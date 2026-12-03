package com.disisot.app.ui.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.disisot.app.R
import com.disisot.app.ui.components.BackTextButton
import com.disisot.app.ui.components.Kicker
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Spacing

/**
 * Pantalla de práctica en modo espejo. En la Fase 1 solo existe la ruta;
 * la cámara frontal y la detección de pose llegan en la Fase 2.
 */
@Composable
fun PracticeScreen(lessonId: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    // Fondo oscuro siempre: aquí irá la imagen de la cámara.
    DanceTheme(darkTheme = true) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = Spacing.screen - Spacing.sm),
        ) {
            BackTextButton(stringResource(R.string.action_back), onBack)
            Column(Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xxl)) {
                Kicker(lessonId)
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = stringResource(R.string.practice_title),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    text = stringResource(R.string.practice_placeholder),
                    style = MaterialTheme.typography.bodyLarge,
                    color = DanceTheme.colors.muted,
                    modifier = Modifier.widthIn(max = 520.dp),
                )
            }
        }
    }
}

