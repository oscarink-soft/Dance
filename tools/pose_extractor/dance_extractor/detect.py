"""Detección de poses con MediaPipe Pose Landmarker en modo VIDEO (el mismo modelo que la app)."""
from __future__ import annotations

import contextlib
import os
import sys
import tempfile
from dataclasses import dataclass
from pathlib import Path
from typing import Callable, Iterable, Iterator, Protocol

import numpy as np

from .landmarks import LANDMARK_COUNT


@dataclass
class PoseTrack:
    """Poses de cada cuadro del video, a [fps] constantes desde [start_s].

    image: (cuadros, 33, 4) con x, y normalizados a la imagen, z relativa y visibilidad.
    world: (cuadros, 33, 3) en metros, con origen entre las caderas (x a la derecha de la
        imagen, y hacia abajo, z hacia el fondo).
    Un cuadro sin persona detectada queda en NaN.
    """

    image: np.ndarray
    world: np.ndarray
    fps: int
    start_s: float

    def __len__(self) -> int:
        return self.image.shape[0]

    @property
    def detected(self) -> np.ndarray:
        return ~np.isnan(self.image[:, 0, 0])

    def time_of(self, index: float) -> float:
        return self.start_s + index / self.fps

    def index_of(self, time_s: float) -> float:
        return (time_s - self.start_s) * self.fps


class PoseDetector(Protocol):
    """Devuelve (puntos de imagen 33×4, puntos del mundo 33×3) o None si no hay persona."""

    def __call__(self, frame: np.ndarray, timestamp_ms: int) -> tuple[np.ndarray, np.ndarray] | None: ...


@contextlib.contextmanager
def _native_logs_hidden() -> Iterator[None]:
    """MediaPipe escribe decenas de líneas de registro de C++ al cargar el modelo. Se ocultan; si
    algo falla, se muestran para no perder el motivo."""
    sys.stderr.flush()
    saved = os.dup(2)
    with tempfile.TemporaryFile() as capture:
        os.dup2(capture.fileno(), 2)
        try:
            yield
        except BaseException:
            os.dup2(saved, 2)
            capture.seek(0)
            sys.stderr.write(capture.read().decode(errors="replace"))
            raise
        finally:
            os.dup2(saved, 2)
            os.close(saved)


class MediaPipeDetector:
    """Pose Landmarker de MediaPipe Tasks, una persona, modo VIDEO (sigue a la persona entre cuadros)."""

    def __init__(self, model_path: Path, min_confidence: float = 0.5):
        try:
            import mediapipe as mp
        except ImportError as error:  # pragma: no cover - depende de la instalación
            raise RuntimeError(
                "Falta MediaPipe. Instala las dependencias con: "
                "pip install -r tools/pose_extractor/requirements.txt"
            ) from error
        if not model_path.is_file():
            raise FileNotFoundError(f"No existe el modelo {model_path}")
        self._mp = mp
        vision = mp.tasks.vision
        options = vision.PoseLandmarkerOptions(
            base_options=mp.tasks.BaseOptions(model_asset_path=str(model_path)),
            running_mode=vision.RunningMode.VIDEO,
            num_poses=1,
            min_pose_detection_confidence=min_confidence,
            min_pose_presence_confidence=min_confidence,
            min_tracking_confidence=min_confidence,
        )
        with _native_logs_hidden():
            self._landmarker = vision.PoseLandmarker.create_from_options(options)
        self._first = True

    def __call__(self, frame: np.ndarray, timestamp_ms: int) -> tuple[np.ndarray, np.ndarray] | None:
        image = self._mp.Image(image_format=self._mp.ImageFormat.SRGB, data=np.ascontiguousarray(frame))
        if self._first:
            self._first = False
            with _native_logs_hidden():
                result = self._landmarker.detect_for_video(image, timestamp_ms)
        else:
            result = self._landmarker.detect_for_video(image, timestamp_ms)
        if not result.pose_landmarks:
            return None
        points = np.array([[p.x, p.y, p.z, p.visibility if p.visibility is not None else 0.0]
                           for p in result.pose_landmarks[0]], dtype=np.float64)
        world = np.array([[p.x, p.y, p.z] for p in result.pose_world_landmarks[0]], dtype=np.float64)
        return points, world

    def close(self) -> None:
        with _native_logs_hidden():
            self._landmarker.close()


def detect_poses(
    frames: Iterable[np.ndarray],
    detector: PoseDetector,
    fps: int,
    start_s: float = 0.0,
    flip: bool = False,
    progress: Callable[[int], None] | None = None,
) -> PoseTrack:
    """Corre [detector] sobre cada cuadro. Con [flip], cada cuadro se voltea antes de detectar (video
    espejado): así la izquierda y la derecha salen de la persona y las coordenadas sin espejar."""
    image_rows: list[np.ndarray] = []
    world_rows: list[np.ndarray] = []
    missing_image = np.full((LANDMARK_COUNT, 4), np.nan)
    missing_world = np.full((LANDMARK_COUNT, 3), np.nan)
    for index, frame in enumerate(frames):
        if flip:
            frame = frame[:, ::-1]
        found = detector(frame, int(round(index * 1000 / fps)))
        if found is None:
            image_rows.append(missing_image)
            world_rows.append(missing_world)
        else:
            image_rows.append(found[0])
            world_rows.append(found[1])
        if progress is not None:
            progress(index + 1)
    if not image_rows:
        raise ValueError("el video no tiene cuadros en el tramo pedido")
    return PoseTrack(np.stack(image_rows), np.stack(world_rows), fps, start_s)
