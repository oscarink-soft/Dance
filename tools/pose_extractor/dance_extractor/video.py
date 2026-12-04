"""Lectura y escritura de video con ffmpeg.

Las dos pasadas del extractor (detectar poses y luego recortar el ciclo) decodifican el video con
los mismos argumentos, así que el cuadro número i es exactamente el mismo en ambas.
"""
from __future__ import annotations

import json
import shutil
import subprocess
from dataclasses import dataclass
from fractions import Fraction
from pathlib import Path
from typing import Iterable, Iterator

import numpy as np


class VideoError(RuntimeError):
    """ffmpeg o ffprobe no están disponibles o no pudieron leer el video."""


@dataclass(frozen=True)
class VideoInfo:
    width: int  # tal como se ve (ya girado si el teléfono grabó en vertical)
    height: int
    fps: float
    duration_s: float


def require_tool(name: str) -> str:
    path = shutil.which(name)
    if path is None:
        raise VideoError(f"No se encontró {name} en el PATH. Instala ffmpeg (incluye {name}).")
    return path


def _rotation(stream: dict) -> int:
    for side in stream.get("side_data_list", []) or []:
        if "rotation" in side:
            return int(float(side["rotation"]))
    tag = (stream.get("tags") or {}).get("rotate")
    return int(float(tag)) if tag else 0


def _rate(text: str | None) -> float:
    if not text or text in ("0/0", "0"):
        return 0.0
    return float(Fraction(text))


def probe(path: Path) -> VideoInfo:
    ffprobe = require_tool("ffprobe")
    result = subprocess.run(
        [ffprobe, "-v", "error", "-select_streams", "v:0", "-show_streams", "-show_format",
         "-print_format", "json", str(path)],
        capture_output=True, text=True,
    )
    if result.returncode != 0:
        raise VideoError(f"ffprobe no pudo leer {path}: {result.stderr.strip()}")
    data = json.loads(result.stdout)
    streams = data.get("streams") or []
    if not streams:
        raise VideoError(f"{path} no tiene pista de video")
    stream = streams[0]
    width, height = int(stream["width"]), int(stream["height"])
    if abs(_rotation(stream)) % 180 == 90:
        width, height = height, width
    fps = _rate(stream.get("avg_frame_rate")) or _rate(stream.get("r_frame_rate"))
    duration = float(stream.get("duration") or (data.get("format") or {}).get("duration") or 0.0)
    return VideoInfo(width=width, height=height, fps=fps, duration_s=duration)


def output_size(width: int, height: int, max_short: int = 720, max_long: int = 1280) -> tuple[int, int]:
    """Tamaño de salida: conserva la proporción, no agranda y usa medidas pares (H.264)."""
    short, long = min(width, height), max(width, height)
    scale = min(1.0, max_short / short, max_long / long)

    def even(value: float) -> int:
        return max(2, int(round(value / 2.0)) * 2)

    return even(width * scale), even(height * scale)


def _decode_args(path: Path, size: tuple[int, int], fps: int, start_s: float, duration_s: float | None) -> list[str]:
    args = [require_tool("ffmpeg"), "-v", "error", "-nostdin"]
    if start_s > 0:
        args += ["-ss", f"{start_s:.3f}"]
    args += ["-i", str(path)]
    if duration_s is not None:
        args += ["-t", f"{duration_s:.3f}"]
    width, height = size
    args += ["-an", "-vf", f"fps={fps},scale={width}:{height}:flags=area,setsar=1",
             "-f", "rawvideo", "-pix_fmt", "rgb24", "-"]
    return args


def read_frames(
    path: Path,
    size: tuple[int, int],
    fps: int = 30,
    start_s: float = 0.0,
    duration_s: float | None = None,
) -> Iterator[np.ndarray]:
    """Cuadros RGB (alto × ancho × 3) a [fps] constantes: el cuadro i es el instante start_s + i/fps."""
    width, height = size
    frame_bytes = width * height * 3
    process = subprocess.Popen(_decode_args(path, size, fps, start_s, duration_s),
                               stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    assert process.stdout is not None and process.stderr is not None
    try:
        while True:
            chunk = process.stdout.read(frame_bytes)
            if len(chunk) < frame_bytes:
                break
            yield np.frombuffer(chunk, dtype=np.uint8).reshape(height, width, 3)
    finally:
        process.stdout.close()
        error = process.stderr.read().decode(errors="replace").strip()
        process.stderr.close()
        code = process.wait()
    if code != 0:
        raise VideoError(f"ffmpeg no pudo decodificar {path}: {error}")


class VideoWriter:
    """Codifica cuadros RGB en H.264 (yuv420p, sin audio, listo para reproducir desde el inicio)."""

    def __init__(self, path: Path, size: tuple[int, int], rate: Fraction, crf: int = 26):
        width, height = size
        path.parent.mkdir(parents=True, exist_ok=True)
        self.path = path
        self.size = size
        self.frames = 0
        self._process = subprocess.Popen(
            [require_tool("ffmpeg"), "-v", "error", "-nostdin", "-y",
             "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{width}x{height}",
             "-r", f"{rate.numerator}/{rate.denominator}", "-i", "-",
             "-an", "-c:v", "libx264", "-preset", "slow", "-crf", str(crf), "-pix_fmt", "yuv420p",
             "-movflags", "+faststart", str(path)],
            stdin=subprocess.PIPE, stderr=subprocess.PIPE,
        )

    def write(self, frame: np.ndarray) -> None:
        assert self._process.stdin is not None
        height, width = frame.shape[:2]
        if (width, height) != self.size:
            raise ValueError(f"cuadro de {width}x{height}; se esperaba {self.size[0]}x{self.size[1]}")
        self._process.stdin.write(np.ascontiguousarray(frame, dtype=np.uint8).tobytes())
        self.frames += 1

    def close(self) -> None:
        assert self._process.stdin is not None and self._process.stderr is not None
        self._process.stdin.close()
        error = self._process.stderr.read().decode(errors="replace").strip()
        self._process.stderr.close()
        if self._process.wait() != 0:
            raise VideoError(f"ffmpeg no pudo escribir {self.path}: {error}")


def pick_frames(frames: Iterable[np.ndarray], wanted: list[int]) -> Iterator[tuple[int, np.ndarray]]:
    """De una secuencia de cuadros, entrega los de índice [wanted] (en orden; puede repetir)."""
    if any(b < a for a, b in zip(wanted, wanted[1:])):
        raise ValueError("los índices pedidos deben ir en orden")
    position = 0
    for index, frame in enumerate(frames):
        while position < len(wanted) and wanted[position] == index:
            yield position, frame
            position += 1
        if position >= len(wanted):
            return
    if position < len(wanted):
        raise VideoError(f"el video terminó antes del cuadro {wanted[position]}")
