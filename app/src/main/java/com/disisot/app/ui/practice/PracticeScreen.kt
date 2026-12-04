package com.disisot.app.ui.practice

import android.util.Log
import android.view.Surface
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.disisot.app.R
import com.disisot.app.camera.FrontCamera
import com.disisot.app.domain.practice.DetectedPose
import com.disisot.app.domain.practice.FramingStatus
import com.disisot.app.domain.practice.InferenceDelegate
import com.disisot.app.domain.practice.PoseModel
import com.disisot.app.ui.components.BackTextButton
import com.disisot.app.ui.components.Kicker
import com.disisot.app.ui.components.PrimaryButton
import com.disisot.app.ui.components.isWideLayout
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Spacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Modo espejo. Siempre en tema oscuro: la cámara ocupa toda la pantalla. */
@Composable
fun PracticeRoute(lessonId: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    DanceTheme(darkTheme = true) {
        val permission = rememberCameraPermissionState()
        if (permission.status == CameraPermission.GRANTED) {
            PracticeCameraRoute(lessonId, onBack, modifier)
        } else {
            CameraPermissionScreen(
                blocked = permission.status == CameraPermission.BLOCKED,
                onAllow = permission::request,
                onOpenSettings = permission::openAppSettings,
                onBack = onBack,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun PracticeCameraRoute(lessonId: String, onBack: () -> Unit, modifier: Modifier) {
    val viewModel: PracticeViewModel = viewModel(
        factory = PracticeViewModel.factory(lessonId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pose = viewModel.pose.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val camera = remember { FrontCamera(context) }
    var mirrored by remember { mutableStateOf(true) }

    LaunchedEffect(camera, lifecycleOwner) {
        try {
            camera.bind(lifecycleOwner, view.display?.rotation ?: Surface.ROTATION_0, viewModel)
            mirrored = camera.isFront
            viewModel.onCameraRunning()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DanceCamera", "No se pudo abrir la cámara", e)
            viewModel.onCameraUnavailable()
        }
    }
    DisposableEffect(camera) { onDispose { camera.shutdown() } }
    DisplayRotationEffect(camera::setDisplayRotation)
    PracticeWindowEffect()
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(TICK_MS)
                viewModel.tick()
            }
        }
    }

    val surfaceRequest by camera.surfaceRequest.collectAsStateWithLifecycle()
    PracticeContent(
        state = state,
        pose = { pose.value },
        mirrored = mirrored,
        onBack = onBack,
        onToggleHud = viewModel::toggleHud,
        onSelectModel = viewModel::selectModel,
        onSelectDelegate = viewModel::selectDelegate,
        onViewportChanged = viewModel::onViewportChanged,
        modifier = modifier,
        camera = {
            surfaceRequest?.let { request ->
                CameraXViewfinder(
                    surfaceRequest = request,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        },
    )
}

private const val TICK_MS = 500L

/**
 * Pantalla del modo espejo sin estado: la cámara llega como [camera] (en las pruebas, un fondo
 * simulado) y el esqueleto se dibuja encima con el mismo recorte que la vista previa.
 */
@Composable
fun PracticeContent(
    state: PracticeUiState,
    pose: () -> DetectedPose?,
    mirrored: Boolean,
    onBack: () -> Unit,
    onToggleHud: () -> Unit,
    onSelectModel: (PoseModel) -> Unit,
    onSelectDelegate: (InferenceDelegate) -> Unit,
    onViewportChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    camera: @Composable () -> Unit,
) {
    if (state.camera == CameraStatus.UNAVAILABLE) {
        MessageScreen(
            kicker = null,
            title = stringResource(R.string.camera_unavailable_title),
            body = stringResource(R.string.camera_unavailable_body),
            onBack = onBack,
            modifier = modifier,
        )
        return
    }
    val colors = DanceTheme.colors
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        val compactHud = maxWidth < 600.dp
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { onViewportChanged(it.width.toFloat(), it.height.toFloat()) },
        ) {
            camera()
            SkeletonOverlay(
                pose = pose,
                color = MaterialTheme.colorScheme.primary,
                outline = colors.overlayOutline,
                mirrored = mirrored,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Barra superior sobre un degradado, para leerla sobre cualquier fondo.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = Spacing.sm, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xl),
        ) {
            BackTextButton(stringResource(R.string.action_back), onBack)
            Text(
                text = state.lessonTitle?.resolve().orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = Spacing.md),
            )
            val toggleDescription = stringResource(R.string.hud_toggle_description)
            TextButton(
                onClick = onToggleHud,
                contentPadding = PaddingValues(horizontal = Spacing.md),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = toggleDescription },
            ) {
                Text(
                    text = stringResource(R.string.hud_toggle),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (state.hudVisible) colors.brandText else MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        if (state.hudVisible) {
            PerformanceHud(
                stats = state.stats,
                autoModel = state.autoModel,
                onSelectModel = onSelectModel,
                onSelectDelegate = onSelectDelegate,
                compact = compactHud,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End))
                    .padding(top = 64.dp, end = Spacing.lg),
            )
        }

        FramingBanner(
            state = state,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
        )
    }
}

/** Aviso de encuadre, grande para leerlo a 2–3 metros o en el televisor. */
@Composable
private fun FramingBanner(state: PracticeUiState, modifier: Modifier = Modifier) {
    val colors = DanceTheme.colors
    val (title, body, accent) = when {
        state.detector == DetectorStatus.FAILED ->
            Triple(stringResource(R.string.practice_detector_failed), null, colors.feedbackOff)
        state.camera == CameraStatus.STARTING || state.detector == DetectorStatus.LOADING ->
            Triple(stringResource(R.string.practice_preparing), null, colors.muted)
        else -> when (state.framing) {
            FramingStatus.NO_PERSON -> Triple(stringResource(R.string.framing_no_person_title), stringResource(R.string.framing_no_person_body), colors.feedbackOff)
            FramingStatus.MOVE_BACK -> Triple(stringResource(R.string.framing_move_back_title), stringResource(R.string.framing_move_back_body), colors.feedbackClose)
            FramingStatus.MOVE_TO_CENTER -> Triple(stringResource(R.string.framing_move_to_center_title), stringResource(R.string.framing_move_to_center_body), colors.feedbackClose)
            FramingStatus.MOVE_CLOSER -> Triple(stringResource(R.string.framing_move_closer_title), stringResource(R.string.framing_move_closer_body), colors.feedbackClose)
            FramingStatus.OK -> Triple(stringResource(R.string.framing_ok_title), stringResource(R.string.framing_ok_body), colors.feedbackGood)
        }
    }
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.huge, bottom = Spacing.xl),
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .height(IntrinsicSize.Min)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Box(
                Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(accent, RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.width(Spacing.lg))
            Column {
                Text(text = title, style = MaterialTheme.typography.headlineLarge, color = Color.White)
                if (body != null) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(text = body, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.82f))
                }
            }
        }
    }
}

/** Pide el permiso explicando antes para qué se usa la cámara. */
@Composable
fun CameraPermissionScreen(
    blocked: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MessageScreen(
        kicker = stringResource(R.string.camera_permission_kicker),
        title = stringResource(R.string.camera_permission_title),
        body = stringResource(if (blocked) R.string.camera_permission_denied_body else R.string.camera_permission_body),
        onBack = onBack,
        modifier = modifier,
        action = if (blocked) stringResource(R.string.camera_permission_open_settings) else stringResource(R.string.camera_permission_allow),
        onAction = if (blocked) onOpenSettings else onAllow,
    )
}

@Composable
private fun MessageScreen(
    kicker: String?,
    title: String,
    body: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val margin = if (isWideLayout()) Spacing.screenWide else Spacing.screen
        Column(Modifier.padding(horizontal = margin - Spacing.sm)) {
            BackTextButton(stringResource(R.string.action_back), onBack, Modifier.padding(top = Spacing.sm))
            Column(
                Modifier
                    .padding(horizontal = Spacing.sm)
                    .padding(top = Spacing.xxl)
                    .widthIn(max = 560.dp),
            ) {
                if (kicker != null) {
                    Kicker(kicker)
                    Spacer(Modifier.height(Spacing.md))
                }
                Text(text = title, style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(Spacing.lg))
                Text(text = body, style = MaterialTheme.typography.bodyLarge, color = DanceTheme.colors.muted)
                if (action != null) {
                    Spacer(Modifier.height(Spacing.xxl))
                    PrimaryButton(text = action, onClick = onAction, modifier = Modifier.widthIn(max = 360.dp))
                }
            }
        }
    }
}
