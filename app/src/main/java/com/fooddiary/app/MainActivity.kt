package com.fooddiary.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fooddiary.app.ui.CalendarScreen
import com.fooddiary.app.ui.DayScreen
import com.fooddiary.app.ui.EditorScreen
import com.fooddiary.app.ui.Routes
import com.fooddiary.app.ui.todayEpochDay
import com.fooddiary.app.ui.theme.FoodDiaryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FoodDiaryTheme {
                FoodDiaryRoot()
            }
        }
    }
}

@androidx.compose.runtime.Composable
fun FoodDiaryRoot() {
    val nav = rememberNavController()
    val start = todayEpochDay()
    NavHost(navController = nav, startDestination = Routes.day(start)) {
        composable(
            route = Routes.DAY,
            arguments = listOf(
                navArgument("day") { type = androidx.navigation.NavType.IntType; defaultValue = start },
            ),
        ) {
            DayScreen(dayArg = it.arguments!!.getInt("day"), nav)
        }
        composable(
            route = Routes.EDITOR,
            arguments = listOf(
                navArgument("entryId") { type = androidx.navigation.NavType.IntType; defaultValue = -1 },
                navArgument("day") { type = androidx.navigation.NavType.IntType; defaultValue = start },
            ),
        ) {
            EditorScreen(
                entryId = it.arguments!!.getInt("entryId").toLong(),
                dayArg = it.arguments!!.getInt("day"),
                nav = nav,
            )
        }
        composable(
            route = Routes.CALENDAR,
            arguments = listOf(
                navArgument("anchor") { type = androidx.navigation.NavType.IntType; defaultValue = start },
            ),
        ) {
            CalendarScreen(anchorArg = it.arguments!!.getInt("anchor"), nav)
        }
    }
}
