import unittest
from fractions import Fraction

import numpy as np

from dance_extractor.cycle import (CycleChoiceError, CycleQuality, Timing, assess_cycles, choose_cycle, close_loop,
                                   cycle_windows, estimate_tempo, output_frame_count, output_rate, output_times_ms)
from dance_extractor.landmarks import LEFT_ANKLE, LEFT_HIP, LEFT_SHOULDER, RIGHT_ANKLE, RIGHT_HIP, RIGHT_SHOULDER

SIZE = (720, 1280)


def dancer(frames, fps, timing, phase_jitter=0.0, seed=3):
    """Puntos de imagen de alguien que repite un movimiento por vuelta (33 × 4)."""
    rng = np.random.default_rng(seed)
    image = np.zeros((frames, 33, 4))
    image[..., 3] = 0.95
    t = np.arange(frames) / fps
    phase = 2 * np.pi * (t - timing.first_count_s) / timing.cycle_s
    for index in range(33):
        image[:, index, 0] = 0.5 + 0.01 * np.sin(index)
        image[:, index, 1] = 0.3 + 0.015 * index
    image[:, LEFT_SHOULDER, :2] = [0.55, 0.3]
    image[:, RIGHT_SHOULDER, :2] = [0.45, 0.3]
    image[:, LEFT_HIP, :2] = [0.53, 0.5]
    image[:, RIGHT_HIP, :2] = [0.47, 0.5]
    image[:, LEFT_ANKLE, 0] = 0.55 + 0.04 * np.sin(phase + phase_jitter * rng.normal(size=frames))
    image[:, RIGHT_ANKLE, 0] = 0.45 + 0.04 * np.sin(2 * phase)
    image[:, LEFT_ANKLE, 1] = 0.85 + 0.02 * np.cos(phase)
    image[:, RIGHT_ANKLE, 1] = 0.85
    return image


class TimingTest(unittest.TestCase):

    def test_la_vuelta_tiene_cuadros_enteros_y_dura_lo_mismo_que_la_cuenta(self):
        self.assertEqual(144, output_frame_count(Timing(100, 8, 0), 30))
        self.assertEqual(150, output_frame_count(Timing(96, 8, 0), 30))
        self.assertEqual(148, output_frame_count(Timing(97, 8, 0), 30))
        self.assertEqual(Fraction(30), output_rate(Timing(100, 8, 0), 144))
        # 97 bpm: 148 cuadros en 4.948 s, así el video dura exactamente una vuelta.
        rate = output_rate(Timing(97, 8, 0), 148)
        self.assertAlmostEqual(148 / float(rate), 8 * 60 / 97, places=9)

    def test_los_tiempos_reparten_la_vuelta_y_el_bucle_de_la_app_cierra(self):
        timing = Timing(97, 8, 0)
        times = output_times_ms(timing, 148)
        self.assertEqual(0, times[0])
        self.assertTrue(all(b > a for a, b in zip(times, times[1:])))
        # La app repite cada (último + último intervalo) ms.
        loop = times[-1] + (times[-1] - times[-2])
        self.assertLessEqual(abs(loop - timing.cycle_s * 1000), 1.5)


class CycleWindowsTest(unittest.TestCase):

    def test_encuentra_las_vueltas_completas_antes_y_despues_del_1(self):
        timing = Timing(100, 8, first_count_s=3.0)  # vuelta de 4.8 s
        windows = cycle_windows(track_frames=int(20 * 30), fps=30, track_start_s=0.0, timing=timing, frames=144)
        self.assertEqual([0, 1, 2], [w.number for w in windows])
        self.assertEqual(90, windows[0].indices[0])
        self.assertEqual(90 + 143, windows[0].indices[-1])
        self.assertEqual(90 + 144, windows[0].next_index)

        earlier = Timing(100, 8, first_count_s=8.0)
        self.assertEqual([-1, 0, 1], [w.number for w in cycle_windows(600, 30, 0.0, earlier, 144)])

    def test_con_un_tramo_que_no_empieza_en_cero(self):
        timing = Timing(100, 8, first_count_s=12.0)
        windows = cycle_windows(track_frames=300, fps=30, track_start_s=10.0, timing=timing, frames=144)
        self.assertEqual([0], [w.number for w in windows])
        self.assertEqual(60, windows[0].indices[0])

    def test_si_la_vuelta_no_tiene_cuadros_enteros_reparte_la_diferencia(self):
        timing = Timing(97, 8, first_count_s=0.0)  # 148.45 cuadros de origen por vuelta
        window = cycle_windows(400, 30, 0.0, timing, 148)[0]
        steps = np.diff(window.indices)
        self.assertTrue(set(steps.tolist()) <= {1, 2})
        self.assertEqual(148, window.next_index)


class AssessAndChooseTest(unittest.TestCase):

    def setUp(self):
        self.fps = 30
        self.timing = Timing(100, 8, first_count_s=1.0)
        frames = int(1.0 * 30 + 4.2 * 144)
        self.image = dancer(frames, self.fps, self.timing)
        self.detected = np.ones(frames, dtype=bool)
        self.windows = cycle_windows(frames, self.fps, 0.0, self.timing, 144)

    def test_elige_la_vuelta_mas_parecida_al_baile_tipico(self):
        # La vuelta 2 tiene un tropiezo: el tobillo izquierdo sale de lugar.
        second = self.windows[1]
        self.image[list(second.indices[40:70]), LEFT_ANKLE, 0] += 0.08
        qualities = assess_cycles(self.detected, self.image, self.windows, SIZE)
        self.assertEqual(4, len(qualities))
        self.assertGreater(qualities[1].deviation, qualities[0].deviation)
        self.assertNotEqual(1, choose_cycle(qualities).number)

    def test_descarta_vueltas_sin_la_persona(self):
        first = self.windows[0]
        self.detected[list(first.indices[:30])] = False
        qualities = assess_cycles(self.detected, self.image, self.windows, SIZE)
        self.assertFalse(qualities[0].usable)
        self.assertNotEqual(0, choose_cycle(qualities).number)

    def test_una_vuelta_pedida_y_una_que_no_existe(self):
        qualities = assess_cycles(self.detected, self.image, self.windows, SIZE)
        self.assertEqual(2, choose_cycle(qualities, requested=3).number)
        with self.assertRaises(CycleChoiceError):
            choose_cycle(qualities, requested=9)

    def test_una_vuelta_muy_distinta_no_es_tipica(self):
        last = self.windows[-1]
        self.image[list(last.indices), LEFT_ANKLE, 0] = 0.75  # dejó de bailar y se fue de lado
        qualities = assess_cycles(self.detected, self.image, self.windows, SIZE)
        self.assertTrue(all(q.typical for q in qualities[:-1]))
        self.assertFalse(qualities[-1].typical)

    def test_sin_vueltas_utiles_explica_el_motivo(self):
        qualities = [CycleQuality(0, 1.0, coverage=0.4, visibility=0.9, deviation=0.1, typical=False)]
        with self.assertRaises(CycleChoiceError):
            choose_cycle(qualities)


class CloseLoopTest(unittest.TestCase):

    def test_reparte_el_salto_y_el_ultimo_cuadro_lleva_al_primero(self):
        # La persona se corre 0.01 por cuadro: al repetirse, del último cuadro volvería de golpe al primero.
        poses = np.zeros((10, 33, 4))
        poses[:, :, 0] = np.linspace(0.5, 0.59, 10)[:, None]
        poses[..., 3] = 0.9
        next_pose = poses[-1].copy()
        next_pose[:, 0] = 0.60
        closed, seam = close_loop(poses, next_pose)

        self.assertAlmostEqual(0.10, seam, places=6)
        self.assertAlmostEqual(0.5, closed[0, 0, 0])
        # Corregido, cada paso entre cuadros (también del último al primero) es igual.
        steps = np.diff(np.append(closed[:, 0, 0], closed[0, 0, 0]))
        np.testing.assert_allclose(steps, steps[0], atol=1e-12)
        np.testing.assert_allclose(closed[..., 3], 0.9)

    def test_el_salto_solo_mide_puntos_que_se_ven(self):
        poses = np.full((4, 33, 4), 0.5)
        poses[..., 3] = 0.9
        poses[:, 30:, 3] = 0.05  # pies fuera de la imagen: MediaPipe los inventa
        next_pose = poses[0].copy()
        next_pose[:11, 0] += 0.01
        next_pose[30:, 0] += 0.3
        _, seam = close_loop(poses, next_pose)
        self.assertAlmostEqual(0.01, seam, places=6)

    def test_sin_el_1_siguiente_no_cambia_nada(self):
        poses = np.full((4, 33, 4), 0.5)
        closed, seam = close_loop(poses, np.full((33, 4), np.nan))
        np.testing.assert_allclose(closed, poses)
        self.assertTrue(np.isnan(seam))


class TempoTest(unittest.TestCase):

    def test_reconoce_el_bpm_del_movimiento(self):
        timing = Timing(100, 8, 0.5)
        image = dancer(int(30 * 4.8 * 4), 30, timing)
        check = estimate_tempo(image, SIZE, 30, timing)
        self.assertAlmostEqual(100, check.bpm, delta=1)
        self.assertGreater(check.correlation, 0.9)

        wrong = Timing(92, 8, 0.5)
        self.assertAlmostEqual(100, estimate_tempo(image, SIZE, 30, wrong).bpm, delta=1)

    def test_con_menos_de_dos_vueltas_y_media_no_opina(self):
        timing = Timing(100, 8, 0.5)
        self.assertIsNone(estimate_tempo(dancer(200, 30, timing), SIZE, 30, timing))


if __name__ == "__main__":
    unittest.main()
