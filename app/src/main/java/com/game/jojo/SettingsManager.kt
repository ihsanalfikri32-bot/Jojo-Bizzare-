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
    private const val KEY_DPAD_X = "dpad_x"
    private const val KEY_DPAD_Y = "dpad_y"
    private const val KEY_CORE_X = "core_x"
    private const val KEY_CORE_Y = "core_y"
    private const val KEY_SKILL_X = "skill_x"
    private const val KEY_SKILL_Y = "skill_y"
    private const val KEY_TOP_X = "top_x"
    private const val KEY_TOP_Y = "top_y"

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

    fun getHudAlpha(context: Context): Float = prefs(context).getFloat(KEY_HUD_ALPHA, 0.55f)
    fun setHudAlpha(context: Context, alpha: Float) =
        prefs(context).edit().putFloat(KEY_HUD_ALPHA, alpha.coerceIn(0.20f, 0.95f)).apply()

    fun getHudScale(context: Context): Float = prefs(context).getFloat(KEY_HUD_SCALE, 1.0f)
    fun setHudScale(context: Context, scale: Float) =
        prefs(context).edit().putFloat(KEY_HUD_SCALE, scale.coerceIn(0.75f, 1.35f)).apply()

    fun getPos(context: Context, group: String): Pair<Float, Float> {
        val p = prefs(context)
        return when (group) {
            "DPAD" -> p.getFloat(KEY_DPAD_X, -1f) to p.getFloat(KEY_DPAD_Y, -1f)
            "CORE" -> p.getFloat(KEY_CORE_X, -1f) to p.getFloat(KEY_CORE_Y, -1f)
            "SKILL" -> p.getFloat(KEY_SKILL_X, -1f) to p.getFloat(KEY_SKILL_Y, -1f)
            "TOP" -> p.getFloat(KEY_TOP_X, -1f) to p.getFloat(KEY_TOP_Y, -1f)
            else -> -1f to -1f
        }
    }

    fun savePos(context: Context, group: String, x: Float, y: Float) {
        val ed = prefs(context).edit()
        when (group) {
            "DPAD" -> ed.putFloat(KEY_DPAD_X, x).putFloat(KEY_DPAD_Y, y)
            "CORE" -> ed.putFloat(KEY_CORE_X, x).putFloat(KEY_CORE_Y, y)
            "SKILL" -> ed.putFloat(KEY_SKILL_X, x).putFloat(KEY_SKILL_Y, y)
            "TOP" -> ed.putFloat(KEY_TOP_X, x).putFloat(KEY_TOP_Y, y)
        }
        ed.apply()
    }

    fun resetHudLayout(context: Context) {
        prefs(context).edit()
            .remove(KEY_DPAD_X).remove(KEY_DPAD_Y)
            .remove(KEY_CORE_X).remove(KEY_CORE_Y)
            .remove(KEY_SKILL_X).remove(KEY_SKILL_Y)
            .remove(KEY_TOP_X).remove(KEY_TOP_Y)
            .putFloat(KEY_HUD_SCALE, 1.0f)
            .putFloat(KEY_HUD_ALPHA, 0.55f)
            .apply()
    }
}
