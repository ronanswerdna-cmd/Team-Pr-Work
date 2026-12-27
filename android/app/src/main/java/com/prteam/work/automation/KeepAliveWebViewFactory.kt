package com.prteam.work.automation

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Message
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.*
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

object KeepAliveWebViewFactory {

    private val cookieFlushExecutor = Executors.newSingleThreadExecutor()
    private val lastCookieFlushAtMs = AtomicLong(0L)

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
    }

    private fun buildNativeMobileUserAgent(context: Context): String {
        val raw = try { WebSettings.getDefaultUserAgent(context) } catch (_: Exception) { "" }
        if (raw.isBlank()) {
            return "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        }
        return raw.replace("; wv)", ")").replace("Version/4.0 ", "")
    }

           fun resolveDeepLink(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val trimmed = rawUrl.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        val igBase = "https://" + "www" + "about:sanitized"
        if (lower.startsWith("intent://")) {
            val fallback = Regex("(?:^|[;?])S\\.browser_fallback_url=([^;]+)").find(trimmed)
            if (fallback != null) {
                val decoded = try { URLDecoder.decode(fallback.groupValues[1], "UTF-8") } catch (_: Exception) { fallback.groupValues[1] }
                if (isAllowedHost(decoded)) return decoded
            }
            val beforeIntent = trimmed.substring(9).substringBefore("#Intent").trimEnd('#')
            if (beforeIntent.isNotBlank()) {
                val normalized = Regex("^(?:www\\.)?instagram\\.com/_u/([A-Za-z0-9_.]+)/?")
                    .replace(beforeIntent, igBase + "$1/")
                val candidate = if (normalized.startsWith("http")) normalized else "https://$normalized"
                if (isAllowedHost(candidate)) return candidate
            }
            return null
        }
        if (lower.startsWith("instagram://")) {
            val userMatch = Regex("[?&]username=([A-Za-z0-9_.]+)").find(trimmed) ?: return null
            return igBase + userMatch.groupValues[1] + "/"
        }
        return null
    }
        if (lower.startsWith("instagram://")) {
            val userMatch = Regex("[?&]username=([A-Za-z0-9_.]+)").find(trimmed) ?: return null
            return igBase + userMatch.groupValues[1] + "/"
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

    fun flushCookiesNow() {
        try { CookieManager.getInstance().flush() } catch (_: Exception) {}
    }

    private fun flushCookiesAsync() {
        val now = SystemClock.elapsedRealtime()
        val prev = lastCookieFlushAtMs.get()
        if (now - prev >= 1000L && lastCookieFlushAtMs.compareAndSet(prev, now)) {
            cookieFlushExecutor.execute { flushCookiesNow() }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun create(
        context: Context,
        site: SiteTarget,
        onPageFinished: (SiteTarget, String) -> Unit,
        onRouteToSite: (SiteTarget, String) -> Unit,
        onLog: (String, String) -> Unit,
        onProgress: ((Int) -> Unit)? = null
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
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            userAgentString = buildNativeMobileUserAgent(context)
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
                flushCookiesNow()
                if (!url.isNullOrBlank() && !url.startsWith("about:")) {
                    (view as? KeepAliveWebView)?.lastPageUrl = url
                    onPageFinished(site, url)
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val newWebView = WebView(context)
                newWebView.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                        val popupUrl = req?.url?.toString()
                        if (!popupUrl.isNullOrBlank() && popupUrl.startsWith("http")) {
                            view?.loadUrl(popupUrl)
                        }
                        return true
                    }
                }
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                transport.webView = newWebView
                resultMsg.sendToTarget()
                return true
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onProgress?.invoke(newProgress)
            }

            override fun getDefaultVideoPoster(): Bitmap =
                Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
        }

        return webView
    }
}
