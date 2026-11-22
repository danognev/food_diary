package com.fooddiary.app.ui

import com.fooddiary.app.data.EMOTION_SET
import com.fooddiary.app.ui.theme.EMOTION_EMOJIS
import com.fooddiary.app.ui.theme.EMOTION_SIGNS
import com.fooddiary.app.ui.theme.EmotionPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Внешний вид закрытого набора: у каждой эмоции есть свой цвет и свой
 * тематический символ, а порядок карточек соответствует лепесткам картинки.
 * Проверяется без Compose — карты собираются из списков, и тест следит, чтобы
 * они не разъехались.
 */
class EmotionLookTest {

    @Test
    fun `у каждой эмоции набора есть знак и цвет`() {
        assertEquals(EMOTION_SET.size, EMOTION_SIGNS.size)
        EMOTION_SET.forEach { label ->
            val look = EMOTION_SIGNS[label]
            check(look != null) { "Нет вида у эмоции «$label»" }
            // День и ночь не должны совпадать: на тёмной базе тон высветляется.
            check(look.day != look.night) { "Дневной и ночной тон «$label» совпали" }
        }
    }

    @Test
    fun `у каждой эмоции набора есть свой эмодзи`() {
        // Набор закрытый: символы покрывают его целиком, без дыр и лишнего.
        assertEquals(EMOTION_SET.toSet(), EMOTION_EMOJIS.keys)
        EMOTION_SET.forEach { label ->
            check(EMOTION_EMOJIS.getValue(label).isNotBlank()) { "Пустой эмодзи у «$label»" }
        }
        // Неизвестное название не остаётся без символа.
        assertEquals("🙂", EmotionPalette.emojiFor("восторг"))
    }

    @Test
    fun `лепестки идут кругом, состояния — в конце`() {
        // Первый лепесток (радость) одним цветом, последний лепесток (злость) — другим.
        assertNotEquals(
            EMOTION_SIGNS.getValue("радость").day,
            EMOTION_SIGNS.getValue("злость").day,
        )
        // Радостный лепесток держится тёплых тонов: «надежда» того же круга, что и «радость».
        assertTrue(
            EMOTION_SIGNS.getValue("радость").day.red >= EMOTION_SIGNS.getValue("радость").day.blue,
        )
        assertTrue(
            EMOTION_SIGNS.getValue("надежда").day.red >= EMOTION_SIGNS.getValue("надежда").day.blue,
        )
        // Состояния замыкают список: «скука» стоит после «злости».
        assertTrue(EMOTION_SET.indexOf("скука") > EMOTION_SET.indexOf("злость"))
    }
}
