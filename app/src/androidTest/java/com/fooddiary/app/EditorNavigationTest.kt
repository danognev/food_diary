package com.fooddiary.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Навигационные тесты редактора записи: FAB открывает «Новую запись»,
 * стрелка «Назад» возвращает на главный экран. Данные не сохраняем — только UI.
 */
@RunWith(AndroidJUnit4::class)
class EditorNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun fabOpensNewEntryEditor() {
        composeRule.onNode(hasContentDescription("Добавить запись")).performClick()
        composeRule.waitForIdle()

        composeRule.onNode(hasText("Новая запись")).assertIsDisplayed()
        // Автосохранение: отдельной кнопки нет — есть «Назад и сохранить».
        composeRule.onNode(hasContentDescription("Назад и сохранить")).assertIsDisplayed()
    }

    @Test
    fun backFromEditorReturnsToDayScreen() {
        composeRule.onNode(hasContentDescription("Добавить запись")).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Новая запись")).assertIsDisplayed()

        composeRule.onNode(hasContentDescription("Назад и сохранить")).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasContentDescription("Добавить запись")).assertIsDisplayed()
    }
}
