"""El ciclo de la cuenta: dónde cae cada vuelta en el video, cuál conviene usar, cómo cerrar el
bucle sin saltos y si el bpm indicado coincide con el movimiento."""
from __future__ import annotations

import math
from dataclasses import dataclass
from fractions import Fraction

import numpy as np

from .landmarks import (FOOT_POINTS, LEFT_HIP, LEFT_SHOULDER, LOWER_BODY, RIGHT_HIP, RIGHT_SHOULDER)

# Un ciclo sirve si la persona se detectó en al menos esta fracción de sus cuadros.
MIN_COVERAGE = 0.9
# Un ciclo que se aparta más que esto (veces la mediana) del baile típico no entra en la vista superior.
MAX_DEVIATION_RATIO = 2.5


@dataclass(frozen=True)
class Timing:
    """bpm, tiempos por vuelta y el segundo del video en el que cae un 1."""

    bpm: int
    counts: int
    first_count_s: float

    @property
    def beat_s(self) -> float:
        return 60.0 / self.bpm

    @property
    def cycle_s(self) -> float:
        return self.beat_s * self.counts

    def time_at(self, cycle: int, beats: float) -> float:
        """Segundo del video [beats] tiempos después del 1 de la vuelta [cycle] (0 = la de first_count_s)."""
        return self.first_count_s + (cycle * self.counts + beats) * self.beat_s


def output_frame_count(timing: Timing, fps: int) -> int:
    """Cuadros de una vuelta en la lección: la vuelta dura exactamente lo que dura la cuenta."""
    return max(2, int(round(timing.cycle_s * fps)))


def output_times_ms(timing: Timing, frames: int) -> list[int]:
    """Tiempo de cada cuadro: reparte la vuelta en partes iguales, así el bucle de la app (último
    cuadro + un intervalo) dura lo mismo que la cuenta y el 1 siempre cae en el primer cuadro."""
    cycle_ms = timing.cycle_s * 1000.0
    return [int(round(i * cycle_ms / frames)) for i in range(frames)]


def output_rate(timing: Timing, frames: int) -> Fraction:
    """Cuadros por segundo del video recortado, exactos: [frames] cuadros en una vuelta."""
    return Fraction(frames * timing.bpm, timing.counts * 60)


@dataclass(frozen=True)
class CycleWindow:
    """Una vuelta dentro del video: el cuadro de origen de cada cuadro de la lección."""

    number: int  # 0 = la vuelta que empieza en first_count_s; negativas = antes
    start_s: float
    indices: tuple[int, ...]
    next_index: int  # el 1 de la vuelta siguiente: sirve para cerrar el bucle


def cycle_windows(track_frames: int, fps: int, track_start_s: float, timing: Timing, frames: int) -> list[CycleWindow]:
    """Todas las vueltas completas que caben en el video (incluida la del 1 siguiente)."""
    step = timing.cycle_s * fps / frames
    first = math.floor((track_start_s - timing.first_count_s) / timing.cycle_s) - 1
    last = math.ceil((track_start_s + track_frames / fps - timing.first_count_s) / timing.cycle_s) + 1
    windows = []
    for number in range(first, last + 1):
        start_s = timing.time_at(number, 0)
        origin = (start_s - track_start_s) * fps
        indices = tuple(int(round(origin + i * step)) for i in range(frames))
        next_index = int(round(origin + frames * step))
        if indices[0] >= 0 and next_index < track_frames:
            windows.append(CycleWindow(number, start_s, indices, next_index))
    return windows


def body_coordinates(image: np.ndarray, size: tuple[int, int]) -> np.ndarray:
    """Puntos en píxeles relativos al centro de la cadera, divididos por el largo del torso.
    Así se comparan vueltas aunque la persona se acerque, se aleje o se corra de lugar."""
    width, height = size
    pixels = image[..., :2] * np.array([width, height], dtype=np.float64)
    hips = (pixels[:, LEFT_HIP] + pixels[:, RIGHT_HIP]) / 2
    shoulders = (pixels[:, LEFT_SHOULDER] + pixels[:, RIGHT_SHOULDER]) / 2
    torso = np.linalg.norm(shoulders - hips, axis=-1)
    scale = np.nanmedian(torso) if np.any(~np.isnan(torso)) else np.nan
    if not np.isfinite(scale) or scale <= 0:
        scale = 1.0
    return (pixels - hips[:, None, :]) / scale


@dataclass(frozen=True)
class CycleQuality:
    number: int
    start_s: float
    coverage: float  # fracción de cuadros con la persona detectada (antes de rellenar)
    visibility: float  # visibilidad media de cadera, piernas y pies
    deviation: float  # distancia media al baile típico, en largos de torso
    typical: bool  # entra en la vista superior

    @property
    def usable(self) -> bool:
        return self.coverage >= MIN_COVERAGE


def assess_cycles(
    detected: np.ndarray, image: np.ndarray, windows: list[CycleWindow], size: tuple[int, int]
) -> list[CycleQuality]:
    """Calidad de cada vuelta. [detected]: cuadros con persona antes de rellenar huecos; [image]:
    puntos ya limpios."""
    body = body_coordinates(image, size)
    covers = [float(np.mean(detected[list(w.indices)])) for w in windows]
    usable = [w for w, c in zip(windows, covers) if c >= MIN_COVERAGE]
    template = None
    if usable:
        with np.errstate(invalid="ignore"):
            stack = np.stack([body[list(w.indices)] for w in usable])
            template = np.nanmedian(stack, axis=0)
    deviations = []
    for window in windows:
        if template is None:
            deviations.append(math.inf)
            continue
        difference = np.linalg.norm(body[list(window.indices)] - template, axis=-1)
        value = float(np.nanmean(difference)) if np.any(~np.isnan(difference)) else math.inf
        deviations.append(value)
    finite = [d for d, c in zip(deviations, covers) if c >= MIN_COVERAGE and math.isfinite(d)]
    limit = MAX_DEVIATION_RATIO * float(np.median(finite)) if finite else 0.0
    qualities = []
    for window, cover, deviation in zip(windows, covers, deviations):
        visibility = image[list(window.indices)][:, list(LOWER_BODY), 3]
        qualities.append(CycleQuality(
            number=window.number,
            start_s=window.start_s,
            coverage=cover,
            visibility=float(np.nanmean(visibility)) if np.any(~np.isnan(visibility)) else 0.0,
            deviation=deviation,
            typical=cover >= MIN_COVERAGE and math.isfinite(deviation) and deviation <= max(limit, 1e-9),
        ))
    return qualities


class CycleChoiceError(ValueError):
    pass


def choose_cycle(qualities: list[CycleQuality], requested: int | None = None) -> CycleQuality:
    """La vuelta pedida (1 = la que empieza en el 1 indicado) o, en automático, la más parecida al
    baile típico entre las que empiezan desde ese 1 y tienen a la persona a la vista."""
    if requested is not None:
        for quality in qualities:
            if quality.number == requested - 1:
                if quality.coverage < 0.5:
                    raise CycleChoiceError(
                        f"en la vuelta {requested} la persona solo se ve en el {quality.coverage:.0%} de los cuadros")
                return quality
        available = [q.number + 1 for q in qualities if q.number >= 0]
        raise CycleChoiceError(
            f"no hay una vuelta {requested} completa en el video (disponibles: {available or 'ninguna'})")
    candidates = [q for q in qualities if q.number >= 0 and q.usable and math.isfinite(q.deviation)]
    if not candidates:
        raise CycleChoiceError(
            "no hay ninguna vuelta completa, desde el 1 indicado, con la persona visible en al menos el "
            f"{MIN_COVERAGE:.0%} de los cuadros")
    return min(candidates, key=lambda q: (round(q.deviation, 3), -q.visibility, q.number))


def close_loop(poses: np.ndarray, next_pose: np.ndarray, min_visibility: float = 0.5) -> tuple[np.ndarray, float]:
    """Reparte a lo largo de la vuelta la diferencia entre el 1 siguiente y el primer cuadro, para
    que al repetirse no haya salto. Devuelve las poses corregidas y el salto que había: el mayor de
    los puntos que se ven en ambos cuadros (visibilidad ≥ [min_visibility]), en unidades
    normalizadas de la imagen; NaN si no se puede medir."""
    out = np.array(poses, dtype=np.float64, copy=True)
    if np.isnan(next_pose).any() or np.isnan(out[0]).any():
        return out, math.nan
    gap = out[0, :, :3] - next_pose[:, :3]
    frames = out.shape[0]
    weights = np.arange(frames, dtype=np.float64)[:, None, None] / frames
    out[:, :, :3] += weights * gap[None]
    visible = (out[0, :, 3] >= min_visibility) & (next_pose[:, 3] >= min_visibility)
    if not visible.any():
        return out, math.nan
    return out, float(np.max(np.linalg.norm(gap[visible, :2], axis=-1)))


def _longest_valid_run(valid: np.ndarray) -> tuple[int, int]:
    best = (0, 0)
    start = None
    for index, value in enumerate(list(valid) + [False]):
        if value and start is None:
            start = index
        elif not value and start is not None:
            if index - start > best[1] - best[0]:
                best = (start, index)
            start = None
    return best


@dataclass(frozen=True)
class TempoCheck:
    bpm: float  # bpm que corresponde a la repetición del movimiento
    correlation: float  # 1 = el movimiento se repite idéntico


def estimate_tempo(image: np.ndarray, size: tuple[int, int], fps: int, timing: Timing) -> TempoCheck | None:
    """Busca cada cuánto se repite el movimiento de los pies (entre 0.75 y 1.33 vueltas) y lo
    traduce a bpm. None si hay menos de dos vueltas y media seguidas con la persona a la vista."""
    feet = [index for points in FOOT_POINTS.values() for index in points]
    body = body_coordinates(image, size)[:, feet].reshape(image.shape[0], -1)
    start, end = _longest_valid_run(~np.isnan(body).any(axis=1))
    cycle_frames = timing.cycle_s * fps
    if end - start < 2.5 * cycle_frames:
        return None
    signal = body[start:end] - body[start:end].mean(axis=0)
    low, high = int(math.floor(0.75 * cycle_frames)), int(math.ceil(1.33 * cycle_frames))

    def correlation(lag: int) -> float:
        a, b = signal[:-lag], signal[lag:]
        denominator = math.sqrt(float(np.sum(a * a)) * float(np.sum(b * b)))
        return float(np.sum(a * b)) / denominator if denominator > 0 else 0.0

    lags = list(range(low, high + 1))
    values = [correlation(lag) for lag in lags]
    best = int(np.argmax(values))
    lag = float(lags[best])
    if 0 < best < len(values) - 1:
        left, middle, right = values[best - 1], values[best], values[best + 1]
        curvature = left - 2 * middle + right
        if curvature < 0:
            lag += 0.5 * (left - right) / curvature
    return TempoCheck(bpm=timing.counts * 60.0 * fps / lag, correlation=values[best])
