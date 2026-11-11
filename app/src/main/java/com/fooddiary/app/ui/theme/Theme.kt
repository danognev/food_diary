package com.fooddiary.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Green40,
    onPrimary = Green95,
    primaryContainer = Green90,
    onPrimaryContainer = Green10,
    secondary = Teal40,
    secondaryContainer = Teal90,
    tertiary = Coral40,
    tertiaryContainer = Coral90,
)

private val DarkColors = darkColorScheme(
    primary = Green90,
    onPrimary = Green30,
    primaryContainer = Green40,
    onPrimaryContainer = Green95,
    secondary = Teal90,
    tertiary = Coral90,
)

@Composable
fun FoodDiaryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        content = content,
    )
}
