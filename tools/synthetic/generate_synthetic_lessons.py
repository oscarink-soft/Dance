#!/usr/bin/env python3
"""Genera lecciones de ejemplo con datos sintéticos para la app Dance.

Construye un esqueleto de 33 puntos (mismo orden que MediaPipe Pose Landmarker)
que ejecuta un paso básico de salsa, y escribe por cada lección:

  <salida>/<id>/lesson.json   secuencia de poses + metadatos (formatVersion 1)
  <salida>/<id>/video.mp4     video simple de la silueta (requiere ffmpeg y Pillow)

Los datos son deterministas: ejecutar el script dos veces produce los mismos JSON.

Uso:
  python3 tools/synthetic/generate_synthetic_lessons.py            # escribe en app/src/main/assets/lessons
  python3 tools/synthetic/generate_synthetic_lessons.py --no-video # solo JSON
"""
from __future__ import annotations

import argparse
import json
import math
import shutil
import subprocess
import sys
from dataclasses import dataclass, field
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_OUT = REPO_ROOT / "app" / "src" / "main" / "assets" / "lessons"
FONT_PATH = REPO_ROOT / "app" / "src" / "main" / "res" / "font" / "bricolage_grotesque_extrabold.ttf"

FORMAT_VERSION = 1
VIDEO_W, VIDEO_H = 720, 1280
FPS = 30

# Índices de MediaPipe Pose Landmarker (33 puntos).
NOSE = 0
LEFT_EYE_INNER, LEFT_EYE, LEFT_EYE_OUTER = 1, 2, 3
RIGHT_EYE_INNER, RIGHT_EYE, RIGHT_EYE_OUTER = 4, 5, 6
LEFT_EAR, RIGHT_EAR = 7, 8
MOUTH_LEFT, MOUTH_RIGHT = 9, 10
LEFT_SHOULDER, RIGHT_SHOULDER = 11, 12
LEFT_ELBOW, RIGHT_ELBOW = 13, 14
LEFT_WRIST, RIGHT_WRIST = 15, 16
LEFT_PINKY, RIGHT_PINKY = 17, 18
LEFT_INDEX, RIGHT_INDEX = 19, 20
LEFT_THUMB, RIGHT_THUMB = 21, 22
LEFT_HIP, RIGHT_HIP = 23, 24
LEFT_KNEE, RIGHT_KNEE = 25, 26
LEFT_ANKLE, RIGHT_ANKLE = 27, 28
LEFT_HEEL, RIGHT_HEEL = 29, 30
LEFT_FOOT_INDEX, RIGHT_FOOT_INDEX = 31, 32
LANDMARK_COUNT = 33

# Proporciones del cuerpo en píxeles del video (persona de frente a la cámara).
# La izquierda de la persona aparece a la DERECHA de la imagen (x mayor).
CX = VIDEO_W / 2
HIP_Y = 640.0
HIP_HALF = 45.0
TORSO = 290.0
SHOULDER_HALF = 80.0
NECK_TO_NOSE = 95.0
UPPER_ARM = 150.0
FOREARM = 135.0
THIGH = 215.0
SHIN = 210.0
ANKLE_REST_Y = 1062.0
ANKLE_HALF = 42.0


@dataclass
class Key:
    """Pose clave en un tiempo de la cuenta. Desplazamientos en píxeles; z normalizado."""

    left_ankle: tuple[float, float, float] = (0.0, 0.0, 0.0)
    right_ankle: tuple[float, float, float] = (0.0, 0.0, 0.0)
    hip_shift: float = 0.0  # + hacia la izquierda de la persona (x mayor)
    arm_sway: float = 0.0  # desplazamiento lateral de las manos


@dataclass
class LessonSpec:
    id: str
    order: int
    title: str
    description: str
    bpm: int
    arms: str  # "waist" o "open"
    keys: list[Key] = field(default_factory=list)  # 8 poses, tiempos 1..8
    step_counts: tuple[int, ...] = (1, 2, 3, 5, 6, 7)
    floor: dict | None = None  # pasos vistos desde arriba (ver docs/formato-leccion.md)


# Vista superior: centímetros, x hacia la derecha de la persona, y hacia adelante.
# La escala de la figura es de unos 0.19 cm por píxel del video (persona de ~1.70 m en ~900 px):
# los tobillos están a 42 px del centro (8 cm), z = −0.12 equivale a 86 px (16 cm) y 70 px a 13 cm.
FEET_START = {"left": [-8, 0], "right": [8, 0]}


LESSONS = [
    LessonSpec(
        id="salsa-basico-adelante-atras",
        order=1,
        title="Básico adelante y atrás",
        description=(
            "El paso base de la salsa en línea. Adelante con el pie izquierdo en el 1, "
            "atrás con el derecho en el 5. En el 4 y el 8 haces una pausa."
        ),
        bpm=100,
        arms="waist",
        keys=[
            Key(left_ankle=(0, 28, -0.12), right_ankle=(0, -6, 0), hip_shift=12),   # 1
            Key(left_ankle=(0, 22, -0.12), hip_shift=-12),                            # 2
            Key(hip_shift=8),                                                         # 3
            Key(hip_shift=4),                                                         # 4 pausa
            Key(right_ankle=(0, -22, 0.12), left_ankle=(0, -6, 0), hip_shift=-12),   # 5
            Key(right_ankle=(0, -18, 0.12), hip_shift=12),                            # 6
            Key(hip_shift=-8),                                                        # 7
            Key(hip_shift=-4),                                                        # 8 pausa
        ],
        floor={
            "start": FEET_START,
            "steps": [
                {"count": 1, "foot": "left", "to": [-8, 16]},
                {"count": 2, "foot": "right"},
                {"count": 3, "foot": "left", "to": [-8, 0]},
                {"count": 5, "foot": "right", "to": [8, -16]},
                {"count": 6, "foot": "left"},
                {"count": 7, "foot": "right", "to": [8, 0]},
            ],
        },
    ),
    LessonSpec(
        id="salsa-basico-lateral",
        order=2,
        title="Básico lateral",
        description=(
            "Paso hacia los lados con los brazos abiertos a la altura del pecho. "
            "Izquierda en el 1, derecha en el 5; el peso cambia de pie en cada tiempo."
        ),
        bpm=96,
        arms="open",
        keys=[
            Key(left_ankle=(70, 0, 0), right_ankle=(0, -6, 0), hip_shift=16, arm_sway=12),   # 1
            Key(left_ankle=(64, -6, 0), hip_shift=-6, arm_sway=4),                          # 2
            Key(hip_shift=8, arm_sway=0),                                                   # 3
            Key(hip_shift=4),                                                               # 4 pausa
            Key(right_ankle=(-70, 0, 0), left_ankle=(0, -6, 0), hip_shift=-16, arm_sway=-12),  # 5
            Key(right_ankle=(-64, -6, 0), hip_shift=6, arm_sway=-4),                        # 6
            Key(hip_shift=-8),                                                              # 7
            Key(hip_shift=-4),                                                              # 8 pausa
        ],
        floor={
            "start": FEET_START,
            "steps": [
                {"count": 1, "foot": "left", "to": [-21, 0]},
                {"count": 2, "foot": "right"},
                {"count": 3, "foot": "left", "to": [-8, 0]},
                {"count": 5, "foot": "right", "to": [21, 0]},
                {"count": 6, "foot": "left"},
                {"count": 7, "foot": "right", "to": [8, 0]},
            ],
        },
    ),
]


def smoothstep(t: float) -> float:
    return t * t * (3 - 2 * t)


def lerp(a: float, b: float, t: float) -> float:
    return a + (b - a) * t


def lerp3(a, b, t):
    return tuple(lerp(x, y, t) for x, y in zip(a, b))


def interpolate_key(keys: list[Key], beat_position: float) -> Key:
    """beat_position en [0, 8): 0 = tiempo 1. Interpola entre poses clave consecutivas."""
    i = int(math.floor(beat_position)) % len(keys)
    j = (i + 1) % len(keys)
    t = smoothstep(beat_position - math.floor(beat_position))
    a, b = keys[i], keys[j]
    return Key(
        left_ankle=lerp3(a.left_ankle, b.left_ankle, t),
        right_ankle=lerp3(a.right_ankle, b.right_ankle, t),
        hip_shift=lerp(a.hip_shift, b.hip_shift, t),
        arm_sway=lerp(a.arm_sway, b.arm_sway, t),
    )


def knee_position(hip, ankle, side: float):
    """Rodilla por cinemática inversa simple: si la pierna se acorta, la rodilla avanza hacia la cámara."""
    (hx, hy, hz), (ax, ay, az) = hip, ankle
    dx, dy, dz_px = ax - hx, ay - hy, (az - hz) * VIDEO_W
    reach = math.sqrt(dx * dx + dy * dy + dz_px * dz_px)
    ratio = THIGH / (THIGH + SHIN)
    along = min(reach * ratio, THIGH)
    forward_px = math.sqrt(max(0.0, THIGH * THIGH - along * along))
    kx = hx + dx * ratio + side * forward_px * 0.15
    ky = hy + dy * ratio
    kz = hz + (az - hz) * ratio - forward_px / VIDEO_W
    return kx, ky, kz


def build_pose(spec: LessonSpec, beat_position: float) -> list[tuple[float, float, float, float]]:
    k = interpolate_key(spec.keys, beat_position)
    pts: list[tuple[float, float, float] | None] = [None] * LANDMARK_COUNT

    # Cadera: se desplaza hacia la pierna de apoyo y la cadera de ese lado sube un poco.
    hip_cx = CX + k.hip_shift
    tilt = max(-1.0, min(1.0, k.hip_shift / 16.0)) * 6.0
    pts[LEFT_HIP] = (hip_cx + HIP_HALF, HIP_Y - tilt, 0.0)
    pts[RIGHT_HIP] = (hip_cx - HIP_HALF, HIP_Y + tilt, 0.0)

    # Hombros: contrabalanceo suave.
    sh_cx = hip_cx - k.hip_shift * 0.35
    sh_y = HIP_Y - TORSO
    pts[LEFT_SHOULDER] = (sh_cx + SHOULDER_HALF, sh_y + tilt * 0.4, -0.02)
    pts[RIGHT_SHOULDER] = (sh_cx - SHOULDER_HALF, sh_y - tilt * 0.4, -0.02)

    # Cabeza.
    nx, ny = sh_cx - k.hip_shift * 0.1, sh_y - NECK_TO_NOSE
    face = {
        NOSE: (0, 0), LEFT_EYE_INNER: (10, -12), LEFT_EYE: (18, -13), LEFT_EYE_OUTER: (26, -12),
        RIGHT_EYE_INNER: (-10, -12), RIGHT_EYE: (-18, -13), RIGHT_EYE_OUTER: (-26, -12),
        LEFT_EAR: (48, -2), RIGHT_EAR: (-48, -2), MOUTH_LEFT: (14, 22), MOUTH_RIGHT: (-14, 22),
    }
    for idx, (fx, fy) in face.items():
        z = -0.32 if idx in (NOSE, MOUTH_LEFT, MOUTH_RIGHT) else -0.28
        if idx in (LEFT_EAR, RIGHT_EAR):
            z = -0.12
        pts[idx] = (nx + fx, ny + fy, z)

    # Brazos.
    for side, sh, el, wr, pinky, index, thumb in (
        (1.0, LEFT_SHOULDER, LEFT_ELBOW, LEFT_WRIST, LEFT_PINKY, LEFT_INDEX, LEFT_THUMB),
        (-1.0, RIGHT_SHOULDER, RIGHT_ELBOW, RIGHT_WRIST, RIGHT_PINKY, RIGHT_INDEX, RIGHT_THUMB),
    ):
        sx, sy, _ = pts[sh]
        if spec.arms == "open":
            # Codos abiertos, manos a la altura del pecho.
            ex, ey = sx + side * 70, sy + 118
            wx, wy = ex + side * 52 + k.arm_sway, ey - 92
            ez, wz = -0.06, -0.16
        else:
            # Codos un poco separados del cuerpo, antebrazos hacia delante y arriba (altura de la cintura).
            ex, ey = sx + side * 44, sy + 132
            wx, wy = ex + side * 10 + k.arm_sway, ey - 44 + abs(k.hip_shift) * 0.3
            ez, wz = -0.04, -0.30
        pts[el] = (ex, ey, ez)
        pts[wr] = (wx, wy, wz)
        ux, uy = wx - ex, wy - ey
        n = math.hypot(ux, uy) or 1.0
        ux, uy = ux / n, uy / n
        px, py = -uy * side, ux * side
        pts[pinky] = (wx + ux * 26 - px * 9, wy + uy * 26 - py * 9, wz - 0.02)
        pts[index] = (wx + ux * 32 + px * 6, wy + uy * 32 + py * 6, wz - 0.03)
        pts[thumb] = (wx + ux * 16 + px * 14, wy + uy * 16 + py * 14, wz - 0.03)

    # Piernas.
    for side, hip, knee, ankle, heel, foot, offset in (
        (1.0, LEFT_HIP, LEFT_KNEE, LEFT_ANKLE, LEFT_HEEL, LEFT_FOOT_INDEX, k.left_ankle),
        (-1.0, RIGHT_HIP, RIGHT_KNEE, RIGHT_ANKLE, RIGHT_HEEL, RIGHT_FOOT_INDEX, k.right_ankle),
    ):
        ax = CX + side * ANKLE_HALF + offset[0]
        ay = ANKLE_REST_Y + offset[1]
        az = offset[2]
        pts[ankle] = (ax, ay, az)
        pts[knee] = knee_position(pts[hip], pts[ankle], side)
        closer = max(0.0, -az) * 50  # el pie adelantado se ve más grande
        pts[heel] = (ax - side * 2, ay + 22, az + 0.02)
        pts[foot] = (ax + side * 6, ay + 38 + closer, az - 0.06)

    out = []
    for idx, p in enumerate(pts):
        assert p is not None, idx
        x, y, z = p
        visibility = 0.95 if idx <= MOUTH_RIGHT else 0.99
        out.append((x / VIDEO_W, y / VIDEO_H, z, visibility))
    return out


def lesson_frames(spec: LessonSpec) -> list[dict]:
    beat_ms = 60000.0 / spec.bpm
    cycle_ms = beat_ms * 8
    n = int(round(cycle_ms * FPS / 1000.0))
    frames = []
    for i in range(n):
        t_ms = i * 1000.0 / FPS
        pose = build_pose(spec, t_ms / beat_ms)
        flat: list[float] = []
        for x, y, z, v in pose:
            flat.extend((round(x, 4), round(y, 4), round(z, 4), round(v, 2)))
        frames.append({"t": int(round(t_ms)), "p": flat})
    return frames


def lesson_json(spec: LessonSpec, frames: list[dict]) -> dict:
    return {
        "formatVersion": FORMAT_VERSION,
        "id": spec.id,
        "order": spec.order,
        "style": "salsa",
        "level": "beginner",
        "title": {"es": spec.title},
        "description": {"es": spec.description},
        "bpm": spec.bpm,
        "countsPerCycle": 8,
        "stepCounts": list(spec.step_counts),
        "firstCountMs": 0,
        "video": {"file": "video.mp4", "width": VIDEO_W, "height": VIDEO_H, "mirrored": False},
        "source": {"kind": "synthetic", "generator": "tools/synthetic/generate_synthetic_lessons.py"},
        "fps": FPS,
        **({"floor": spec.floor} if spec.floor else {}),
        "frames": frames,
    }


BONES = [
    (LEFT_SHOULDER, RIGHT_SHOULDER), (LEFT_HIP, RIGHT_HIP),
    (LEFT_SHOULDER, LEFT_HIP), (RIGHT_SHOULDER, RIGHT_HIP),
    (LEFT_SHOULDER, LEFT_ELBOW), (LEFT_ELBOW, LEFT_WRIST),
    (RIGHT_SHOULDER, RIGHT_ELBOW), (RIGHT_ELBOW, RIGHT_WRIST),
    (LEFT_HIP, LEFT_KNEE), (LEFT_KNEE, LEFT_ANKLE), (LEFT_ANKLE, LEFT_FOOT_INDEX), (LEFT_ANKLE, LEFT_HEEL),
    (RIGHT_HIP, RIGHT_KNEE), (RIGHT_KNEE, RIGHT_ANKLE), (RIGHT_ANKLE, RIGHT_FOOT_INDEX), (RIGHT_ANKLE, RIGHT_HEEL),
]


def render_video(spec: LessonSpec, frames: list[dict], path: Path) -> None:
    from PIL import Image, ImageDraw, ImageFont

    ffmpeg = shutil.which("ffmpeg")
    if ffmpeg is None:
        raise RuntimeError("No se encontró ffmpeg en el PATH.")
    big = ImageFont.truetype(str(FONT_PATH), 150)
    small = ImageFont.truetype(str(FONT_PATH), 30)
    bg, ink, brand = (255, 248, 239), (31, 26, 22), (240, 122, 30)
    beat_ms = 60000.0 / spec.bpm

    cmd = [
        ffmpeg, "-loglevel", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24",
        "-s", f"{VIDEO_W}x{VIDEO_H}", "-r", str(FPS), "-i", "-",
        "-c:v", "libx264", "-preset", "veryslow", "-crf", "32", "-pix_fmt", "yuv420p",
        "-movflags", "+faststart", str(path),
    ]
    proc = subprocess.Popen(cmd, stdin=subprocess.PIPE)
    assert proc.stdin is not None
    for frame in frames:
        p = frame["p"]
        pts = [(p[i * 4] * VIDEO_W, p[i * 4 + 1] * VIDEO_H) for i in range(LANDMARK_COUNT)]
        img = Image.new("RGB", (VIDEO_W, VIDEO_H), bg)
        d = ImageDraw.Draw(img)
        count = int(frame["t"] // beat_ms) % 8 + 1
        d.text((VIDEO_W - 48, 40), str(count), font=big, fill=brand if count in spec.step_counts else ink, anchor="ra")
        d.text((48, VIDEO_H - 70), "DATOS SINTÉTICOS", font=small, fill=ink)
        for a, b in BONES:
            d.line([pts[a], pts[b]], fill=ink, width=20, joint="curve")
        for q in pts[LEFT_SHOULDER:]:
            d.ellipse([q[0] - 10, q[1] - 10, q[0] + 10, q[1] + 10], fill=ink)
        hx = (pts[LEFT_EAR][0] + pts[RIGHT_EAR][0]) / 2
        hy = pts[NOSE][1] - 6
        d.ellipse([hx - 52, hy - 60, hx + 52, hy + 56], fill=ink)
        proc.stdin.write(img.tobytes())
    proc.stdin.close()
    if proc.wait() != 0:
        raise RuntimeError(f"ffmpeg falló al generar {path}")


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT, help="Carpeta de lecciones (por defecto, los assets de la app)")
    parser.add_argument("--no-video", action="store_true", help="No generar video.mp4")
    args = parser.parse_args(argv)

    for spec in LESSONS:
        folder = args.out / spec.id
        folder.mkdir(parents=True, exist_ok=True)
        frames = lesson_frames(spec)
        data = lesson_json(spec, frames)
        (folder / "lesson.json").write_text(
            json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8"
        )
        if not args.no_video:
            render_video(spec, frames, folder / "video.mp4")
        print(f"{spec.id}: {len(frames)} cuadros, {frames[-1]['t'] / 1000:.2f} s -> {folder}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
