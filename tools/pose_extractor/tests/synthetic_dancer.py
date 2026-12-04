"""Bailarín sintético para las pruebas: sigue un `floor` como lo hace la app y entrega los puntos
3D tal como los daría MediaPipe (en metros, centrados en la cadera, x a la derecha de la imagen,
y hacia abajo y z hacia el fondo)."""
from __future__ import annotations

import math

import numpy as np

from dance_extractor.landmarks import (LANDMARK_COUNT, LEFT_ANKLE, LEFT_FOOT_INDEX, LEFT_HEEL, LEFT_HIP,
                                       RIGHT_ANKLE, RIGHT_FOOT_INDEX, RIGHT_HEEL, RIGHT_HIP)

FORWARD_BACK = {
    "start": {"left": [-8, 0], "right": [8, 0]},
    "steps": [
        {"count": 1, "foot": "left", "to": [-8, 16]},
        {"count": 2, "foot": "right"},
        {"count": 3, "foot": "left", "to": [-8, 0]},
        {"count": 5, "foot": "right", "to": [8, -16]},
        {"count": 6, "foot": "left"},
        {"count": 7, "foot": "right", "to": [8, 0]},
    ],
}

LATERAL = {
    "start": {"left": [-8, 0], "right": [8, 0]},
    "steps": [
        {"count": 1, "foot": "left", "to": [-21, 0]},
        {"count": 2, "foot": "right"},
        {"count": 3, "foot": "left", "to": [-8, 0]},
        {"count": 5, "foot": "right", "to": [21, 0]},
        {"count": 6, "foot": "left"},
        {"count": 7, "foot": "right", "to": [8, 0]},
    ],
}

HIP_HEIGHT_M = 0.9
HALF_FOOT_M = 0.1
LIFT_CM = 4.0


def _smoothstep(t: float) -> float:
    return t * t * (3 - 2 * t)


def landed(floor: dict, counts: int = 8) -> tuple[list[dict[str, np.ndarray]], list[str]]:
    """Dónde están los pies y quién lleva el peso al caer cada tiempo (índice 0 = tiempo 1)."""
    by_count = {step["count"]: step for step in floor["steps"]}
    feet = {foot: np.array(floor["start"][foot], dtype=np.float64) for foot in ("left", "right")}
    weight = floor["steps"][-1]["foot"]
    positions, weights = [], []
    for count in range(1, counts + 1):
        step = by_count.get(count)
        if step is not None:
            if "to" in step:
                feet = {**feet, step["foot"]: np.array(step["to"], dtype=np.float64)}
            weight = step["foot"]
        positions.append({foot: value.copy() for foot, value in feet.items()})
        weights.append(weight)
    return positions, weights


def world_sequence(
    floor: dict,
    bpm: int,
    seconds: float,
    first_count_s: float,
    fps: int = 30,
    counts: int = 8,
    hip_share: float = 0.7,
    noise_cm: tuple[float, float, float] = (0.0, 0.0, 0.0),
    travel_cm_per_cycle: tuple[float, float] = (0.0, 0.0),
    seed: int = 7,
) -> np.ndarray:
    """(cuadros, 33, 3): solo cadera y pies tienen datos; el resto queda en 0.

    El pie que se mueve viaja durante el tiempo anterior al suyo (como en la app) y se levanta un
    poco en el camino; la cadera se corre hacia el pie que lleva el peso ([hip_share] de la
    distancia). [noise_cm]: ruido en x, y, z. [travel_cm_per_cycle]: la persona además se desplaza.
    """
    rng = np.random.default_rng(seed)
    positions, weights = landed(floor, counts)
    beat_s = 60.0 / bpm
    frames = int(round(seconds * fps))
    world = np.zeros((frames, LANDMARK_COUNT, 3))
    for index in range(frames):
        beat = (index / fps - first_count_s) / beat_s  # 0 = cae un 1
        cycle_beat = beat % counts
        landing = int(math.floor(cycle_beat))  # último tiempo que cayó (0 = el 1)
        upcoming = (landing + 1) % counts
        progress = _smoothstep(cycle_beat - landing)
        before, after = positions[landing], positions[upcoming]
        feet = {foot: before[foot] + (after[foot] - before[foot]) * progress for foot in before}
        travel = np.array(travel_cm_per_cycle) * (beat / counts)
        feet = {foot: value + travel for foot, value in feet.items()}
        moving = {foot: float(np.linalg.norm(after[foot] - before[foot])) > 0.5 for foot in feet}

        def hip_over(weight: str, place: dict[str, np.ndarray]) -> np.ndarray:
            other = "right" if weight == "left" else "left"
            return place[weight] * hip_share + place[other] * (1 - hip_share)

        hip = hip_over(weights[landing], before) + (hip_over(weights[upcoming], after) - hip_over(weights[landing], before)) * progress
        hip = hip + travel
        for foot, (ankle, heel, toe) in {
            "left": (LEFT_ANKLE, LEFT_HEEL, LEFT_FOOT_INDEX),
            "right": (RIGHT_ANKLE, RIGHT_HEEL, RIGHT_FOOT_INDEX),
        }.items():
            lift = LIFT_CM * math.sin(math.pi * (cycle_beat - landing)) if moving[foot] else 0.0
            relative = (feet[foot] - hip) / 100.0
            x, z = -relative[0], -relative[1]
            y = HIP_HEIGHT_M - lift / 100.0
            world[index, heel] = (x, y, z + HALF_FOOT_M)
            world[index, toe] = (x, y, z - HALF_FOOT_M)
            world[index, ankle] = (x, y - 0.08, z + HALF_FOOT_M * 0.8)
        world[index, LEFT_HIP] = (0.1, 0.0, 0.0)
        world[index, RIGHT_HIP] = (-0.1, 0.0, 0.0)
    noise = rng.normal(0.0, 1.0, size=world.shape) * (np.array(noise_cm) / 100.0)
    return world + noise
