package com.disisot.app.ui.practice

import android.util.Log
import android.view.Surface
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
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
import com.disisot.app.domain.practice.SessionPhase
import com.disisot.app.domain.practice.allowsDancing
import com.disisot.app.domain.scoring.SegmentMatches
import com.disisot.app.ui.components.BackTextButton
import com.disisot.app.domain.practice.GhostPlacement
import com.disisot.app.ui.components.FloorMap
import com.disisot.app.ui.components.FloorMapDefaults
import com.disisot.app.ui.components.Kicker
import com.disisot.app.ui.components.PrimaryButton
import com.disisot.app.ui.components.isWideLayout
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Spacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Modo espejo. Siempre en tema oscuro: la cámara ocupa toda la pantalla. */
@Composable
fun PracticeRoute(lessonId: String, onBack: () -> Unit, modifier: Modifier = Modifier, onOpenSoundSync: () -> Unit = {}) {
    DanceTheme(darkTheme = true) {
        val permission = rememberCameraPermissionState()
        if (permission.status == CameraPermission.GRANTED) {
            PracticeCameraRoute(lessonId, onBack, onOpenSoundSync, modifier)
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
private fun PracticeCameraRoute(lessonId: String, onBack: () -> Unit, onOpenSoundSync: () -> Unit, modifier: Modifier) {
    val viewModel: PracticeViewModel = viewModel(
        factory = PracticeViewModel.factory(lessonId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pose = viewModel.pose.collectAsStateWithLifecycle()
    val ghost = viewModel.ghost.collectAsStateWithLifecycle()
    val ghostPlacement = viewModel.ghostPlacement.collectAsStateWithLifecycle()
    val feedback = viewModel.feedback.collectAsStateWithLifecycle()
    val floorBeat = viewModel.floorBeat.collectAsStateWithLifecycle()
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
            viewModel.onStart()
            launch {
                while (true) {
                    delay(TICK_MS)
                    viewModel.tick()
                }
            }
            // La cuenta, el audio y la silueta avanzan con cada cuadro de pantalla.
            try {
                while (true) withFrameMillis { viewModel.onDisplayFrame() }
            } finally {
                viewModel.onStop()
            }
        }
    }

    val actions = remember(viewModel, onBack, onOpenSoundSync) {
        PracticeActions(
            onBack = onBack,
            onToggleHud = viewModel::toggleHud,
            onSelectModel = viewModel::selectModel,
            onSelectDelegate = viewModel::selectDelegate,
            onViewportChanged = viewModel::onViewportChanged,
            onTogglePause = viewModel::togglePause,
            onSelectSpeed = viewModel::selectSpeed,
            onToggleLoop = viewModel::toggleLoop,
            onToggleVideo = viewModel::toggleVideo,
            onToggleFloor = viewModel::toggleFloor,
            onRestart = viewModel::restart,
            onToggleSound = viewModel::toggleSoundPanel,
            sound = SoundPanelActions(
                onMusic = viewModel::setMusic,
                onVoice = viewModel::setVoice,
                onMusicVolume = viewModel::setMusicVolume,
                onVoiceVolume = viewModel::setVoiceVolume,
                onChangeFinished = viewModel::onSoundChangeFinished,
                onOpenSync = onOpenSoundSync,
            ),
        )
    }
    val surfaceRequest by camera.surfaceRequest.collectAsStateWithLifecycle()
    PracticeContent(
        state = state,
        pose = { pose.value },
        ghost = { ghost.value },
        ghostPlacement = { ghostPlacement.value },
        feedback = { feedback.value },
        floorBeat = { floorBeat.value },
        mirrored = mirrored,
        actions = actions,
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
        referenceVideo = { videoModifier ->
            state.video?.let { video ->
                ReferenceVideo(
                    uri = video.uri,
                    snapshots = viewModel.snapshot,
                    mirrored = mirrored && !video.sourceMirrored,
                    modifier = videoModifier,
                )
            }
        },
    )
}

private const val TICK_MS = 500L

/** Tiempo sin tocar la pantalla tras el que se ocultan los controles mientras bailas. */
const val CONTROLS_TIMEOUT_MS = 4_000L

/** Acciones de la pantalla de práctica, agrupadas para no pasar diez funciones sueltas. */
@Immutable
class PracticeActions(
    val onBack: () -> Unit = {},
    val onToggleHud: () -> Unit = {},
    val onSelectModel: (PoseModel) -> Unit = {},
    val onSelectDelegate: (InferenceDelegate) -> Unit = {},
    val onViewportChanged: (Float, Float) -> Unit = { _, _ -> },
    val onTogglePause: () -> Unit = {},
    val onSelectSpeed: (Float) -> Unit = {},
    val onToggleLoop: () -> Unit = {},
    val onToggleVideo: () -> Unit = {},
    val onToggleFloor: () -> Unit = {},
    val onRestart: () -> Unit = {},
    val onToggleSound: () -> Unit = {},
    val sound: SoundPanelActions = SoundPanelActions(),
)

/**
 * Pantalla del modo espejo sin estado: la cámara llega como [camera] y el video como
 * [referenceVideo] (en las pruebas, sustitutos dibujados). Encima, con el mismo recorte que la
 * vista previa: la silueta del instructor y luego el esqueleto del usuario.
 *
 * Mientras bailas, los controles se ocultan tras [controlsTimeoutMs] para dejar ver los pies;
 * tocar la pantalla los muestra. null = no se ocultan.
 *
 * [floorBeat]: tiempo de la vista superior (ver [com.disisot.app.domain.floor.footworkBeat]); se
 * lee al dibujar, en cada cuadro.
 */
@Composable
fun PracticeContent(
    state: PracticeUiState,
    pose: () -> DetectedPose?,
    ghost: () -> DetectedPose?,
    mirrored: Boolean,
    actions: PracticeActions,
    modifier: Modifier = Modifier,
    feedback: () -> SegmentMatches? = { null },
    floorBeat: () -> Double = { -1.0 },
    ghostPlacement: () -> GhostPlacement? = { null },
    controlsTimeoutMs: Long? = CONTROLS_TIMEOUT_MS,
    camera: @Composable () -> Unit,
    referenceVideo: @Composable (Modifier) -> Unit,
) {
    if (state.camera == CameraStatus.UNAVAILABLE) {
        MessageScreen(
            kicker = null,
            title = stringResource(R.string.camera_unavailable_title),
            body = stringResource(R.string.camera_unavailable_body),
            onBack = actions.onBack,
            modifier = modifier,
        )
        return
    }
    val colors = DanceTheme.colors
    val session = state.session
    val running = session.phase == SessionPhase.COUNT_IN || session.phase == SessionPhase.DANCING
    var interactions by remember { mutableIntStateOf(0) }
    var controlsHidden by remember { mutableStateOf(false) }
    LaunchedEffect(running, interactions, controlsTimeoutMs) {
        controlsHidden = false
        if (running && controlsTimeoutMs != null) {
            delay(controlsTimeoutMs)
            controlsHidden = true
        }
    }
    val touched: () -> Unit = { interactions++ }
    val showControlsLabel = stringResource(R.string.controls_show_description)

    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        val wide = maxWidth > maxHeight
        val large = maxWidth >= 840.dp || (wide && maxHeight >= 500.dp)
        val compactHud = maxWidth < 600.dp
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { actions.onViewportChanged(it.width.toFloat(), it.height.toFloat()) }
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = showControlsLabel,
                    onClick = touched,
                ),
        ) {
            camera()
            val floor = state.floor
            if (floor != null && state.floorVisible) {
                FloorGridOverlay(
                    floor = floor,
                    placement = ghostPlacement,
                    mirrored = mirrored,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            GhostOverlay(
                ghost = ghost,
                color = colors.ghost,
                mirrored = mirrored,
                modifier = Modifier.fillMaxSize(),
            )
            SkeletonOverlay(
                pose = pose,
                color = MaterialTheme.colorScheme.primary,
                outline = colors.overlayOutline,
                mirrored = mirrored,
                feedback = feedback,
                modifier = Modifier.fillMaxSize(),
            )
            // Al terminar, la cámara pasa a segundo plano para que el puntaje se lea completo.
            if (state.session.phase == SessionPhase.FINISHED) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
            }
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
            BackTextButton(stringResource(R.string.action_back), actions.onBack)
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
                onClick = actions.onToggleHud,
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

        // Video del instructor arriba a la derecha (del lado contrario al panel de rendimiento).
        val video = state.video
        if (video != null && state.videoVisible) {
            val shape = RoundedCornerShape(12.dp)
            val videoDescription = stringResource(R.string.video_box_description)
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End))
                    .padding(top = 64.dp, end = Spacing.lg)
                    .then(
                        if (wide) Modifier.height(maxHeight * 0.4f) else Modifier.width(minOf(maxWidth * 0.26f, 160.dp)),
                    )
                    .aspectRatio(video.aspectRatio)
                    .clip(shape)
                    .background(Color.Black, shape)
                    .border(1.dp, Color.White.copy(alpha = 0.3f), shape)
                    .semantics { contentDescription = videoDescription },
            ) {
                referenceVideo(Modifier.fillMaxSize())
            }
        }

        // Pasos vistos desde arriba, arriba a la izquierda (enfrente del video). El panel de
        // rendimiento usa el mismo lugar: mientras está abierto, el recuadro se oculta. Sin
        // instructor (solo pasos) es la guía principal y se ve más grande.
        val footwork = state.footwork
        val floorShown = footwork != null && state.floorVisible && !state.hudVisible
        val floorSize = when {
            // Sin tapar la cuenta de abajo ni la cabeza de quien baila más de lo necesario.
            state.stepsOnly && wide -> minOf(maxHeight * 0.5f, 320.dp)
            state.stepsOnly -> minOf(maxWidth * 0.46f, 240.dp)
            wide -> minOf(maxHeight * 0.4f, 240.dp)
            else -> minOf(maxWidth * 0.34f, 180.dp)
        }
        if (floorShown && footwork != null) {
            val shape = RoundedCornerShape(12.dp)
            val floorDescriptionText = stringResource(R.string.floor_box_description)
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                    .padding(top = 64.dp, start = Spacing.lg)
                    .size(floorSize)
                    .clip(shape)
                    .background(Color.Black.copy(alpha = 0.55f), shape)
                    .border(1.dp, Color.White.copy(alpha = 0.3f), shape)
                    .semantics { contentDescription = floorDescriptionText },
            ) {
                FloorMap(
                    footwork = footwork,
                    beat = floorBeat,
                    colors = FloorMapDefaults.onCamera(),
                    large = large,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (state.lowLight && !running && !state.hudVisible) {
            LowLightHint(
                Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                    .padding(top = if (floorShown) 64.dp + floorSize + Spacing.sm else 64.dp, start = Spacing.lg)
                    .widthIn(max = minOf(maxWidth * 0.6f, 380.dp)),
            )
        }

        if (state.hudVisible) {
            PerformanceHud(
                stats = state.stats,
                autoModel = state.autoModel,
                onSelectModel = actions.onSelectModel,
                onSelectDelegate = actions.onSelectDelegate,
                compact = compactHud,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                    .padding(top = 64.dp, start = Spacing.lg),
            )
        }

        BottomPanel(
            state = state,
            showControls = !controlsHidden,
            large = large,
            wide = wide,
            short = maxHeight < 500.dp,
            actions = actions,
            onTouched = touched,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
        )
    }
}

/**
 * Parte de abajo según el momento: avisos de encuadre mientras espera, la cuenta mientras baila,
 * la pausa, el final; y debajo los controles.
 */
@Composable
private fun BottomPanel(
    state: PracticeUiState,
    showControls: Boolean,
    large: Boolean,
    wide: Boolean,
    short: Boolean,
    actions: PracticeActions,
    onTouched: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DanceTheme.colors
    val session = state.session
    val horizontal = if (large) Spacing.screenWide else Spacing.screen
    val blocked = state.lessonFailed || state.detector == DetectorStatus.FAILED
    val controlsShown = showControls && !blocked && session.phase != SessionPhase.FINISHED
    // En una pantalla baja (teléfono acostado) no caben la cuenta, el panel Sonido y los controles:
    // mientras se ajusta el sonido se oculta la cuenta (la voz sigue contando).
    val statusShown = !(short && controlsShown && state.soundPanelVisible)
    Column(
        modifier
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = horizontal, end = horizontal, top = Spacing.huge, bottom = if (large) Spacing.xl else Spacing.lg),
    ) {
        if (statusShown) when {
            state.lessonFailed -> StatusBanner(
                title = stringResource(R.string.detail_error),
                body = stringResource(R.string.lesson_failed_body),
                accent = colors.feedbackOff,
            )
            state.detector == DetectorStatus.FAILED -> StatusBanner(
                title = stringResource(R.string.practice_detector_failed),
                body = null,
                accent = colors.feedbackOff,
            )
            session.phase == SessionPhase.FINISHED -> FinishedPanel(
                session = session,
                large = large,
                scored = !state.stepsOnly,
                onAgain = actions.onRestart,
                onBack = actions.onBack,
            )
            session.phase == SessionPhase.COUNT_IN || session.phase == SessionPhase.DANCING -> CountDisplay(
                session = session,
                countsPerCycle = state.countsPerCycle,
                stepCounts = state.stepCounts,
                warning = if (state.framing.allowsDancing()) null else framingTitle(state.framing),
                large = large,
                wide = wide,
            )
            session.phase == SessionPhase.PAUSED -> PausedPanel(session)
            state.camera == CameraStatus.STARTING || state.detector == DetectorStatus.LOADING -> StatusBanner(
                title = stringResource(R.string.practice_preparing),
                body = null,
                accent = colors.muted,
            )
            else -> WaitingBanner(state.framing, interrupted = session.interrupted)
        }
        if (controlsShown) {
            if (state.soundPanelVisible) {
                if (statusShown) Spacer(Modifier.height(if (large) Spacing.xl else Spacing.lg))
                val sound = actions.sound
                SoundPanel(
                    sound = state.sound,
                    large = large,
                    // Cada cambio reinicia la espera para ocultar los controles.
                    actions = SoundPanelActions(
                        onMusic = { onTouched(); sound.onMusic(it) },
                        onVoice = { onTouched(); sound.onVoice(it) },
                        onMusicVolume = { onTouched(); sound.onMusicVolume(it) },
                        onVoiceVolume = { onTouched(); sound.onVoiceVolume(it) },
                        onChangeFinished = sound.onChangeFinished,
                        onOpenSync = sound.onOpenSync,
                    ),
                    sideBySide = wide,
                )
            }
            Spacer(Modifier.height(if (large) Spacing.xl else Spacing.lg))
            PracticeControls(
                session = session,
                videoAvailable = state.video != null,
                videoVisible = state.videoVisible,
                onTogglePause = { onTouched(); actions.onTogglePause() },
                onSelectSpeed = { onTouched(); actions.onSelectSpeed(it) },
                onToggleLoop = { onTouched(); actions.onToggleLoop() },
                onToggleVideo = { onTouched(); actions.onToggleVideo() },
                floorAvailable = state.footwork != null,
                floorVisible = state.floorVisible,
                onToggleFloor = { onTouched(); actions.onToggleFloor() },
                soundPanelVisible = state.soundPanelVisible,
                onToggleSound = { onTouched(); actions.onToggleSound() },
                large = large,
            )
        }
    }
}

/** Antes de empezar (o tras salir del cuadro): qué falta para que arranque la cuenta. */
@Composable
private fun WaitingBanner(framing: FramingStatus, interrupted: Boolean) {
    val colors = DanceTheme.colors
    val accent = when (framing) {
        FramingStatus.OK -> colors.feedbackGood
        FramingStatus.NO_PERSON -> colors.feedbackOff
        else -> colors.feedbackClose
    }
    val title = when {
        framing == FramingStatus.OK -> stringResource(R.string.framing_ok_title)
        interrupted -> stringResource(R.string.session_resume_title)
        else -> framingTitle(framing)
    }
    val body = when {
        framing == FramingStatus.OK && interrupted -> stringResource(R.string.session_resume_ready_body)
        framing == FramingStatus.OK -> stringResource(R.string.session_ready_body)
        else -> framingBody(framing)
    }
    StatusBanner(title = title, body = body, accent = accent)
}

@Composable
private fun framingTitle(framing: FramingStatus): String = stringResource(
    when (framing) {
        FramingStatus.NO_PERSON -> R.string.framing_no_person_title
        FramingStatus.MOVE_BACK -> R.string.framing_move_back_title
        FramingStatus.MOVE_TO_CENTER -> R.string.framing_move_to_center_title
        FramingStatus.MOVE_CLOSER -> R.string.framing_move_closer_title
        FramingStatus.OK -> R.string.framing_ok_title
    },
)

@Composable
private fun framingBody(framing: FramingStatus): String = stringResource(
    when (framing) {
        FramingStatus.NO_PERSON -> R.string.framing_no_person_body
        FramingStatus.MOVE_BACK -> R.string.framing_move_back_body
        FramingStatus.MOVE_TO_CENTER -> R.string.framing_move_to_center_body
        FramingStatus.MOVE_CLOSER -> R.string.framing_move_closer_body
        FramingStatus.OK -> R.string.framing_ok_body
    },
)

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
