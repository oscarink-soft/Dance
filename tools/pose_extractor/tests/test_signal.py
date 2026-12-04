import unittest

import numpy as np

from dance_extractor.signal import fill_all, fill_gaps, smooth, window_mean


class FillGapsTest(unittest.TestCase):

    def test_rellena_huecos_cortos_en_linea_recta(self):
        values = np.array([[0.0], [np.nan], [np.nan], [3.0]])
        np.testing.assert_allclose(fill_gaps(values, max_gap=2)[:, 0], [0, 1, 2, 3])

    def test_deja_huecos_largos_y_de_los_extremos(self):
        values = np.array([[np.nan], [1.0], [np.nan], [np.nan], [np.nan], [5.0], [np.nan]])
        filled = fill_gaps(values, max_gap=2)[:, 0]
        self.assertTrue(np.isnan(filled[[0, 2, 3, 4, 6]]).all())
        self.assertEqual(1.0, filled[1])

    def test_un_cuadro_con_un_solo_valor_faltante_cuenta_como_hueco(self):
        values = np.array([[[0.0, 0.0]], [[np.nan, 5.0]], [[2.0, 2.0]]])
        np.testing.assert_allclose(fill_gaps(values, max_gap=1)[1, 0], [1.0, 1.0])

    def test_fill_all_completa_tambien_los_extremos(self):
        values = np.array([[np.nan], [2.0], [np.nan], [np.nan], [np.nan], [np.nan], [6.0], [np.nan]])
        filled, count = fill_all(values)
        np.testing.assert_allclose(filled[:, 0], [2, 2, 2.8, 3.6, 4.4, 5.2, 6, 6])
        self.assertEqual(6, count)


class SmoothTest(unittest.TestCase):

    def test_no_cambia_constantes_ni_rectas(self):
        line = np.linspace(0, 1, 30)[:, None]
        np.testing.assert_allclose(smooth(line, 1.5)[5:-5], line[5:-5], atol=1e-12)
        constant = np.full((10, 3), 0.4)
        np.testing.assert_allclose(smooth(constant, 2.0), constant)

    def test_no_adelanta_ni_atrasa_un_pico(self):
        values = np.zeros((41, 1))
        values[20] = 1.0
        smoothed = smooth(values, 2.0)[:, 0]
        self.assertEqual(20, int(np.argmax(smoothed)))
        self.assertAlmostEqual(smoothed[18], smoothed[22])

    def test_reduce_el_temblor(self):
        rng = np.random.default_rng(1)
        noisy = rng.normal(0, 1, size=(300, 2))
        self.assertLess(np.std(smooth(noisy, 1.5)), 0.5 * np.std(noisy))

    def test_respeta_los_tramos_sin_datos(self):
        values = np.array([[1.0], [1.0], [np.nan], [5.0], [5.0]])
        smoothed = smooth(values, 1.0)[:, 0]
        self.assertTrue(np.isnan(smoothed[2]))
        np.testing.assert_allclose(smoothed[[0, 1, 3, 4]], [1, 1, 5, 5])


class WindowMeanTest(unittest.TestCase):

    def test_promedia_la_ventana_e_ignora_nan(self):
        values = np.array([[0.0], [2.0], [np.nan], [4.0], [100.0]])
        np.testing.assert_allclose(window_mean(values, center=2, half_width=1), [3.0])
        self.assertTrue(np.isnan(window_mean(values[2:3], 0, 0)).all())


if __name__ == "__main__":
    unittest.main()
