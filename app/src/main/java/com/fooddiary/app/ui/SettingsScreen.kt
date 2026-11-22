package com.fooddiary.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.navigation.NavHostController
import com.fooddiary.app.data.SettingsStore
import com.fooddiary.app.data.ThemeMode
import com.fooddiary.app.data.ThemePalette
import com.fooddiary.app.di.Graph
import com.fooddiary.app.di.localViewModel
import com.fooddiary.app.ui.theme.Cobalt
import com.fooddiary.app.ui.theme.Mist
import com.fooddiary.app.ui.theme.NightSky

/** ViewModel экрана настроек. */
class SettingsViewModel(private val settings: SettingsStore) : ViewModel() {
    val themeMode = settings.themeMode
    fun setThemeMode(mode: ThemeMode) = settings.setThemeMode(mode)

    val themePalette = settings.themePalette
    fun setThemePalette(palette: ThemePalette) = settings.setThemePalette(palette)
}

/**
 * Выбор темы оформления: режим тёмности (как в телефоне / всегда светлый /
 * всегда тёмный) и независимый от него цветовой акцент — у каждой палитры
 * есть и светлый, и тёмный вид.
 */
@Composable
fun SettingsScreen(nav: NavHostController) {
    val viewModel: SettingsViewModel = localViewModel { app ->
        SettingsViewModel(Graph.settings(app))
    }
    val themeMode by viewModel.themeMode.collectAsState()
    val themePalette by viewModel.themePalette.collectAsState()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { nav.popBackStack() }) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.size(12.dp))
                Text("Настройки", style = MaterialTheme.typography.titleLarge)
            }

            Text(
                "Тема оформления",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            Text(
                "Режим тёмного оформления",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ThemeMode.entries.forEach { mode ->
                    ThemeOptionCard(
                        title = mode.titleRu(),
                        subtitle = mode.subtitleRu(),
                        swatch = mode.swatchBrush(),
                        selected = mode == themeMode,
                        onClick = { viewModel.setThemeMode(mode) },
                    )
                }
            }

            Text(
                "Цветовой акцент",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 16.dp, bottom = 2.dp),
            )
            Text(
                "Акцент работает и в светлом, и в тёмном оформлении — режим выбирается выше.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            // Сетка карточек акцента: колонки по ширине окна, а не жёсткие две —
            // в ландшафте и на планшете карточки встают в 3–4 колонки.
            val paletteEntries = ThemePalette.entries.toList()
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = (maxWidth / 300.dp).toInt().coerceIn(1, 4)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    paletteEntries.chunked(columns).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { palette ->
                                ThemeOptionCard(
                                    title = palette.titleRu(),
                                    subtitle = palette.subtitleRu(),
                                    swatch = palette.swatchBrush(),
                                    selected = palette == themePalette,
                                    onClick = { viewModel.setThemePalette(palette) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            // Неполный ряд: пустые ячейки держат ширину карточек.
                            repeat(columns - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Карточка-выбор: образец палитры слева, название и подпись, галочка справа. */
@Composable
private fun ThemeOptionCard(
    title: String,
    subtitle: String,
    swatch: Brush,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = scheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.6f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(1.dp, scheme.outlineVariant, CircleShape),
            )
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = scheme.primary,
                )
            }
        }
    }
}

private fun ThemeMode.swatchBrush(): Brush = when (this) {
    ThemeMode.LIGHT -> Brush.linearGradient(listOf(Mist, Cobalt.copy(alpha = 0.25f)))
    ThemeMode.DARK -> Brush.linearGradient(listOf(NightSky, Cobalt))
    ThemeMode.SYSTEM -> Brush.linearGradient(listOf(Mist, NightSky))
}

private fun ThemeMode.titleRu(): String = when (this) {
    ThemeMode.SYSTEM -> "Как в системе"
    ThemeMode.LIGHT -> "Светлая"
    ThemeMode.DARK -> "Тёмная"
}

private fun ThemeMode.subtitleRu(): String = when (this) {
    ThemeMode.SYSTEM -> "Тема следует оформлению телефона"
    ThemeMode.LIGHT -> "Светлая база, тёмные чернила"
    ThemeMode.DARK -> "Тёмная база, амбер-акценты"
}

/** Образец акцента: светлая и тёмная сторона палитры — по тону базового слоя. */
private val ThemePalette.swatchBase: Pair<Color, Color>
    get() = when (this) {
        ThemePalette.CLASSIC -> Mist to NightSky
        ThemePalette.FOREST -> Color(0xFFEEF4F0) to Color(0xFF0C1A16)
        ThemePalette.PLUM -> Color(0xFFF2EFF5) to Color(0xFF150F1E)
        ThemePalette.SAND -> Color(0xFFF5F0E6) to Color(0xFF1A140A)
        ThemePalette.OCEAN -> Color(0xFFECF3F5) to Color(0xFF0A171C)
        ThemePalette.TERRACOTTA -> Color(0xFFF7EFE9) to Color(0xFF1D120D)
        ThemePalette.MOSS -> Color(0xFFF1F2E7) to Color(0xFF12150B)
        ThemePalette.STEEL -> Color(0xFFEFF1F4) to Color(0xFF11151A)
    }

private fun ThemePalette.swatchBrush(): Brush {
    val (light, dark) = swatchBase
    return Brush.linearGradient(listOf(light, dark))
}

private fun ThemePalette.titleRu(): String = when (this) {
    ThemePalette.CLASSIC -> "Классическая"
    ThemePalette.FOREST -> "Хвойная"
    ThemePalette.PLUM -> "Сливовая"
    ThemePalette.SAND -> "Дюнная"
    ThemePalette.OCEAN -> "Морская"
    ThemePalette.TERRACOTTA -> "Терракотовая"
    ThemePalette.MOSS -> "Мховая"
    ThemePalette.STEEL -> "Стальная"
}

private fun ThemePalette.subtitleRu(): String = when (this) {
    ThemePalette.CLASSIC -> "Кобальт и амбер"
    ThemePalette.FOREST -> "Зелёная глубина"
    ThemePalette.PLUM -> "Лиловые оттенки"
    ThemePalette.SAND -> "Тёплый песок"
    ThemePalette.OCEAN -> "Морская сине-зелень"
    ThemePalette.TERRACOTTA -> "Обожжённая глина"
    ThemePalette.MOSS -> "Оливковая зелень"
    ThemePalette.STEEL -> "Серо-синий графит"
}
