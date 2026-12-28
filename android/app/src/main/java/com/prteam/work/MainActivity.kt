package com.prteam.work

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.webkit.WebViewAssetLoader
import com.prteam.work.automation.AutoRunnerForegroundService
import com.prteam.work.automation.AutoTaskEngine
import com.prteam.work.automation.KeepAliveWebViewFactory
import com.prteam.work.automation.SiteTarget
import com.prteam.work.automation.TaskMode
import com.prteam.work.automation.WebViewAccessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : Activity(), WebViewAccessor {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var engine: AutoTaskEngine

    private lateinit var appWeb: WebView
    private lateinit var browserWeb: KeepAliveWebViewFactory.KeepAliveWebView
    private var bgIgWeb: KeepAliveWebViewFactory.KeepAliveWebView? = null

    private lateinit var browserLayer: LinearLayout
    private lateinit var browserBackBtn: TextView
    private lateinit var browserUrlInput: EditText
    private lateinit var browserProgress: ProgressBar
    private lateinit var browserStatus: TextView
    private lateinit var assetLoader: WebViewAssetLoader

    private var browserOpen = false
    private var browserSite: String? = null
    private var closeOnLogin = false
    private var completedTasksCount = 0
    private val mainHandler = Handler(Looper.getMainLooper())

    private val loginWatcherRunnable = object : Runnable {
        override fun run() {
            if (browserOpen && closeOnLogin) {
                KeepAliveWebViewFactory.flushCookiesNow()
                val currentUrl = browserWeb.url ?: browserWeb.lastPageUrl
                if (browserSite == SITE_INSTAGRAM && hasInstagramSession()) {
                    completeLogin(SITE_INSTAGRAM)
                    return
                }
                if (browserSite == SITE_PRSOCIAL && hasPrSocialSession(currentUrl)) {
                    completeLogin(SITE_PRSOCIAL)
                    return
                }
                mainHandler.postDelayed(this, 1500L)
            }
        }
    }

    private inner class WwwAssetPathHandler : WebViewAssetLoader.PathHandler {
        override fun handle(path: String): WebResourceResponse? {
            val clean = path.trimStart('/').ifEmpty { "index.html" }
            val candidates = if (clean.endsWith("/")) listOf(clean + "index.html")
            else listOf(clean, "$clean/index.html")
            for (candidate in candidates) {
                try {
                    val stream = assets.open("www/$candidate")
                    return WebResourceResponse(mimeTypeFor(candidate), if (isTextAsset(candidate)) "UTF-8" else null, stream)
                } catch (_: Exception) {}
            }
            return null
        }
    }

    private fun isTextAsset(path: String): Boolean {
        val lower = path.lowercase()
        return lower.endsWith(".html") || lower.endsWith(".js") || lower.endsWith(".css") || lower.endsWith(".svg") || lower.endsWith(".json")
    }

    private fun mimeTypeFor(path: String): String = when {
        path.endsWith(".html", true) -> "text/html"
        path.endsWith(".js", true) -> "application/javascript"
        path.endsWith(".css", true) -> "text/css"
        path.endsWith(".svg", true) -> "image/svg+xml"
        path.endsWith(".png", true) -> "image/png"
        path.endsWith(".jpg", true) || path.endsWith(".jpeg", true) -> "image/jpeg"
        path.endsWith(".json", true) -> "application/json"
        else -> "application/octet-stream"
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = COLOR_BACKGROUND
        window.navigationBarColor = COLOR_BACKGROUND

        val prefs = getSharedPreferences("PRWorkPrefs", MODE_PRIVATE)
        completedTasksCount = prefs.getInt("completed_tasks", 0)

        engine = AutoTaskEngine(
            context = this,
            scope = scope,
            onLog = { _, _, site, message ->
                runOnUiThread {
                    pushAppLog("[$site] $message")
                    setBrowserStatus(message)
                }
            },
            onToast = { msg ->
                runOnUiThread { pushAppLog(msg) }
            }
        )

        assetLoader = WebViewAssetLoader.Builder()
            .setDomain(APP_HOST)
            .addPathHandler("/", WwwAssetPathHandler())
            .build()

        val root = FrameLayout(this).apply {
            setBackgroundColor(COLOR_BACKGROUND)
            fitsSystemWindows = true
        }

        appWeb = buildAppWebView()
        browserLayer = buildBrowserLayer()
        browserLayer.visibility = View.GONE

        engine.attachAccessor(this)

        root.addView(appWeb, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(browserLayer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        setContentView(root)

        observeEngineState()
        appWeb.loadUrl(APP_URL)
    }

    override fun getWebView(site: SiteTarget): WebView? = when (site) {
        SiteTarget.PR_SOCIAL -> browserWeb
        SiteTarget.INSTAGRAM -> ensureBackgroundIgWebView()
    }

    private fun observeEngineState() {
        scope.launch {
            engine.state.collectLatest { st ->
                val totalDone = completedTasksCount + st.completedInSession
                if (st.completedInSession > 0) {
                    getSharedPreferences("PRWorkPrefs", MODE_PRIVATE)
                        .edit().putInt("completed_tasks", totalDone).apply()
                    notifyApp("updateTaskCount", totalDone.toString())
                }
                if (!st.igUsername.isNullOrBlank()) {
                    getSharedPreferences("PRWorkPrefs", MODE_PRIVATE)
                        .edit().putBoolean("ig_connected", true).apply()
                    notifyApp("setIgConnected", "true")
                }
                if (st.isRunning) {
                    notifyApp("updateBotStatus", "\"running\"")
                    val title = if (st.batchRestRemainingSeconds > 0)
                        "PR Work · Pause ${AutoTaskEngine.formatCountdownMmSs(st.batchRestRemainingSeconds)}"
                    else
                        "PR Work · Cycle #${st.cycleNumber} (${st.completedInSession}/50)"
                    AutoRunnerForegroundService.startOrUpdate(
                        this@MainActivity, title, "${st.phase.label} — ${st.lastDetail}", showBubble = true
                    )
                } else {
                    notifyApp("updateBotStatus", "\"paused\"")
                    AutoRunnerForegroundService.stop(this@MainActivity)
                }
            }
        }

        scope.launch {
            AutoRunnerForegroundService.commands.collectLatest { cmd ->
                if (cmd == "STOP") engine.stop("Arrêté depuis la notification")
            }
        }
    }

    override fun onPause() {
        super.onPause()
        KeepAliveWebViewFactory.flushCookiesNow()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(loginWatcherRunnable)
        KeepAliveWebViewFactory.flushCookiesNow()
        engine.detachAccessor()
        scope.cancel()
        browserWeb.destroy()
        bgIgWeb?.destroy()
        appWeb.destroy()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (browserOpen) {
            if (browserWeb.canGoBack()) browserWeb.goBack()
            else closeBrowserFromUser()
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun pill(fill: Int, stroke: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radius).toFloat()
            setColor(fill)
            setStroke(dp(1), stroke)
        }

    private fun chromeButton(label: String, description: String): TextView =
        TextView(this).apply {
            text = label
            contentDescription = description
            setTextColor(COLOR_FOREGROUND)
            textSize = 15f
            gravity = Gravity.CENTER
            background = pill(COLOR_SURFACE, COLOR_BORDER, 10)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
        }

    private fun buildBrowserLayer(): LinearLayout {
        val layer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BACKGROUND)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COLOR_CARD)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        browserBackBtn = chromeButton("←", "Retour").apply {
            setOnClickListener {
                if (browserWeb.canGoBack()) browserWeb.goBack()
                else closeBrowserFromUser()
            }
        }
        topBar.addView(browserBackBtn)

        val homeBtn = chromeButton("⌂", "Accueil").apply {
            (layoutParams as LinearLayout.LayoutParams).leftMargin = dp(6)
            setOnClickListener {
                val homeUrl = when (browserSite) {
                    SITE_INSTAGRAM -> IG_HOME_URL
                    SITE_PRSOCIAL -> TASKS_URL
                    else -> GOOGLE_HOME
                }
                browserWeb.loadUrl(homeUrl)
            }
        }
        topBar.addView(homeBtn)

        browserUrlInput = EditText(this).apply {
            hint = "Rechercher ou saisir une URL"
            setHintTextColor(COLOR_MUTED)
            setTextColor(COLOR_FOREGROUND)
            textSize = 13f
            isSingleLine = true
            isFocusable = true
            isFocusableInTouchMode = true
            setSelectAllOnFocus(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            background = pill(COLOR_SURFACE, COLOR_BORDER, 10)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                leftMargin = dp(6)
                rightMargin = dp(6)
            }
            setOnClickListener {
                requestFocus()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                    navigateFromAddressBar()
                    true
                } else false
            }
        }
        topBar.addView(browserUrlInput)

        val refreshBtn = chromeButton("↻", "Actualiser").apply {
            (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(6)
            setOnClickListener { forceFastRefresh() }
        }
        topBar.addView(refreshBtn)

        val closeBtn = chromeButton("✕", "Fermer").apply {
            setOnClickListener { closeBrowserFromUser() }
        }
        topBar.addView(closeBtn)
        layer.addView(topBar)

        browserProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(3))
        }
        layer.addView(browserProgress)

        browserStatus = TextView(this).apply {
            setBackgroundColor(0xFF1F242D.toInt())
            setTextColor(COLOR_FOREGROUND)
            textSize = 12f
            setPadding(dp(12), dp(8), dp(12), dp(8))
            visibility = View.GONE
        }
        layer.addView(browserStatus)

        browserWeb = buildBrowserWebView()
        layer.addView(browserWeb, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        return layer
    }

    private fun forceFastRefresh() {
        val target = browserUrlInput.text?.toString()?.trim()?.takeIf { it.startsWith("http") }
            ?: browserWeb.url
            ?: when (browserSite) {
                SITE_INSTAGRAM -> IG_LOGIN_URL
                SITE_PRSOCIAL -> PR_LOGIN_URL
                else -> GOOGLE_HOME
            }
        browserProgress.progress = 15
        browserProgress.visibility = View.VISIBLE
        setBrowserStatus("Actualisation rapide…")
        browserWeb.stopLoading()
        browserWeb.clearCache(false)
        browserWeb.loadUrl(target)
    }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun buildAppWebView(): WebView {
        val web = WebView(this)
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(web, true)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }
        web.addJavascriptInterface(NativeBridge(), "AndroidBridge")
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (url.startsWith(APP_URL)) return false
                openFreeBrowser(url)
                return true
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                checkInitialLogins()
            }
        }
        return web
    }

    private fun buildBrowserWebView(): KeepAliveWebViewFactory.KeepAliveWebView {
        return KeepAliveWebViewFactory.create(
            context = this,
            site = SiteTarget.PR_SOCIAL,
            onPageFinished = { site, url ->
                runOnUiThread {
                    if (!browserUrlInput.hasFocus()) {
                        browserUrlInput.setText(url)
                    }
                    handleBrowserPage(url)
                    engine.onPageFinished(site, url)
                }
            },
               onRouteToSite = { target, url ->
                if (target == SiteTarget.INSTAGRAM) {
                    engine.onCapturedTargetUrl(url)
                    runOnUiThread { ensureBackgroundIgWebView().loadUrl(url) }
                }
            },
            onLog = { _, msg ->
                runOnUiThread { setBrowserStatus(msg) }
            },
            onProgress = { progress ->
                runOnUiThread {
                    browserProgress.progress = progress
                    browserProgress.visibility = if (progress in 1..99) View.VISIBLE else View.GONE
                    if (progress >= 100 && browserStatus.text == "Actualisation rapide…") {
                        browserStatus.visibility = View.GONE
                    }
                }
            }
        )
    }

    private fun ensureBackgroundIgWebView(): KeepAliveWebViewFactory.KeepAliveWebView {
        bgIgWeb?.let { return it }
        val web = KeepAliveWebViewFactory.create(
            context = this,
            site = SiteTarget.INSTAGRAM,
            onPageFinished = { site, url ->
                engine.onPageFinished(site, url)
            },
            onRouteToSite = { _, _ -> },
            onLog = { _, _ -> }
        )
        val loggingIn = closeOnLogin && browserSite == SITE_INSTAGRAM
        if (!loggingIn && hasInstagramSession()) web.loadUrl(IG_HOME_URL)
        bgIgWeb = web
        return web
    }
    private fun openInAppBrowser(url: String, site: String?, closeOnLoginFlow: Boolean) {
        browserSite = site
        closeOnLogin = closeOnLoginFlow
        browserOpen = true
        browserLayer.visibility = View.VISIBLE
        browserUrlInput.setText(url)
        if (site == SITE_INSTAGRAM && closeOnLoginFlow) {
            bgIgWeb?.stopLoading()
            bgIgWeb?.loadUrl("about:blank")
        }
        browserWeb.loadUrl(url)
        mainHandler.removeCallbacks(loginWatcherRunnable)
        if (closeOnLoginFlow) {
            mainHandler.postDelayed(loginWatcherRunnable, 1500L)
        }
    }

    private fun openFreeBrowser(url: String?) {
        val target = resolveBrowserInput(url.orEmpty())
        openInAppBrowser(target, site = null, closeOnLoginFlow = false)
    }

    private fun navigateFromAddressBar() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(browserUrlInput.windowToken, 0)
        browserUrlInput.clearFocus()
        browserWeb.loadUrl(resolveBrowserInput(browserUrlInput.text.toString()))
    }

    private fun resolveBrowserInput(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return GOOGLE_HOME
        if (s.startsWith("http://") || s.startsWith("https://")) return s
        if (HOST_REGEX.matches(s) && !s.contains(" ")) return SCHEME_HTTPS + s
        return GOOGLE_SEARCH_URL + Uri.encode(s)
    }

    private fun hideBrowser() {
        mainHandler.removeCallbacks(loginWatcherRunnable)
        browserOpen = false
        browserLayer.visibility = View.GONE
    }

    private fun closeBrowserFromUser() {
        hideBrowser()
        checkInitialLogins()
    }

    private fun handleBrowserPage(url: String) {
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path?.lowercase().orEmpty()

        if ((host == "pr.social" || host.endsWith(".pr.social")) &&
            closeOnLogin && browserSite == SITE_PRSOCIAL && !path.contains("login") && !path.contains("register")
        ) {
            completeLogin(SITE_PRSOCIAL)
            return
        }

        if ((host == "instagram.com" || host.endsWith(".instagram.com")) &&
            closeOnLogin && browserSite == SITE_INSTAGRAM && hasInstagramSession()
        ) {
            completeLogin(SITE_INSTAGRAM)
        }
    }

    private fun hasPrSocialSession(url: String): Boolean {
        val lower = url.lowercase()
        if (!lower.contains("pr.social") || lower.contains("login") || lower.contains("register")) return false
        val cookie = CookieManager.getInstance().getCookie(PR_ROOT_URL) ?: ""
        return cookie.length > 25
    }

    private fun hasInstagramSession(): Boolean {
        val cm = CookieManager.getInstance()
        val c1 = cm.getCookie(IG_HOME_URL) ?: ""
        val c2 = cm.getCookie(IG_APEX_URL) ?: ""
        val all = "$c1; $c2"
        return all.contains("sessionid=")
    }

    private fun checkInitialLogins() {
        val prefs = getSharedPreferences("PRWorkPrefs", MODE_PRIVATE)
        val prCookie = CookieManager.getInstance().getCookie(PR_ROOT_URL) ?: ""

        val igSaved = prefs.getBoolean("ig_connected", false) || hasInstagramSession()
        val prSaved = prefs.getBoolean("pr_connected", false) || prCookie.length > 25

        if (igSaved) {
            prefs.edit().putBoolean("ig_connected", true).apply()
            notifyApp("setIgConnected", "true")
            engine.refreshIgUsername()
        }
        if (prSaved) {
            prefs.edit().putBoolean("pr_connected", true).apply()
            notifyApp("setPrConnected", "true")
        }
        if (completedTasksCount > 0) {
            notifyApp("updateTaskCount", completedTasksCount.toString())
        }
    }

    private fun completeLogin(site: String) {
        closeOnLogin = false
        mainHandler.removeCallbacks(loginWatcherRunnable)
        KeepAliveWebViewFactory.flushCookiesNow()
        val prefs = getSharedPreferences("PRWorkPrefs", MODE_PRIVATE)
        setBrowserStatus("Connexion confirmée et mémorisée…")
        if (site == SITE_PRSOCIAL) {
            prefs.edit().putBoolean("pr_connected", true).apply()
            notifyApp("setPrConnected", "true")
            pushAppLog("Compte PR.SOCIAL mémorisé")
        } else {
            prefs.edit().putBoolean("ig_connected", true).apply()
            notifyApp("setIgConnected", "true")
            pushAppLog("Compte INSTAGRAM mémorisé")
            ensureBackgroundIgWebView().loadUrl(IG_HOME_URL)
            engine.refreshIgUsername()
        }
        mainHandler.postDelayed({
            if (browserOpen && !engine.state.value.isRunning) hideBrowser()
        }, 600)
    }

    private fun startBot() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            pushAppLog("Autorisez 'Superposer aux autres applis' puis cliquez à nouveau sur Démarrer.")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        ensureBackgroundIgWebView().loadUrl(IG_HOME_URL)
        browserSite = SITE_PRSOCIAL
        closeOnLogin = false
        browserOpen = true
        browserLayer.visibility = View.VISIBLE
        browserUrlInput.setText(TASKS_URL)
        browserWeb.loadUrl(TASKS_URL)
        mainHandler.postDelayed({
            engine.start()
        }, 2500L)
    }

    private fun stopBot() {
        engine.stop("Bot en pause")
    }
    private fun setBrowserStatus(text: String) {
        browserStatus.text = text
        browserStatus.visibility = if (browserOpen) View.VISIBLE else View.GONE
    }

    private inner class NativeBridge {
        @JavascriptInterface
        fun openLogin(site: String?) {
            runOnUiThread {
                val isIg = site == "ig" || site == SITE_INSTAGRAM
                val key = if (isIg) SITE_INSTAGRAM else SITE_PRSOCIAL
                val dest = if (isIg) IG_LOGIN_URL else PR_LOGIN_URL
                openInAppBrowser(dest, key, closeOnLoginFlow = true)
            }
        }

        @JavascriptInterface
        fun toggleBot(running: Boolean) {
            runOnUiThread {
                if (running) startBot() else stopBot()
            }
        }

        @JavascriptInterface
        fun setBotMode(mode: String?) {
            runOnUiThread {
                val parsed = when (mode?.uppercase()) {
                    "FOLLOW", "FOLLOW_ONLY" -> TaskMode.FOLLOW_ONLY
                    "LIKE", "LIKE_ONLY" -> TaskMode.LIKE_ONLY
                    else -> TaskMode.FOLLOW_THEN_LIKE
                }
                engine.setMode(parsed)
            }
        }

        @JavascriptInterface
        fun closeBrowser() {
            runOnUiThread { closeBrowserFromUser() }
        }

        @JavascriptInterface
        fun openBrowser(url: String?) {
            runOnUiThread { openFreeBrowser(url) }
        }

        @JavascriptInterface
        fun resetAccounts() {
            runOnUiThread {
                stopBot()
                getSharedPreferences("PRWorkPrefs", MODE_PRIVATE).edit().clear().apply()
                CookieManager.getInstance().removeAllCookies(null)
                KeepAliveWebViewFactory.flushCookiesNow()
                notifyApp("setPrConnected", "false")
                notifyApp("setIgConnected", "false")
                pushAppLog("Comptes réinitialisés. Connectez vos nouveaux comptes.")
            }
        }
    }

    private fun notifyApp(method: String, vararg args: String) {
        val script = "window." + method + " && window." + method + "(" + args.joinToString(",") + ")"
        appWeb.evaluateJavascript(script, null)
    }

    private fun pushAppLog(message: String) {
        notifyApp("updateBotLog", JSONObject.quote(message))
    }

    companion object {
        private const val SCHEME_HTTPS = "https://"
        private const val APP_HOST = "appassets.androidplatform.net"
        private const val APP_URL = SCHEME_HTTPS + APP_HOST + "/index.html"
        private const val PR_DOMAIN = "pr.social"
        private const val IG_DOMAIN = "www" + ".instagram.com"
        private const val GOOGLE_DOMAIN = "www" + ".google.com"

        private const val PR_ROOT_URL = SCHEME_HTTPS + PR_DOMAIN
        private const val TASKS_URL = SCHEME_HTTPS + PR_DOMAIN + "/tasks"
        private const val PR_LOGIN_URL = SCHEME_HTTPS + PR_DOMAIN + "/login?lang=fr"
        private const val IG_APEX_URL = SCHEME_HTTPS + "instagram.com"
        private const val IG_HOME_URL = SCHEME_HTTPS + IG_DOMAIN + "/"
        private const val IG_LOGIN_URL = SCHEME_HTTPS + IG_DOMAIN + "/accounts/login/"
        private const val GOOGLE_HOME = SCHEME_HTTPS + GOOGLE_DOMAIN + "/webhp?hl=fr"
        private const val GOOGLE_SEARCH_URL = SCHEME_HTTPS + GOOGLE_DOMAIN + "/search?hl=fr&q="

        private val HOST_REGEX = Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+([/:?#].*)?$")
        private const val SITE_PRSOCIAL = "prsocial"
        private const val SITE_INSTAGRAM = "instagram"
        private const val MATCH_PARENT = ViewGroup.LayoutParams.MATCH_PARENT

        private const val COLOR_BACKGROUND = 0xFF121316.toInt()
        private const val COLOR_CARD = 0xFF191C21.toInt()
        private const val COLOR_SURFACE = 0xFF23272F.toInt()
        private const val COLOR_BORDER = 0xFF2A2F38.toInt()
        private const val COLOR_FOREGROUND = 0xFFF3F4F6.toInt()
        private const val COLOR_MUTED = 0xFF8D94A1.toInt()
    }
}
