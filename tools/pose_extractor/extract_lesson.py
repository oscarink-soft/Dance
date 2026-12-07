#!/usr/bin/env python3
"""Convierte el video de un instructor en una lección para la app Dance.

Detecta la pose del instructor en cada cuadro con MediaPipe Pose Landmarker (el mismo modelo que
usa la app), elige la vuelta de la cuenta más representativa, la recorta y escribe:

  <salida>/lesson.json   poses de una vuelta + metadatos (formatVersion 1), con el 1 en el cuadro 0
  <salida>/video.mp4     la misma vuelta del video, sin audio

También propone los pasos vistos desde arriba (`floor`) para revisarlos en la app.

Ejemplo:
  python3 tools/pose_extractor/extract_lesson.py clase.mp4 --bpm 100 --first-count 3.25 \\
      --id salsa-basico-cruzado --title "Básico cruzado"

Por defecto escribe en app/src/main/assets/lessons/<id>/.
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from dance_extractor.footwork import describe_floor  # noqa: E402
from dance_extractor.lesson import BPM_RANGE, CLAVES, DEFAULT_CLAVE, LEVELS, SALSA, LessonMeta, validate_id  # noqa: E402
from dance_extractor.pipeline import (DEFAULT_LESSONS, DEFAULT_MODEL, ExtractionError, ExtractOptions,  # noqa: E402
                                      ExtractResult, extract)
from dance_extractor.video import VideoError  # noqa: E402


def parse_counts(text: str) -> list[int]:
    try:
        return [int(part) for part in text.replace(" ", "").split(",") if part]
    except ValueError as error:
        raise argparse.ArgumentTypeError("usa números separados por comas, por ejemplo 1,2,3,5,6,7") from error


def parse_cycle(text: str) -> int | None:
    if text == "auto":
        return None
    try:
        value = int(text)
    except ValueError as error:
        raise argparse.ArgumentTypeError("usa auto o un número de vuelta (1, 2, …)") from error
    if value < 1:
        raise argparse.ArgumentTypeError("la primera vuelta es la 1")
    return value


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("video", type=Path, help="video del instructor, de frente a la cámara")
    timing = parser.add_argument_group("cuenta")
    timing.add_argument("--bpm", type=int, required=True, help="tiempos por minuto de la música (40–240)")
    timing.add_argument("--first-count", type=float, required=True, metavar="SEGUNDOS",
                        help="segundo del video en el que cae un 1 (cuando el pie llega al piso)")
    timing.add_argument("--counts", type=int, default=8, help="tiempos por vuelta (por defecto 8)")
    timing.add_argument("--cycle", type=parse_cycle, default=None, metavar="auto|N",
                        help="vuelta a recortar: 1 es la que empieza en --first-count (por defecto, la más representativa)")
    timing.add_argument("--step-counts", type=parse_counts, default=None, metavar="1,2,3,5,6,7",
                        help="tiempos con paso (por defecto, los que salen de la vista superior)")
    lesson = parser.add_argument_group("lección")
    lesson.add_argument("--id", required=True, help="identificador y nombre de la carpeta (minúsculas y guiones)")
    lesson.add_argument("--title", required=True, help="título en español")
    lesson.add_argument("--title-en", help="título en inglés")
    lesson.add_argument("--description", default="", help="descripción en español")
    lesson.add_argument("--description-en", help="descripción en inglés")
    lesson.add_argument("--style", default=SALSA)
    lesson.add_argument("--clave", choices=CLAVES, default=None,
                        help=f"sentido de la clave en el ritmo que toca la app (solo salsa; por defecto {DEFAULT_CLAVE})")
    lesson.add_argument("--level", default="beginner", choices=LEVELS)
    lesson.add_argument("--order", type=int, default=100, help="posición en la lista (menor va primero)")
    video = parser.add_argument_group("video")
    video.add_argument("--mirrored", action="store_true", help="el video está espejado (grabado con la cámara frontal)")
    video.add_argument("--start", type=float, default=0.0, metavar="SEGUNDOS", help="analizar desde este segundo")
    video.add_argument("--end", type=float, default=None, metavar="SEGUNDOS", help="analizar hasta este segundo")
    video.add_argument("--model", type=Path, default=DEFAULT_MODEL, help="modelo .task de MediaPipe (por defecto, el de la app)")
    floor = parser.add_mutually_exclusive_group()
    floor.add_argument("--floor", type=Path, metavar="ARCHIVO.json", help="usar estos pasos vistos desde arriba en lugar de la propuesta")
    floor.add_argument("--no-floor", action="store_true", help="no incluir la vista superior")
    out = parser.add_argument_group("salida")
    out.add_argument("--out", type=Path, default=None, help="carpeta de la lección (por defecto, la de los assets de la app)")
    out.add_argument("--force", action="store_true", help="reemplazar la lección si la carpeta ya existe")
    out.add_argument("--preview", type=Path, default=None, metavar="ARCHIVO.mp4",
                     help="además, un video con el esqueleto y la cuenta dibujados, para revisar")
    return parser


def check_args(parser: argparse.ArgumentParser, args: argparse.Namespace) -> None:
    if not args.video.is_file():
        parser.error(f"no existe el video {args.video}")
    if args.bpm not in BPM_RANGE:
        parser.error(f"--bpm debe estar entre {BPM_RANGE.start} y {BPM_RANGE.stop - 1}")
    if not 1 <= args.counts <= 16:
        parser.error("--counts debe estar entre 1 y 16")
    if problem := validate_id(args.id):
        parser.error(f"--id {args.id}: {problem}")
    if args.step_counts is not None and any(not 1 <= c <= args.counts for c in args.step_counts):
        parser.error(f"--step-counts solo puede tener tiempos entre 1 y {args.counts}")
    if args.end is not None and args.end <= args.start:
        parser.error("--end debe ser mayor que --start")
    if not args.start <= args.first_count:
        parser.error("--first-count debe estar dentro del tramo analizado (después de --start)")
    if args.clave is not None and args.style != SALSA:
        parser.error(f"--clave solo aplica a --style {SALSA}")
    if args.preview is not None and args.preview.suffix.lower() != ".mp4":
        parser.error("--preview debe terminar en .mp4")


def load_floor(path: Path) -> dict:
    data = json.loads(path.read_text(encoding="utf-8"))
    # Acepta tanto {"start":…, "steps":…} como un lesson.json completo.
    return data.get("floor", data) if isinstance(data, dict) else data


def print_report(result: ExtractResult, counts: int) -> None:
    lesson = result.lesson
    print()
    print(f"Lección {lesson['id']}: {len(lesson['frames'])} cuadros, {lesson['bpm']} bpm")
    print(f"  {result.lesson_path}")
    print(f"  {result.video_path}")
    print()
    print("Vueltas (1 = la que empieza en --first-count):")
    print("  vuelta  inicio   persona  piernas  diferencia")
    for quality in result.qualities:
        mark = "  <- elegida" if quality.number == result.chosen.number else ""
        if not quality.typical and quality.usable:
            mark += "  (atípica, no entra en la vista superior)"
        deviation = f"{quality.deviation:.2f}" if quality.deviation != float("inf") else "-"
        print(f"  {quality.number + 1:>6}  {quality.start_s:6.2f}s  {quality.coverage:6.0%}  "
              f"{quality.visibility:7.2f}  {deviation:>10}{mark}")
    print("  (persona: cuadros con la persona detectada; piernas: visibilidad media de 0 a 1;")
    print("   diferencia: distancia media al baile típico, en largos de torso)")
    if result.tempo is not None:
        print(f"\nRepetición del movimiento: ~{result.tempo.bpm:.1f} bpm (parecido entre vueltas {result.tempo.correlation:.2f})")
    floor = lesson.get("floor")
    if floor is not None:
        origin = "propuesta" if result.floor is not None else "de archivo"
        used = f", con {result.floor.cycles_used} vuelta(s)" if result.floor is not None else ""
        print(f"\nVista superior ({origin}{used}); salida: izquierdo {floor['start']['left']}, derecho {floor['start']['right']} cm")
        for line in describe_floor(floor):
            print(f"  {line}")
        steps = {step["count"] for step in floor["steps"]}
        pauses = [str(c) for c in range(1, counts + 1) if c not in steps]
        if pauses:
            print(f"  pausa en: {', '.join(pauses)}")
        if result.floor is not None:
            print("  Revísala en el detalle de la lección antes de publicarla: la profundidad es la medida menos precisa.")
    else:
        print("\nSin vista superior.")
    print(f"stepCounts: {lesson['stepCounts']}")
    if "rhythm" in lesson:
        print(f"Ritmo en la app: {lesson['rhythm']['pattern']}, clave {lesson['rhythm']['clave']}")
    if result.warnings:
        print("\nAvisos:")
        for warning in result.warnings:
            print(f"  - {warning}")


def main(argv: list[str]) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    check_args(parser, args)
    out_dir = args.out if args.out is not None else DEFAULT_LESSONS / args.id
    if out_dir.exists() and any(out_dir.iterdir()) and not args.force:
        parser.error(f"la carpeta {out_dir} ya existe; usa --force para reemplazar la lección")

    title = {"es": args.title, **({"en": args.title_en} if args.title_en else {})}
    description = {"es": args.description} if args.description else {}
    if args.description_en:
        description["en"] = args.description_en
    floor: str | dict = "off" if args.no_floor else "auto"
    if args.floor is not None:
        floor = load_floor(args.floor)
    options = ExtractOptions(
        video=args.video,
        out_dir=out_dir,
        meta=LessonMeta(id=args.id, title=title, bpm=args.bpm, description=description, style=args.style,
                        level=args.level, order=args.order, counts=args.counts, clave=args.clave or DEFAULT_CLAVE),
        first_count_s=args.first_count,
        mirrored=args.mirrored,
        cycle=args.cycle,
        step_counts=args.step_counts,
        floor=floor,
        start_s=args.start,
        end_s=args.end,
        model=args.model,
        preview=args.preview,
    )
    try:
        result = extract(options)
    except (ExtractionError, VideoError, FileNotFoundError) as error:
        print(f"error: {error}", file=sys.stderr)
        return 1
    print_report(result, args.counts)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
