package com.disisot.app.ui.sound

import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.disisot.app.R
import com.disisot.app.audio.AudioOutput
import com.disisot.app.audio.OutputKind
import kotlin.math.roundToInt

/** Pasos del volumen: de 10 en 10 %. */
private const val VOLUME_STEPS = 9

/**
 * Deslizador de volumen de 0 a 100 %, de 10 en 10.
 *
 * Con el control remoto o el teclado: izquierda y derecha cambian el volumen; arriba y abajo
 * pasan al control de arriba o de abajo. (El deslizador de Material usa también arriba y abajo para
 * el volumen, y en la tele el foco quedaría atrapado.)
 */
@Composable
fun VolumeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SliderColors = SliderDefaults.colors(),
) {
    val focusManager = LocalFocusManager.current
    val description = stringResource(R.string.sound_volume_description, label)
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        steps = VOLUME_STEPS,
        enabled = enabled,
        colors = colors,
        modifier = modifier
            .semantics { contentDescription = description }
            .onPreviewKeyEvent { event ->
                val direction = when (event.key) {
                    Key.DirectionUp -> FocusDirection.Up
                    Key.DirectionDown -> FocusDirection.Down
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(direction)
                true
            },
    )
}

/** "80 %". */
@Composable
fun volumeText(volume: Float): String = stringResource(R.string.sound_percent, (volume * 100).roundToInt())

/** Nombre de una salida de audio: "Bocina del teléfono", "JBL Flip 5 · Bluetooth"… */
@Composable
fun outputLabel(output: AudioOutput): String {
    val kind = stringResource(
        when (output.kind) {
            OutputKind.PHONE_SPEAKER -> R.string.output_phone
            OutputKind.WIRED -> R.string.output_wired
            OutputKind.BLUETOOTH -> R.string.output_bluetooth
            OutputKind.HDMI -> R.string.output_hdmi
            OutputKind.USB -> R.string.output_usb
            OutputKind.OTHER -> R.string.output_other
        },
    )
    val name = output.name.trim()
    return if (output.kind == OutputKind.PHONE_SPEAKER || name.isEmpty()) kind else stringResource(R.string.output_named, name, kind)
}
