package com.game.jojo

import android.content.Context

data class CheatItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val code: String,
    val enabled: Boolean
)

object CheatManager {
    private const val PREF_NAME = "jojo_cheats_prefs"
    private const val KEY_CUSTOM_CODE = "custom_cheat_code"
    private const val KEY_CUSTOM_ENABLED = "custom_cheat_enabled"

    private data class BuiltInCheat(
        val id: String,
        val title: String,
        val subtitle: String,
        val code: String,
        val defaultEnabled: Boolean = false
    )

    private val builtInCheats = listOf(
        BuiltInCheat(
            id = "unlock_all_chars",
            title = "Unlock All Secret Characters",
            subtitle = "Buka Shadow DIO, Khan, Mariah, Alessi, Rubber Soul & Young Joseph",
            code = "0,02031214,FF+0,02031215,FF",
            defaultEnabled = true
        ),
        BuiltInCheat(
            id = "inf_health_p1",
            title = "Infinite Health (Darah Penuh P1)",
            subtitle = "HP Pemain 1 terkunci penuh selama pertarungan",
            code = "0,0203488C,68+0,0203488D,68"
        ),
        BuiltInCheat(
            id = "inf_super_p1",
            title = "Infinite Super Gauge (Energi Super MAX)",
            subtitle = "Bar Super selalu penuh untuk spam jurus HHA / The World",
            code = "0,02034890,0A+0,02034891,50"
        ),
        BuiltInCheat(
            id = "inf_stand_p1",
            title = "Infinite Stand Gauge (Stand Kebal)",
            subtitle = "Energi Stand tidak berkurang saat diserang atau menangkis",
            code = "0,02034894,50"
        ),
        BuiltInCheat(
            id = "inf_time",
            title = "Infinite Round Time (Waktu 99 Detik)",
            subtitle = "Timer ronde tidak berjalan mundur",
            code = "0,020314B4,63"
        ),
        BuiltInCheat(
            id = "one_hit_ko",
            title = "One-Hit KO Enemy (Musuh Sekali Pukul)",
            subtitle = "Darah lawan langsung kritis untuk menamatkan Arcade dengan cepat",
            code = "0,02034C9C,01"
        )
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getAllCheats(context: Context): List<CheatItem> {
        val p = prefs(context)
        val list = builtInCheats.map { item ->
            CheatItem(
                id = item.id,
                title = item.title,
                subtitle = item.subtitle,
                code = item.code,
                enabled = p.getBoolean("cheat_${item.id}", item.defaultEnabled)
            )
        }.toMutableList()

        val customCode = getCustomCheatCode(context)
        if (customCode.isNotBlank()) {
            list.add(
                CheatItem(
                    id = "custom_cheat",
                    title = "Custom Cheat Code",
                    subtitle = "Kode aktif: $customCode",
                    code = customCode,
                    enabled = p.getBoolean(KEY_CUSTOM_ENABLED, false)
                )
            )
        }
        return list
    }

    fun setCheatEnabled(context: Context, id: String, enabled: Boolean) {
        val ed = prefs(context).edit()
        if (id == "custom_cheat") {
            ed.putBoolean(KEY_CUSTOM_ENABLED, enabled)
        } else {
            ed.putBoolean("cheat_$id", enabled)
        }
        ed.apply()
    }

    fun getCustomCheatCode(context: Context): String =
        prefs(context).getString(KEY_CUSTOM_CODE, "") ?: ""

    fun setCustomCheatCode(context: Context, code: String) {
        val trimmed = code.trim()
        prefs(context).edit()
            .putString(KEY_CUSTOM_CODE, trimmed)
            .putBoolean(KEY_CUSTOM_ENABLED, trimmed.isNotEmpty())
            .apply()
    }
}
