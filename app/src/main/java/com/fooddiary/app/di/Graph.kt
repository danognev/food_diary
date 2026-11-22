package com.fooddiary.app.di

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import com.fooddiary.app.data.AppDb
import com.fooddiary.app.data.Repository
import com.fooddiary.app.data.PhotoStore
import com.fooddiary.app.data.PhotoCache
import com.fooddiary.app.data.SettingsStore

/** Минимальный контейнер зависимостей приложения (без стороннего DI). */
object Graph {
    private var repository: Repository? = null
    private var settings: SettingsStore? = null
    private var photoCache: PhotoCache? = null

    @Synchronized
    fun repository(context: Context): Repository {
        return repository ?: Repository(AppDb.get(context), PhotoStore(context)).also { repository = it }
    }

    /** Временные снимки черновика — один экземпляр на процесс. */
    @Synchronized
    fun photoCache(context: Context): PhotoCache {
        return photoCache ?: PhotoCache(context).also { photoCache = it }
    }

    @Synchronized
    fun settings(context: Context): SettingsStore {
        return settings ?: SettingsStore(context).also { settings = it }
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
