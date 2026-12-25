package dev.julminus.mediagrab

import android.app.Activity
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors

/** Pulls the first link out of pasted/shared text, e.g. "Check this out! https://vm.tiktok.com/x/ #fyp". */
internal fun findUrl(text: CharSequence?): String? {
    val link = text?.let { Regex("""https?://[^\s<>"]+""").find(it)?.value } ?: return null
    return link.trimEnd { it in ".,;:!'" || (it == ')' && '(' !in link) } // "(see https://…)" but keep File:Name_(x)
}

/** yt-dlp's stderr is mostly warnings; keep the ERROR line, minus its "ERROR: [Site] id: " prefix. */
internal fun friendlyError(stderr: String): String {
    val line = stderr.lines().lastOrNull { "ERROR" in it } ?: stderr
    return line.substringAfter("ERROR: ").replace(Regex("""^\[[^\]]+] [^:]+: """), "").trim()
}

/** True when yt-dlp's only complaint is photos: an Instagram post can mix them with videos, which did download. */
internal fun onlyPhotosFailed(stderr: String): Boolean {
    val errors = stderr.lines().filter { it.startsWith("ERROR") }
    return errors.isNotEmpty() && errors.all { "[Instagram" in it && "No video formats found" in it }
}

/** A playlist or channel can hold thousands of videos and there is no cancel button; Instagram posts hold 20 at most. */
internal const val MAX_VIDEOS = 20

internal fun savedMessage(count: Int, someFailed: Boolean): String {
    val saved = if (count > 1) "Saved $count videos to Movies/MediaGrab" else "Saved to Movies/MediaGrab"
    return when {
        someFailed -> "$saved\n\nOther videos at this link couldn't be downloaded."
        count >= MAX_VIDEOS -> "$saved\n\nIf this was a playlist or channel, only its start was downloaded."
        else -> saved
    }
}

internal enum class Phase { IDLE, WORKING, DONE, FAILED }

/**
 * Download state lives here, not in the Activity: Android re-creates the Activity on theme, wallpaper
 * and config changes, and a running download has to survive that. Fields are only touched on the main thread.
 */
private object Downloader {
    private val worker = Executors.newSingleThreadExecutor() // library init runs first; downloads never overlap
    private val main = Handler(Looper.getMainLooper())
    private var started = false
    var phase = Phase.IDLE
    var link = ""
    var platform = ""
    var title = ""
    var uploader = ""
    var error = ""
    var percent = -1f
    var uris = emptyList<Uri>()
    var someFailed = false
    var screen: MainActivity? = null

    private fun update(block: Downloader.() -> Unit) = main.post { block(); screen?.render() }

    fun init(app: Context) {
        if (started) return
        started = true
        worker.execute {
            // Android can kill the app mid-download, leaving the cookie copy and half a video behind
            downloadDir(app).deleteRecursively()
            try {
                YoutubeDL.init(app)
                FFmpeg.init(app)
            } catch (e: Exception) {
                update { error = "Couldn't start the downloader: ${e.message}"; phase = Phase.FAILED }
            }
            runCatching { YoutubeDL.updateYoutubeDL(app) } // sites break old yt-dlp often; offline is fine
        }
    }

    fun start(app: Context, link: String) {
        if (phase == Phase.WORKING) {
            Toast.makeText(app, "Wait for the current download to finish", Toast.LENGTH_SHORT).show()
            return
        }
        phase = Phase.WORKING
        this.link = link
        platform = ""
        title = ""
        uploader = ""
        error = ""
        percent = -1f
        uris = emptyList()
        someFailed = false
        screen?.render()
        worker.execute { download(app, link) }
    }

    private fun downloadDir(app: Context) = File(app.cacheDir, "download")

    private fun download(app: Context, link: String) {
        val dir = downloadDir(app).apply { deleteRecursively(); mkdirs() }
        val ytCache = File(app.cacheDir, "yt-dlp").path // reused by the 2nd call, so YouTube's JS challenge is solved once
        val loggedIn = instagramCookies(app).exists()
        // yt-dlp rewrites its cookie file on exit; give it a throwaway copy so a logout mid-download sticks
        val cookies = File(dir, "cookies.txt")
        val finished = File(dir, "finished.txt")
        fun YoutubeDLRequest.common() = addOption("--no-playlist").addOption("--playlist-end", MAX_VIDEOS)
            .addOption("--cache-dir", ytCache)
            .apply { if (loggedIn) addOption("--cookies", cookies.path) }
        try {
            if (loggedIn) instagramCookies(app).copyTo(cookies)
            val info = YoutubeDL.getInfo(YoutubeDLRequest(link).common().addOption("--ignore-errors")) // photos in a mixed post
            update {
                platform = info.extractorKey.orEmpty()
                title = info.title.orEmpty()
                uploader = info.uploader.orEmpty()
            }

            val request = YoutubeDLRequest(link).common()
                // best resolution first; prefer VP9 over AV1 and AAC over Opus so every phone plays the mp4
                .addOption("-S", "res,fps,vcodec:vp9,acodec:aac")
                .addOption("--merge-output-format", "mp4")
                .addOption("--recode-video", "mp4") // no-op for mp4; re-encodes the rare codec mp4 can't hold (e.g. .ogv)
                .addOption("--embed-metadata")
                // numbered in multi-video posts: Instagram gives them all one title, and yt-dlp skips a name it already has
                .addOption("-o", "${dir.path}/%(title).150B%(playlist_index& {}|)s.%(ext)s")
                // only finished videos: a failed one can leave a silent or half-merged mp4 behind
                .addCommands(listOf("--print-to-file", "after_move:filepath", finished.path))
            var failure: Exception? = null // one bad video must not throw away the others
            try {
                YoutubeDL.execute(request, null, false) { p, _, _ -> update { percent = p } }
            } catch (e: YoutubeDLException) {
                if (!onlyPhotosFailed(e.message.orEmpty())) failure = e
            }

            val files = if (finished.exists()) finished.readLines().distinct().map(::File).filter { it.extension == "mp4" } else emptyList()
            val saved = files.mapNotNull {
                try { saveToGallery(app, it) } catch (e: Exception) { failure = e; null }
            }
            if (saved.isEmpty()) throw failure ?: IllegalStateException("No video found at that link.")
            update { uris = saved; someFailed = failure != null; phase = Phase.DONE }
        } catch (e: Exception) {
            val raw = e.message ?: e.toString()
            var msg = friendlyError(raw)
            if (raw.contains("[instagram", ignoreCase = true) && !loggedIn) msg += "\n\nTap \"Log in to Instagram\" below, then try again."
            update { error = msg; phase = Phase.FAILED }
        } finally {
            dir.deleteRecursively()
        }
    }

    /** Copies into shared storage (Movies/MediaGrab) so the gallery and other apps see it. No permission needed. */
    private fun saveToGallery(app: Context, file: File): Uri {
        val resolver = app.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/MediaGrab")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        // Android numbers a repeated name but gives up after 32, and every post by one Instagram user has the same title
        fun <T> renameIfTaken(values: ContentValues, write: () -> T): T = try { write() } catch (e: IllegalStateException) {
            values.put(MediaStore.Video.Media.DISPLAY_NAME, "${file.nameWithoutExtension} ${System.currentTimeMillis()}.mp4")
            write()
        }
        val uri = renameIfTaken(values) { resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) }
            ?: error("Couldn't create the file in Movies/MediaGrab.")
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            renameIfTaken(done) { resolver.update(uri, done, null, null) } // the final name is only claimed here
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // don't leave a half-written video behind
            throw e
        }
        return uri
    }
}

class MainActivity : Activity() {
    private val root: ViewGroup by lazy { findViewById(R.id.root) }
    private val url: EditText by lazy { findViewById(R.id.url) }
    private val fieldError: TextView by lazy { findViewById(R.id.field_error) }
    private val download: Button by lazy { findViewById(R.id.download) }
    private val card: View by lazy { findViewById(R.id.card) }
    private val platform: TextView by lazy { findViewById(R.id.platform) }
    private val videoTitle: TextView by lazy { findViewById(R.id.title) } // not "title": Activity.getTitle() is final
    private val uploader: TextView by lazy { findViewById(R.id.uploader) }
    private val statusIcon: ImageView by lazy { findViewById(R.id.status_icon) }
    private val message: TextView by lazy { findViewById(R.id.message) }
    private val percent: TextView by lazy { findViewById(R.id.percent) }
    private val progress: ProgressBar by lazy { findViewById(R.id.progress) }
    private val share: Button by lazy { findViewById(R.id.share) }
    private val instagramIcon: ImageView by lazy { findViewById(R.id.instagram_icon) }
    private val instagramTitle: TextView by lazy { findViewById(R.id.instagram_title) }
    private val instagramHint: TextView by lazy { findViewById(R.id.instagram_hint) }
    private var shown = Phase.IDLE to "" // last phase + title rendered, to animate only real changes

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        url.setText(Downloader.link) // before the watcher is attached, so a re-created screen doesn't re-download
        download.setOnClickListener { start() }
        share.setOnClickListener { shareVideos(Downloader.uris) }
        findViewById<View>(R.id.paste).setOnClickListener { paste() }
        findViewById<View>(R.id.instagram).setOnClickListener {
            if (instagramCookies(this).exists()) {
                logOutOfInstagram(this)
                showInstagramState()
            } else {
                startActivity(Intent(this, InstagramLoginActivity::class.java))
            }
        }
        url.setOnEditorActionListener { _, _, _ -> start(); true }
        url.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                fieldError.visibility = View.GONE
                if (count > 1 && findUrl(s) != null) start() // pasted or shared, not typed
            }
        })

        Downloader.screen = this
        Downloader.init(applicationContext)
        shown = Downloader.phase to Downloader.title // a re-created screen shows the current state without replaying animations
        render()
        if (savedInstanceState == null) handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onResume() {
        super.onResume()
        showInstagramState() // may have just come back from the login screen
    }

    override fun onDestroy() {
        if (Downloader.screen === this) Downloader.screen = null
        super.onDestroy()
    }

    private fun handleShare(intent: Intent) {
        // Re-opening from Recents hands back the old share; don't download it a second time
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        findUrl(intent.getCharSequenceExtra(Intent.EXTRA_TEXT))?.let { url.setText(it) } // the text watcher starts it
    }

    private fun paste() {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        val link = findUrl(clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this))
        if (link == null) showFieldError("There's no link on your clipboard. Copy one from TikTok, YouTube or Instagram first.")
        else url.setText(link) // the text watcher starts it
    }

    private fun start() {
        val link = findUrl(url.text) ?: return showFieldError("That doesn't look like a link. It should start with https://")
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(url.windowToken, 0)
        url.clearFocus()
        Downloader.start(applicationContext, link)
    }

    private fun showFieldError(text: String) {
        fieldError.text = text
        fieldError.visibility = View.VISIBLE
    }

    private fun showInstagramState() {
        val loggedIn = instagramCookies(this).exists()
        instagramIcon.setImageResource(if (loggedIn) R.drawable.ic_log_out else R.drawable.ic_log_in)
        instagramTitle.text = if (loggedIn) "Log out of Instagram" else "Log in to Instagram"
        instagramHint.text = if (loggedIn) "Logged in. Private posts you can see will download."
        else "For private posts and posts that need an account"
    }

    fun render() {
        val d = Downloader
        // Animate when the screen's structure changes (phase or title), never on progress ticks.
        // Platform animators honour the system "Remove animations" setting on their own.
        if (shown != (d.phase to d.title)) {
            TransitionManager.beginDelayedTransition(root, AutoTransition().setDuration(220).excludeTarget(card, true))
            if (shown.first == Phase.IDLE) rise(card)
            if (d.phase == Phase.DONE && shown.first != Phase.DONE) pop(statusIcon)
            shown = d.phase to d.title
        }

        val working = d.phase == Phase.WORKING
        val p = d.percent.toInt()
        val knownProgress = working && p in 1..99 // -1 = starting, 100 = merging/finishing

        download.isEnabled = !working
        download.text = if (working) "Downloading…" else "Download"
        card.show(d.phase != Phase.IDLE)
        platform.text = d.platform
        platform.show(d.platform.isNotEmpty())
        videoTitle.text = d.title.ifEmpty {
            if (d.phase == Phase.FAILED) "Couldn't download this" else Uri.parse(d.link).host?.removePrefix("www.").orEmpty()
        }
        uploader.text = "by ${d.uploader}"
        uploader.show(d.uploader.isNotEmpty())

        message.text = when (d.phase) {
            Phase.DONE -> savedMessage(d.uris.size, d.someFailed)
            Phase.FAILED -> d.error
            else -> when {
                d.title.isEmpty() -> "Finding the video…"
                p < 0 -> "Starting download…"
                p >= 100 -> "Finishing up…"
                else -> "Downloading"
            }
        }
        message.setTextColor(getColor(when (d.phase) {
            Phase.DONE -> R.color.success
            Phase.FAILED -> R.color.error
            else -> R.color.text_secondary
        }))
        statusIcon.show(d.phase == Phase.DONE || d.phase == Phase.FAILED)
        statusIcon.setImageResource(if (d.phase == Phase.FAILED) R.drawable.ic_alert_circle else R.drawable.ic_check_circle)
        statusIcon.imageTintList = message.textColors

        percent.text = "$p%"
        percent.show(knownProgress)
        progress.show(working)
        progress.isIndeterminate = !knownProgress
        if (knownProgress) progress.setProgress(p, true)
        share.show(d.phase == Phase.DONE)
    }

    /** Card enters by fading up from just below the button that created it. */
    private fun rise(v: View) {
        v.alpha = 0f
        v.translationY = 16 * resources.displayMetrics.density
        v.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator(2f))
    }

    /** Small, quick settle on the success check; failures stay still. */
    private fun pop(v: View) {
        v.scaleX = 0.6f
        v.scaleY = 0.6f
        v.animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(OvershootInterpolator(1.4f))
    }

    private fun View.show(visible: Boolean) {
        visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun shareVideos(uris: List<Uri>) {
        val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        send.setType("video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send, null))
    }
}
