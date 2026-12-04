"""Propuesta de los pasos vistos desde arriba (`floor`) a partir de los puntos 3D de MediaPipe.

Los puntos del mundo de MediaPipe están centrados en la cadera: dicen dónde está cada pie respecto
del cuerpo, pero no cuánto se movió el cuerpo por el piso. Por eso se trabaja tiempo por tiempo,
con la misma regla que usa el formato: en cada tiempo, a lo sumo un pie da un paso y ese pie recibe
el peso; el otro se queda donde estaba.

Un poco después de cada tiempo de la cuenta, en todas las vueltas, se mide la separación entre los
pies (izquierdo menos derecho) y qué pie lleva el peso (el que queda más debajo de la cadera), y se
toma la mediana. Si la separación cambió al menos MOVE_CM desde el tiempo anterior, el pie que
recibió el peso dio un paso y cae a esa separación del otro pie. Si no cambió pero el peso pasó al
otro pie, es un cambio de peso sin `to`; si tampoco, es una pausa.

Es una propuesta: la profundidad (adelante/atrás) que calcula MediaPipe con una sola cámara es la
medida menos precisa, así que conviene revisarla en el detalle de la lección antes de publicarla.
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field

import numpy as np

from .cycle import Timing
from .landmarks import FOOT_POINTS, LEFT_HIP, RIGHT_HIP
from .signal import smooth, window_mean

FEET = ("left", "right")
FOOT_NAMES = {"left": "izquierdo", "right": "derecho"}

MOVE_CM = 5.0  # cambio mínimo de la separación entre pies para considerar que hubo un paso
SNAP_CM = 4.0  # un paso que cae así de cerca de un lugar ya usado por ese pie, cae ahí mismo
# Cuándo se mide, en tiempos desde cada número. La separación, en el instante de este tramo en
# que los pies están más quietos (el pie ya se asentó y el siguiente todavía no salió), promediando
# GAP_HALF_FRAMES cuadros a cada lado. El peso, un poco después del número, cuando ya pasó al pie
# que llegó (promedio de ± WEIGHT_HALF_BEATS).
GAP_FROM_BEATS, GAP_TO_BEATS, GAP_HALF_FRAMES = -0.15, 0.5, 2
STILL_SIGMA_BEATS = 0.1
WEIGHT_AT_BEATS, WEIGHT_HALF_BEATS = 0.3, 0.12
HEIGHT_WEIGHT = 2.0  # al decidir qué pie lleva el peso, cuánto pesa que un pie esté levantado
CLOSE_CM = 1.0  # la app exige que cada pie vuelva a su lugar con esta tolerancia
DIRECTION_CM = 4.0  # igual que la app: desde aquí se nombra una dirección
SPREAD_WARNING_CM = 6.0
MIN_FEET_VISIBILITY = 0.5  # con menos, MediaPipe está adivinando dónde están los pies


@dataclass(frozen=True)
class FeetSeries:
    """Por cuadro: pies respecto de la cadera en el piso (cm, x a la derecha de la persona, y hacia
    la cámara) y altura de cada pie sobre el más bajo (cm)."""

    floor: dict[str, np.ndarray]  # pie -> (cuadros, 2)
    lift: dict[str, np.ndarray]  # pie -> (cuadros,)

    @property
    def gap(self) -> np.ndarray:
        """Separación entre los pies, izquierdo menos derecho (cuadros, 2)."""
        return self.floor["left"] - self.floor["right"]


def feet_series(world: np.ndarray) -> FeetSeries:
    """[world]: (cuadros, 33, 3) en metros, x a la derecha de la imagen, y hacia abajo, z hacia el fondo."""
    hips = (world[:, LEFT_HIP] + world[:, RIGHT_HIP]) / 2
    floor, height = {}, {}
    for foot in FEET:
        _, heel, toe = FOOT_POINTS[foot]
        centre = (world[:, heel] + world[:, toe]) / 2 - hips
        # Mirando a la cámara, la derecha de la persona queda a la izquierda de la imagen (x menor)
        # y adelante es hacia la cámara (z menor).
        floor[foot] = np.stack([-centre[:, 0], -centre[:, 2]], axis=-1) * 100.0
        # y crece hacia abajo: el punto más bajo del pie es el de mayor y.
        height[foot] = np.maximum(world[:, heel, 1], world[:, toe, 1]) * 100.0
    lowest = np.maximum(height["left"], height["right"])
    lift = {foot: lowest - height[foot] for foot in FEET}
    return FeetSeries(floor, lift)


def weight_share(series: FeetSeries) -> np.ndarray:
    """Por cuadro: 1 si el peso está en el derecho, 0 si en el izquierdo (NaN sin datos). El peso
    va en el pie más cerca de quedar bajo la cadera y apoyado en el piso."""
    costs = np.stack([
        np.linalg.norm(series.floor[foot], axis=-1) + HEIGHT_WEIGHT * series.lift[foot] for foot in FEET
    ], axis=-1)
    share = (costs[:, 1] < costs[:, 0]).astype(np.float64)
    share[np.isnan(costs).any(axis=-1)] = np.nan
    return share


@dataclass(frozen=True)
class CountSample:
    """Mediana de todas las vueltas en un tiempo de la cuenta (0 = el último tiempo de la vuelta anterior)."""

    count: int
    gap: tuple[float, float]  # izquierdo menos derecho, en cm
    weight: str
    spread_cm: float  # cuánto varían las vueltas entre sí (mediana de las desviaciones)


@dataclass
class FloorProposal:
    floor: dict | None  # listo para lesson.json, o None si no se detectaron pasos
    step_counts: list[int]
    samples: list[CountSample]
    cycles_used: int
    warnings: list[str] = field(default_factory=list)


def _sample_cycles(
    series: FeetSeries, fps: int, track_start_s: float, timing: Timing, cycles: list[int],
    feet_visibility: np.ndarray | None,
) -> tuple[np.ndarray, np.ndarray, list[int], int]:
    """Separación entre pies (vueltas, tiempos 0..counts, 2) y parte del peso en el derecho
    (vueltas, tiempos 0..counts), solo de las vueltas con todos los tiempos y los pies a la vista.
    También devuelve cuántas vueltas se descartaron porque los pies no se veían."""
    counts = timing.counts
    gap = series.gap
    # La quietud se busca en la separación suavizada (el temblor de MediaPipe no cuenta como movimiento).
    still_sigma = max(1.0, STILL_SIGMA_BEATS * timing.beat_s * fps)
    speed = np.linalg.norm(np.gradient(smooth(gap, still_sigma), axis=0), axis=-1)  # cm por cuadro
    share = weight_share(series)[:, None]
    frames = gap.shape[0]

    def frame_at(number: int, count: int, beats: float) -> float:
        # count 0 = último tiempo de la vuelta anterior: la posición de salida.
        return (timing.time_at(number, count - 1 + beats) - track_start_s) * fps

    def settled_gap(number: int, count: int) -> np.ndarray | None:
        low = int(math.ceil(frame_at(number, count, GAP_FROM_BEATS)))
        high = int(math.floor(frame_at(number, count, GAP_TO_BEATS)))
        if low - GAP_HALF_FRAMES < 0 or high + GAP_HALF_FRAMES > frames - 1:
            return None
        window = speed[low:high + 1]
        if np.isnan(window).all():
            return None
        still = low + int(np.nanargmin(window))
        value = window_mean(gap, still, GAP_HALF_FRAMES)
        return None if np.isnan(value).any() else value

    def weight(number: int, count: int) -> float | None:
        center = frame_at(number, count, WEIGHT_AT_BEATS)
        half = WEIGHT_HALF_BEATS * timing.beat_s * fps
        if center - half < 0 or center + half > frames - 1:
            return None
        value = float(window_mean(share, center, half)[0])
        return None if math.isnan(value) else value

    def feet_hidden(number: int) -> bool:
        if feet_visibility is None:
            return False
        low = max(0, int(frame_at(number, 0, 0)))
        high = min(frames, int(frame_at(number, counts, 1)))
        values = feet_visibility[low:high]
        return values.size == 0 or np.isnan(values).all() or float(np.nanmean(values)) < MIN_FEET_VISIBILITY

    gaps_all, shares_all, used = [], [], []
    hidden = 0
    for number in cycles:
        if feet_hidden(number):
            hidden += 1
            continue
        gap_rows = [settled_gap(number, c) for c in range(counts + 1)]
        share_rows = [weight(number, c) for c in range(counts + 1)]
        if any(row is None for row in gap_rows) or any(row is None for row in share_rows):
            continue
        gaps_all.append(gap_rows)
        shares_all.append(share_rows)
        used.append(number)
    return np.array(gaps_all), np.array(shares_all), used, hidden


def _rounded(point: np.ndarray) -> np.ndarray:
    return np.round(point).astype(np.float64) + 0.0


def describe_step(step: dict, before: np.ndarray, start: np.ndarray) -> str:
    """El paso en palabras, como lo dice la app: "izquierdo adelante", "derecho vuelve a su lugar"…"""
    foot = FOOT_NAMES[step["foot"]].capitalize()
    if "to" not in step or np.linalg.norm(np.array(step["to"]) - before) < CLOSE_CM:
        return f"{foot} recibe el peso, sin moverse"
    to = np.array(step["to"], dtype=np.float64)
    if np.linalg.norm(to - start) < CLOSE_CM:
        return f"{foot} vuelve a su lugar"
    dx, dy = to - before
    words = []
    if abs(dy) >= DIRECTION_CM:
        words.append("adelante" if dy > 0 else "atrás")
    if abs(dx) >= DIRECTION_CM:
        words.append("a la derecha" if dx > 0 else "a la izquierda")
    if not words:
        return f"{foot} se acomoda en su lugar"
    return f"{foot} {' y '.join(words)} ({math.hypot(dx, dy):.0f} cm)"


def plan_steps(gaps: np.ndarray, weights: list[str]) -> tuple[dict[str, np.ndarray], list[dict], list[str]]:
    """Pasos a partir de la separación entre los pies en cada tiempo.

    [gaps]: (tiempos 0..counts, 2) en cm, izquierdo menos derecho, donde el tiempo 0 es el último de
    la vuelta anterior; [weights]: pie con el peso en cada tiempo. Devuelve la salida (centrada en
    0, 0), los pasos (como en lesson.json) y avisos. El ciclo siempre cierra: cada pie termina
    donde empezó.
    """
    counts = gaps.shape[0] - 1
    half = _rounded((gaps[0] + gaps[counts]) / 4)  # la salida: promedio del principio y del final
    start = {"left": half, "right": -half + 0.0}
    current = {foot: start[foot].copy() for foot in FEET}
    spots = {foot: [start[foot].copy()] for foot in FEET}
    weight = weights[0]
    steps: list[dict] = []
    warnings: list[str] = []
    for count in range(1, counts + 1):
        change = float(np.linalg.norm(gaps[count] - (current["left"] - current["right"])))
        if change >= MOVE_CM:
            # Da el paso el pie que recibe el peso; si el peso no cambió, el que estaba libre.
            if weights[count] != weight:
                mover = weights[count]
            else:
                mover = "right" if weight == "left" else "left"
            to = _rounded(current["right"] + gaps[count] if mover == "left" else current["left"] - gaps[count])
            nearest = min(spots[mover], key=lambda spot: float(np.linalg.norm(spot - to)))
            if np.linalg.norm(nearest - to) <= SNAP_CM:
                to = nearest.copy()
            else:
                spots[mover].append(to.copy())
            current[mover] = to
            steps.append({"count": count, "foot": mover, "to": [int(to[0]), int(to[1])]})
            # Un pie libre que se apoya sin recibir el peso (un toque) no cambia quién lo lleva.
            weight = weights[count]
        elif weights[count] != weight:
            weight = weights[count]
            steps.append({"count": count, "foot": weight})

    # La app exige que cada pie termine donde empezó: si no, el último paso de ese pie lo devuelve.
    for foot in FEET:
        missing = float(np.linalg.norm(current[foot] - start[foot]))
        if missing <= CLOSE_CM:
            continue
        last = next(step for step in reversed(steps) if step["foot"] == foot and "to" in step)
        last["to"] = [int(start[foot][0]), int(start[foot][1])]
        warnings.append(
            f"el pie {FOOT_NAMES[foot]} no volvía a su lugar (faltaban {missing:.0f} cm): el paso del "
            f"{last['count']} ahora lo devuelve a [{int(start[foot][0])}, {int(start[foot][1])}]")
    return start, steps, warnings


def propose_floor(
    world: np.ndarray, fps: int, track_start_s: float, timing: Timing, cycles: list[int],
    feet_visibility: np.ndarray | None = None,
) -> FloorProposal:
    """Propuesta de `floor` con las vueltas [cycles] (números de vuelta de [timing]).
    [feet_visibility]: visibilidad media de talones y puntas en cada cuadro; las vueltas en las que
    los pies casi no se ven no se usan."""
    counts = timing.counts
    gaps, shares, used, hidden = _sample_cycles(feet_series(world), fps, track_start_s, timing, cycles, feet_visibility)
    warnings: list[str] = []
    if hidden:
        warnings.append(f"en {hidden} vuelta(s) los pies casi no se ven; no se usaron")
    if not used:
        reason = ("los pies no se ven bien en ninguna vuelta: graba con los pies en cuadro o escribe los pasos a mano "
                  "con --floor") if hidden else (
                  "no hay vueltas completas con los pies a la vista (incluido el tiempo anterior al 1) para proponerla")
        return FloorProposal(None, [], [], 0, [reason])
    if len(used) < 3:
        warnings.append(f"sale de solo {len(used)} vuelta(s) completa(s); con 3 o más es más confiable")

    median = np.median(gaps, axis=0)  # (counts+1, 2)
    spread = np.median(np.linalg.norm(gaps - median[None], axis=-1), axis=0)
    share = np.mean(shares, axis=0)
    samples = [
        CountSample(c, (float(median[c, 0]), float(median[c, 1])),
                    "right" if share[c] > 0.5 else "left", float(spread[c]))
        for c in range(counts + 1)
    ]
    for sample in samples[1:]:
        if 0.3 < share[sample.count] < 0.7 and len(used) > 1:
            warnings.append(f"en el {sample.count} no está claro qué pie lleva el peso")
    start, steps, step_warnings = plan_steps(median, [sample.weight for sample in samples])
    warnings += step_warnings
    if not steps:
        warnings.append("no se detectaron pasos: los pies no se mueven ni cambia el peso entre tiempos")
        return FloorProposal(None, [], samples, len(used), warnings)
    worst = max(samples[1:], key=lambda sample: sample.spread_cm)
    if len(used) > 1 and worst.spread_cm > SPREAD_WARNING_CM:
        warnings.append(
            f"las vueltas no coinciden bien en el {worst.count} (la separación de los pies varía "
            f"~{worst.spread_cm:.0f} cm): revisa ese paso")
    floor = {
        "start": {foot: [int(start[foot][0]), int(start[foot][1])] for foot in FEET},
        "steps": steps,
    }
    return FloorProposal(floor, [step["count"] for step in steps], samples, len(used), warnings)


def describe_floor(floor: dict) -> list[str]:
    """Cada paso en palabras, con su tiempo: ["1  Izquierdo adelante (16 cm)", …]."""
    start = {foot: np.array(floor["start"][foot], dtype=np.float64) for foot in FEET}
    current = {foot: start[foot].copy() for foot in FEET}
    lines = []
    for step in sorted(floor["steps"], key=lambda s: s["count"]):
        foot = step["foot"]
        lines.append(f"{step['count']:>2}  {describe_step(step, current[foot], start[foot])}")
        if "to" in step:
            current[foot] = np.array(step["to"], dtype=np.float64)
    return lines
