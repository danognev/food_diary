package com.fooddiary.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.fooddiary.app.ui.components.EmotionCards
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Drag реальных карточек, жест точно как в рабочем StructureDragTest/
 * MiniDragTest: down(c) → waitUntil(dragging) → moveTo(advanceEventTime) → up.
 * Единственное отличие от клона — сам Composable EmotionCards.
 */
class RealEmotionCardsDragTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun dragRealGrid() {
        var changes = 0
        rule.setContent {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                EmotionCards(
                    selected = emptySet(),
                    editMode = true,
                    onToggle = {},
                    onLayoutChange = { changes++ },
                )
            }
        }
        rule.waitForIdle()
        val joy = rule.onNode(hasTestTag("emotion-card-радость"))
        val b = joy.fetchSemanticsNode().boundsInRoot
        val sparkle0 = rule.onNode(hasTestTag("emotion-card-вдохновение"))
            .fetchSemanticsNode().boundsInRoot
        val c = Offset(b.left + b.width * 0.25f, b.top + b.height * 0.25f)

        // Как в StructureDragTest: down, ждём реальный порог долгого нажатия,
        // потом тащим.
        joy.performTouchInput { down(c) }
        rule.waitUntil(3_000) {
            rule.onAllNodes(hasTestTag("emotion-dragging")).fetchSemanticsNodes().isNotEmpty()
        }

        joy.performTouchInput {
            for (i in 1..24) {
                moveTo(Offset(c.x + (sparkle0.center.x - c.x) * i / 24f, c.y))
                advanceEventTime(40)
            }
        }
        rule.waitForIdle()
        joy.performTouchInput { up() }
        rule.waitForIdle()

        val sparkle = rule.onNode(hasTestTag("emotion-card-вдохновение"))
            .fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertNotEquals("drag не двигал порядок: changes=0", 0, changes)
        assertTrue(
            "после drag'а «вдохновение» должно встать левее «радость»: вдох=$sparkle",
            sparkle.center.x < b.center.x + 60f,
        )
    }
}
