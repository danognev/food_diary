package com.fooddiary.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.navigation.compose.rememberNavController
import com.fooddiary.app.ui.theme.FoodDiaryTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Матрица «I/O & Edge Cases», строка EMPTY_DAY:
 * дата без записей → пусто-состояние с подсказкой на экране; FAB присутствует и активен.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DayScreenEmptyDayTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `empty day shows hint and enabled add FAB`() {
        compose.setContent {
            FoodDiaryTheme(dynamicColor = false) {
                val nav = rememberNavController()
                DayScreen(dayArg = todayEpochDay() - 10_000, nav = nav)
            }
        }
        compose.waitForIdle()

        val rootBounds = compose.onRoot().fetchSemanticsNode().boundsInWindow

        // Подсказка пусто-состояния присутствует и размещена в видимой области окна
        val hintBounds = compose
            .onNodeWithText("За этот день записей пока нет")
            .fetchSemanticsNode().boundsInWindow
        assertFalse("hint bounds empty", hintBounds.isEmpty)
        assertTrue(
            "hint outside root: $hintBounds / $rootBounds",
            rootBounds.contains(Offset(hintBounds.left + 1f, hintBounds.top + 1f)),
        )
        val tipBounds = compose
            .onNodeWithText("Нажмите круглую кнопку внизу, чтобы добавить первую запись.")
            .fetchSemanticsNode().boundsInWindow
        assertFalse("tip bounds empty", tipBounds.isEmpty)

        // FAB «Добавить запись»: ровно один, активен
        compose.onAllNodes(
            SemanticsMatcher("Добавить запись") { node ->
                node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }
                    ?.any { it == "Добавить запись" } == true
            },
        ).assertCountEquals(1)
        compose.onNodeWithContentDescription("Добавить запись").assertIsEnabled()
    }
}
