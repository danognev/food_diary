package com.fooddiary.app.di

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import com.fooddiary.app.data.AppDb
import com.fooddiary.app.data.Repository

/** Минимальный контейнер зависимостей приложения (без стороннего DI). */
object Graph {
    private var repository: Repository? = null

    @Synchronized
    fun repository(context: Context): Repository {
        return repository ?: Repository(AppDb.get(context)).also { repository = it }
    }
}

/**
 * Создаёт ViewModel, привязанную к текущему владельцу (обычно экрану навигации).
 * Опциональный ключ позволяет держать отдельные экземпляры для разных параметров маршрута.
 */
@Composable
inline fun <reified V : ViewModel> localViewModel(
    key: String? = null,
    crossinline builder: (Application) -> V,
): V {
    val context = LocalContext.current
    return androidx.lifecycle.viewmodel.compose.viewModel(key = key) {
        builder(context.applicationContext as Application)
    }
}
