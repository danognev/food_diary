package com.fooddiary.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ColorScheme
import com.fooddiary.app.data.ThemeMode
import com.fooddiary.app.data.ThemePalette

/**
 * Тема «Погодный альманах». Цвета — в Color.kt, явления — в Weather.kt,
 * типографика — в Type.kt. Скругления карточек спокойные, слои — белые
 * страницы над туманом/ночным небом.
 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/**
 * Реально применённая «тёмность»: выбор пользователя, разрешённый против системы.
 * Неbo и палитра явлений обязаны следовать ему, а не isSystemInDarkTheme().
 */
val LocalThemeDark = staticCompositionLocalOf { false }

/**
 * Фон окна до первого кадра Compose (windowBackground) для выбранной темы.
 * Цвета согласованы с `background` схем в Color.kt: экран загрузки и первый
 * кадр не должны щёлкать цветом. Тёмность здесь «разрешается» системной
 * темой (config) — ровно так же, как это позже делает FoodDiaryTheme.
 */
fun windowBackgroundArgb(mode: ThemeMode, palette: ThemePalette, systemDark: Boolean): Int {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    return when (palette) {
        ThemePalette.CLASSIC -> if (dark) 0xFF101A28 else 0xFFEDF2F6
        ThemePalette.FOREST -> if (dark) 0xFF0C1A16 else 0xFFEEF4F0
        ThemePalette.PLUM -> if (dark) 0xFF150F1E else 0xFFF2EFF5
        ThemePalette.SAND -> if (dark) 0xFF1A140A else 0xFFF5F0E6
        ThemePalette.OCEAN -> if (dark) 0xFF0A171C else 0xFFECF3F5
        ThemePalette.TERRACOTTA -> if (dark) 0xFF1D120D else 0xFFF7EFE9
        ThemePalette.MOSS -> if (dark) 0xFF12150B else 0xFFF1F2E7
        ThemePalette.STEEL -> if (dark) 0xFF11151A else 0xFFEFF1F4
    }.toInt()
}

/**
 * Схема для пары выборов: режим тёмности + цветовой акцент.
 * У каждой палитры есть светлый и тёмный вариант, поэтому акцент работает
 * при любом режиме — и в светлом, и в тёмном.
 */
fun schemeFor(mode: ThemeMode, palette: ThemePalette, dark: Boolean): ColorScheme =
    when (palette) {
        ThemePalette.CLASSIC -> if (dark) DarkColors else LightColors
        ThemePalette.FOREST -> if (dark) ForestDark else ForestLight
        ThemePalette.PLUM -> if (dark) PlumDark else PlumLight
        ThemePalette.SAND -> if (dark) SandDark else SandLight
        ThemePalette.OCEAN -> if (dark) OceanDark else OceanLight
        ThemePalette.TERRACOTTA -> if (dark) TerracottaDark else TerracottaLight
        ThemePalette.MOSS -> if (dark) MossDark else MossLight
        ThemePalette.STEEL -> if (dark) SteelDark else SteelLight
    }

@Composable
fun FoodDiaryTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themePalette: ThemePalette = ThemePalette.CLASSIC,
    // Фирменная небесная палитра; динамическая (по обоям) — только явно.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> schemeFor(themeMode, themePalette, darkTheme)
    }
    CompositionLocalProvider(LocalThemeDark provides darkTheme) {
        MaterialTheme(
            colorScheme = colors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
