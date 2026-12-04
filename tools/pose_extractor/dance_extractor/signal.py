"""Limpieza de las series de puntos: relleno de huecos cortos y suavizado sin desfase.

Todas las funciones trabajan sobre el eje 0 (el tiempo) y aceptan arreglos de cualquier forma.
"""
from __future__ import annotations

import math
import warnings

import numpy as np


def _runs(mask: np.ndarray) -> list[tuple[int, int]]:
    """Tramos [inicio, fin) donde [mask] es verdadero."""
    runs = []
    start = None
    for index, value in enumerate(mask):
        if value and start is None:
            start = index
        elif not value and start is not None:
            runs.append((start, index))
            start = None
    if start is not None:
        runs.append((start, len(mask)))
    return runs


def fill_gaps(values: np.ndarray, max_gap: int) -> np.ndarray:
    """Rellena por interpolación lineal los huecos (NaN en el cuadro) de hasta [max_gap] cuadros
    que tienen datos a ambos lados. Los huecos largos y los de los extremos quedan en NaN."""
    out = np.array(values, dtype=np.float64, copy=True)
    flat = out.reshape(out.shape[0], -1)
    missing = np.isnan(flat).any(axis=1)
    for start, end in _runs(missing):
        if start == 0 or end == len(missing) or end - start > max_gap:
            continue
        before, after = flat[start - 1], flat[end]
        for index in range(start, end):
            t = (index - start + 1) / (end - start + 1)
            flat[index] = before + (after - before) * t
    return out


def gaussian_kernel(sigma: float) -> np.ndarray:
    radius = max(1, int(math.ceil(3 * sigma)))
    x = np.arange(-radius, radius + 1, dtype=np.float64)
    kernel = np.exp(-0.5 * (x / sigma) ** 2)
    return kernel / kernel.sum()


def smooth(values: np.ndarray, sigma: float) -> np.ndarray:
    """Suavizado gaussiano centrado (no adelanta ni atrasa los movimientos). Cada tramo sin NaN se
    suaviza por separado; en los bordes se repite el valor extremo. sigma en cuadros; 0 = sin cambio."""
    out = np.array(values, dtype=np.float64, copy=True)
    if sigma <= 0:
        return out
    flat = out.reshape(out.shape[0], -1)
    kernel = gaussian_kernel(sigma)
    radius = len(kernel) // 2
    valid = ~np.isnan(flat).any(axis=1)
    for start, end in _runs(valid):
        segment = flat[start:end]
        padded = np.concatenate([np.repeat(segment[:1], radius, axis=0), segment,
                                 np.repeat(segment[-1:], radius, axis=0)])
        for column in range(segment.shape[1]):
            flat[start:end, column] = np.convolve(padded[:, column], kernel, mode="valid")
    return out


def window_mean(values: np.ndarray, center: float, half_width: float) -> np.ndarray:
    """Promedio de los cuadros entre center ± half_width (en cuadros), ignorando NaN."""
    low = max(0, int(math.floor(center - half_width)))
    high = min(values.shape[0], int(math.ceil(center + half_width)) + 1)
    if high <= low:
        return np.full(values.shape[1:], np.nan)
    with warnings.catch_warnings():
        warnings.simplefilter("ignore", RuntimeWarning)  # promedio de solo NaN: queda NaN
        return np.nanmean(values[low:high], axis=0)


def fill_all(values: np.ndarray) -> tuple[np.ndarray, int]:
    """Rellena todos los huecos: los internos por interpolación y los de los extremos repitiendo el
    cuadro válido más cercano. Devuelve el resultado y cuántos cuadros se rellenaron."""
    out = fill_gaps(values, max_gap=values.shape[0])
    flat = out.reshape(out.shape[0], -1)
    missing = np.isnan(flat).any(axis=1)
    filled = int(np.isnan(np.reshape(values, (values.shape[0], -1))).any(axis=1).sum())
    if missing.all():
        raise ValueError("no hay ningún cuadro con datos")
    valid = np.flatnonzero(~missing)
    flat[: valid[0]] = flat[valid[0]]
    flat[valid[-1] + 1:] = flat[valid[-1]]
    return out, filled
