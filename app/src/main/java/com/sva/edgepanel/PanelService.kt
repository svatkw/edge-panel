package com.sva.edgepanel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.abs

class PanelService : Service(), SharedPreferences.OnSharedPreferenceChangeListener {

    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences
    private lateinit var params: WindowManager.LayoutParams
    private var root: LinearLayout? = null
    private lateinit var handle: View
    private lateinit var panel: LinearLayout
    private var open = false

    // Настройки, прочитанные при сборке панели
    private var right = true
    private var accent = 0
    private var textColor = 0
    private var animMs = 220L
    private var panelWpx = 0
    private var closeOutside = true
    private var vibrate = true

    // Яркость
    private var brightSeek: SeekBar? = null
    private var brightLabel: TextView? = null
    private var autoChip: TextView? = null
    private var autoOn = false
    private var lastBright = -1

    // Фонарик
    private var cm: CameraManager? = null
    private var camId: String? = null
    private var torchMax = 1
    private var torchOn = false
    private var torchChip: TextView? = null
    private val torchCb = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            if (id != camId) return
            torchOn = enabled
            torchChip?.text = if (enabled) "Вкл" else "Выкл"
            styleChip(torchChip, enabled)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Prefs.get(this)
        if (!Prefs.bool(prefs, Prefs.ENABLED)) { stopSelf(); return }
        initTorch()
        build()
        prefs.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onDestroy() {
        if (::prefs.isInitialized) prefs.unregisterOnSharedPreferenceChangeListener(this)
        try { cm?.unregisterTorchCallback(torchCb) } catch (e: Exception) {}
        root?.let { wm.removeView(it) }
        root = null
        super.onDestroy()
    }

    // Панель перестраивается только когда меняются настройки
    override fun onSharedPreferenceChanged(p: SharedPreferences, key: String?) {
        if (root == null) return
        when (key) {
            Prefs.TORCH_LEVEL -> Unit
            Prefs.POS_Y -> {
                params.y = posToY()
                wm.updateViewLayout(root, params)
            }
                        Prefs.ENABLED -> { if (!Prefs.bool(p, Prefs.ENABLED)) stopSelf() }
            else -> build()
        }
    }

    // ---------- Сборка панели ----------

    private fun build() {
        root?.let { wm.removeView(it) }
        open = false
        val p = prefs
        right = Prefs.bool(p, Prefs.SIDE_RIGHT)
        accent = Prefs.int(p, Prefs.ACCENT_COLOR)
        textColor = Prefs.int(p, Prefs.TEXT_COLOR)
        animMs = Prefs.int(p, Prefs.ANIM_MS).toLong()
        panelWpx = dp(Prefs.int(p, Prefs.PANEL_W))
        closeOutside = Prefs.bool(p, Prefs.CLOSE_OUTSIDE)
        vibrate = Prefs.bool(p, Prefs.VIBRATE)
        val hr = dp(8).toFloat()

        handle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                dp(Prefs.int(p, Prefs.HANDLE_W)), dp(Prefs.int(p, Prefs.HANDLE_H))
            )
            background = GradientDrawable().apply {
                setColor(withAlpha(Prefs.int(p, Prefs.HANDLE_COLOR), Prefs.int(p, Prefs.HANDLE_ALPHA)))
                cornerRadii = if (this@PanelService.right) floatArrayOf(hr, hr, 0f, 0f, 0f, 0f, hr, hr)
                else floatArrayOf(0f, 0f, hr, hr, hr, hr, 0f, 0f)
            }
            setOnTouchListener(HandleTouch(Prefs.bool(p, Prefs.DRAG_HANDLE)))
        }

        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(panelWpx, WRAP)
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = GradientDrawable().apply {
                setColor(withAlpha(Prefs.int(p, Prefs.PANEL_COLOR), Prefs.int(p, Prefs.PANEL_ALPHA)))
                cornerRadius = dp(Prefs.int(p, Prefs.RADIUS)).toFloat()
            }
            visibility = View.GONE
        }

        brightSeek = null; brightLabel = null; autoChip = null; torchChip = null
        if (Prefs.bool(p, Prefs.SHOW_BRIGHTNESS)) addBrightness()
        if (Prefs.bool(p, Prefs.SHOW_TORCH) && camId != null) addTorch()
        if (panel.childCount == 0) panel.addView(text("Все функции выключены в настройках", 13f, 190))

        root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            if (this@PanelService.right) { addView(handle); addView(panel) } else { addView(panel); addView(handle) }
            setOnTouchListener { _, e ->
                if (e.action == MotionEvent.ACTION_OUTSIDE && open && closeOutside) toggle()
                false
            }
        }

        params = WindowManager.LayoutParams(
            WRAP, WRAP,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (right) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            y = posToY()
        }
        wm.addView(root, params)
    }

    private fun addBrightness() {
        val auto = chip("Авто")
        auto.setOnClickListener { setAuto(!autoOn) }
        panel.addView(row(text("☀  Яркость", 16f), auto))

        val label = text("", 13f, 190)
        val seek = SeekBar(this).apply {
            max = 255
            setPadding(dp(4), dp(14), dp(4), dp(6))
            tint(this)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, user: Boolean) {
                    label.text = "${v * 100 / 255}%"
                    if (user) setBrightness(v)
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        panel.addView(seek)
        panel.addView(label)
        brightSeek = seek; brightLabel = label; autoChip = auto
    }

    private fun addTorch() {
        if (panel.childCount > 0) panel.addView(View(this), LinearLayout.LayoutParams(1, dp(16)))
        val btn = chip(if (torchOn) "Вкл" else "Выкл")
        btn.setOnClickListener { setTorch(!torchOn) }
        styleChip(btn, torchOn)
        torchChip = btn
        panel.addView(row(text("🔦  Фонарик", 16f), btn))

        if (torchMax > 1) {
            val label = text("", 13f, 190)
            val seek = SeekBar(this).apply {
                max = torchMax - 1
                progress = savedLevel() - 1
                setPadding(dp(4), dp(14), dp(4), dp(6))
                tint(this)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, v: Int, user: Boolean) {
                        label.text = "Мощность: ${(v + 1) * 100 / torchMax}%"
                        if (user) torchLevel(v + 1)
                    }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {
                        prefs.edit().putInt(Prefs.TORCH_LEVEL, s.progress + 1).apply()
                    }
                })
            }
            label.text = "Мощность: ${(seek.progress + 1) * 100 / torchMax}%"
            panel.addView(seek)
            panel.addView(label)
        } else {
            panel.addView(text("Этот телефон не умеет менять мощность фонарика", 12f, 150))
        }
    }

    // ---------- Открытие и закрытие ----------

    private fun toggle() {
        val w = panelWpx.toFloat() * (if (right) 1 else -1)
        if (!open) {
            refresh()
            panel.translationX = w
            handle.translationX = w
            panel.visibility = View.VISIBLE
            panel.animate().translationX(0f).setDuration(animMs).start()
            handle.animate().translationX(0f).setDuration(animMs).start()
            if (vibrate) handle.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        } else {
            handle.animate().translationX(w).setDuration(animMs).start()
            panel.animate().translationX(w).setDuration(animMs).withEndAction {
                panel.visibility = View.GONE
                handle.translationX = 0f
            }.start()
        }
        open = !open
    }

    private inner class HandleTouch(private val drag: Boolean) : View.OnTouchListener {
        private var downY = 0f
        private var startY = 0
        private var moved = false
        private val slop = ViewConfiguration.get(this@PanelService).scaledTouchSlop

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downY = e.rawY; startY = params.y; moved = false }
                MotionEvent.ACTION_MOVE -> if (drag && !open) {
                    val dy = e.rawY - downY
                    if (moved || abs(dy) > slop) {
                        moved = true
                        params.y = startY + dy.toInt()
                        wm.updateViewLayout(root, params)
                    }
                }
                MotionEvent.ACTION_UP -> if (moved) savePos() else toggle()
            }
            return true
        }
    }

    private fun posToY(): Int {
        val h = resources.displayMetrics.heightPixels
        return ((Prefs.int(prefs, Prefs.POS_Y) - 50) / 100f * h).toInt()
    }

    private fun savePos() {
        val h = resources.displayMetrics.heightPixels
        val pos = (params.y * 100f / h + 50).toInt().coerceIn(0, 100)
        prefs.edit().putInt(Prefs.POS_Y, pos).apply()
    }

    // ---------- Яркость ----------

    private fun canWrite() = Settings.System.canWrite(this)

    private fun refresh() {
        autoOn = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        styleChip(autoChip, autoOn)
        val b = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        brightSeek?.progress = b
        brightLabel?.text = "${b * 100 / 255}%"
    }

    private fun setAuto(on: Boolean) {
        if (!canWrite()) return
        Settings.System.putInt(
            contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        autoOn = on
        styleChip(autoChip, on)
    }

    // Пишем в систему только если значение реально изменилось
    private fun setBrightness(v: Int) {
        if (!canWrite()) return
        val value = v.coerceIn(1, 255)
        if (value == lastBright) return
        lastBright = value
        if (autoOn) setAuto(false)
        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
    }

    // ---------- Фонарик ----------

        private fun initTorch() {
        try {
            val m = getSystemService(CameraManager::class.java) ?: return
            val id = m.cameraIdList.firstOrNull {
                m.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            cm = m
            camId = id
            if (Build.VERSION.SDK_INT >= 33) {
                torchMax = m.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
            }
            m.registerTorchCallback(torchCb, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            cm = null
            camId = null
        }
    }

    private fun savedLevel(): Int {
        val l = Prefs.int(prefs, Prefs.TORCH_LEVEL)
        return if (l <= 0) torchMax else l.coerceIn(1, torchMax)
    }

    private fun setTorch(on: Boolean) {
        val m = cm ?: return
        val id = camId ?: return
        try {
            if (on && torchMax > 1 && Build.VERSION.SDK_INT >= 33) {
                m.turnOnTorchWithStrengthLevel(id, savedLevel())
            } else {
                m.setTorchMode(id, on)
            }
        } catch (e: Exception) {}
    }

    private fun torchLevel(level: Int) {
        val m = cm ?: return
        val id = camId ?: return
        if (Build.VERSION.SDK_INT >= 33) {
            try { m.turnOnTorchWithStrengthLevel(id, level) } catch (e: Exception) {}
        }
    }

    // ---------- Мелкие помощники ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    private fun text(s: String, size: Float, alpha: Int = 255) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(withAlpha(textColor, alpha))
    }

    private fun chip(s: String) = TextView(this).apply {
        text = s
        textSize = 13f
        gravity = Gravity.CENTER
        setPadding(dp(14), dp(6), dp(14), dp(6))
    }

    private fun styleChip(t: TextView?, on: Boolean) {
        t ?: return
        t.background = GradientDrawable().apply {
            cornerRadius = dp(50).toFloat()
            if (on) setColor(accent) else setStroke(dp(1), withAlpha(textColor, 110))
        }
        t.setTextColor(if (on) Color.WHITE else textColor)
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        views.forEachIndexed { i, v ->
            addView(v, if (i == 0) LinearLayout.LayoutParams(0, WRAP, 1f) else LinearLayout.LayoutParams(WRAP, WRAP))
        }
    }

    private fun tint(s: SeekBar) {
        val c = ColorStateList.valueOf(accent)
        s.progressTintList = c
        s.thumbTintList = c
    }

    // ---------- Фоновый режим ----------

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
