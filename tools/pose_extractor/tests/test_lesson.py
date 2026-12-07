import json
import tempfile
import unittest
from pathlib import Path

import numpy as np

from dance_extractor.lesson import LessonMeta, build_lesson, frame_values, validate_id, validate_lesson, write_lesson
from tests.synthetic_dancer import FORWARD_BACK
from tests.test_footwork import minimal_lesson

REPO = Path(__file__).resolve().parents[3]
BUNDLED = REPO / "app" / "src" / "main" / "assets" / "lessons"


class ValidateLessonTest(unittest.TestCase):
    """Las mismas reglas que LessonParser en la app."""

    def test_las_lecciones_incluidas_en_la_app_son_validas(self):
        files = sorted(BUNDLED.glob("*/lesson.json"))
        self.assertGreaterEqual(len(files), 2)
        for path in files:
            with self.subTest(lesson=path.parent.name):
                self.assertEqual([], validate_lesson(json.loads(path.read_text(encoding="utf-8"))))

    def test_una_leccion_minima_es_valida(self):
        self.assertEqual([], validate_lesson(minimal_lesson()))
        self.assertEqual([], validate_lesson(minimal_lesson(floor=FORWARD_BACK)))

    def test_rechaza_lo_mismo_que_la_app(self):
        cases = {
            "formatVersion 2 no es compatible": minimal_lesson(formatVersion=2),
            "bpm 300 fuera de rango": minimal_lesson(bpm=300),
            "title necesita al menos un idioma": minimal_lesson(title={}),
            "stepCounts solo puede contener tiempos entre 1 y 8": minimal_lesson(stepCounts=[0, 9]),
            "level \"experto\" no es válido": minimal_lesson(level="experto"),
            "video.width y video.height deben ser mayores que 0": minimal_lesson(video={"file": "v.mp4", "width": 0, "height": 10}),
            "la lección no tiene cuadros": minimal_lesson(frames=[]),
            "el cuadro 1 tiene 4 valores": minimal_lesson(frames=[{"t": 0, "p": [0.5] * 132}, {"t": 40, "p": [0.5] * 4}]),
            "el cuadro 1 (t=0) no avanza": minimal_lesson(frames=[{"t": 0, "p": [0.5] * 132}, {"t": 0, "p": [0.5] * 132}]),
            "rhythm.pattern \"son\" no existe; usa \"salsa\" o \"beat\"": minimal_lesson(rhythm={"pattern": "son"}),
            "rhythm.clave debe ser \"2-3\" o \"3-2\" (es \"23\")": minimal_lesson(rhythm={"pattern": "salsa", "clave": "23"}),
            "rhythm necesita pattern": minimal_lesson(rhythm={"clave": "2-3"}),
        }
        for expected, lesson in cases.items():
            with self.subTest(expected=expected):
                errors = validate_lesson(lesson)
                self.assertTrue(any(expected in e for e in errors), errors)

    def test_el_ritmo_es_opcional_y_la_clave_por_defecto_es_2_3(self):
        self.assertEqual([], validate_lesson(minimal_lesson(rhythm={"pattern": "salsa"})))
        self.assertEqual([], validate_lesson(minimal_lesson(rhythm={"pattern": "salsa", "clave": " 3-2 "})))
        self.assertEqual([], validate_lesson(minimal_lesson(rhythm={"pattern": "beat"})))
        self.assertEqual([], validate_lesson(minimal_lesson(rhythm=None)))

    def test_revisa_los_pasos_vistos_desde_arriba(self):
        not_closing = {"start": FORWARD_BACK["start"], "steps": [{"count": 1, "foot": "left", "to": [-8, 16]}]}
        repeated = {"start": FORWARD_BACK["start"], "steps": [{"count": 2, "foot": "left"}, {"count": 2, "foot": "right"}]}
        cases = {
            "el pie left queda en [-8, 16] y empezó en [-8, 0]": not_closing,
            "el tiempo 2 tiene dos pasos": repeated,
            "count 9 fuera de rango": {"start": FORWARD_BACK["start"], "steps": [{"count": 9, "foot": "left"}]},
            "foot \"izq\" no es válido": {"start": FORWARD_BACK["start"], "steps": [{"count": 1, "foot": "izq"}]},
            "floor.steps necesita al menos un paso": {"start": FORWARD_BACK["start"], "steps": []},
            "floor.start.left debe tener 2 números": {"start": {"left": [1], "right": [8, 0]}, "steps": [{"count": 1, "foot": "left"}]},
            "fuera de rango (±300 cm)": {"start": {"left": [-800, 0], "right": [8, 0]}, "steps": [{"count": 1, "foot": "left"}]},
        }
        for expected, floor in cases.items():
            with self.subTest(expected=expected):
                errors = validate_lesson(minimal_lesson(floor=floor))
                self.assertTrue(any(expected in e for e in errors), errors)


class BuildLessonTest(unittest.TestCase):

    def test_arma_una_leccion_valida_con_el_1_en_el_primer_cuadro(self):
        poses = np.full((3, 33, 4), 0.123456)
        poses[..., 3] = 1.2  # la visibilidad se recorta a 1
        meta = LessonMeta(id="salsa-prueba", title={"es": "Prueba"}, bpm=100, description={"es": "Texto"})
        lesson = build_lesson(meta, poses, [0, 33, 67], "video.mp4", (720, 1280), mirrored=True, fps=30,
                              step_counts=[1, 2, 3, 5, 6, 7], floor=FORWARD_BACK, source={"kind": "mediapipe"})
        self.assertEqual([], validate_lesson(lesson))
        self.assertEqual(0, lesson["firstCountMs"])
        self.assertTrue(lesson["video"]["mirrored"])
        self.assertEqual([0.1235, 0.1235, 0.1235, 1.0], lesson["frames"][0]["p"][:4])
        self.assertEqual(list(lesson)[-1], "frames")  # los cuadros, al final, como en las de ejemplo

        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "salsa-prueba" / "lesson.json"
            write_lesson(lesson, path)
            self.assertEqual(lesson, json.loads(path.read_text(encoding="utf-8")))

    def test_escribe_el_ritmo_de_salsa_con_su_clave(self):
        poses = np.zeros((2, 33, 4))
        args = dict(poses=poses, times_ms=[0, 33], video_file="video.mp4", video_size=(720, 1280), mirrored=False,
                    fps=30, step_counts=[1, 5], floor=None, source={"kind": "mediapipe"})
        salsa = build_lesson(LessonMeta(id="salsa-prueba", title={"es": "Prueba"}, bpm=100), **args)
        self.assertEqual({"pattern": "salsa", "clave": "2-3"}, salsa["rhythm"])
        tres_dos = build_lesson(LessonMeta(id="salsa-prueba", title={"es": "Prueba"}, bpm=100, clave="3-2"), **args)
        self.assertEqual({"pattern": "salsa", "clave": "3-2"}, tres_dos["rhythm"])
        self.assertEqual([], validate_lesson(tres_dos))
        # Otro estilo: sin campo; la app toca una campana en cada tiempo.
        bachata = build_lesson(LessonMeta(id="bachata-prueba", title={"es": "Prueba"}, bpm=120, style="bachata"), **args)
        self.assertNotIn("rhythm", bachata)

    def test_no_escribe_menos_cero(self):
        pose = np.zeros((33, 4))
        pose[0, 2] = -0.00001
        self.assertEqual("0.0", repr(frame_values(pose)[2]))

    def test_el_id_sirve_de_carpeta(self):
        self.assertIsNone(validate_id("salsa-basico-2"))
        for bad in ("Salsa", "salsa basico", "salsa_basico", "-salsa", ""):
            with self.subTest(bad=bad):
                self.assertIsNotNone(validate_id(bad))


if __name__ == "__main__":
    unittest.main()
