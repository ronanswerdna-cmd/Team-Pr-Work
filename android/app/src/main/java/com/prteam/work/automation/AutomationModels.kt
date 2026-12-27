package com.prteam.work.automation

import android.webkit.WebView

enum class SiteTarget(val homeUrl: String, val displayName: String) {
    PR_SOCIAL("https://pr.social", "PR.SOCIAL"),
    INSTAGRAM("https://instagram.com", "Instagram")
}

enum class TaskMode {
    FOLLOW_ONLY,
    LIKE_ONLY,
    FOLLOW_THEN_LIKE
}

enum class RunnerPhase(val label: String) {
    IDLE("Inactif"),
    SELECTING("Recherche tâche"),
    OPENING_PANEL("Ouverture fiche"),
    EXTRACTING_LINK("Extraction lien"),
    PERFORMING_IG("Action Instagram"),
    VERIFYING("Vérification PR"),
    COOLDOWN("Pause sécurité"),
    WARMUP("Échauffement IG")
}

data class PrSocialStats(
    val balance: Double? = null,
    val verifying: Int? = null,
    val rejected: Int? = null,
    val validated: Int? = null,
    val todayGain: Double? = null,
    val todayCount: Int? = null,
    val paidTotal: Double? = null,
    val sessionValidated: Int = 0,
    val sessionRejected: Int = 0,
    val sessionEarned: Double = 0.0
)

data class AutoRunnerState(
    val isRunning: Boolean = false,
    val phase: RunnerPhase = RunnerPhase.IDLE,
    val mode: TaskMode = TaskMode.FOLLOW_THEN_LIKE,
    val currentTaskKind: String = "follow",
    val currentTargetUrl: String = "",
    val completedInSession: Int = 0,
    val completedTotal: Int = 0,
    val cycleNumber: Int = 1,
    val skippedInSession: Int = 0,
    val errorsInSession: Int = 0,
    val batchRestRemainingSeconds: Int = 0,
    val igUsername: String? = null,
    val stats: PrSocialStats = PrSocialStats(),
    val lastDetail: String = "Prêt · 50 tâches / pause 15 min",
    val cooldownSeconds: Int = 6,
    val maxTasksPerSession: Int = 50,
    val vibrationEnabled: Boolean = false
)

interface WebViewAccessor {
    fun getWebView(site: SiteTarget): WebView?
}
