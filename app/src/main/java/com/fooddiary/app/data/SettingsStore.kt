package com.fooddiary.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Когда применять тёмный вид: по телефону, всегда светлый или всегда тёмный.
 */
enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        fun fromStorageKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

/**
 * Цветовой акцент: палитра, у которой есть и светлый, и тёмный вид.
 * Выбор работает вместе с любым режимом тёмности — акцент не зависит от него.
 */
enum class ThemePalette(val storageKey: String) {
    CLASSIC("classic"),
    FOREST("forest"),
    PLUM("plum"),
    SAND("sand"),
    OCEAN("ocean"),
    TERRACOTTA("terracotta"),
    MOSS("moss"),
    STEEL("steel"),
    ;

    companion object {
        fun fromStorageKey(key: String?): ThemePalette =
            entries.firstOrNull { it.storageKey == key } ?: CLASSIC
    }
}

/** Пользовательские настройки: лежат в SharedPreferences, наружу — StateFlow для Compose. */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    private val _themeMode =
        MutableStateFlow(ThemeMode.fromStorageKey(prefs.getString(KEY_THEME_MODE, null)))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        if (_themeMode.value == mode) return
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME_MODE, mode.storageKey).apply()
    }

    private val _themePalette =
        MutableStateFlow(ThemePalette.fromStorageKey(prefs.getString(KEY_THEME_PALETTE, null)))
    val themePalette: StateFlow<ThemePalette> = _themePalette.asStateFlow()

    fun setThemePalette(palette: ThemePalette) {
        if (_themePalette.value == palette) return
        _themePalette.value = palette
        prefs.edit().putString(KEY_THEME_PALETTE, palette.storageKey).apply()
    }

    /**
     * Порядок карточек эмоций (названия через «|»), выбранный пользователем в
     * редакторе. Пусто — порядок по умолчанию. Хранятся только те названия, что
     * пользователь реально переставлял: свои эмоции и так идут по своему sortOrder.
     */
    private val _emotionLayout =
        MutableStateFlow(prefs.getString(KEY_EMOTION_LAYOUT, "")?.split(SEP)?.filter { it.isNotBlank() }.orEmpty())
    val emotionLayout: StateFlow<List<String>> = _emotionLayout.asStateFlow()

    fun setEmotionLayout(labels: List<String>) {
        val next = labels.map { it.trim() }.filter { it.isNotEmpty() }
        if (_emotionLayout.value == next) return
        _emotionLayout.value = next
        prefs.edit().putString(KEY_EMOTION_LAYOUT, next.joinToString(SEP)).apply()
    }

    private companion object {
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_THEME_PALETTE = "theme_palette"
        const val KEY_EMOTION_LAYOUT = "emotion_layout"
        const val SEP = "|"
    }
}
