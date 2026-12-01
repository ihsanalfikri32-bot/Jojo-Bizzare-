package com.game.jojo

import android.content.Context

object SettingsManager {
    private const val PREF_NAME = "jojo_launcher_prefs"

    private const val KEY_RES_SCALE = "res_scale"
    private const val KEY_ASPECT_RATIO = "aspect_ratio"
    private const val KEY_GPU_MODE = "gpu_mode"
    private const val KEY_AUDIO = "audio_enabled"
    private const val KEY_HAPTIC = "haptic_enabled"

    private const val KEY_HUD_ALPHA = "hud_alpha"
    private const val KEY_HUD_SCALE = "hud_scale"

    val ALL_HUD_IDS = listOf(
        "DPAD",
        "BTN_L", "BTN_M", "BTN_H", "BTN_S",
        "BTN_ROLL", "BTN_TANDEM", "BTN_RUSH", "BTN_SUPER",
        "BTN_COIN", "BTN_START", "BTN_TURBO", "BTN_MENU"
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getResolutionScale(context: Context): Float = prefs(context).getFloat(KEY_RES_SCALE, 1.0f)
    fun setResolutionScale(context: Context, scale: Float) =
        prefs(context).edit().putFloat(KEY_RES_SCALE, scale).apply()

    fun getAspectRatio(context: Context): String = prefs(context).getString(KEY_ASPECT_RATIO, "4:3") ?: "4:3"
    fun setAspectRatio(context: Context, ratio: String) =
        prefs(context).edit().putString(KEY_ASPECT_RATIO, ratio).apply()

    fun getGpuMode(context: Context): String = prefs(context).getString(KEY_GPU_MODE, "AUTO") ?: "AUTO"
    fun setGpuMode(context: Context, mode: String) =
        prefs(context).edit().putString(KEY_GPU_MODE, mode).apply()

    fun isAudioEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_AUDIO, true)
    fun setAudioEnabled(context: Context, enabled: Boolean) =
        prefs(context).edit().putBoolean(KEY_AUDIO, enabled).apply()

    fun isHapticEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_HAPTIC, true)
    fun setHapticEnabled(context: Context, enabled: Boolean) =
        prefs(context).edit().putBoolean(KEY_HAPTIC, enabled).apply()

    // Global defaults & batch setters (used by SettingsActivity)
    fun getHudAlpha(context: Context): Float = prefs(context).getFloat(KEY_HUD_ALPHA, 0.65f)
    fun setHudAlpha(context: Context, alpha: Float) {
        val clamped = alpha.coerceIn(0.15f, 1.0f)
        val ed = prefs(context).edit().putFloat(KEY_HUD_ALPHA, clamped)
        ALL_HUD_IDS.forEach { id -> ed.putFloat("hud_alpha_$id", clamped) }
        ed.apply()
    }

    fun getHudScale(context: Context): Float = prefs(context).getFloat(KEY_HUD_SCALE, 1.0f)
    fun setHudScale(context: Context, scale: Float) {
        val clamped = scale.coerceIn(0.70f, 1.50f)
        val ed = prefs(context).edit().putFloat(KEY_HUD_SCALE, clamped)
        ALL_HUD_IDS.forEach { id -> ed.putFloat("hud_scale_$id", clamped) }
        ed.apply()
    }

    // Per-button / per-icon position, scale, and opacity
    fun getControlPos(context: Context, id: String): Pair<Float, Float> {
        val p = prefs(context)
        return p.getFloat("hud_x_$id", -1f) to p.getFloat("hud_y_$id", -1f)
    }

    fun saveControlPos(context: Context, id: String, x: Float, y: Float) {
        prefs(context).edit()
            .putFloat("hud_x_$id", x)
            .putFloat("hud_y_$id", y)
            .apply()
    }

    fun getControlScale(context: Context, id: String): Float {
        val p = prefs(context)
        return p.getFloat("hud_scale_$id", getHudScale(context)).coerceIn(0.70f, 1.50f)
    }

    fun saveControlScale(context: Context, id: String, scale: Float) {
        prefs(context).edit()
            .putFloat("hud_scale_$id", scale.coerceIn(0.70f, 1.50f))
            .apply()
    }

    fun getControlAlpha(context: Context, id: String): Float {
        val p = prefs(context)
        return p.getFloat("hud_alpha_$id", getHudAlpha(context)).coerceIn(0.15f, 1.0f)
    }

    fun saveControlAlpha(context: Context, id: String, alpha: Float) {
        prefs(context).edit()
            .putFloat("hud_alpha_$id", alpha.coerceIn(0.15f, 1.0f))
            .apply()
    }

    fun resetHudLayout(context: Context) {
        val ed = prefs(context).edit()
        ALL_HUD_IDS.forEach { id ->
            ed.remove("hud_x_$id")
            ed.remove("hud_y_$id")
            ed.remove("hud_scale_$id")
            ed.remove("hud_alpha_$id")
        }
        ed.putFloat(KEY_HUD_SCALE, 1.0f)
            .putFloat(KEY_HUD_ALPHA, 0.65f)
            .apply()
    }
}
