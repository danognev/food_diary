package com.fooddiary.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Закрытая грамматика эмоций: каждая эмоция — свой тематический символ
 * (эмодзи из `EmotionEmojis.kt`) и свой цвет (тон подписи — в `EmotionSigns.kt`).
 * Названия набора живут в `data/EmotionSet.kt`, их цвет — в [EMOTION_SIGNS].
 * Символ никогда не заменяет слово: название эмоции печатается текстом.
 *
 * Погоды в эмоциях больше нет: прежние знаки-«явления» остались только как
 * геометрия единственного знака вне эмоций (пустой день), см. `WeatherSigns.kt`.
 *
 * Набор закрыт, поэтому вид эмоции всегда один и тот же — в карточках
 * редактора, в строках дня и в PDF.
 */
data class EmotionLook(val day: Color, val night: Color)

/** Цвет эмоции. Ключи — названия набора (нижний регистр). */
object EmotionPalette {

    private val presets: Map<String, EmotionLook> = EMOTION_SIGNS

    /**
     * Цвет эмоции. Неизвестное название (например, оставшееся в старой записи)
     * получает тон детерминированно из набора — набор закрытый, своих эмоций
     * больше не добавляют.
     */
    fun lookFor(label: String): EmotionLook {
        val key = label.trim().lowercase()
        presets[key]?.let { return it }
        val look = EMOTION_CYCLE.let { cycle -> cycle[((key.hashCode() % cycle.size) + cycle.size) % cycle.size] }
        return look
    }

    /**
     * Тематический символ эмоции вместо прежнего «погодного» знака — рисуется
     * текстом (эмодзи), а не Canvas'ом. Знаки задаёт `EmotionEmojis.kt`; набор
     * закрыт, поэтому неизвестное название получает нейтральный символ.
     */
    fun emojiFor(label: String): String {
        val key = label.trim().lowercase()
        return EMOTION_EMOJIS[key] ?: NEUTRAL_EMOJI
    }

    /**
     * Подпись эмоции: символ + название. Название всегда печатается — символ
     * только помогает различать карточки, но не заменяет слово.
     */
    fun captionFor(label: String): String = "${emojiFor(label)} $label"

    /** Цвет эмоции в текущей теме. */
    @Composable
    fun colorFor(label: String): Color {
        val look = lookFor(label)
        return if (LocalThemeDark.current) look.night else look.day
    }

    /** Цвет эмоции без CompositionLocal — для мест вне дерева (экспорт, превью). */
    fun colorFor(label: String, dark: Boolean): Color {
        val look = lookFor(label)
        return if (dark) look.night else look.day
    }
}
