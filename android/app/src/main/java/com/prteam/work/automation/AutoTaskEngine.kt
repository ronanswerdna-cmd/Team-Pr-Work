package com.prteam.work.automation

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.webkit.WebView
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale
import kotlin.coroutines.resume

class AutoTaskEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onLog: (level: String, source: String, site: String, message: String) -> Unit,
    private val onToast: (String) -> Unit
) {
    private val _state = MutableStateFlow(AutoRunnerState())
    val state: StateFlow<AutoRunnerState> = _state.asStateFlow()

    private var runnerJob: Job? = null
    private var accessor: WebViewAccessor? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scriptCache = mutableMapOf<String, String>()
    private val triedTaskKeys = mutableSetOf<String>()

    @Volatile private var igPageLoadToken = 0L
    @Volatile private var prPageLoadToken = 0L
    @Volatile private var lastLoadedIgUrl = ""
    private var tasksSinceStatsSync = 0

    fun attachAccessor(acc: WebViewAccessor) {
        this.accessor = acc
    }

    fun detachAccessor() {
        this.accessor = null
    }

    fun setMode(mode: TaskMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun setCooldownSeconds(seconds: Int) {
        _state.update { it.copy(cooldownSeconds = seconds.coerceIn(6, 30)) }
    }

    fun setMaxTasks(max: Int) {
        _state.update { it.copy(maxTasksPerSession = max.coerceIn(1, 100)) }
    }
    fun onPageFinished(site: SiteTarget, url: String) {
        when (site) {
            SiteTarget.INSTAGRAM -> {
                lastLoadedIgUrl = url
                igPageLoadToken++
                scope.launch {
                    delay(1200L)
                    refreshIgUsername()
                }
            }
            SiteTarget.PR_SOCIAL -> {
                prPageLoadToken++
                scope.launch {
                    delay(1000L)
                    refreshPrStats()
                }
            }
        }
    }

    fun refreshIgUsername() {
        val igView = accessor?.getWebView(SiteTarget.INSTAGRAM) ?: return
        scope.launch {
            val json = evalScriptJson(igView, "ig_whoami.js") ?: return@launch
            if (json.optString("r") == "ok") {
                val user = json.optString("u", "").trim()
                if (user.isNotEmpty()) {
                    val prev = _state.value.igUsername
                    _state.update { it.copy(igUsername = user) }
                    if (prev != user) {
                        onLog("INFO", "ig_whoami", "Instagram", "Compte détecté : @$user")
                    }
                }
            }
        }
    }

    fun refreshPrStats() {
        val prView = accessor?.getWebView(SiteTarget.PR_SOCIAL) ?: return
        scope.launch {
            val json = evalScriptJson(prView, "auto_stats.js") ?: return@launch
            if (json.optString("r") == "ok") {
                applyStatsJson(json)
            }
        }
    }

    private fun applyStatsJson(json: JSONObject) {
        val balance = if (json.has("balance") && !json.isNull("balance")) json.optDouble("balance") else null
        val verifying = if (json.has("verifying")) json.optInt("verifying") else null
        val rejected = if (json.has("rejected")) json.optInt("rejected") else null
        val validated = if (json.has("validated")) json.optInt("validated") else null
        val gain = if (json.has("gain") && !json.isNull("gain")) json.optDouble("gain") else null
        val count = if (json.has("count")) json.optInt("count") else null
        val paidTotal = if (json.has("paid_total") && !json.isNull("paid_total")) json.optDouble("paid_total") else null

        _state.update { st ->
            val old = st.stats
            st.copy(
                stats = old.copy(
                    balance = balance ?: old.balance,
                    verifying = verifying ?: old.verifying,
                    rejected = rejected ?: old.rejected,
                    validated = validated ?: count ?: old.validated,
                    todayGain = gain ?: old.todayGain,
                    todayCount = count ?: old.todayCount,
                    paidTotal = paidTotal ?: old.paidTotal
                )
            )
        }
    }

    fun start() {
        if (_state.value.isRunning) return
        val acc = accessor ?: run {
            onToast("Initialisez d'abord les navigateurs")
            return
        }
        runnerJob?.cancel()
        runnerJob = scope.launch {
            try {
                runLoop(acc)
            } catch (_: CancellationException) {
                _state.update {
                    if (it.isRunning) it.copy(isRunning = false, phase = RunnerPhase.IDLE, lastDetail = "Arrêté")
                    else it
                }
            } finally {
                keepWebViewsAwake(acc.getWebView(SiteTarget.PR_SOCIAL), acc.getWebView(SiteTarget.INSTAGRAM), false)
            }
        }
    }

    fun stop(reason: String = "PR SRY arrêté") {
        runnerJob?.cancel()
        runnerJob = null
        keepWebViewsAwake(accessor?.getWebView(SiteTarget.PR_SOCIAL), accessor?.getWebView(SiteTarget.INSTAGRAM), false)
        _state.update {
            it.copy(isRunning = false, phase = RunnerPhase.IDLE, currentTargetUrl = "", lastDetail = reason)
        }
        onLog("INFO", "PR SRY", "Système", reason)
    }
    private suspend fun runLoop(acc: WebViewAccessor) {
        val prView = acc.getWebView(SiteTarget.PR_SOCIAL) ?: return
        val igView = acc.getWebView(SiteTarget.INSTAGRAM) ?: return

        keepWebViewsAwake(prView, igView, true)
        _state.update { it.copy(isRunning = true, phase = RunnerPhase.SELECTING, lastDetail = "Démarrage...") }
        onLog("INFO", "PR SRY", "Système", "Moteur démarré (Mode : ${_state.value.mode.name})")

        evalScriptRaw(igView, "stealth.js")
        evalScriptRaw(prView, "auto_start.js")
        delay(800L)

        var emptyReloadCount = 0

        while (currentCoroutineContext().isActive && _state.value.isRunning) {
            val st = _state.value

            if (st.completedInSession > 0 && st.completedInSession % BATCH_TASK_LIMIT == 0 && tasksSinceStatsSync > 0) {
                tasksSinceStatsSync = 0
                executeBatchCooldownWithWarmup(prView, igView)
                _state.update { it.copy(cycleNumber = it.cycleNumber + 1) }
                continue
            }

            updatePhase(RunnerPhase.SELECTING, "Scan des tâches disponibles...")
            val modeArg = when (st.mode) {
                TaskMode.FOLLOW_ONLY -> "follow"
                TaskMode.LIKE_ONLY -> "like"
                TaskMode.FOLLOW_THEN_LIKE -> "both"
            }
            val triedJson = JSONObject.quote(JSONArray(triedTaskKeys.toList()).toString())
            val selectCode = loadScript("auto_select.js") +
                "\n;(function(){ try { if(typeof window.__pbSelectTask==='function'){ return JSON.stringify(window.__pbSelectTask('$modeArg', JSON.parse($triedJson))); } } catch(e){} return ''; })();"

            val selectRes = evalJsString(prView, selectCode)
            val selectObj = decodeJson(selectRes)

            val selStatus = selectObj?.optString("r") ?: ""
            if (selStatus == "ban_pause" || selStatus == "cooldown") {
                val detectedSec = selectObj?.optInt("seconds", 300) ?: 300
                val pauseSec = computeAntiBanPauseSeconds(detectedSec)
                onLog("WARN", "Anti-Ban", "PR.SOCIAL", "Pause détectée (${detectedSec}s) -> attente ${pauseSec}s")
                waitSafetyCooldown(pauseSec, "Pause anti-ban")
                reloadUrlAndWait(prView, "https://pr.social", isPr = true)
                continue
            }

            if (selStatus != "ok" && selStatus != "selected") {
                emptyReloadCount++
                updatePhase(RunnerPhase.SELECTING, "Aucune tâche (tentative #$emptyReloadCount)...")
                if (emptyReloadCount >= 4) {
                    emptyReloadCount = 0
                    waitSafetyCooldown(60, "Aucune tâche disponible, pause")
                } else {
                    delay(4000L)
                }
                reloadUrlAndWait(prView, "https://pr.social", isPr = true)
                continue
            }

            emptyReloadCount = 0
            val taskKey = selectObj?.optString("key", "") ?: ""
            val taskKind = selectObj?.optString("kind", "follow") ?: "follow"
            if (taskKey.isNotEmpty()) triedTaskKeys.add(taskKey)

            _state.update { it.copy(currentTaskKind = taskKind) }
            delay(900L)

            updatePhase(RunnerPhase.OPENING_PANEL, "Ouverture de la fiche ($taskKind)...")
            val panelObj = evalScriptJson(prView, "auto_panel.js")
            val panelStatus = panelObj?.optString("r") ?: ""
            if (panelStatus == "skip" || panelStatus == "unsupported") {
                _state.update { it.copy(skippedInSession = it.skippedInSession + 1) }
                cancelCurrentPrTask(prView)
                continue
            }
            delay(1000L)

            updatePhase(RunnerPhase.EXTRACTING_LINK, "Extraction du lien Instagram...")
            val linkObj = evalScriptJson(prView, "auto_link.js")
            val igUrl = linkObj?.optString("url", "")?.trim() ?: ""
            if (igUrl.isEmpty() || !igUrl.contains("instagram.com")) {
                onLog("WARN", "auto_link", "PR.SOCIAL", "Lien Instagram introuvable, tâche ignorée.")
                _state.update { it.copy(skippedInSession = it.skippedInSession + 1) }
                cancelCurrentPrTask(prView)
                continue
            }

            _state.update { it.copy(currentTargetUrl = igUrl) }
            onLog("INFO", "Tâche", "PR.SOCIAL", "Cible ($taskKind) : $igUrl")

            val igOutcome = performInstagramAction(igView, igUrl, taskKind)
            when (igOutcome) {
                IgOutcome.NEEDS_LOGIN -> {
                    onLog("ERROR", "Instagram", "Instagram", "Session Instagram expirée ! Reconnectez-vous.")
                    stop("Connexion Instagram requise")
                    return
                }
                IgOutcome.RATE_LIMITED -> {
                    onLog("WARN", "Instagram", "Instagram", "Action bloquée temporairement (pause 5 min)")
                    cancelCurrentPrTask(prView)
                    waitSafetyCooldown(RATE_LIMIT_COOLDOWN_SECONDS, "Limite Instagram")
                    continue
                }
                IgOutcome.SKIPPED -> {
                    _state.update { it.copy(skippedInSession = it.skippedInSession + 1) }
                    cancelCurrentPrTask(prView)
                    continue
                }
                IgOutcome.SUCCESS -> {
                    updatePhase(RunnerPhase.VERIFYING, "Validation sur PR.SOCIAL...")
                    delay(1500L)
                    val verified = verifyPrTask(prView)
                    if (verified) {
                        tasksSinceStatsSync++
                        _state.update {
                            it.copy(
                                completedInSession = it.completedInSession + 1,
                                completedTotal = it.completedTotal + 1
                            )
                        }
                        onLog("INFO", "Succès", "PR.SOCIAL", "Tâche validée ! Total session : ${_state.value.completedInSession}")
                        if (tasksSinceStatsSync % MY_TASKS_SYNC_INTERVAL == 0) {
                            refreshPrStats()
                        }
                    } else {
                        _state.update { it.copy(errorsInSession = it.errorsInSession + 1) }
                        onLog("WARN", "Vérification", "PR.SOCIAL", "Validation échouée, passage à la suivante.")
                        cancelCurrentPrTask(prView)
                    }
                }
            }

            waitSafetyCooldown(_state.value.cooldownSeconds, "Prochaine tâche")
        }
    }
    private enum class IgOutcome { SUCCESS, RATE_LIMITED, NEEDS_LOGIN, SKIPPED }

    private suspend fun performInstagramAction(igView: WebView, igUrl: String, taskKind: String): IgOutcome {
        val isFollow = taskKind.lowercase(Locale.ROOT).contains("follow")
        updatePhase(RunnerPhase.PERFORMING_IG, if (isFollow) "Abonnement Instagram..." else "Like Instagram...")

        reloadUrlAndWait(igView, igUrl, isPr = false)
        evalScriptRaw(igView, "stealth.js")
        delay(1800L)

        val actionScript = if (isFollow) "auto_ig_follow.js" else "ig_like.js"
        val stateScript = if (isFollow) "auto_ig_state.js" else "ig_like_state.js"

        for (attempt in 1..3) {
            val res = evalScriptJson(igView, actionScript)
            val code = res?.optString("r") ?: ""

            if (code == "login" || code == "logged_out") return IgOutcome.NEEDS_LOGIN
            if (code == "rate_limit" || code == "blocked" || code == "try_later") return IgOutcome.RATE_LIMITED
            if (code == "not_found" || code == "unavailable" || code == "private") return IgOutcome.SKIPPED

            if (res != null && res.has("cx") && res.has("cy")) {
                val cx = res.optDouble("cx", 0.0)
                val cy = res.optDouble("cy", 0.0)
                val vw = res.optDouble("vw", 0.0)
                val vh = res.optDouble("vh", 0.0)
                if (cx > 0 && cy > 0) {
                    performNativeTap(igView, cx, cy, vw, vh)
                }
            }

            delay(2000L)

            val check = evalScriptJson(igView, stateScript)
            val stateCode = check?.optString("r") ?: ""
            if (stateCode == "login" || stateCode == "logged_out") return IgOutcome.NEEDS_LOGIN
            if (stateCode == "following" || stateCode == "requested" || stateCode == "liked" || stateCode == "done" || code == "already") {
                return IgOutcome.SUCCESS
            }

            delay(1200L)
        }
        return IgOutcome.SKIPPED
    }

    private suspend fun verifyPrTask(prView: WebView): Boolean {
        for (attempt in 1..4) {
            val res = evalScriptJson(prView, "auto_verify.js") ?: return false
            val code = res.optString("r")
            when (code) {
                "ok", "verified", "done" -> return true
                "wait" -> {
                    val waitSec = res.optInt("seconds", 5).coerceIn(2, 20)
                    waitSafetyCooldown(waitSec, "Attente vérification PR")
                }
                "skip", "error", "failed" -> return false
                else -> delay(2000L)
            }
        }
        return false
    }

    private suspend fun cancelCurrentPrTask(prView: WebView) {
        val js = """
            (function(){
                var btns = Array.from(document.querySelectorAll('button, a'));
                var cancel = btns.find(function(b){
                    var t = (b.innerText || '').toLowerCase();
                    return t.includes('annuler') || t.includes('ignorer') || t.includes('skip') || t.includes('passer');
                });
                if(cancel){ cancel.click(); return 'clicked'; }
                return 'none';
            })();
        """.trimIndent()
        evalJsString(prView, js)
        delay(1000L)
    }

    private suspend fun executeBatchCooldownWithWarmup(prView: WebView, igView: WebView) {
        onLog("INFO", "Cycle", "Système", "50 tâches atteintes : pause de 15 min avec échauffement Instagram.")
        reloadUrlAndWait(igView, "https://instagram.com", isPr = false)
        var likesDone = 0

        for (sec in BATCH_COOLDOWN_SECONDS downTo 1) {
            if (!currentCoroutineContext().isActive || !_state.value.isRunning) break
            _state.update {
                it.copy(
                    phase = if (sec > BATCH_COOLDOWN_SECONDS - WARMUP_DURATION_SECONDS) RunnerPhase.WARMUP else RunnerPhase.COOLDOWN,
                    batchRestRemainingSeconds = sec,
                    lastDetail = "Pause cycle : ${formatCountdownMmSs(sec)}"
                )
            }
            if (sec % 75 == 0 && likesDone < MAX_WARMUP_LIKES) {
                val res = evalScriptJson(igView, "auto_ig_warmup.js")
                if (res?.optBoolean("liked", false) == true) {
                    likesDone++
                    onLog("INFO", "Warmup", "Instagram", "Échauffement : like #$likesDone effectué")
                }
            }
            delay(1000L)
        }
        _state.update { it.copy(batchRestRemainingSeconds = 0) }
        reloadUrlAndWait(prView, "https://pr.social", isPr = true)
    }

    private suspend fun waitSafetyCooldown(seconds: Int, prefix: String) {
        for (sec in seconds downTo 1) {
            if (!currentCoroutineContext().isActive || !_state.value.isRunning) break
            updatePhase(RunnerPhase.COOLDOWN, "$prefix (${sec}s)...")
            delay(1000L)
        }
    }

    private suspend fun reloadUrlAndWait(webView: WebView, url: String, isPr: Boolean) {
        val tokenBefore = if (isPr) prPageLoadToken else igPageLoadToken
        mainHandler.post { webView.loadUrl(url) }
        var waited = 0
        while (waited < 15000) {
            delay(300L)
            waited += 300
            val currentToken = if (isPr) prPageLoadToken else igPageLoadToken
            if (currentToken > tokenBefore) break
        }
    }

    private suspend fun performNativeTap(webView: WebView, cx: Double, cy: Double, vw: Double, vh: Double): Boolean {
        if (vw <= 0 || vh <= 0 || cx <= 0 || cy <= 0) return false
        return withTimeoutOrNull(2000L) {
            suspendCancellableCoroutine { cont ->
                mainHandler.post {
                    try {
                        val px = ((cx / vw) * webView.width).toFloat()
                        val py = ((cy / vh) * webView.height).toFloat()
                        val downTime = SystemClock.uptimeMillis()
                        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, px, py, 0)
                        webView.dispatchTouchEvent(down)
                        down.recycle()
                        mainHandler.postDelayed({
                            val up = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, px, py, 0)
                            webView.dispatchTouchEvent(up)
                            up.recycle()
                            if (cont.isActive) cont.resume(true)
                        }, 70L)
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(false)
                    }
                }
            }
        } ?: false
    }

    private fun updatePhase(phase: RunnerPhase, detail: String) {
        _state.update { it.copy(phase = phase, lastDetail = detail) }
    }

    private fun keepWebViewsAwake(prView: WebView?, igView: WebView?, awake: Boolean) {
        mainHandler.post {
            listOfNotNull(prView, igView).forEach { wv ->
                (wv as? KeepAliveWebViewFactory.KeepAliveWebView)?.keepAwakeInBackground = awake
                if (awake) {
                    try { wv.onResume(); wv.resumeTimers() } catch (_: Exception) {}
                }
            }
        }
    }

    private fun loadScript(filename: String): String {
        return scriptCache.getOrPut(filename) {
            context.assets.open(filename).bufferedReader().use { it.readText() }
        }
    }

    private suspend fun evalScriptRaw(webView: WebView, filename: String): String? {
        return evalJsString(webView, loadScript(filename))
    }

    private suspend fun evalScriptJson(webView: WebView, filename: String): JSONObject? {
        val raw = evalScriptRaw(webView, filename) ?: return null
        return decodeJson(raw)
    }

    private suspend fun evalJsString(webView: WebView, js: String): String? {
        return withTimeoutOrNull(12000L) {
            suspendCancellableCoroutine { cont ->
                mainHandler.post {
                    try {
                        webView.onResume()
                        webView.resumeTimers()
                        webView.evaluateJavascript(js) { res ->
                            if (cont.isActive) cont.resume(res)
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
    }

    private fun decodeJson(raw: String?): JSONObject? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return try {
            val parsed = JSONTokener(raw).nextValue()
            when (parsed) {
                is JSONObject -> parsed
                is String -> {
                    val trimmed = parsed.trim()
                    if (trimmed.startsWith("{")) JSONObject(trimmed) else null
                }
                else -> null
            }
        } catch (_: Exception) { null }
    }

    companion object {
        const val BATCH_TASK_LIMIT = 50
        const val BATCH_COOLDOWN_SECONDS = 900
        const val WARMUP_DURATION_SECONDS = 300
        const val MAX_WARMUP_LIKES = 3
        const val MY_TASKS_SYNC_INTERVAL = 10
        const val RATE_LIMIT_COOLDOWN_SECONDS = 300
        const val MAX_ANTI_BAN_PAUSE_SECONDS = 7200

        fun computeAntiBanPauseSeconds(detectedSeconds: Int): Int {
            val safe = detectedSeconds.coerceAtLeast(1)
            val total = if (safe < 60) maxOf(120, safe + 60)
            else {
                val mins = kotlin.math.ceil(safe / 60.0).toInt()
                60 * (mins + ((mins + 1) / 3).coerceAtLeast(1))
            }
            return total.coerceAtMost(MAX_ANTI_BAN_PAUSE_SECONDS)
        }

        fun formatCountdownMmSs(totalSeconds: Int): String {
val safe = totalSeconds.coerceAtLeast(0)
return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
    }
  }
}