package com.prteam.work.automation

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.*
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

object KeepAliveWebViewFactory {

    private val cookieFlushExecutor = Executors.newSingleThreadExecutor()
    private val lastCookieFlushAtMs = AtomicLong(0L)

    // User-Agent Chrome Android officiel pour que le bouton "Se connecter" d'Instagram réponde
    private const val CHROME_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    class KeepAliveWebView(context: Context) : WebView(context) {
        @Volatile var keepAwakeInBackground: Boolean = false
        @Volatile var lastPageUrl: String = ""

        override fun onWindowVisibilityChanged(visibility: Int) {
            if (keepAwakeInBackground && visibility != VISIBLE) {
                super.onWindowVisibilityChanged(VISIBLE)
            } else {
                super.onWindowVisibilityChanged(visibility)
            }
        }

        override fun onTouchEvent(event: MotionEvent?): Boolean {
            if (event?.actionMasked == MotionEvent.ACTION_DOWN) {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            return super.onTouchEvent(event)
        }
    }

    fun resolveDeepLink(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val trimmed = rawUrl.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("intent://")) {
            val fallback = Regex("(?:^|[;?])S\\.browser_fallback_url=([^;]+)").find(trimmed)
            if (fallback != null) {
                val decoded = try { URLDecoder.decode(fallback.groupValues[1], "UTF-8") } catch (_: Exception) { fallback.groupValues[1] }
                if (isAllowedHost(decoded)) return decoded
            }
            val beforeIntent = trimmed.substring(9).substringBefore("#Intent").trimEnd('#')
            if (beforeIntent.isNotBlank()) {
                val normalized = Regex("^(?:www\\.)?instagram\\.com/_u/([A-Za-z0-9_.]+)/?")
                    .replace(beforeIntent, "https://instagram.com")
                val candidate = "https://$normalized"
                if (isAllowedHost(candidate)) return candidate
            }
            return null
        }
        if (lower.startsWith("instagram://")) {
            val userMatch = Regex("[?&]username=([A-Za-z0-9_.]+)").find(trimmed) ?: return null
            return "https://instagram.com{userMatch.groupValues[1]}/"
        }
        return null
    }

    fun isAllowedHost(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = try { Uri.parse(url).host?.lowercase(Locale.ROOT) ?: "" } catch (_: Exception) { "" }
        return host == "pr.social" || host.endsWith(".pr.social") ||
               host == "instagram.com" || host.endsWith(".instagram.com") ||
               host.endsWith(".cdninstagram.com") || host.endsWith(".fbcdn.net") ||
               host.contains("facebook.com") || host.contains("fbsbx.com")
    }

    private fun flushCookiesAsync() {
        val now = SystemClock.elapsedRealtime()
        val prev = lastCookieFlushAtMs.get()
        if (now - prev >= 2000L && lastCookieFlushAtMs.compareAndSet(prev, now)) {
            cookieFlushExecutor.execute {
                try { CookieManager.getInstance().flush() } catch (_: Exception) {}
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun create(
        context: Context,
        site: SiteTarget,
        onPageFinished: (SiteTarget, String) -> Unit,
        onRouteToSite: (SiteTarget, String) -> Unit,
        onLog: (String, String) -> Unit
    ): KeepAliveWebView {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)

        val webView = KeepAliveWebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(-1)
            if (Build.VERSION.SDK_INT >= 29) isForceDarkAllowed = false
            isFocusable = true
            isFocusableInTouchMode = true
        }
        cm.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(false)
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            offscreenPreRaster = true
            userAgentString = CHROME_MOBILE_UA
        }

        if (Build.VERSION.SDK_INT >= 26) {
            webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val targetUrl = request?.url?.toString() ?: return false
                val isMain = request.isForMainFrame
                val lower = targetUrl.lowercase(Locale.ROOT)

                if (lower.startsWith("about:") || lower.startsWith("data:") || lower.startsWith("blob:") || lower.startsWith("javascript:")) {
                    return false
                }
                if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                    val resolved = resolveDeepLink(targetUrl)
                    if (resolved != null) {
                        if (resolved.contains("instagram.com") && site != SiteTarget.INSTAGRAM) {
                            onRouteToSite(SiteTarget.INSTAGRAM, resolved)
                        } else {
                            view?.loadUrl(resolved)
                        }
                    }
                    return true
                }
                if (isMain && !isAllowedHost(targetUrl)) {
                    onLog("WARN", "Domaine externe bloqué : $targetUrl")
                    return true
                }
                if (isMain && site == SiteTarget.PR_SOCIAL && targetUrl.contains("instagram.com")) {
                    onRouteToSite(SiteTarget.INSTAGRAM, targetUrl)
                    return true
                }
                return false
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                flushCookiesAsync()
                if (!url.isNullOrBlank() && !url.startsWith("about:")) {
                    (view as? KeepAliveWebView)?.lastPageUrl = url
                    onPageFinished(site, url)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                flushCookiesAsync()
                if (!url.isNullOrBlank() && !url.startsWith("about:")) {
                    (view as? KeepAliveWebView)?.lastPageUrl = url
                    onPageFinished(site, url)
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun getDefaultVideoPoster(): Bitmap =
                Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
        }

        return webView
    }
}

