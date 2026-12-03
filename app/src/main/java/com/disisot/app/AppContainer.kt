package com.disisot.app

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.disisot.app.data.lesson.AndroidAssetSource
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.data.lesson.LessonRepository
import com.disisot.app.data.settings.DataStoreThemePreferences
import com.disisot.app.data.settings.ThemePreferences

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** Inyección de dependencias manual: un solo lugar donde se crean los repositorios. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val lessonRepository: LessonRepository by lazy {
        AssetLessonRepository(AndroidAssetSource(appContext.assets))
    }

    val themePreferences: ThemePreferences by lazy {
        DataStoreThemePreferences(appContext.settingsDataStore)
    }
}
