package dev.julminus.mediagrab

import android.app.Activity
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
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors

/** Pulls the first link out of pasted/shared text, e.g. "Check this out! https://vm.tiktok.com/x/ #fyp". */
internal fun findUrl(text: CharSequence?): String? = text?.let { Regex("""https?://\S+""").find(it)?.value }

/**
 * Download state lives here, not in the Activity: Android re-creates the Activity on theme, wallpaper
 * and config changes, and a running download has to survive that. Fields are only touched on the main thread.
 */
private object Downloader {
    private val worker = Executors.newSingleThreadExecutor() // library init runs first; downloads never overlap
    private val main = Handler(Looper.getMainLooper())
    private var started = false
    var busy = false
    var link = ""
    var status = ""
    var percent = -1f
    var uris = emptyList<Uri>()
    var screen: MainActivity? = null

    private fun update(block: Downloader.() -> Unit) = main.post { block(); screen?.render() }

    fun init(app: Context) {
        if (started) return
        started = true
        worker.execute {
            try {
                YoutubeDL.init(app)
                FFmpeg.init(app)
            } catch (e: Exception) {
                update { status = "Failed to start downloader: ${e.message}" }
            }
            runCatching { YoutubeDL.updateYoutubeDL(app) } // sites break old yt-dlp often; offline is fine
        }
    }

    fun start(app: Context, link: String) {
        if (busy) {
            Toast.makeText(app, "Wait for the current download to finish", Toast.LENGTH_SHORT).show()
            return
        }
        busy = true
        this.link = link
        status = "Detecting platform…"
        percent = -1f
        uris = emptyList()
        screen?.render()
        worker.execute { download(app, link) }
    }

    private fun download(app: Context, link: String) {
        val dir = File(app.cacheDir, "download").apply { deleteRecursively(); mkdirs() }
        val ytCache = File(app.cacheDir, "yt-dlp").path // reused by the 2nd call, so YouTube's JS challenge is solved once
        val loggedIn = instagramCookies(app).exists()
        // yt-dlp rewrites its cookie file on exit; give it a throwaway copy so a logout mid-download sticks
        val cookies = File(dir, "cookies.txt")
        fun YoutubeDLRequest.common() = addOption("--no-playlist").addOption("--cache-dir", ytCache)
            .apply { if (loggedIn) addOption("--cookies", cookies.path) }
        try {
            if (loggedIn) instagramCookies(app).copyTo(cookies)
            val info = YoutubeDL.getInfo(YoutubeDLRequest(link).common())
            update { status = "${info.extractorKey}\n${info.title}\nby ${info.uploader ?: "unknown"}" }

            val request = YoutubeDLRequest(link).common()
                // best resolution first; prefer VP9 over AV1 and AAC over Opus so every phone plays the mp4
                .addOption("-S", "res,fps,vcodec:vp9,acodec:aac")
                .addOption("--merge-output-format", "mp4")
                .addOption("--recode-video", "mp4") // no-op for mp4; re-encodes the rare codec mp4 can't hold (e.g. .ogv)
                .addOption("--embed-metadata")
                .addOption("-o", "${dir.path}/%(title).150B.%(ext)s")
            YoutubeDL.execute(request, null, false) { p, _, _ -> update { percent = p } }

            val files = dir.listFiles { f -> f.extension == "mp4" }.orEmpty()
            check(files.isNotEmpty()) { "No video found at that link." }
            val saved = files.map { saveToGallery(app, it) }
            update {
                status += "\n\nSaved to Movies/MediaGrab:\n" + files.joinToString("\n") { it.name }
                uris = saved
            }
        } catch (e: Exception) {
            // yt-dlp's stderr is mostly warnings; the ERROR line is the one that explains the failure
            var msg = e.message?.lines()?.lastOrNull { "ERROR" in it } ?: e.message ?: e.toString()
            if ("[Instagram]" in msg && !loggedIn) msg += "\n\nTap \"Log in to Instagram\" below, then try again."
            update { status = "Failed: $msg" }
        } finally {
            dir.deleteRecursively()
            update { busy = false }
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
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Couldn't create the file in Movies/MediaGrab.")
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // don't leave a half-written video behind
            throw e
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        return uri
    }
}

class MainActivity : Activity() {
    private lateinit var url: EditText
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var share: Button
    private lateinit var instagram: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        url = findViewById(R.id.url)
        status = findViewById(R.id.status)
        progress = findViewById(R.id.progress)
        share = findViewById(R.id.share)
        instagram = findViewById(R.id.instagram)
        instagram.setOnClickListener {
            if (instagramCookies(this).exists()) {
                logOutOfInstagram(this)
                showInstagramState()
            } else {
                startActivity(Intent(this, InstagramLoginActivity::class.java))
            }
        }

        url.setText(Downloader.link) // before the watcher is attached, so a re-created screen doesn't re-download
        findViewById<Button>(R.id.download).setOnClickListener { start() }
        share.setOnClickListener { shareVideos(Downloader.uris) }
        url.setOnEditorActionListener { _, _, _ -> start(); true }
        url.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (count > 1 && findUrl(s) != null) start() // pasted or shared, not typed
            }
        })

        Downloader.screen = this
        Downloader.init(applicationContext)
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

    private fun showInstagramState() {
        instagram.text = if (instagramCookies(this).exists()) "Log out of Instagram" else "Log in to Instagram"
    }

    override fun onDestroy() {
        if (Downloader.screen === this) Downloader.screen = null
        super.onDestroy()
    }

    private fun handleShare(intent: Intent) {
        findUrl(intent.getStringExtra(Intent.EXTRA_TEXT))?.let { url.setText(it) } // the text watcher starts it
    }

    private fun start() {
        val link = findUrl(url.text)
        if (link == null) {
            status.text = "That doesn't look like a link."
            return
        }
        Downloader.start(applicationContext, link)
    }

    fun render() {
        status.text = Downloader.status
        progress.visibility = if (Downloader.busy) View.VISIBLE else View.INVISIBLE
        progress.isIndeterminate = Downloader.percent <= 0
        progress.progress = Downloader.percent.toInt()
        share.visibility = if (Downloader.uris.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun shareVideos(uris: List<Uri>) {
        val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        send.setType("video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send, null))
    }
}
