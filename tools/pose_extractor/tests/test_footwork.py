import unittest

import numpy as np

from dance_extractor.cycle import Timing
from dance_extractor.footwork import describe_floor, plan_steps, propose_floor
from dance_extractor.lesson import validate_lesson
from tests.synthetic_dancer import FORWARD_BACK, LATERAL, world_sequence

FPS = 30


def propose(floor, bpm=100, cycles=4, **kwargs):
    first_count = 1.2
    timing = Timing(bpm, 8, first_count)
    seconds = first_count + (cycles + 0.5) * timing.cycle_s
    world = world_sequence(floor, bpm, seconds, first_count, fps=FPS, **kwargs)
    return propose_floor(world, FPS, 0.0, timing, list(range(cycles)))


def assert_same_floor(test, expected, actual, tolerance_cm=1.0):
    test.assertIsNotNone(actual)
    test.assertEqual(
        [(s["count"], s["foot"], "to" in s) for s in expected["steps"]],
        [(s["count"], s["foot"], "to" in s) for s in actual["steps"]],
    )
    for foot in ("left", "right"):
        np.testing.assert_allclose(actual["start"][foot], expected["start"][foot], atol=tolerance_cm)
    for want, got in zip(expected["steps"], actual["steps"]):
        if "to" in want:
            np.testing.assert_allclose(got["to"], want["to"], atol=tolerance_cm, err_msg=f"tiempo {want['count']}")


class ProposeFloorTest(unittest.TestCase):

    def test_basico_adelante_y_atras_sin_ruido(self):
        proposal = propose(FORWARD_BACK)
        self.assertEqual(4, proposal.cycles_used)
        self.assertEqual([], proposal.warnings)
        assert_same_floor(self, FORWARD_BACK, proposal.floor, tolerance_cm=0)
        self.assertEqual([1, 2, 3, 5, 6, 7], proposal.step_counts)

    def test_basico_lateral_sin_ruido(self):
        proposal = propose(LATERAL, bpm=96)
        assert_same_floor(self, LATERAL, proposal.floor, tolerance_cm=0)

    def test_con_ruido_de_mediapipe(self):
        # MediaPipe es más impreciso en la profundidad (z) que de lado (x). Con 6 vueltas, la
        # mediana alcanza aunque la cadera apenas se corra hacia el pie que lleva el peso.
        for floor in (FORWARD_BACK, LATERAL):
            for hip_share in (0.6, 0.8):
                with self.subTest(floor=floor["steps"][0]["to"], hip_share=hip_share):
                    proposal = propose(floor, cycles=6, noise_cm=(1.0, 0.8, 3.0), hip_share=hip_share)
                    assert_same_floor(self, floor, proposal.floor, tolerance_cm=1)

    def test_si_la_persona_avanza_por_el_piso_igual_cierra_el_ciclo(self):
        proposal = propose(FORWARD_BACK, travel_cm_per_cycle=(3.0, 6.0))
        assert_same_floor(self, FORWARD_BACK, proposal.floor, tolerance_cm=1)

    def test_la_propuesta_pasa_la_validacion_de_la_app(self):
        proposal = propose(FORWARD_BACK, noise_cm=(0.6, 0.4, 1.5))
        lesson = minimal_lesson(floor=proposal.floor)
        self.assertEqual([], validate_lesson(lesson))

    def test_parado_sin_moverse_no_propone_pasos(self):
        still = {"start": {"left": [-8, 0], "right": [8, 0]}, "steps": [{"count": 1, "foot": "left"}]}
        proposal = propose(still, hip_share=0.5)
        self.assertIsNone(proposal.floor)
        self.assertTrue(any("no se detectaron pasos" in w for w in proposal.warnings))

    def test_si_los_pies_no_se_ven_no_inventa_pasos(self):
        first_count = 1.2
        timing = Timing(100, 8, first_count)
        world = world_sequence(FORWARD_BACK, 100, first_count + 4.5 * timing.cycle_s, first_count)
        hidden = np.full(world.shape[0], 0.05)
        proposal = propose_floor(world, FPS, 0.0, timing, [0, 1, 2, 3], feet_visibility=hidden)
        self.assertIsNone(proposal.floor)
        self.assertTrue(any("los pies no se ven bien" in w for w in proposal.warnings), proposal.warnings)

        # Si solo en una vuelta se taparon, se usan las demás.
        partly = np.full(world.shape[0], 0.9)
        partly[int(1.2 * FPS):int((1.2 + timing.cycle_s) * FPS)] = 0.1
        proposal = propose_floor(world, FPS, 0.0, timing, [0, 1, 2, 3], feet_visibility=partly)
        assert_same_floor(self, FORWARD_BACK, proposal.floor, tolerance_cm=0)
        self.assertEqual(3, proposal.cycles_used)
        self.assertIn("en 1 vuelta(s) los pies casi no se ven; no se usaron", proposal.warnings)

    def test_sin_vueltas_completas_avisa(self):
        timing = Timing(100, 8, 1.2)
        world = world_sequence(FORWARD_BACK, 100, 3.0, 1.2)
        proposal = propose_floor(world, FPS, 0.0, timing, [0])
        self.assertIsNone(proposal.floor)
        self.assertEqual(0, proposal.cycles_used)

    def test_describe_los_pasos_como_la_app(self):
        self.assertEqual(
            [
                " 1  Izquierdo adelante (16 cm)",
                " 2  Derecho recibe el peso, sin moverse",
                " 3  Izquierdo vuelve a su lugar",
                " 5  Derecho atrás (16 cm)",
                " 6  Izquierdo recibe el peso, sin moverse",
                " 7  Derecho vuelve a su lugar",
            ],
            describe_floor(FORWARD_BACK),
        )
        self.assertEqual(" 1  Izquierdo a la izquierda (13 cm)", describe_floor(LATERAL)[0])


def gaps(*rows):
    """rows: (izquierdo, derecho) por tiempo, del 0 (salida) al 8. Devuelve izquierdo menos derecho."""
    return np.array([np.subtract(left, right) for left, right in rows], dtype=np.float64)


HOME = ((-8, 0), (8, 0))


class PlanStepsTest(unittest.TestCase):

    def test_la_misma_separacion_se_lee_segun_quien_recibe_el_peso(self):
        # Izquierdo 16 cm adelante o derecho 16 cm atrás dejan los pies igual de separados: lo que
        # decide quién se movió es qué pie recibe el peso.
        forward, back = ((-8, 16), (8, 0)), ((-8, 0), (8, -16))
        median = gaps(HOME, forward, forward, HOME, HOME, back, back, HOME, HOME)

        _, steps, warnings = plan_steps(median, ["right", "left", "right", "left", "left", "right", "left", "right", "right"])
        self.assertEqual(FORWARD_BACK["steps"], steps)
        self.assertEqual([], warnings)

        _, steps, _ = plan_steps(median, ["left", "right", "left", "right", "right", "left", "right", "left", "left"])
        self.assertEqual({"count": 1, "foot": "right", "to": [8, -16]}, steps[0])
        self.assertEqual({"count": 5, "foot": "left", "to": [-8, 16]}, steps[3])

    def test_si_el_peso_no_cambia_se_movio_el_pie_libre(self):
        tap = ((-8, 0), (8, -12))
        median = gaps(HOME, tap, tap, HOME, HOME, HOME, HOME, HOME, HOME)
        _, steps, warnings = plan_steps(median, ["left"] * 9)
        self.assertEqual([{"count": 1, "foot": "right", "to": [8, -12]}, {"count": 3, "foot": "right", "to": [8, 0]}], steps)
        self.assertEqual([], warnings)

    def test_un_pie_que_no_vuelve_del_todo_regresa_en_su_ultimo_paso(self):
        median = gaps(
            HOME, ((-8, 16), (8, 0)), ((-8, 16), (8, 0)), ((-8, 6), (8, 0)), ((-8, 6), (8, 0)),
            ((-8, 6), (8, 0)), ((-8, 6), (8, 0)), ((-8, 6), (8, 0)), ((-8, 2), (8, 0)),
        )
        weights = ["right", "left", "right", "left", "left", "left", "left", "left", "left"]
        start, steps, warnings = plan_steps(median, weights)

        self.assertEqual({"count": 1, "foot": "left", "to": [-8, 16]}, steps[0])
        self.assertEqual({"count": 2, "foot": "right"}, steps[1])
        # El 3 dejó el pie 6 cm adelante y del 8 no se distingue un paso; como el ciclo tiene que
        # cerrar, ese paso lo devuelve a su lugar.
        self.assertEqual({"count": 3, "foot": "left", "to": [-8, 0]}, steps[2])
        self.assertEqual(3, len(steps))
        self.assertTrue(any("no volvía a su lugar" in w for w in warnings))
        np.testing.assert_allclose(start["left"], [-8, 0])
        np.testing.assert_allclose(start["right"], [8, 0])

    def test_un_paso_cerca_de_un_lugar_conocido_cae_ahi_mismo(self):
        median = gaps(
            HOME, ((-8, 16), (8, 0)), ((-8, 16), (8, 0)), ((-6, 3), (8, 0)), ((-6, 3), (8, 0)),
            ((-6, 3), (8, 0)), ((-6, 3), (8, 0)), ((-6, 3), (8, 0)), HOME,
        )
        weights = ["right", "left", "right", "left", "left", "left", "left", "left", "left"]
        _, steps, warnings = plan_steps(median, weights)
        self.assertEqual({"count": 3, "foot": "left", "to": [-8, 0]}, steps[2])
        self.assertEqual([], warnings)


def minimal_lesson(floor=None, **overrides):
    lesson = {
        "formatVersion": 1, "id": "prueba", "title": {"es": "Prueba"}, "bpm": 100, "countsPerCycle": 8,
        "stepCounts": [1, 2, 3, 5, 6, 7], "video": {"file": "video.mp4", "width": 720, "height": 1280},
        "fps": 30, "frames": [{"t": 0, "p": [0.5] * 132}, {"t": 33, "p": [0.5] * 132}],
    }
    if floor is not None:
        lesson["floor"] = floor
    lesson.update(overrides)
    return lesson


if __name__ == "__main__":
    unittest.main()
