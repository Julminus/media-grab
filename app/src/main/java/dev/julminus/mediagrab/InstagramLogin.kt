package dev.julminus.mediagrab

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.File

private const val INSTAGRAM = "https://www.instagram.com"

/** yt-dlp reads this via --cookies. App-private storage, excluded from backups (see manifest). */
internal fun instagramCookies(ctx: Context) = File(ctx.filesDir, "instagram_cookies.txt")

internal fun logOutOfInstagram(ctx: Context) {
    instagramCookies(ctx).delete()
    CookieManager.getInstance().removeAllCookies(null)
}

/** WebView's "a=1; b=2" cookie header -> the Netscape cookies.txt format yt-dlp reads. */
internal fun toNetscapeCookies(header: String, expiry: Long): String =
    "# Netscape HTTP Cookie File\n" + header.split(';').map { it.trim() }.filter { "=" in it }.joinToString("") {
        val (name, value) = it.split("=", limit = 2)
        ".instagram.com\tTRUE\t/\tTRUE\t$expiry\t$name\t$value\n"
    }

/** The real instagram.com login page; closes itself once Instagram hands out a session cookie. */
class InstagramLoginActivity : Activity() {
    private lateinit var web: WebView

    // Polled because Instagram is a single-page app: logging in doesn't always trigger a page load.
    private val checkLogin = object : Runnable {
        override fun run() {
            val header = CookieManager.getInstance().getCookie(INSTAGRAM)
            if (header == null || "sessionid=" !in header) {
                web.postDelayed(this, 1000)
                return
            }
            val oneYear = System.currentTimeMillis() / 1000 + 365L * 24 * 3600
            instagramCookies(this@InstagramLoginActivity).writeText(toNetscapeCookies(header, oneYear))
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = WebViewClient() // keep navigation inside the WebView
        web.loadUrl("$INSTAGRAM/accounts/login/")
        web.post(checkLogin)
    }
}
