package com.sva.edgepanel

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

// Экран настроек. Всё сохраняется сразу и тут же применяется к панели.
class MainActivity : Activity() {

    private lateinit var p: SharedPreferences
    private lateinit var status: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p = Prefs.get(this)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(48))
        }
        setContentView(ScrollView(this).apply { addView(col) })

        col.addView(label("Боковая панель", 26f, true))
        status = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(status)
        col.addView(switch("Панель включена", Prefs.ENABLED) { startPanel() })

        col.addView(header("Положение"))
        col.addView(switch("Справа (выключи — будет слева)", Prefs.SIDE_RIGHT))
        col.addView(slider("Высота на экране, %", Prefs.POS_Y, 0, 100))
        col.addView(switch("Двигать язычок пальцем вверх-вниз", Prefs.DRAG_HANDLE))

        col.addView(header("Язычок"))
        col.addView(slider("Толщина", Prefs.HANDLE_W, 4, 40))
        col.addView(slider("Длина", Prefs.HANDLE_H, 30, 300))
        col.addView(colors("Цвет", Prefs.HANDLE_COLOR))
        col.addView(slider("Непрозрачность", Prefs.HANDLE_ALPHA, 20, 255))

        col.addView(header("Панель"))
        col.addView(slider("Ширина", Prefs.PANEL_W, 180, 400))
        col.addView(colors("Цвет фона", Prefs.PANEL_COLOR))
        col.addView(slider("Непрозрачность фона", Prefs.PANEL_ALPHA, 40, 255))
        col.addView(colors("Цвет кнопок и ползунков", Prefs.ACCENT_COLOR))
        col.addView(colors("Цвет текста", Prefs.TEXT_COLOR))
        col.addView(slider("Скругление углов", Prefs.RADIUS, 0, 40))

        col.addView(header("Поведение"))
        col.addView(slider("Скорость анимации, мс", Prefs.ANIM_MS, 0, 600))
        col.addView(switch("Закрывать тапом мимо панели", Prefs.CLOSE_OUTSIDE))
        col.addView(switch("Отклик вибрацией при открытии", Prefs.VIBRATE))

        col.addView(header("Что показывать в панели"))
        col.addView(switch("Яркость экрана", Prefs.SHOW_BRIGHTNESS))
        col.addView(switch("Фонарик", Prefs.SHOW_TORCH))

        col.addView(header(""))
        col.addView(button("Сбросить все настройки") { Prefs.reset(this); recreate() })
    }

    override fun onResume() {
        super.onResume()
        status.removeAllViews()
        val pkg = Uri.parse("package:$packageName")
        if (!Settings.canDrawOverlays(this))
            status.addView(button("⚠ Разрешить показ поверх других приложений") {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg))
            })
        if (!Settings.System.canWrite(this))
            status.addView(button("⚠ Разрешить изменение яркости") {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg))
            })
        if (status.childCount == 0)
            status.addView(label("✓ Всё разрешено. Изменения применяются сразу.", 14f))
        startPanel()
    }

    private fun startPanel() {
        val i = Intent(this, PanelService::class.java)
        if (!Prefs.bool(p, Prefs.ENABLED)) { stopService(i); return }
        if (Settings.canDrawOverlays(this)) startForegroundService(i)
    }

    // ---------- Элементы экрана ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(t: String, size: Float = 15f, bold: Boolean = false) = TextView(this).apply {
        text = t
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(6), 0, dp(2))
    }

    private fun header(t: String) = label(t, 19f, true).apply { setPadding(0, dp(24), 0, dp(4)) }

    private fun button(t: String, on: () -> Unit) = Button(this).apply {
        text = t
        isAllCaps = false
        setOnClickListener { on() }
    }

    private fun switch(t: String, key: String, onChange: ((Boolean) -> Unit)? = null) =
        Switch(this).apply {
            text = t
            textSize = 15f
            setPadding(0, dp(8), 0, dp(8))
            isChecked = Prefs.bool(p, key)
            setOnCheckedChangeListener { _, v ->
                p.edit().putBoolean(key, v).apply()
                onChange?.invoke(v)
            }
        }

    // Ползунок сохраняет значение, когда отпускаешь палец, а не на каждое движение
    private fun slider(t: String, key: String, min: Int, max: Int): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lbl = label("$t: ${Prefs.int(p, key)}")
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = Prefs.int(p, key) - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, user: Boolean) {
                    lbl.text = "$t: ${v + min}"
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {
                    p.edit().putInt(key, s.progress + min).apply()
                }
            })
        }
        box.addView(lbl)
        box.addView(sb)
        return box
    }

    private fun colors(t: String, key: String): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(label(t))
        val row = LinearLayout(this).apply { setPadding(0, dp(4), 0, dp(4)) }
        val dots = mutableListOf<View>()

        fun mark() {
            val sel = Prefs.int(p, key)
            for (d in dots) {
                val chosen = d.tag == sel
                (d.background as GradientDrawable)
                    .setStroke(dp(if (chosen) 4 else 1), if (chosen) Color.BLACK else Color.LTGRAY)
            }
        }

        for (c in Prefs.palette) {
            val d = View(this).apply {
                tag = c
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(8) }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(c)
                }
                setOnClickListener {
                    p.edit().putInt(key, c).apply()
                    mark()
                }
            }
            dots += d
            row.addView(d)
        }
        mark()
        box.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        })
        return box
    }
}
