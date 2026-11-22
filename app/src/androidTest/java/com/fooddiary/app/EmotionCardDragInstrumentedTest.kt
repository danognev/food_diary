package com.fooddiary.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * Перетаскивание карточек эмоций в живом приложении: карандаш -> режим
 * перестановки -> долгий захват и жест на чужое место. Проверяет то, за чем
 * человек и идёт в этот режим: тащимая карточка висит над сеткой с ореолом
 * (узел `emotion-dragging` под пальцем), а сосед ещё ДО отпускания въезжает на
 * её прежнее место. Порядок проверяем координатами, а не строкой: offset у
 * карточек, и он в `boundsInRoot` виден.
 *
 * Жест — тот, что реально доходит на эмуляторе: down, реальный порог долгого
 * нажатия через waitUntil (advanceEventTime его не переносит), потом шаги
 * moveTo с advanceEventTime, и только затем up.
 */
@RunWith(AndroidJUnit4::class)
class EmotionCardDragInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val joy
        get() = composeRule.onNode(hasTestTag("emotion-card-радость"))

    private val sparkle
        get() = composeRule.onNode(hasTestTag("emotion-card-вдохновение"))

    private fun near(a: Offset, b: Offset, tol: Float) =
        abs(a.x - b.x) < tol && abs(a.y - b.y) < tol

    @Test
    fun draggingCardLiftsAndPushesNeighbour() {
        composeRule.onNode(hasContentDescription("Добавить запись")).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Новая запись")).assertIsDisplayed()

        composeRule.onNode(hasContentDescription("Изменить порядок карточек")).performClick()
        composeRule.waitForIdle()
        composeRule
            .onNode(hasText("Удерживайте карточку и перетащите, чтобы изменить порядок."))
            .assertIsDisplayed()
        joy.assertIsDisplayed()

        val joyBefore = joy.fetchSemanticsNode().boundsInRoot
        val sparkleBefore = sparkle.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "до жеста «вдохновение» должно быть НЕ на месте «радости»: $joyBefore / $sparkleBefore",
            !near(joyBefore.center, sparkleBefore.center, 40f),
        )

        // Вводим палец в ЦЕНТР карточки (координаты внутри узла) и ведём
        // относительными шагами: delta между центрами карточек — это то же
        // расстояние в любой системе координат.
        val start = joyBefore.center
        val delta = Offset(
            sparkleBefore.center.x - joyBefore.center.x,
            sparkleBefore.center.y - joyBefore.center.y,
        )

        joy.performTouchInput { down(Offset(joyBefore.width / 2f, joyBefore.height / 2f)) }
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodes(hasTestTag("emotion-dragging")).fetchSemanticsNodes().isNotEmpty()
        }

        joy.performTouchInput {
            val steps = 24
            for (i in 1..steps) {
                moveBy(Offset(delta.x / steps, delta.y / steps))
                advanceEventTime(40)
            }
        }
        composeRule.waitForIdle()

        // Ореол: тащимая висит над сеткой ровно там, где палец.
        val halo = composeRule.onNode(hasTestTag("emotion-dragging")).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "тащимая не поехала за пальцем: ореол=$halo, ждали около ${sparkleBefore.center}",
            near(halo.center, sparkleBefore.center, 80f),
        )
        // Вытеснение: сосед уже занял прежнее место тащимой — до отпускания.
        val sparkleMid = sparkle.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "сосед не въехал в освободившееся место: вдохновение=$sparkleMid, ждали ${joyBefore.center}",
            near(sparkleMid.center, joyBefore.center, 80f),
        )

        joy.performTouchInput { up() }
        composeRule.waitForIdle()

        val joyAfter = joy.fetchSemanticsNode().boundsInRoot
        val sparkleAfter = sparkle.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "после отпускания порядок не поменялся: радость=$joyAfter вдохновение=$sparkleAfter",
            near(sparkleAfter.center, joyBefore.center, 80f) &&
                near(joyAfter.center, sparkleBefore.center, 80f),
        )
        assertTrue(
            "после отпускания тащимая осталась висеть над сеткой",
            composeRule.onAllNodes(hasTestTag("emotion-dragging")).fetchSemanticsNodes().isEmpty(),
        )
    }
}
