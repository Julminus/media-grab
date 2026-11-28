package dev.julminus.mediagrab

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors

/** Pulls the first link out of pasted/shared text, e.g. "Check this out! https://vm.tiktok.com/x/ #fyp". */
internal fun findUrl(text: CharSequence?): String? = text?.let { Regex("""https?://\S+""").find(it)?.value }

class MainActivity : Activity() {
    // One thread: library init/update finishes before the first download, and downloads never overlap.
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var url: EditText
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var share: Button
    private var busy = false // main thread only

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        url = findViewById(R.id.url)
        status = findViewById(R.id.status)
        progress = findViewById(R.id.progress)
        share = findViewById(R.id.share)

        findViewById<Button>(R.id.download).setOnClickListener { start() }
        url.setOnEditorActionListener { _, _, _ -> start(); true }
        url.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (count > 1 && findUrl(s) != null) url.post { start() } // pasted or shared, not typed
            }
        })

        worker.execute {
            try {
                YoutubeDL.init(applicationContext)
                FFmpeg.init(applicationContext)
            } catch (e: Exception) {
                ui { status.text = "Failed to start downloader: ${e.message}" }
            }
            runCatching { YoutubeDL.updateYoutubeDL(applicationContext) } // sites break old yt-dlp often; offline is fine
        }

        if (savedInstanceState == null) handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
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
        if (busy) return
        busy = true
        share.visibility = View.GONE
        progress.visibility = View.VISIBLE
        progress.isIndeterminate = true
        status.text = "Detecting platform…"
        worker.execute { download(link) }
    }

    private fun download(link: String) {
        val dir = File(cacheDir, "download").apply { deleteRecursively(); mkdirs() }
        val ytCache = File(cacheDir, "yt-dlp").path // reused by the 2nd call, so YouTube's JS challenge is solved once
        try {
            val info = YoutubeDL.getInfo(
                YoutubeDLRequest(link).addOption("--no-playlist").addOption("--cache-dir", ytCache)
            )
            ui { status.text = "${info.extractorKey}\n${info.title}\nby ${info.uploader ?: "unknown"}" }

            val request = YoutubeDLRequest(link)
                .addOption("--no-playlist")
                .addOption("--cache-dir", ytCache)
                // best resolution first; prefer VP9 over AV1 and AAC over Opus so every phone plays the mp4
                .addOption("-S", "res,fps,vcodec:vp9,acodec:aac")
                .addOption("--merge-output-format", "mp4")
                .addOption("--remux-video", "mp4")
                .addOption("--embed-metadata")
                .addOption("-o", "${dir.path}/%(title).150B.%(ext)s")
            YoutubeDL.execute(request, null, false) { percent, _, _ ->
                ui { progress.isIndeterminate = percent <= 0; progress.progress = percent.toInt() }
            }

            val files = dir.listFiles { f -> f.extension == "mp4" }.orEmpty()
            check(files.isNotEmpty()) { "No video found at that link." }
            val uris = files.map(::saveToGallery)
            ui {
                status.append("\n\nSaved to Movies/MediaGrab:\n" + files.joinToString("\n") { it.name })
                share.setOnClickListener { shareVideos(uris) }
                share.visibility = View.VISIBLE
            }
        } catch (e: Exception) {
            // yt-dlp's stderr is mostly warnings; the ERROR line is the one that explains the failure
            val msg = e.message?.lines()?.lastOrNull { "ERROR" in it } ?: e.message ?: e.toString()
            ui { status.text = "Failed: $msg" }
        } finally {
            dir.deleteRecursively()
            ui { busy = false; progress.visibility = View.INVISIBLE }
        }
    }

    /** Copies into shared storage (Movies/MediaGrab) so the gallery and other apps see it. No permission needed. */
    private fun saveToGallery(file: File): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/MediaGrab")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Couldn't create the file in Movies/MediaGrab.")
        try {
            contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null) // don't leave a half-written video behind
            throw e
        }
        contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        return uri
    }

    private fun shareVideos(uris: List<Uri>) {
        val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        send.setType("video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send, null))
    }

    private fun ui(block: () -> Unit) = runOnUiThread(block)
}
