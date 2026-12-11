package com.lightkrusher.armoury.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color

enum class LightAuraPreset(
    val id: String,
    val titleEn: String,
    val titleId: String,
    val background: Color,
    val surface: Color,
    val primaryGlow: Color,
    val accentGlow: Color
) {
    CRIMSON(
        id = "crimson",
        titleEn = "ROG Crimson",
        titleId = "Merah ROG",
        background = Color(0xFF0A0A0E),
        surface = Color(0xFF14141C),
        primaryGlow = Color(0xFFFF003C),
        accentGlow = Color(0xFFFF5E00)
    ),
    VIOLET(
        id = "violet",
        titleEn = "Cyber Violet",
        titleId = "Ungu Cyberpunk",
        background = Color(0xFF09080F),
        surface = Color(0xFF131122),
        primaryGlow = Color(0xFFB026FF),
        accentGlow = Color(0xFF00F0FF)
    ),
    GOLD(
        id = "gold",
        titleEn = "Imperial Gold",
        titleId = "Emas Imperial",
        background = Color(0xFF0C0B08),
        surface = Color(0xFF181610),
        primaryGlow = Color(0xFFFFD700),
        accentGlow = Color(0xFFFF9100)
    ),
    GLACIER(
        id = "glacier",
        titleEn = "Ice Glacier",
        titleId = "Biru Glacier",
        background = Color(0xFF070B12),
        surface = Color(0xFF101826),
        primaryGlow = Color(0xFF00E5FF),
        accentGlow = Color(0xFF2979FF)
    )
}

object ArmouryPrefs {
    private const val PREF_NAME = "light_armoury_prefs"
    private const val KEY_THEME = "aura_theme"
    private const val KEY_LANG = "app_lang"
    private const val KEY_GAMES = "saved_games"
    private const val KEY_ROOT = "root_boost_enabled"

    fun getTheme(context: Context): LightAuraPreset {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_THEME, LightAuraPreset.CRIMSON.id)
        return LightAuraPreset.entries.find { it.id == saved } ?: LightAuraPreset.CRIMSON
    }

    fun setTheme(context: Context, preset: LightAuraPreset) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME, preset.id).apply()
    }

    fun getLanguage(context: Context): String {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANG, "id") ?: "id"
    }

    fun setLanguage(context: Context, langCode: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANG, langCode).apply()
    }

    fun getSavedGames(context: Context): Set<String> {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_GAMES, emptySet()) ?: emptySet()
    }

    fun saveGames(context: Context, packages: Set<String>) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_GAMES, packages).apply()
    }

    fun isRootBoostEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ROOT, false)
    }

    fun setRootBoostEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ROOT, enabled).apply()
    }
}
