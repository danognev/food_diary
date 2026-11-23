package com.fooddiary.app

import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fooddiary.app.di.Graph
import com.fooddiary.app.ui.CalendarScreen
import com.fooddiary.app.ui.DayScreen
import com.fooddiary.app.ui.EditorScreen
import com.fooddiary.app.ui.Routes
import com.fooddiary.app.ui.SettingsScreen
import com.fooddiary.app.ui.todayEpochDay
import com.fooddiary.app.ui.theme.FoodDiaryTheme
import com.fooddiary.app.ui.theme.windowBackgroundArgb

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Фон окна до первого кадра Compose — цвет выбранной темы, а не
        // статичный «туман» из стилей: при запуске не должно быть цветовой вспышки.
        applyWindowBackground()
        // Контент тянется под системные панели: градиентные шапки доходят до края.
        enableEdgeToEdge()
        setContent {
            val settings = Graph.settings(this)
            val themeMode by settings.themeMode.collectAsState()
            val themePalette by settings.themePalette.collectAsState()
            FoodDiaryTheme(themeMode = themeMode, themePalette = themePalette) {
                FoodDiaryRoot()
            }
        }
    }

    /**
     * Цвет окна = фон темы (режим тёмности + акцент), разрешённый против
     * текущей системной темы. Меняется сразу при смене настройки (onCreate)
     * и при перевороте системной тёмности (onConfigurationChanged), поэтому
     * следующий кадр после composable-темы всегда совпадает с фоном окна.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyWindowBackground()
    }

    private fun applyWindowBackground() {
        val settings = Graph.settings(this)
        val systemDark =
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
        window.decorView.setBackgroundColor(
            windowBackgroundArgb(
                mode = settings.themeMode.value,
                palette = settings.themePalette.value,
                systemDark = systemDark,
            ),
        )
    }
}

@Composable
fun FoodDiaryRoot() {
    val nav = rememberNavController()
    val start = todayEpochDay()
    // Системный «без анимаций» (animator duration = 0) гасит переходы до мгновенных.
    val ctx = LocalContext.current
    val motion = remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0.001f
    }
    fun ms(base: Int) = if (motion) base else 0

    NavHost(
        navController = nav,
        // «Сегодня» без даты в маршруте: дату запуска сюда не пишем, иначе после
        // полуночи экран возвращал бы вчерашний день.
        startDestination = Routes.DAY_TODAY,
        enterTransition = { fadeIn(tween(ms(260))) },
        exitTransition = { fadeOut(tween(ms(180))) },
        popEnterTransition = { fadeIn(tween(ms(220))) },
        popExitTransition = { fadeOut(tween(ms(180))) },
    ) {
        composable(
            route = Routes.DAY,
            arguments = listOf(
                // -1 = «сегодня», день знает ViewModel; явная дата приезжает только с календаря.
                navArgument("day") { type = androidx.navigation.NavType.IntType; defaultValue = -1 },
            ),
        ) {
            DayScreen(dayArg = it.arguments!!.getInt("day"), nav)
        }
        composable(
            route = Routes.EDITOR,
            arguments = listOf(
                navArgument("entryId") { type = androidx.navigation.NavType.LongType; defaultValue = -1L },
                navArgument("day") { type = androidx.navigation.NavType.IntType; defaultValue = start },
            ),
            // Редактор «выезжает» справа и туда же уезжает — он над днём.
            enterTransition = {
                slideInHorizontally(tween(ms(320))) { it / 2 } + fadeIn(tween(ms(240)))
            },
            exitTransition = { fadeOut(tween(ms(160))) },
            popEnterTransition = { fadeIn(tween(ms(200))) },
            popExitTransition = {
                slideOutHorizontally(tween(ms(300))) { it / 2 } + fadeOut(tween(ms(220)))
            },
        ) {
            EditorScreen(
                entryId = it.arguments!!.getLong("entryId"),
                dayArg = it.arguments!!.getInt("day"),
                nav = nav,
            )
        }
        composable(
            route = Routes.CALENDAR,
            arguments = listOf(
                navArgument("anchor") { type = androidx.navigation.NavType.IntType; defaultValue = start },
            ),
            enterTransition = { scaleIn(tween(ms(260)), 0.96f) + fadeIn(tween(ms(220))) },
            popExitTransition = { scaleOut(tween(ms(220)), 0.96f) + fadeOut(tween(ms(180))) },
        ) {
            CalendarScreen(anchorArg = it.arguments!!.getInt("anchor"), nav)
        }
        composable(
            Routes.SETTINGS,
            enterTransition = { scaleIn(tween(ms(260)), 0.96f) + fadeIn(tween(ms(220))) },
            popExitTransition = { scaleOut(tween(ms(220)), 0.96f) + fadeOut(tween(ms(180))) },
        ) {
            SettingsScreen(nav)
        }
    }
}
