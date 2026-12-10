package com.disisot.app.domain.practice

import com.disisot.app.domain.model.Landmark
import com.disisot.app.domain.model.Instructor
import com.disisot.app.domain.model.PoseFrame
import com.disisot.app.domain.model.PoseLandmark
import kotlin.math.exp
import kotlin.math.hypot

/**
 * Datos fijos del instructor para colocar su silueta: largo de torso típico (mediana) y posición
 * media de la cadera, en píxeles del video. Se calculan una vez por lección.
 */
class InstructorReference(
    val videoWidth: Int,
    val videoHeight: Int,
    val torsoPx: Float,
    val meanHipXPx: Float,
    val meanHipYPx: Float,
) {
    companion object {
        fun from(instructor: Instructor): InstructorReference {
            val w = instructor.video.width
            val h = instructor.video.height
            val torsos = instructor.frames.map { torsoLength(it.landmarks, w.toFloat(), h.toFloat()) }.sorted()
            val hips = instructor.frames.map { midHip(it.landmarks, w.toFloat(), h.toFloat()) }
            return InstructorReference(
                videoWidth = w,
                videoHeight = h,
                torsoPx = torsos[torsos.size / 2],
                meanHipXPx = hips.map { it.first }.average().toFloat(),
                meanHipYPx = hips.map { it.second }.average().toFloat(),
            )
        }
    }
}

/**
 * Coloca la pose del instructor sobre el cuerpo del usuario, en coordenadas de la imagen de la
 * cámara (sin espejar: se dibuja con el mismo espejo que el esqueleto del usuario).
 *
 * - **Escala**: largo de torso del usuario / del instructor, en píxeles reales. Así se respetan
 *   los ángulos aunque el video y la cámara tengan proporciones distintas.
 * - **Posición**: la cadera media del instructor va a la "posición de casa" del usuario (su
 *   cadera suavizada en ~1.5 s). Los pasos del instructor se ven como desplazamientos desde ahí.
 * - **Lados**: izquierda y derecha son anatómicas en ambos; no se invierte nada.
 *
 * Sin usuario visible, la silueta queda centrada con un tamaño típico, para indicar dónde pararse.
 */
class GhostAligner(
    private val reference: InstructorReference,
    private val homeTimeConstantMs: Float = 1_500f,
    private val sizeTimeConstantMs: Float = 800f,
    /** Tras este tiempo sin ver al usuario, la silueta vuelve al centro. */
    private val forgetAfterMs: Long = 3_000L,
) {
    private var homeX = Float.NaN
    private var homeY = Float.NaN
    private var torso = Float.NaN
    private var lastUpdateMs = -1L
    private var lastSeenMs = -1L
    private var imageWidth = 0
    private var imageHeight = 0

    /** Incorpora una pose detectada del usuario (suaviza posición y tamaño). */
    fun observe(user: DetectedPose, nowMs: Long) {
        val w = user.imageWidth.toFloat()
        val h = user.imageHeight.toFloat()
        if (!torsoVisible(user.landmarks)) return
        if (user.imageWidth != imageWidth || user.imageHeight != imageHeight) {
            // Cambió la orientación: empezar de cero en el nuevo espacio de imagen.
            homeX = Float.NaN
            imageWidth = user.imageWidth
            imageHeight = user.imageHeight
        }
        val (hipX, hipY) = midHip(user.landmarks, w, h)
        val userTorso = torsoLength(user.landmarks, w, h)
        if (homeX.isNaN() || lastSeenMs < 0 || nowMs - lastSeenMs > forgetAfterMs) {
            homeX = hipX
            homeY = hipY
            torso = userTorso
        } else {
            val dt = (nowMs - lastUpdateMs).coerceAtLeast(0L).toFloat()
            val aHome = 1f - exp(-dt / homeTimeConstantMs)
            val aSize = 1f - exp(-dt / sizeTimeConstantMs)
            homeX += (hipX - homeX) * aHome
            homeY += (hipY - homeY) * aHome
            torso += (userTorso - torso) * aSize
        }
        lastUpdateMs = nowMs
        lastSeenMs = nowMs
    }

    /** Pose del instructor colocada en una imagen de [width] × [height] px. */
    fun place(frame: PoseFrame, width: Int, height: Int, nowMs: Long): DetectedPose =
        placement(width, height, nowMs).place(frame, nowMs)

    /** Cómo se lleva ahora el video del instructor a una imagen de [width] × [height] px. */
    fun placement(width: Int, height: Int, nowMs: Long): GhostPlacement {
        val w = width.toFloat()
        val h = height.toFloat()
        val known = !homeX.isNaN() && width == imageWidth && height == imageHeight &&
            lastSeenMs >= 0 && nowMs - lastSeenMs <= forgetAfterMs
        val anchorX = if (known) homeX else w * 0.5f
        val anchorY = if (known) homeY else h * DEFAULT_HIP_Y
        val userTorso = if (known) torso else h * DEFAULT_TORSO
        return GhostPlacement(reference, width, height, anchorX, anchorY, scale = userTorso / reference.torsoPx)
    }

    private companion object {
        /**
         * Sin usuario: una persona a 2–3 m, con el cuerpo en ~65 % del alto y centrado; deja
         * margen arriba y abajo para indicar dónde pararse sin tocar los bordes.
         */
        const val DEFAULT_HIP_Y = 0.49f
        const val DEFAULT_TORSO = 0.19f
    }
}

/**
 * Escala y posición con que la silueta del instructor se pone sobre el usuario: un píxel del video
 * del instructor va a ([imageX], [imageY]) de la imagen de la cámara. La pose y la cuadrícula del
 * piso usan la misma, así el piso queda bajo los pies de la silueta.
 */
class GhostPlacement(
    private val reference: InstructorReference,
    val imageWidth: Int,
    val imageHeight: Int,
    private val anchorX: Float,
    private val anchorY: Float,
    private val scale: Float,
) {
    /** Píxel de la imagen de la cámara para el píxel [videoX] del video del instructor. */
    fun imageX(videoX: Float): Float = anchorX + (videoX - reference.meanHipXPx) * scale

    fun imageY(videoY: Float): Float = anchorY + (videoY - reference.meanHipYPx) * scale

    fun place(frame: PoseFrame, nowMs: Long): DetectedPose {
        val w = imageWidth.toFloat()
        val h = imageHeight.toFloat()
        val landmarks = frame.landmarks.map { l ->
            Landmark(
                x = imageX(l.x * reference.videoWidth) / w,
                y = imageY(l.y * reference.videoHeight) / h,
                z = l.z,
                visibility = l.visibility,
            )
        }
        return DetectedPose(landmarks, imageWidth, imageHeight, timestampMs = nowMs, inferenceMs = 0)
    }
}

private fun torsoVisible(l: List<Landmark>): Boolean =
    listOf(PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER, PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP)
        .all { l[it.ordinal].visibility >= 0.5f }

/** Distancia entre el punto medio de los hombros y el de las caderas, en píxeles. */
internal fun torsoLength(l: List<Landmark>, w: Float, h: Float): Float {
    val sx = (l[PoseLandmark.LEFT_SHOULDER.ordinal].x + l[PoseLandmark.RIGHT_SHOULDER.ordinal].x) / 2f * w
    val sy = (l[PoseLandmark.LEFT_SHOULDER.ordinal].y + l[PoseLandmark.RIGHT_SHOULDER.ordinal].y) / 2f * h
    val (hx, hy) = midHip(l, w, h)
    return hypot(sx - hx, sy - hy)
}

internal fun midHip(l: List<Landmark>, w: Float, h: Float): Pair<Float, Float> =
    (l[PoseLandmark.LEFT_HIP.ordinal].x + l[PoseLandmark.RIGHT_HIP.ordinal].x) / 2f * w to
        (l[PoseLandmark.LEFT_HIP.ordinal].y + l[PoseLandmark.RIGHT_HIP.ordinal].y) / 2f * h
