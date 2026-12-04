"""Extracción de lecciones para la app Dance a partir del video de un instructor.

Módulos:
  landmarks  índices de los 33 puntos de MediaPipe Pose Landmarker
  video      lectura y escritura de video con ffmpeg
  detect     detección de poses con MediaPipe (modo VIDEO)
  signal     relleno de huecos y suavizado sin desfase
  cycle      elección del ciclo de la cuenta, bucle sin saltos y revisión del bpm
  footwork   propuesta de los pasos vistos desde arriba (`floor`)
  lesson     armado y validación de lesson.json (formato 1)
  pipeline   el proceso completo, usado por extract_lesson.py
"""
