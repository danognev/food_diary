package com.fooddiary.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.fooddiary.app.data.EMOTION_SET

/**
 * Тон подписи каждой эмоции закрытого набора (названия — в `data/EmotionSet.kt`,
 * там источник правды для данных; здесь только то, как эмоция выглядит).
 *
 * Эмоции идут тем же порядком, что и лепестки на картинке: от кончика к
 * середине, по кругу (радость → принятие → страх → изумление → печаль →
 * презрение → злость), замыкают набор спокойные состояния. Поэтому список
 * карточек в редакторе идёт тем же кругом, что и рисунок, а цвета соседних
 * карточек меняются так же плавно, как на картинке.
 *
 * Тон [EmotionLook.day] — цвет подписи лепестка, [EmotionLook.night] — тот же
 * тон, высветленный под ночную тему. В карточках редактора этим цветом печатают
 * название; в строках дня и в экспорте цвет несёт только подпись.
 *
 * Соответствие «название → лепесток» задано по позициям: имена и порядок
 * проверяет тест [com.fooddiary.app.ui.EmotionLookTest], поэтому набор и
 * картинки не разъезжаются.
 */
private fun look(day: Int, night: Int) =
    EmotionLook(Color(0xFF000000L or day.toLong()), Color(0xFF000000L or night.toLong()))

/** Тон подписи каждой эмоции набора, по порядку [EMOTION_SET]. */
private val EMOTION_LOOKS: List<EmotionLook> = listOf(
    // — радость —
    look(0xC77E12, 0xE8A13C),
    look(0xD28F22, 0xEFBA5F),
    look(0xDCA433, 0xF5CC68),
    look(0xC08E1F, 0xE9BE55),
    look(0xA87A18, 0xDCAC48),
    look(0xC59A24, 0xECBF5E),

    // — принятие —
    look(0xB8A31C, 0xDFCC5B),
    look(0xA9AC22, 0xD4D662),
    look(0x9BB026, 0xCADF66),
    look(0x8DA61F, 0xC4CF5F),
    look(0x9E9B1E, 0xCBC45A),
    look(0xAF9420, 0xD8C25C),

    // — страх —
    look(0x4F9431, 0x8CC767),
    look(0x1F6E6E, 0x6FC2BE),
    look(0x3C8A44, 0x82C079),
    look(0x2E8250, 0x77BC86),
    look(0x236F52, 0x6BB08E),
    look(0x2C8F86, 0x74C6BD),

    // — изумление —
    look(0x3F89BA, 0x84BCE2),
    look(0x3B93B8, 0x82C6E2),
    look(0x3393A8, 0x7AC9DA),
    look(0x4790A6, 0x8AC0D2),
    look(0x3E7FAC, 0x86B4D6),
    look(0x5A85A0, 0x9AB8CC),

    // — печаль —
    look(0x2F6BAE, 0x86B2E0),
    look(0x2F5485, 0x8FB4E2),
    look(0x35578F, 0x8FA6CC),
    look(0x3D5A96, 0x96AEDA),
    look(0x46618F, 0x9CADD2),
    look(0x5B6BAE, 0xA6B2DE),

    // — презрение —
    look(0x6F63A8, 0xB3A9DE),
    look(0x6B5E9E, 0xB0A4D8),
    look(0x7C6AA4, 0xBCA9D8),
    look(0x94679C, 0xCEA3CA),
    look(0xA65F92, 0xD89BC4),
    look(0x8A6296, 0xC69CC8),

    // — злость —
    look(0xB3261E, 0xF0796F),
    look(0xC1691F, 0xEAA05A),
    look(0xB5471E, 0xE2805B),
    look(0xC96A2B, 0xEE9F66),
    look(0xBB5A22, 0xE69450),
    look(0xA8391D, 0xDA7055),

    // — состояние —
    look(0x5E8A86, 0x9DC2BE),
    look(0x478C5F, 0x8AC796),
    look(0x3F8C62, 0x85C79E),
    look(0x54608F, 0xA3AEDC),
    look(0x5E7186, 0x9DB0C4),
    look(0x6B7B8E, 0xA9B8C8),
)

/**
 * Тон каждой эмоции. Пустая карта (если размеров не совпало) означала бы «цвета
 * нет у всех», поэтому тест сверяет размеры списков.
 */
val EMOTION_SIGNS: Map<String, EmotionLook> =
    if (EMOTION_LOOKS.size != EMOTION_SET.size) {
        emptyMap()
    } else {
        EMOTION_SET.mapIndexed { index, label -> label to EMOTION_LOOKS[index] }.toMap()
    }

/**
 * Тоны-опора по одному на каждый круг лепестка. Нужен только названиям, которые
 * не входят в набор: такие строки остаются в записях, сохранённых до этого
 * набора, и цвет они получают детерминированно из этого круга.
 */
internal val EMOTION_CYCLE: List<EmotionLook> = listOf(
    EMOTION_LOOKS[0],  // радость
    EMOTION_LOOKS[6],  // принятие
    EMOTION_LOOKS[12], // страх
    EMOTION_LOOKS[18], // изумление
    EMOTION_LOOKS[24], // печаль
    EMOTION_LOOKS[30], // презрение
    EMOTION_LOOKS[36], // злость
    EMOTION_LOOKS[42], // состояние
)
