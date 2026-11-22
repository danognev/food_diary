package com.fooddiary.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Закрытый набор эмоций: проверка того, что миграция 3→4 и сохранение записи
 * считают «своим» названием. Набор — источник правды и для интерфейса, поэтому
 * тест следит за его целостностью.
 */
class EmotionPruneTest {

    @Test
    fun `названия вне набора уходят, остальные остаются`() {
        val kept = pruneEmotionLabels(
            listOf(" Тревога ", "эйфория", "", "стресс", "уверенность"),
        )
        // «Стресс» в новом наборе нет, «эйфория» — старая своя эмоция.
        // Написание оставшееся не перебивает: пользователь видел его именно таким.
        assertEquals(listOf("Тревога", "уверенность"), kept)
    }

    @Test
    fun `пустая строка эмоций остаётся пустой`() {
        assertEquals(emptyList<String>(), pruneEmotionLabels(listOf(" , ", "")))
    }

    @Test
    fun `в наборе восемь лепестков по шесть названий`() {
        assertEquals(48, EMOTION_SET.size)
        assertEquals(48, EMOTION_LABELS.size)
        assertTrue(EMOTION_SET.none { it != it.lowercase() })
    }

    @Test
    fun `все названия набора проходят через собственную проверку`() {
        assertEquals(EMOTION_LABELS, pruneEmotionLabels(EMOTION_SET).toSet())
    }
}
