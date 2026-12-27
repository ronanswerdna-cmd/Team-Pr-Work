package com.prteam.work.automation

import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.*
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.math.abs

class AutoRunnerForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var windowManager: WindowManager? = null
    private var rootOverlay: LinearLayout? = null
    private var panelContainer: LinearLayout? = null
    private var panelTitleView: TextView? = null
    private var panelBodyView: TextView? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    private var lastTitle: String = "PR Work · Bot actif"
    private var lastBody: String = "En attente des tâches..."
    private var isPanelExpanded: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_BOT -> {
                _commands.tryEmit("STOP")
                hideBubble()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_BUBBLE -> {
                val show = intent.getBooleanExtra(EXTRA_SHOW_BUBBLE, false)
                if (show) showBubble() else hideBubble()
            }
            ACTION_HIDE_BUBBLE -> hideBubble()
        }

        lastTitle = intent?.getStringExtra(EXTRA_TITLE) ?: lastTitle
        lastBody = intent?.getStringExtra(EXTRA_BODY) ?: lastBody
        val showBubble = intent?.getBooleanExtra(EXTRA_SHOW_BUBBLE, false) ?: false

        startForeground(NOTIF_ID, buildNotification(lastTitle, lastBody))
        if (showBubble) {
            showBubble()
            updatePanelTexts()
        }
        return START_STICKY
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PRWork::BotWakeLock").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PR Work Automatisation",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, body: String): Notification {
        val openIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingOpen = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = Intent(this, AutoRunnerForegroundService::class.java).apply {
            action = ACTION_STOP_BOT
        }
        val pendingStop = PendingIntent.getService(
            this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setContentIntent(pendingOpen)
            .addAction(android.R.drawable.ic_media_pause, "Arrêter", pendingStop)
            .build()
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()
    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        if (!Settings.canDrawOverlays(this)) return
        if (rootOverlay != null) {
            updatePanelTexts()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val sizePx = dp(52f)
        val bubbleBtn = TextView(this).apply {
            text = "PR"
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 14f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF6B00"))
                setStroke(dp(2f), Color.WHITE)
            }
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (isPanelExpanded) View.VISIBLE else View.GONE
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14f).toFloat()
                setColor(Color.parseColor("#191C21"))
                setStroke(dp(1f), Color.parseColor("#FF6B00"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(230f), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(8f)
            }
        }

        val titleTv = TextView(this).apply {
            text = lastTitle
            setTextColor(Color.parseColor("#FF6B00"))
            setTypeface(null, Typeface.BOLD)
            textSize = 12f
            maxLines = 1
        }
        val bodyTv = TextView(this).apply {
            text = lastBody
            setTextColor(Color.parseColor("#F3F4F6"))
            textSize = 11f
            maxLines = 2
            setPadding(0, dp(3f), 0, dp(8f))
        }

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val openAppBtn = TextView(this).apply {
            text = "Ouvrir"
            setTextColor(Color.WHITE)
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            background = GradientDrawable().apply {
                cornerRadius = dp(8f).toFloat()
                setColor(Color.parseColor("#2A2F38"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(6f)
            }
            setOnClickListener {
                packageManager.getLaunchIntentForPackage(packageName)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    startActivity(it)
                }
            }
        }

        val stopBotBtn = TextView(this).apply {
            text = "Arrêter"
            setTextColor(Color.WHITE)
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            background = GradientDrawable().apply {
                cornerRadius = dp(8f).toFloat()
                setColor(Color.parseColor("#DC2626"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                _commands.tryEmit("STOP")
                hideBubble()
                stopSelf()
            }
        }

        actionsRow.addView(openAppBtn)
        actionsRow.addView(stopBotBtn)
        panel.addView(titleTv)
        panel.addView(bodyTv)
        panel.addView(actionsRow)

        container.addView(bubbleBtn)
        container.addView(panel)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 260
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        bubbleBtn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    try { windowManager?.updateViewLayout(container, params) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (abs(event.rawX - initialTouchX) < 12 && abs(event.rawY - initialTouchY) < 12) {
                        isPanelExpanded = !isPanelExpanded
                        panel.visibility = if (isPanelExpanded) View.VISIBLE else View.GONE
                        updatePanelTexts()
                        try { windowManager?.updateViewLayout(container, params) } catch (_: Exception) {}
                    }
                    true
                }
                else -> false
            }
        }

        windowManager?.addView(container, params)
        rootOverlay = container
        panelContainer = panel
        panelTitleView = titleTv
        panelBodyView = bodyTv
        overlayParams = params
    }

    private fun updatePanelTexts() {
        panelTitleView?.text = lastTitle
        panelBodyView?.text = lastBody
    }

    private fun hideBubble() {
        rootOverlay?.let {
            try { windowManager?.removeView(it) } catch (_: Exception) {}
        }
        rootOverlay = null
        panelContainer = null
        panelTitleView = null
        panelBodyView = null
    }

    override fun onDestroy() {
        hideBubble()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "prwork_bot_channel"
        private const val NOTIF_ID = 4041
        const val ACTION_STOP_BOT = "com.prteam.work.STOP_BOT"
        const val ACTION_TOGGLE_BUBBLE = "com.prteam.work.TOGGLE_BUBBLE"
        const val ACTION_HIDE_BUBBLE = "com.prteam.work.HIDE_BUBBLE"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_SHOW_BUBBLE = "show_bubble"

        private val _commands = MutableSharedFlow<String>(extraBufferCapacity = 8)
        val commands = _commands.asSharedFlow()

        fun startOrUpdate(context: Context, title: String, body: String, showBubble: Boolean) {
            val intent = Intent(context, AutoRunnerForegroundService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_SHOW_BUBBLE, showBubble)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AutoRunnerForegroundService::class.java))
        }
    }
}
