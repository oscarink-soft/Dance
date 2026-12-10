"""Armado y validación de lesson.json (formato 1, ver docs/formato-leccion.md).

validate_lesson revisa lo mismo que LessonParser en la app, con los mismos mensajes, para que una
lección que pasa aquí también cargue en el teléfono.
"""
from __future__ import annotations

import json
import math
import re
from dataclasses import dataclass, field
from pathlib import Path

import numpy as np

from .landmarks import LANDMARK_COUNT, VALUES_PER_LANDMARK

FORMAT_VERSION = 1
# Versión más nueva que lee la app (la 2 agrega la canción y las lecciones de solo pasos).
APP_FORMAT_VERSION = 2
VALUES_PER_FRAME = LANDMARK_COUNT * VALUES_PER_LANDMARK
BPM_RANGE = range(40, 241)
LEVELS = ("beginner", "intermediate", "advanced")
FLOOR_LIMIT_CM = 300
FLOOR_CLOSE_CM = 1.0
ID_PATTERN = re.compile(r"^[a-z0-9]+(-[a-z0-9]+)*$")
DEFAULT_STEP_COUNTS = [1, 2, 3, 5, 6, 7]
SALSA = "salsa"
RHYTHM_PATTERNS = (SALSA, "beat")
CLAVES = ("2-3", "3-2")
DEFAULT_CLAVE = "2-3"


@dataclass
class LessonMeta:
    id: str
    title: dict[str, str]
    bpm: int
    description: dict[str, str] = field(default_factory=dict)
    style: str = "salsa"
    level: str = "beginner"
    order: int = 100
    counts: int = 8
    clave: str = DEFAULT_CLAVE  # sentido de la clave del ritmo de salsa que toca la app


def frame_values(pose: np.ndarray) -> list[float]:
    """33 × [x, y, z, visibilidad], redondeados como en las lecciones de ejemplo."""
    values: list[float] = []
    for x, y, z, visibility in pose:
        values.extend((round(float(x), 4), round(float(y), 4), round(float(z), 4),
                       round(min(1.0, max(0.0, float(visibility))), 2)))
    return [0.0 if v == 0 else v for v in values]  # sin -0.0


def build_lesson(
    meta: LessonMeta,
    poses: np.ndarray,
    times_ms: list[int],
    video_file: str,
    video_size: tuple[int, int],
    mirrored: bool,
    fps: int,
    step_counts: list[int],
    floor: dict | None,
    source: dict,
) -> dict:
    """lesson.json con la vuelta ya recortada: el 1 cae en el primer cuadro (firstCountMs = 0)."""
    if len(poses) != len(times_ms):
        raise ValueError("hace falta un tiempo por cuadro")
    width, height = video_size
    lesson = {
        "formatVersion": FORMAT_VERSION,
        "id": meta.id,
        "order": meta.order,
        "style": meta.style,
        "level": meta.level,
        "title": meta.title,
        "description": meta.description,
        "bpm": meta.bpm,
        "countsPerCycle": meta.counts,
        "stepCounts": list(step_counts),
        "firstCountMs": 0,
        "video": {"file": video_file, "width": width, "height": height, "mirrored": mirrored},
        "source": source,
        "fps": fps,
    }
    if meta.style == SALSA:
        # Sin este campo la app igual toca salsa en 2-3; se escribe para que quede a la vista.
        lesson["rhythm"] = {"pattern": SALSA, "clave": meta.clave}
    if floor is not None:
        lesson["floor"] = floor
    lesson["frames"] = [{"t": t, "p": frame_values(pose)} for t, pose in zip(times_ms, poses)]
    return lesson


def write_lesson(lesson: dict, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(lesson, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")


def _number(value) -> bool:
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(value)


def _integer(value) -> bool:
    return isinstance(value, int) and not isinstance(value, bool)


def _floor_point(value, where: str, errors: list[str]) -> np.ndarray | None:
    if not isinstance(value, list) or len(value) != 2 or not all(_number(v) for v in value):
        errors.append(f"{where} debe tener 2 números [x, y] en centímetros")
        return None
    if any(abs(v) > FLOOR_LIMIT_CM for v in value):
        errors.append(f"{where} está fuera de rango (±{FLOOR_LIMIT_CM} cm)")
        return None
    return np.array(value, dtype=np.float64)


def _validate_floor(floor, counts: int, errors: list[str]) -> None:
    if not isinstance(floor, dict) or not isinstance(floor.get("start"), dict):
        errors.append("floor necesita start con left y right")
        return
    start = {foot: _floor_point(floor["start"].get(foot), f"floor.start.{foot}", errors) for foot in ("left", "right")}
    steps = floor.get("steps")
    if not isinstance(steps, list) or not steps:
        errors.append("floor.steps necesita al menos un paso")
        return
    parsed = []
    for index, step in enumerate(steps):
        where = f"floor.steps[{index}]"
        if not isinstance(step, dict) or not _integer(step.get("count")):
            errors.append(f"{where}: falta count")
            continue
        if not 1 <= step["count"] <= counts:
            errors.append(f"{where}: count {step['count']} fuera de rango (1–{counts})")
        foot = str(step.get("foot", "")).lower()
        if foot not in ("left", "right"):
            errors.append(f"{where}: foot \"{step.get('foot')}\" no es válido (left o right)")
            continue
        to = _floor_point(step["to"], f"{where}.to", errors) if step.get("to") is not None else None
        parsed.append((step["count"], foot, to))
    parsed.sort(key=lambda s: s[0])
    for (a, _, _), (b, _, _) in zip(parsed, parsed[1:]):
        if a == b:
            errors.append(f"floor.steps: el tiempo {a} tiene dos pasos")
            return
    if any(point is None for point in start.values()):
        return
    feet = dict(start)
    for _, foot, to in parsed:
        if to is not None:
            feet[foot] = to
    for foot in ("left", "right"):
        if np.linalg.norm(feet[foot] - start[foot]) > FLOOR_CLOSE_CM:
            end = [int(round(v)) for v in feet[foot]]
            begin = [int(round(v)) for v in start[foot]]
            errors.append(
                f"floor: al terminar la cuenta el pie {foot} queda en [{end[0]}, {end[1]}] y empezó en "
                f"[{begin[0]}, {begin[1]}]; debe volver a su lugar para que el paso se repita")


def validate_lesson(lesson: dict) -> list[str]:
    """Errores que harían que la app rechace la lección (lista vacía = válida)."""
    errors: list[str] = []
    version = lesson.get("formatVersion")
    if not isinstance(version, int) or not 1 <= version <= APP_FORMAT_VERSION:
        errors.append(f"formatVersion {version} no es compatible (la app lee hasta {APP_FORMAT_VERSION})")
    if not str(lesson.get("id", "")).strip():
        errors.append("id está vacío")
    if not isinstance(lesson.get("title"), dict) or not lesson["title"]:
        errors.append("title necesita al menos un idioma")
    bpm = lesson.get("bpm")
    if not _integer(bpm) or bpm not in BPM_RANGE:
        errors.append(f"bpm {bpm} fuera de rango ({BPM_RANGE.start}–{BPM_RANGE.stop - 1})")
    counts = lesson.get("countsPerCycle", 8)
    if not _integer(counts) or not 1 <= counts <= 16:
        errors.append("countsPerCycle debe estar entre 1 y 16")
        counts = 8
    step_counts = lesson.get("stepCounts", DEFAULT_STEP_COUNTS)
    if not isinstance(step_counts, list) or any(not _integer(c) or not 1 <= c <= counts for c in step_counts):
        errors.append(f"stepCounts solo puede contener tiempos entre 1 y {counts}")
    if str(lesson.get("level", "beginner")).lower() not in LEVELS:
        errors.append(f"level \"{lesson.get('level')}\" no es válido (beginner, intermediate o advanced)")
    video = lesson.get("video") or {}
    if not str(video.get("file", "")).strip():
        errors.append("video.file está vacío")
    if not _integer(video.get("width")) or not _integer(video.get("height")) or video["width"] <= 0 or video["height"] <= 0:
        errors.append("video.width y video.height deben ser mayores que 0")
    if not _integer(lesson.get("fps", 30)) or lesson.get("fps", 30) <= 0:
        errors.append("fps debe ser mayor que 0")
    frames = lesson.get("frames")
    if not isinstance(frames, list) or not frames:
        errors.append("la lección no tiene cuadros (frames)")
    else:
        previous = None
        for index, frame in enumerate(frames):
            values = frame.get("p") if isinstance(frame, dict) else None
            if not isinstance(values, list) or len(values) != VALUES_PER_FRAME:
                size = len(values) if isinstance(values, list) else 0
                errors.append(f"el cuadro {index} tiene {size} valores; se esperaban {VALUES_PER_FRAME} (33 puntos × 4)")
                break
            if not all(_number(v) for v in values):
                errors.append(f"el cuadro {index} tiene valores que no son números")
                break
            t = frame.get("t")
            if not _integer(t) or (previous is not None and t <= previous):
                errors.append(f"los tiempos deben ser crecientes: el cuadro {index} (t={t}) no avanza")
                break
            previous = t
    if lesson.get("rhythm") is not None:
        _validate_rhythm(lesson["rhythm"], errors)
    if lesson.get("floor") is not None:
        _validate_floor(lesson["floor"], counts, errors)
    return errors


def _validate_rhythm(rhythm, errors: list[str]) -> None:
    if not isinstance(rhythm, dict) or not isinstance(rhythm.get("pattern"), str):
        errors.append("rhythm necesita pattern (por ejemplo {\"pattern\": \"salsa\", \"clave\": \"2-3\"})")
        return
    pattern = rhythm["pattern"]
    if pattern not in RHYTHM_PATTERNS:
        known = " o ".join(f'"{p}"' for p in RHYTHM_PATTERNS)
        errors.append(f"rhythm.pattern \"{pattern}\" no existe; usa {known}")
    clave = rhythm.get("clave", DEFAULT_CLAVE)
    if not isinstance(clave, str) or clave.strip() not in CLAVES:
        errors.append(f"rhythm.clave debe ser \"2-3\" o \"3-2\" (es \"{clave}\")")


def validate_id(value: str) -> str | None:
    """Mensaje si el id no sirve como nombre de carpeta en los assets."""
    if not ID_PATTERN.match(value):
        return "usa solo minúsculas, números y guiones (por ejemplo salsa-cumbia-basico)"
    return None
