package com.prteam.work

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class BotOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: LinearLayout? = null

    companion object {
        var counterText: TextView? = null
        var speedText: TextView? = null
        var statusText: TextView? = null
        var onTogglePause: (() -> Unit)? = null
        var isPaused = false

        fun updateStats(count: Int, step: String) {
            counterText?.post {
                counterText?.text = "Tâche $count terminée"
                statusText?.text = step
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        createSystemBubble()
    }

    private fun startForegroundNotification() {
        val channelId = "pr_work_bot_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "PR Work Bot Actif",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
            val notif = Notification.Builder(this, channelId)
                .setContentTitle("PR Work Bot en cours")
                .setContentText("Exécution automatique des tâches (30s/tâche)")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build()
            startForeground(101, notif)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createSystemBubble() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(0xEE191C21.toInt())
            setStroke(dp(2), 0xFFFF5722.toInt())
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        val tvCount = TextView(this).apply {
            text = "Tâche 0 terminée"
            setTextColor(0xFFFF5722.toInt())
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        }
        counterText = tvCount

        val tvSpeed = TextView(this).apply {
            text = "Vitesse : ~2.0 tâches/min (30s)"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 11f
        }
        speedText = tvSpeed

        val tvStep = TextView(this).apply {
            text = "Ouverture de pr.social/tasks..."
            setTextColor(0xFF9CA3AF.toInt())
            textSize = 10f
            setPadding(0, dp(2), 0, dp(6))
        }
        statusText = tvStep

        val btnPause = TextView(this).apply {
            text = "⏸ PAUSE / REPRENDRE"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(0xFFDC2626.toInt())
            }
            setPadding(dp(8), dp(5), dp(8), dp(5))
            setOnClickListener {
                onTogglePause?.invoke()
            }
        }

        container.addView(tvCount)
        container.addView(tvSpeed)
        container.addView(tvStep)
        container.addView(btnPause)

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(80)
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX - (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager?.updateViewLayout(container, params)
                    true
                }
                else -> false
            }
        }

        windowManager?.addView(container, params)
        bubbleView = container
    }

    override fun onDestroy() {
        bubbleView?.let { windowManager?.removeView(it) }
        bubbleView = null
        super.onDestroy()
    }
}
