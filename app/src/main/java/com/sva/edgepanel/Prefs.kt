package com.sva.edgepanel

import android.content.Context
import android.content.SharedPreferences

// Все настройки панели в одном месте
object Prefs {
    const val ENABLED = "enabled"
    const val SIDE_RIGHT = "side_right"
    const val POS_Y = "pos_y"
    const val DRAG_HANDLE = "drag_handle"
    const val HANDLE_W = "handle_w"
    const val HANDLE_H = "handle_h"
    const val HANDLE_COLOR = "handle_color"
    const val HANDLE_ALPHA = "handle_alpha"
    const val PANEL_W = "panel_w"
    const val PANEL_COLOR = "panel_color"
    const val PANEL_ALPHA = "panel_alpha"
    const val ACCENT_COLOR = "accent_color"
    const val TEXT_COLOR = "text_color"
    const val RADIUS = "radius"
    const val ANIM_MS = "anim_ms"
    const val CLOSE_OUTSIDE = "close_outside"
    const val VIBRATE = "vibrate"
    const val SHOW_BRIGHTNESS = "show_brightness"
    const val SHOW_TORCH = "show_torch"
    const val TORCH_LEVEL = "torch_level"

    private val defaults: Map<String, Any> = mapOf(
        ENABLED to true,
        SIDE_RIGHT to true,
        POS_Y to 50,
        DRAG_HANDLE to true,
        HANDLE_W to 12,
        HANDLE_H to 96,
        HANDLE_COLOR to 0xFFFFFFFF.toInt(),
        HANDLE_ALPHA to 170,
        PANEL_W to 280,
        PANEL_COLOR to 0xFF1E1E24.toInt(),
        PANEL_ALPHA to 235,
        ACCENT_COLOR to 0xFF4F8CFF.toInt(),
        TEXT_COLOR to 0xFFFFFFFF.toInt(),
        RADIUS to 20,
        ANIM_MS to 220,
        CLOSE_OUTSIDE to true,
        VIBRATE to true,
        SHOW_BRIGHTNESS to true,
        SHOW_TORCH to true,
        TORCH_LEVEL to 0
    )

    val palette: IntArray = longArrayOf(
        0xFFFFFFFF, 0xFFB0B0B8, 0xFF3A3A44, 0xFF1E1E24, 0xFF000000,
        0xFF4F8CFF, 0xFF22C3E6, 0xFF3DDC84, 0xFFFFD23F, 0xFFFF8A3D,
        0xFFFF4D4D, 0xFFFF5FA2, 0xFF9B6BFF
    ).map { it.toInt() }.toIntArray()

    fun get(c: Context): SharedPreferences =
        c.getSharedPreferences("panel_prefs", Context.MODE_PRIVATE)

    fun int(p: SharedPreferences, k: String) = p.getInt(k, defaults[k] as Int)
    fun bool(p: SharedPreferences, k: String) = p.getBoolean(k, defaults[k] as Boolean)
    fun reset(c: Context) = get(c).edit().clear().apply()
}
