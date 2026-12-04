package com.disisot.app.ui.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.disisot.app.R
import com.disisot.app.domain.practice.InferenceDelegate
import com.disisot.app.domain.practice.PerformanceStats
import com.disisot.app.domain.practice.PoseModel
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Sizes
import com.disisot.app.ui.theme.Spacing

/**
 * Panel de rendimiento (Fase 2): cuadros por segundo de la cámara y de MediaPipe, tiempo de
 * inferencia, modelo y acelerador. Permite cambiar el modelo a mano.
 */
@Composable
fun PerformanceHud(
    stats: PerformanceStats,
    autoModel: Boolean,
    onSelectModel: (PoseModel) -> Unit,
    onSelectDelegate: (InferenceDelegate) -> Unit,
    modifier: Modifier = Modifier,
    /** En teléfonos en vertical el cuerpo llena la imagen: panel más angosto y letra menor. */
    compact: Boolean = false,
) {
    val base = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
    val tabular = base.copy(fontFeatureSettings = "tnum")
    Column(
        modifier = modifier
            .widthIn(min = if (compact) 180.dp else 220.dp, max = if (compact) 210.dp else 300.dp)
            .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(12.dp))
            .padding(horizontal = if (compact) Spacing.md else Spacing.lg, vertical = if (compact) Spacing.sm else Spacing.md),
    ) {
        Text(
            text = stringResource(R.string.hud_title).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = DanceTheme.colors.brandText,
        )
        Spacer(Modifier.height(if (compact) Spacing.xs else Spacing.sm))
        HudRow(stringResource(R.string.hud_sensor), stringResource(R.string.hud_fps_value, stats.sensorFps), tabular)
        HudRow(stringResource(R.string.hud_camera), stringResource(R.string.hud_fps_value, stats.cameraFps), tabular)
        HudRow(stringResource(R.string.hud_prep), stringResource(R.string.hud_ms_value, stats.prepMs), tabular)
        HudRow(
            stringResource(R.string.hud_image),
            if (stats.imageWidth > 0) stringResource(R.string.hud_image_value, stats.imageWidth, stats.imageHeight) else stringResource(R.string.hud_none),
            tabular,
        )
        HudRow(stringResource(R.string.hud_pose), stringResource(R.string.hud_fps_value, stats.poseFps), tabular)
        HudRow(stringResource(R.string.hud_inference), stringResource(R.string.hud_ms_value, stats.inferenceMs), tabular)

        OptionRow(stringResource(R.string.hud_accelerator), tabular) {
            HudOption(stringResource(R.string.hud_delegate_gpu), stats.delegate == InferenceDelegate.GPU) { onSelectDelegate(InferenceDelegate.GPU) }
            HudOption(stringResource(R.string.hud_delegate_cpu), stats.delegate == InferenceDelegate.CPU) { onSelectDelegate(InferenceDelegate.CPU) }
        }
        OptionRow(stringResource(R.string.hud_model), tabular) {
            HudOption(stringResource(R.string.hud_model_full), stats.model == PoseModel.FULL) { onSelectModel(PoseModel.FULL) }
            HudOption(stringResource(R.string.hud_model_lite), stats.model == PoseModel.LITE) { onSelectModel(PoseModel.LITE) }
        }
        val note = when {
            stats.autoFallback -> stringResource(R.string.hud_auto_fallback)
            !autoModel -> stringResource(R.string.hud_manual)
            else -> null
        }
        if (note != null) {
            Text(text = note, style = MaterialTheme.typography.bodySmall, color = DanceTheme.colors.muted)
        }
    }
}

@Composable
private fun HudRow(label: String, value: String, style: androidx.compose.ui.text.TextStyle) {
    Row(Modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(text = label, style = style, color = DanceTheme.colors.muted, modifier = Modifier.weight(1f))
        Text(text = value, style = style, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun OptionRow(label: String, style: androidx.compose.ui.text.TextStyle, options: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, style = style, color = DanceTheme.colors.muted, modifier = Modifier.weight(1f))
        options()
    }
}

@Composable
private fun HudOption(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = Spacing.sm),
        modifier = Modifier
            .heightIn(min = Sizes.touchTarget)
            .width(56.dp)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) DanceTheme.colors.brandText else DanceTheme.colors.muted,
            textDecoration = if (selected) TextDecoration.Underline else null,
        )
    }
}
