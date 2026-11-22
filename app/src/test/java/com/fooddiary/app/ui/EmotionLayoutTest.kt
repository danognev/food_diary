package com.fooddiary.app.ui

import com.fooddiary.app.ui.components.PRESET_EMOTIONS
import com.fooddiary.app.ui.components.orderedEmotionLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Порядок карточек закрытого набора: сохранённый пользователем поверх порядка
 * по умолчанию. Чистая функция без Compose — проверяется как есть.
 */
class EmotionLayoutTest {

    private val default = PRESET_EMOTIONS

    @Test
    fun `без сохранения — порядок лепестков по умолчанию`() {
        assertEquals(default, orderedEmotionLabels())
    }

    @Test
    fun `сохранённый порядок переставляет карточки, остальное дописывается`() {
        val layout = listOf("гнев", "радость", "страх")
        val result = orderedEmotionLabels(layout = layout)
        assertEquals(layout + default.filter { it !in layout }, result)
        assertEquals(default.size, result.size)
    }

    @Test
    fun `названия из сохранённого порядка, которых нет в наборе, игнорируются`() {
        // «эйфория» — старая своя эмоция, «стресс» — снятый с набора пресет.
        val result = orderedEmotionLabels(layout = listOf("эйфория", "гнев", "стресс"))
        assertEquals(
            listOf("гнев") + default.filter { it != "гнев" },
            result,
        )
    }

    @Test
    fun `регистр сохранённого названия не важен`() {
        val result = orderedEmotionLabels(layout = listOf("ГНЕВ", "Радость"))
        assertEquals(
            listOf("гнев", "радость") + default.filter { it != "гнев" && it != "радость" },
            result,
        )
    }

    @Test
    fun `дубликаты в сохранённом порядке не удваивают карточку`() {
        val result = orderedEmotionLabels(layout = listOf("гнев", "ГНЕВ", "страх"))
        assertEquals(1, result.count { it == "гнев" })
        assertTrue(result.contains("страх"))
        assertEquals(default.size, result.size)
    }
}
