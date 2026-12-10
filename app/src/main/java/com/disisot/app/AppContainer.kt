package com.disisot.app

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.disisot.app.audio.CalibrationSound
import com.disisot.app.audio.PracticeAudio
import com.disisot.app.audio.StreamCalibrationSound
import com.disisot.app.audio.StreamPracticeAudio
import com.disisot.app.data.lesson.AndroidAssetSource
import com.disisot.app.data.lesson.AssetLessonRepository
import com.disisot.app.data.lesson.LessonRepository
import com.disisot.app.data.settings.DataStoreSoundPreferences
import com.disisot.app.data.settings.DataStoreThemePreferences
import com.disisot.app.data.settings.SoundPreferences
import com.disisot.app.data.settings.ThemePreferences
import com.disisot.app.pose.MediaPipePoseDetector
import com.disisot.app.pose.PoseDetector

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

    val soundPreferences: SoundPreferences by lazy {
        DataStoreSoundPreferences(appContext.settingsDataStore)
    }

    /** Un detector nuevo por sesión de práctica: carga el modelo y libera la GPU al cerrarse. */
    fun createPoseDetector(): PoseDetector = MediaPipePoseDetector(appContext)

    /** Música y cuenta de una práctica. Se libera al cerrar la práctica. */
    fun createPracticeAudio(): PracticeAudio = StreamPracticeAudio(appContext)

    fun createCalibrationSound(): CalibrationSound = StreamCalibrationSound(appContext)
}
