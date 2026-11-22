package com.fooddiary.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Рисованные знаки (одна толщина штриха на весь набор) — вне эмоций: их набор
 * закрыт и помечается эмодзи (`EmotionEmojis.kt`). Знак — геометрия, а не
 * «картинка»: солнце, облако с дождём, ветер, туман, грозовое облако, молния,
 * луна. Цвет задаёт вызывающий.
 */
enum class WeatherSign { Sun, Rain, Wind, Fog, Storm, Bolt, Moon }

/** Насколько больше знака нужно поле вокруг (для «ножки»-стебля у дождя и т.п.). */
private fun signStroke(sizePx: Float): Float = sizePx * 0.09f

@Suppress("UNUSED_PARAMETER")
fun drawWeatherSign(
    scope: DrawScope,
    sign: WeatherSign,
    cx: Float,
    cy: Float,
    r: Float,
    color: Color,
) {
    val stroke = Stroke(width = r * 0.16f, cap = StrokeCap.Round)
    when (sign) {
        WeatherSign.Sun -> {
            scope.drawCircle(color = color, radius = r * 0.42f, center = Offset(cx, cy), style = stroke)
            val rays = Path()
            for (i in 0 until 8) {
                val a = Math.PI / 4 * i
                val ca = cos(a).toFloat()
                val sa = sin(a).toFloat()
                rays.moveTo(cx + ca * r * 0.62f, cy + sa * r * 0.62f)
                rays.lineTo(cx + ca * r, cy + sa * r)
            }
            scope.drawPath(rays, color, style = stroke)
        }

        WeatherSign.Rain -> {
            drawCloud(scope, cx, cy - r * 0.25f, r, color, stroke)
            val drops = Path()
            for (i in -1..1) {
                val x = cx + i * r * 0.45f
                drops.moveTo(x, cy + r * 0.42f)
                drops.lineTo(x - r * 0.14f, cy + r * 0.82f)
            }
            scope.drawPath(drops, color, style = stroke)
        }

        WeatherSign.Wind -> {
            val gusts = Path()
            for (i in -1..1) {
                val y = cy + i * r * 0.5f
                val x0 = cx - r * (if (i == 0) 1f else 0.7f)
                val x1 = cx + r * (if (i == 0) 0.55f else 0.85f)
                gusts.moveTo(x0, y)
                gusts.quadraticTo(cx, y - r * 0.28f, x1, y)
                gusts.quadraticTo(cx + r * 1.05f, y + r * 0.1f, x1 + r * 0.12f, y - r * 0.18f)
            }
            scope.drawPath(gusts, color, style = stroke)
        }

        WeatherSign.Fog -> {
            val bars = Path()
            for (i in -1..1) {
                val y = cy + i * r * 0.5f
                val inset = if (i == 0) 0f else r * 0.35f
                bars.moveTo(cx - r + inset, y)
                bars.lineTo(cx + r - inset, y)
            }
            scope.drawPath(bars, color, style = stroke)
        }

        WeatherSign.Storm -> {
            drawCloud(scope, cx, cy - r * 0.3f, r * 0.9f, color, stroke)
            val bolt = Path()
            bolt.moveTo(cx + r * 0.08f, cy + r * 0.18f)
            bolt.lineTo(cx - r * 0.18f, cy + r * 0.62f)
            bolt.lineTo(cx + r * 0.06f, cy + r * 0.62f)
            bolt.lineTo(cx - r * 0.12f, cy + r * 1.02f)
            scope.drawPath(bolt, color, style = stroke)
        }

        WeatherSign.Bolt -> {
            val bolt = Path()
            bolt.moveTo(cx + r * 0.35f, cy - r)
            bolt.lineTo(cx - r * 0.45f, cy + r * 0.18f)
            bolt.lineTo(cx - r * 0.02f, cy + r * 0.18f)
            bolt.lineTo(cx - r * 0.35f, cy + r)
            bolt.lineTo(cx + r * 0.45f, cy - r * 0.18f)
            bolt.lineTo(cx + r * 0.02f, cy - r * 0.18f)
            bolt.close()
            scope.drawPath(bolt, color, style = stroke)
        }

        WeatherSign.Moon -> {
            // Полумесяц: дуга-«луна», намеченная двумя штрихами.
            val moon = Path()
            moon.addArc(
                oval = androidx.compose.ui.geometry.Rect(cx - r * 0.75f, cy - r * 0.75f, cx + r * 0.75f, cy + r * 0.75f),
                startAngleDegrees = 55f, sweepAngleDegrees = 250f,
            )
            scope.drawPath(moon, color, style = stroke)
            val cloud = Path()
            cloud.moveTo(cx - r, cy + r * 0.55f)
            cloud.quadraticTo(cx - r * 0.2f, cy + r * 0.15f, cx + r * 0.5f, cy + r * 0.5f)
            cloud.quadraticTo(cx + r * 0.95f, cy + r * 0.55f, cx + r, cy + r * 0.85f)
            scope.drawPath(cloud, color, style = stroke)
        }
    }
}

private fun drawCloud(scope: DrawScope, cx: Float, cy: Float, r: Float, color: Color, stroke: Stroke) {
    val cloud = Path()
    cloud.moveTo(cx - r * 0.95f, cy + r * 0.35f)
    cloud.arcTo(
        androidx.compose.ui.geometry.Rect(cx - r * 0.95f, cy - r * 0.6f, cx - r * 0.1f, cy + r * 0.35f),
        startAngleDegrees = 180f, sweepAngleDegrees = 200f, forceMoveTo = false,
    )
    cloud.cubicTo(
        cx - r * 0.7f, cy - r * 0.85f, cx + r * 0.15f, cy - r * 1.1f, cx + r * 0.35f, cy - r * 0.45f,
    )
    cloud.cubicTo(
        cx + r * 0.95f, cy - r * 0.55f, cx + r * 1.15f, cy + r * 0.2f, cx + r * 0.8f, cy + r * 0.35f,
    )
    cloud.lineTo(cx - r * 0.95f, cy + r * 0.35f)
    scope.drawPath(cloud, color, style = stroke)
    // нижняя кромка облака — базовая линия знака
    val base = Path().apply {
        moveTo(cx - r, cy + r * 0.35f)
        lineTo(cx + r * 0.9f, cy + r * 0.35f)
    }
    scope.drawPath(base, color, style = stroke)
}

/** Знак отдельным Composable (чипы, строки, заголовки). */
@Composable
fun WeatherIcon(
    sign: WeatherSign,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val pad = size.toPx() * 0.18f
        val r = (size.toPx() - pad * 2f) / 2f
        drawWeatherSign(this, sign, size.toPx() / 2f, size.toPx() / 2f, r, color)
    }
}
