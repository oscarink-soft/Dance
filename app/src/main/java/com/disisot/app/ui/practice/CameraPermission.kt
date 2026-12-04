package com.disisot.app.ui.practice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

enum class CameraPermission {
    GRANTED,

    /** Aún se puede pedir con el diálogo del sistema. */
    CAN_REQUEST,

    /** El usuario lo negó y marcó no volver a preguntar: solo se activa desde Ajustes. */
    BLOCKED,
}

@Stable
class CameraPermissionState internal constructor(
    private val statusState: State<CameraPermission>,
    private val launch: () -> Unit,
    private val openSettings: () -> Unit,
) {
    val status: CameraPermission get() = statusState.value

    /** Muestra el diálogo del sistema. */
    fun request() = launch()

    /** Abre la ficha de la app en Ajustes (cuando el permiso quedó bloqueado). */
    fun openAppSettings() = openSettings()
}

/**
 * Estado del permiso de cámara. Se vuelve a comprobar al regresar a la app, por si el usuario lo
 * activó desde Ajustes.
 */
@Composable
fun rememberCameraPermissionState(): CameraPermissionState {
    val context = LocalContext.current
    val activity = LocalActivity.current
    // Se guarda para distinguir "nunca preguntado" de "bloqueado" (en ambos casos Android
    // responde que no hace falta explicar).
    var askedBefore by rememberSaveable { mutableStateOf(false) }

    fun current(): CameraPermission = when {
        context.hasCameraPermission() -> CameraPermission.GRANTED
        askedBefore && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA) -> CameraPermission.BLOCKED
        else -> CameraPermission.CAN_REQUEST
    }

    val status = remember { mutableStateOf(current()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        askedBefore = true
        status.value = current()
    }
    LifecycleResumeEffect(Unit) {
        status.value = current()
        onPauseOrDispose { }
    }
    return remember(launcher) {
        CameraPermissionState(
            statusState = status,
            launch = { launcher.launch(Manifest.permission.CAMERA) },
            openSettings = { context.openAppSettings() },
        )
    }
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent)
}
