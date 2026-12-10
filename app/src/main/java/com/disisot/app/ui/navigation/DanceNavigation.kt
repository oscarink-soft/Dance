package com.disisot.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.disisot.app.ui.lessondetail.LessonDetailRoute
import com.disisot.app.ui.lessons.LessonListRoute
import com.disisot.app.ui.practice.PracticeRoute
import com.disisot.app.ui.settings.SettingsRoute
import com.disisot.app.ui.sound.SoundSyncRoute
import kotlinx.serialization.Serializable

/** Destinos de la app. Se serializan para sobrevivir a cambios de configuración y a la muerte del proceso. */
@Serializable
data object LessonsKey : NavKey

@Serializable
data class LessonDetailKey(val lessonId: String) : NavKey

@Serializable
data class PracticeKey(val lessonId: String) : NavKey

@Serializable
data object SettingsKey : NavKey

@Serializable
data object SoundSyncKey : NavKey

@Composable
fun DanceNavDisplay() {
    val backStack = rememberNavBackStack(LessonsKey)
    val pop: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

    NavDisplay(
        backStack = backStack,
        onBack = pop,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<LessonsKey> {
                LessonListRoute(
                    onOpenLesson = { id -> backStack.add(LessonDetailKey(id)) },
                    onOpenSettings = { backStack.add(SettingsKey) },
                )
            }
            entry<LessonDetailKey> { key ->
                LessonDetailRoute(
                    lessonId = key.lessonId,
                    onBack = pop,
                    onPractice = { id -> backStack.add(PracticeKey(id)) },
                )
            }
            entry<PracticeKey> { key ->
                PracticeRoute(
                    lessonId = key.lessonId,
                    onBack = pop,
                    onOpenSoundSync = { backStack.add(SoundSyncKey) },
                )
            }
            entry<SettingsKey> {
                SettingsRoute(onBack = pop, onOpenSoundSync = { backStack.add(SoundSyncKey) })
            }
            entry<SoundSyncKey> {
                SoundSyncRoute(onBack = pop)
            }
        },
    )
}
