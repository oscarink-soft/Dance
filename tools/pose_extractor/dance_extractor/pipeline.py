"""El proceso completo: video del instructor -> lesson.json + video.mp4 de una vuelta."""
from __future__ import annotations

import importlib.util
import math
from dataclasses import dataclass, field
from pathlib import Path
from typing import Callable

import numpy as np

from . import video as videoio
from .cycle import (CycleQuality, CycleWindow, TempoCheck, Timing, assess_cycles, choose_cycle, close_loop,
                    cycle_windows, estimate_tempo, output_frame_count, output_rate, output_times_ms)
from .detect import MediaPipeDetector, PoseDetector, PoseTrack, detect_poses
from .footwork import FloorProposal, propose_floor
from .landmarks import BONES, FOOT_POINTS
from .lesson import DEFAULT_STEP_COUNTS, LessonMeta, build_lesson, validate_lesson, write_lesson
from .signal import fill_all, fill_gaps, smooth

REPO_ROOT = Path(__file__).resolve().parents[3]
DEFAULT_MODEL = REPO_ROOT / "app" / "src" / "main" / "assets" / "models" / "pose_landmarker_full.task"
DEFAULT_LESSONS = REPO_ROOT / "app" / "src" / "main" / "assets" / "lessons"

MAX_GAP_S = 0.25  # huecos sin persona más cortos que esto se rellenan
IMAGE_SIGMA = 1.0  # suavizado de los puntos de imagen, en cuadros (a 30 fps, ~33 ms)
WORLD_SIGMA = 1.5  # los puntos 3D tiemblan más
TEMPO_TOLERANCE = 0.03  # diferencia de bpm (relativa) que merece un aviso
PREVIEW_MIN_VISIBILITY = 0.5


class ExtractionError(RuntimeError):
    pass


@dataclass
class ExtractOptions:
    video: Path
    out_dir: Path
    meta: LessonMeta
    first_count_s: float
    mirrored: bool = False
    cycle: int | None = None  # None = automático; 1 = la vuelta que empieza en first_count_s
    step_counts: list[int] | None = None
    floor: str | dict = "auto"  # "auto", "off" o un floor escrito a mano
    fps: int = 30
    start_s: float = 0.0
    end_s: float | None = None
    model: Path = DEFAULT_MODEL
    preview: Path | None = None


@dataclass
class ExtractResult:
    lesson: dict
    lesson_path: Path
    video_path: Path
    track: PoseTrack
    qualities: list[CycleQuality]
    chosen: CycleQuality
    seam: float
    tempo: TempoCheck | None
    floor: FloorProposal | None
    warnings: list[str] = field(default_factory=list)


def clean_track(track: PoseTrack) -> tuple[np.ndarray, np.ndarray]:
    """Puntos de imagen y del mundo con los huecos cortos rellenos y suavizados."""
    max_gap = max(1, int(round(MAX_GAP_S * track.fps)))
    image = smooth(fill_gaps(track.image, max_gap), IMAGE_SIGMA)
    image[..., 3] = np.clip(image[..., 3], 0.0, 1.0)
    world = smooth(fill_gaps(track.world, max_gap), WORLD_SIGMA)
    return image, world


def _draw_preview(frame: np.ndarray, pose: np.ndarray, count: int, accent: bool, mirrored: bool) -> np.ndarray:
    import cv2

    out = np.array(frame, copy=True)
    height, width = out.shape[:2]
    stroke = max(2, int(round(min(width, height) / 160)))

    def point(index: int) -> tuple[int, int]:
        x = pose[index, 0]
        if mirrored:
            x = 1.0 - x
        return int(round(x * width)), int(round(pose[index, 1] * height))

    ink, brand, faint = (255, 255, 255), (240, 122, 30), (150, 150, 150)
    visible = pose[:, 3] >= PREVIEW_MIN_VISIBILITY
    # Los puntos que MediaPipe no ve (fuera de la imagen o tapados) los estima: van finos y grises.
    for a, b in sorted(BONES, key=lambda bone: visible[bone[0]] and visible[bone[1]]):
        if visible[a] and visible[b]:
            cv2.line(out, point(a), point(b), (0, 0, 0), stroke + 3, cv2.LINE_AA)
            cv2.line(out, point(a), point(b), brand, stroke, cv2.LINE_AA)
        else:
            cv2.line(out, point(a), point(b), faint, 1, cv2.LINE_AA)
    for index in range(11, 33):
        if visible[index]:
            cv2.circle(out, point(index), stroke + 1, ink, -1, cv2.LINE_AA)
    scale = min(width, height) / 140
    text = str(count)
    (text_width, _), _ = cv2.getTextSize(text, cv2.FONT_HERSHEY_DUPLEX, scale, 3)
    origin = (width - text_width - int(width * 0.05), int(height * 0.12))
    cv2.putText(out, text, origin, cv2.FONT_HERSHEY_DUPLEX, scale, (0, 0, 0), 9, cv2.LINE_AA)
    cv2.putText(out, text, origin, cv2.FONT_HERSHEY_DUPLEX, scale, brand if accent else ink, 3, cv2.LINE_AA)
    return out


def extract(
    options: ExtractOptions,
    detector: PoseDetector | None = None,
    log: Callable[[str], None] = print,
) -> ExtractResult:
    meta = options.meta
    timing = Timing(meta.bpm, meta.counts, options.first_count_s)
    if options.preview is not None and importlib.util.find_spec("cv2") is None:
        raise ExtractionError("la vista previa (--preview) necesita OpenCV, que se instala junto con mediapipe")
    info = videoio.probe(options.video)
    size = videoio.output_size(info.width, info.height)
    end_s = options.end_s if options.end_s is not None else info.duration_s
    duration = end_s - options.start_s if end_s > 0 else None
    if duration is not None and duration < timing.cycle_s:
        raise ExtractionError(f"el tramo del video dura {duration:.1f} s y una vuelta de la cuenta dura {timing.cycle_s:.1f} s")
    log(f"Video: {info.width}x{info.height}, {info.fps:.2f} fps, {info.duration_s:.1f} s -> se analiza a "
        f"{size[0]}x{size[1]}, {options.fps} fps")

    owns_detector = detector is None
    if detector is None:
        detector = MediaPipeDetector(options.model)
    expected = int(math.ceil((duration or info.duration_s) * options.fps)) or 1
    marks = {int(expected * p / 10) for p in range(1, 11)}

    def progress(done: int) -> None:
        if done in marks:
            log(f"  poses: {min(100, round(done * 100 / expected))}%")

    try:
        frames = videoio.read_frames(options.video, size, options.fps, options.start_s, duration)
        track = detect_poses(frames, detector, options.fps, options.start_s, flip=options.mirrored, progress=progress)
    finally:
        if owns_detector:
            detector.close()  # type: ignore[union-attr]
    detected = track.detected
    if not detected.any():
        raise ExtractionError("MediaPipe no encontró a ninguna persona en el video")
    image, world = clean_track(track)

    frames_per_cycle = output_frame_count(timing, options.fps)
    windows = cycle_windows(len(track), options.fps, options.start_s, timing, frames_per_cycle)
    if not any(window.number >= 0 for window in windows):
        raise ExtractionError(
            f"no cabe una vuelta completa ({timing.cycle_s:.2f} s más el 1 siguiente) a partir del 1 en "
            f"{options.first_count_s:.2f} s")
    qualities = assess_cycles(detected, image, windows, size)
    try:
        chosen = choose_cycle(qualities, options.cycle)
    except ValueError as error:
        raise ExtractionError(str(error)) from error
    window: CycleWindow = next(w for w in windows if w.number == chosen.number)

    warnings: list[str] = []
    if chosen.visibility < 0.5:
        warnings.append(
            f"en la vuelta elegida la cadera y las piernas casi no se ven (visibilidad {chosen.visibility:.2f}): "
            "MediaPipe las estima y la app compararía las piernas contra esa estimación")
    poses, filled = fill_all(image[list(window.indices)])
    if filled:
        warnings.append(f"en la vuelta elegida faltaba la persona en {filled} cuadro(s); se rellenaron")
    poses, seam = close_loop(poses, image[window.next_index])
    if math.isfinite(seam) and seam > 0.03:
        warnings.append(
            f"el final de la vuelta no empalma bien con el principio (salto de {seam * 100:.0f}% de la imagen); "
            "revisa --first-count y --bpm")

    proposal: FloorProposal | None = None
    floor: dict | None = None
    if options.floor == "auto":
        cycles = [q.number for q in qualities if q.number >= 0 and q.typical]
        heels_and_toes = [index for points in FOOT_POINTS.values() for index in points[1:]]
        feet_visibility = image[:, heels_and_toes, 3].mean(axis=1)
        proposal = propose_floor(world, options.fps, options.start_s, timing, cycles, feet_visibility)
        floor = proposal.floor
        warnings += [f"vista superior: {w}" for w in proposal.warnings]
    elif isinstance(options.floor, dict):
        floor = options.floor

    if options.step_counts is not None:
        step_counts = sorted(set(options.step_counts))
    else:
        # Un floor escrito a mano puede venir mal: la validación de abajo explica qué le falta.
        steps = floor.get("steps") if isinstance(floor, dict) else None
        counts = sorted({s["count"] for s in steps if isinstance(s, dict) and isinstance(s.get("count"), int)}) \
            if isinstance(steps, list) else []
        step_counts = counts or list(DEFAULT_STEP_COUNTS)

    tempo = estimate_tempo(image, size, options.fps, timing)
    if tempo is not None and tempo.correlation >= 0.5 and abs(tempo.bpm - meta.bpm) / meta.bpm > TEMPO_TOLERANCE:
        warnings.append(
            f"el movimiento se repite como a {tempo.bpm:.0f} bpm y se indicó --bpm {meta.bpm}; revisa el bpm")
    elif tempo is not None and tempo.correlation < 0.3:
        warnings.append("el movimiento no se repite con claridad de una vuelta a otra")

    source = {
        "kind": "mediapipe",
        "tool": "tools/pose_extractor/extract_lesson.py",
        "model": options.model.stem,
        "cycleStartMs": int(round(chosen.start_s * 1000)),
    }
    lesson = build_lesson(
        meta=meta, poses=poses, times_ms=output_times_ms(timing, frames_per_cycle), video_file="video.mp4",
        video_size=size, mirrored=options.mirrored, fps=options.fps, step_counts=step_counts, floor=floor,
        source=source,
    )
    errors = validate_lesson(lesson)
    if errors:
        raise ExtractionError("la lección no pasaría la validación de la app:\n  " + "\n  ".join(errors))

    video_path = options.out_dir / "video.mp4"
    lesson_path = options.out_dir / "lesson.json"
    log(f"Recortando la vuelta {chosen.number + 1} ({chosen.start_s:.2f} s) en {video_path}")
    rate = output_rate(timing, frames_per_cycle)
    writer = videoio.VideoWriter(video_path, size, rate)
    preview = videoio.VideoWriter(options.preview, size, rate) if options.preview else None
    try:
        frames = videoio.read_frames(options.video, size, options.fps, options.start_s, duration)
        for position, frame in videoio.pick_frames(frames, list(window.indices)):
            writer.write(frame)
            if preview is not None:
                count = int(position * meta.counts // frames_per_cycle) + 1
                preview.write(_draw_preview(frame, poses[position], count, count in step_counts, options.mirrored))
    finally:
        writer.close()
        if preview is not None:
            preview.close()
    if writer.frames != frames_per_cycle:
        raise ExtractionError(f"se escribieron {writer.frames} cuadros de video y la lección tiene {frames_per_cycle}")
    write_lesson(lesson, lesson_path)
    return ExtractResult(lesson, lesson_path, video_path, track, qualities, chosen, seam, tempo, proposal, warnings)
