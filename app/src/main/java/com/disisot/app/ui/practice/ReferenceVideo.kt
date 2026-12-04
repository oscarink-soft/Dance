package com.disisot.app.ui.practice

import android.content.Context
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.disisot.app.domain.practice.SessionSnapshot
import com.disisot.app.domain.practice.VideoSync
import kotlinx.coroutines.flow.StateFlow

/**
 * Video del instructor en un recuadro, sin sonido, siguiendo el reloj de la sesión: corre solo
 * mientras se baila, a la misma velocidad, y queda quieto en la pose donde se retoma.
 *
 * Usa TextureView (no SurfaceView) para que se dibuje encima de la cámara y se pueda espejar.
 * `PlayerSurface` está marcado como API inestable en Media3 1.11: al actualizar Media3 hay que
 * revisar si cambió su firma.
 */
@OptIn(UnstableApi::class)
@Composable
fun ReferenceVideo(
    uri: String,
    snapshots: StateFlow<SessionSnapshot?>,
    mirrored: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember(uri) { createPlayer(context, uri) }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(player, snapshots) {
        val sync = VideoSync()
        snapshots.collect { snapshot -> if (snapshot != null) player.follow(snapshot, sync) }
    }
    PlayerSurface(
        player = player,
        surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
        modifier = modifier.graphicsLayer { scaleX = if (mirrored) -1f else 1f },
    )
}

private fun createPlayer(context: Context, uri: String): ExoPlayer =
    ExoPlayer.Builder(context).build().apply {
        // Sin pista de audio: ni se decodifica.
        trackSelectionParameters = trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            .build()
        volume = 0f
        repeatMode = Player.REPEAT_MODE_ONE
        setMediaItem(MediaItem.fromUri(uri))
        prepare()
    }

private fun Player.follow(snapshot: SessionSnapshot, sync: VideoSync) {
    if (playbackState == Player.STATE_IDLE) return // error de reproducción: el recuadro queda quieto
    val command = sync.decide(
        phase = snapshot.phase,
        targetMs = snapshot.lessonTimeMs,
        speed = snapshot.speed,
        positionMs = currentPosition,
        durationMs = duration.takeIf { it != C.TIME_UNSET } ?: 0L,
        nowMs = SystemClock.uptimeMillis(),
    )
    command.seekToMs?.let(::seekTo)
    if (playbackParameters.speed != command.speed) setPlaybackSpeed(command.speed)
    if (playWhenReady != command.play) playWhenReady = command.play
}
