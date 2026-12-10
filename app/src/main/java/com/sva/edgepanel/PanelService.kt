package com.sva.edgepanel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class PanelService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var root: LinearLayout
    private lateinit var handle: View
    private lateinit var panel: LinearLayout
    private lateinit var seek: SeekBar
    private lateinit var percent: TextView
    private var open = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        buildViews()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }

        wm.addView(root, params)
    }

    override fun onDestroy() {
        if (::root.isInitialized) wm.removeView(root)
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildViews() {
        handle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(12), dp(96))
            background = GradientDrawable().apply {
                setColor(Color.argb(170, 255, 255, 255))
                cornerRadii = floatArrayOf(
                    dp(8).toFloat(), dp(8).toFloat(), 0f, 0f,
                    0f, 0f, dp(8).toFloat(), dp(8).toFloat()
                )
            }
            setOnClickListener { toggle() }
        }

        val title = TextView(this).apply {
            text = "Яркость"
            setTextColor(Color.WHITE)
            textSize = 18f
        }
        percent = TextView(this).apply {
            setTextColor(Color.argb(200, 255, 255, 255))
            textSize = 14f
        }
        seek = SeekBar(this).apply {
            max = 255
            setPadding(dp(4), dp(16), dp(4), dp(16))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) setBrightness(value)
                    percent.text = "${value * 100 / 255}%"
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(dp(260), LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.argb(235, 30, 30, 36))
                cornerRadius = dp(20).toFloat()
            }
            addView(title)
            addView(seek)
            addView(percent)
            visibility = View.GONE
        }

        root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(handle)
            addView(panel)
            setOnTouchListener { _, e ->
                if (e.action == MotionEvent.ACTION_OUTSIDE && open) toggle()
                false
            }
        }
    }

    private fun toggle() {
        if (!open) {
            seek.progress = currentBrightness()
            panel.visibility = View.VISIBLE
            panel.post {
                val w = panel.width.toFloat()
                panel.translationX = w
                handle.translationX = w
                panel.animate().translationX(0f).setDuration(220).start()
                handle.animate().translationX(0f).setDuration(220).start()
            }
        } else {
            val w = panel.width.toFloat()
            handle.animate().translationX(w).setDuration(200).start()
            panel.animate().translationX(w).setDuration(200).withEndAction {
                panel.visibility = View.GONE
                handle.translationX = 0f
            }.start()
        }
        open = !open
    }

    private fun currentBrightness() =
        Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)

    private fun setBrightness(value: Int) {
        if (!Settings.System.canWrite(this)) return
        Settings.System.putInt(
            contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        Settings.System.putInt(
            contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            value.coerceIn(1, 255)
        )
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("panel", "Боковая панель", NotificationManager.IMPORTANCE_MIN)
        )
        val n = Notification.Builder(this, "panel")
            .setContentTitle("Боковая панель активна")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }
}
