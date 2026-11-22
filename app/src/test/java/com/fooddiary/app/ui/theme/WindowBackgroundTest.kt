package com.fooddiary.app.ui.theme

import androidx.compose.ui.graphics.toArgb
import com.fooddiary.app.data.ThemeMode
import com.fooddiary.app.data.ThemePalette
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Фон окна до первого кадра Compose обязан совпадать с `background` схемы,
 * которую получит эта же пара (режим + акцент). Иначе при запуске видна
 * цветовая вспышка «окно → контент».
 */
class WindowBackgroundTest {

    private val modes = ThemeMode.entries
    private val palettes = ThemePalette.entries

    private fun systemDarkOf(mode: ThemeMode): Boolean = when (mode) {
        // SYSTEM проверяем в обоих системных режимах, остальные — игнорируют систему.
        ThemeMode.SYSTEM -> true
        else -> false
    }

    @Test
    fun `фон окна совпадает с background схемы для любой пары выборов`() {
        for (mode in modes) {
            for (palette in palettes) {
                for (systemDark in listOf(false, true)) {
                    val argb = windowBackgroundArgb(mode, palette, systemDark)
                    val dark = when (mode) {
                        ThemeMode.SYSTEM -> systemDark
                        ThemeMode.LIGHT -> false
                        ThemeMode.DARK -> true
                    }
                    val expected = schemeFor(mode, palette, dark).background
                    assertEquals(
                        "mode=$mode palette=$palette systemDark=$systemDark",
                        expected.toArgb(),
                        argb,
                    )
                }
            }
        }
    }

    @Test
    fun `системный режим в светлой системе даёт светлый фон, в тёмной — тёмный`() {
        val light = windowBackgroundArgb(ThemeMode.SYSTEM, ThemePalette.CLASSIC, systemDark = false)
        val dark = windowBackgroundArgb(ThemeMode.SYSTEM, ThemePalette.CLASSIC, systemDark = true)
        assertEquals(Mist.toArgb(), light)
        assertEquals(NightSky.toArgb(), dark)
    }
}
