"""Prueba de punta a punta sin MediaPipe: un video generado con ffmpeg y un detector falso que
devuelve las poses del bailarín sintético según el instante de cada cuadro."""
import importlib.util
import json
import shutil
import subprocess
import sys
import tempfile
import unittest
from fractions import Fraction
from pathlib import Path

import numpy as np

from dance_extractor import video as videoio
from dance_extractor.cycle import Timing
from dance_extractor.detect import detect_poses
from dance_extractor.lesson import LessonMeta, validate_lesson
from dance_extractor.pipeline import ExtractionError, ExtractOptions, extract
from tests.synthetic_dancer import FORWARD_BACK, world_sequence
from tests.test_footwork import assert_same_floor

REPO = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(REPO / "tools" / "synthetic"))
import generate_synthetic_lessons as synthetic  # noqa: E402

HAS_FFMPEG = shutil.which("ffmpeg") is not None and shutil.which("ffprobe") is not None
HAS_OPENCV = importlib.util.find_spec("cv2") is not None  # viene con mediapipe
FPS = 30
SIZE = (180, 320)


def brightness(index: int) -> int:
    """Cada cuadro del video de prueba lleva su número escrito como un gris."""
    return 40 + (index % 60) * 3


def make_video(path: Path, frames: int, fps: int = FPS, size=SIZE) -> None:
    writer = videoio.VideoWriter(path, size, Fraction(fps), crf=12)
    width, height = size
    for index in range(frames):
        frame = np.full((height, width, 3), brightness(index), dtype=np.uint8)
        frame[:, :8] = 255  # marca en el borde izquierdo
        writer.write(frame)
    writer.close()


def frame_brightness(frame: np.ndarray) -> float:
    return float(frame[:, 20:].mean())


class FakeDetector:
    """Devuelve la pose del básico adelante y atrás que corresponde al instante del cuadro."""

    def __init__(self, timing: Timing, frames: int, track_start_s: float = 0.0):
        self.timing = timing
        self.start_s = track_start_s
        self.spec = synthetic.LESSONS[0]
        self.world = world_sequence(FORWARD_BACK, timing.bpm, frames / FPS + track_start_s + 1, timing.first_count_s,
                                    fps=FPS, noise_cm=(0.5, 0.4, 1.2))
        self.calls = 0

    def pose_at(self, time_s: float) -> np.ndarray:
        beat = (time_s - self.timing.first_count_s) / self.timing.beat_s
        return np.array(synthetic.build_pose(self.spec, beat % 8), dtype=np.float64)

    def __call__(self, frame, timestamp_ms):
        self.calls += 1
        time_s = self.start_s + timestamp_ms / 1000
        return self.pose_at(time_s), self.world[int(round(time_s * FPS))]

    def close(self):
        pass


@unittest.skipUnless(HAS_FFMPEG, "hace falta ffmpeg")
class ExtractTest(unittest.TestCase):

    def setUp(self):
        self.folder = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.folder)
        self.timing = Timing(100, 8, first_count_s=1.5)
        self.frames = int(round((1.5 + 4.4 * self.timing.cycle_s) * FPS))
        self.video = self.folder / "clase.mp4"
        make_video(self.video, self.frames)

    def options(self, **overrides) -> ExtractOptions:
        values = dict(
            video=self.video,
            out_dir=self.folder / "salida" / "salsa-prueba",
            meta=LessonMeta(id="salsa-prueba", title={"es": "Prueba"}, bpm=100),
            first_count_s=1.5,
        )
        values.update(overrides)
        return ExtractOptions(**values)

    def test_de_un_video_sale_una_leccion_valida_de_una_vuelta(self):
        preview = self.folder / "revision.mp4" if HAS_OPENCV else None
        result = extract(self.options(preview=preview), detector=FakeDetector(self.timing, self.frames), log=lambda _: None)
        lesson = json.loads(result.lesson_path.read_text(encoding="utf-8"))

        self.assertEqual([], validate_lesson(lesson))
        self.assertEqual(144, len(lesson["frames"]))
        self.assertEqual(0, lesson["frames"][0]["t"])
        self.assertEqual(0, lesson["firstCountMs"])
        self.assertEqual("mediapipe", lesson["source"]["kind"])
        self.assertEqual({"file": "video.mp4", "width": 180, "height": 320, "mirrored": False}, lesson["video"])

        # Las poses son las del instructor en cada instante de la vuelta (el 1 en el cuadro 0).
        detector = FakeDetector(self.timing, self.frames)
        for index in (0, 36, 72, 100, 143):
            expected = detector.pose_at(1.5 + index * self.timing.cycle_s / 144)
            got = np.array(lesson["frames"][index]["p"]).reshape(33, 4)
            np.testing.assert_allclose(got[:, :2], expected[:, :2], atol=0.004, err_msg=f"cuadro {index}")

        # La vista superior se recupera del movimiento de los pies y define los tiempos con paso.
        assert_same_floor(self, FORWARD_BACK, lesson["floor"], tolerance_cm=1)
        self.assertEqual([1, 2, 3, 5, 6, 7], lesson["stepCounts"])
        self.assertAlmostEqual(100, result.tempo.bpm, delta=1.5)

        # El video recortado tiene un cuadro por cada pose y dura exactamente una vuelta.
        info = videoio.probe(result.video_path)
        self.assertEqual((180, 320), (info.width, info.height))
        self.assertAlmostEqual(30.0, info.fps, places=3)
        decoded = list(videoio.read_frames(result.video_path, SIZE, fps=30))
        self.assertEqual(144, len(decoded))
        window_start = result.chosen.start_s * FPS
        for index in (0, 1, 77, 143):
            self.assertAlmostEqual(brightness(int(round(window_start + index))), frame_brightness(decoded[index]),
                                   delta=4, msg=f"cuadro {index}")
        if preview is not None:
            self.assertEqual(144, len(list(videoio.read_frames(preview, SIZE, fps=30))))

    def test_un_bpm_sin_cuadros_enteros_igual_dura_una_vuelta(self):
        timing = Timing(97, 8, first_count_s=1.5)
        frames = int(round((1.5 + 3.4 * timing.cycle_s) * FPS))
        make_video(self.video, frames)
        options = self.options(meta=LessonMeta(id="salsa-prueba", title={"es": "Prueba"}, bpm=97), floor="off",
                               out_dir=self.folder / "b")
        result = extract(options, detector=FakeDetector(timing, frames), log=lambda _: None)
        lesson = result.lesson
        self.assertEqual(148, len(lesson["frames"]))
        self.assertNotIn("floor", lesson)
        self.assertEqual([1, 2, 3, 5, 6, 7], lesson["stepCounts"])
        loop_ms = lesson["frames"][-1]["t"] + (lesson["frames"][-1]["t"] - lesson["frames"][-2]["t"])
        self.assertAlmostEqual(timing.cycle_s * 1000, loop_ms, delta=1.5)
        out = subprocess.run(["ffprobe", "-v", "error", "-count_frames", "-select_streams", "v:0", "-show_entries",
                              "stream=nb_read_frames,duration", "-of", "json", str(result.video_path)],
                             capture_output=True, text=True, check=True)
        stream = json.loads(out.stdout)["streams"][0]
        self.assertEqual(148, int(stream["nb_read_frames"]))
        self.assertAlmostEqual(timing.cycle_s, float(stream["duration"]), delta=0.02)

    def test_un_tramo_del_video_y_un_floor_escrito_a_mano(self):
        manual = {"start": FORWARD_BACK["start"], "steps": [{"count": 1, "foot": "left"}, {"count": 5, "foot": "right"}]}
        options = self.options(start_s=1.0, end_s=12.0, floor=manual, cycle=2, step_counts=[1, 5])
        detector = FakeDetector(self.timing, self.frames, track_start_s=1.0)
        result = extract(options, detector=detector, log=lambda _: None)
        self.assertEqual(manual, result.lesson["floor"])
        self.assertEqual([1, 5], result.lesson["stepCounts"])
        self.assertEqual(1, result.chosen.number)
        self.assertEqual(330, detector.calls)  # solo los 11 s pedidos
        self.assertAlmostEqual(1.5 + self.timing.cycle_s, result.chosen.start_s)

    def test_errores_claros(self):
        class Nobody(FakeDetector):
            def __call__(self, frame, timestamp_ms):
                return None

        with self.assertRaisesRegex(ExtractionError, "ninguna persona"):
            extract(self.options(), detector=Nobody(self.timing, self.frames), log=lambda _: None)
        with self.assertRaisesRegex(ExtractionError, "no cabe una vuelta completa"):
            extract(self.options(first_count_s=18.0), detector=FakeDetector(self.timing, self.frames), log=lambda _: None)
        broken = {"start": {"left": [-8, 0]}, "steps": "1,2,3"}
        with self.assertRaisesRegex(ExtractionError, "no pasaría la validación de la app"):
            extract(self.options(floor=broken), detector=FakeDetector(self.timing, self.frames), log=lambda _: None)
        with self.assertRaisesRegex(ExtractionError, "no hay una vuelta 7"):
            extract(self.options(cycle=7), detector=FakeDetector(self.timing, self.frames), log=lambda _: None)
        self.assertFalse((self.folder / "salida").exists())


class DetectPosesTest(unittest.TestCase):

    def test_un_video_espejado_se_voltea_antes_de_detectar(self):
        frame = np.zeros((4, 6, 3), dtype=np.uint8)
        frame[:, 0] = 255  # marca a la izquierda de la imagen
        seen = []

        def detector(image, timestamp_ms):
            seen.append((int(image[0, 0, 0]), int(image[0, -1, 0]), timestamp_ms))
            return None

        track = detect_poses([frame, frame, frame], detector, fps=30, flip=True)
        self.assertEqual([(0, 255, 0), (0, 255, 33), (0, 255, 67)], seen)
        self.assertEqual(3, len(track))
        self.assertFalse(track.detected.any())


class VideoHelpersTest(unittest.TestCase):

    def test_tamano_de_salida(self):
        self.assertEqual((720, 1280), videoio.output_size(1080, 1920))
        self.assertEqual((1280, 720), videoio.output_size(3840, 2160))
        self.assertEqual((640, 480), videoio.output_size(640, 480))
        self.assertEqual((720, 1280), videoio.output_size(721, 1281))
        self.assertEqual((404, 718), videoio.output_size(405, 718))  # no agranda; medidas pares

    def test_pick_frames_repite_y_respeta_el_orden(self):
        frames = [np.full((1, 1, 3), i, dtype=np.uint8) for i in range(6)]
        picked = [(position, int(frame[0, 0, 0])) for position, frame in videoio.pick_frames(frames, [1, 2, 2, 4])]
        self.assertEqual([(0, 1), (1, 2), (2, 2), (3, 4)], picked)
        with self.assertRaises(videoio.VideoError):
            list(videoio.pick_frames(frames, [5, 6]))

    @unittest.skipUnless(HAS_FFMPEG, "hace falta ffmpeg")
    def test_un_video_grabado_en_vertical_se_lee_girado(self):
        with tempfile.TemporaryDirectory() as folder:
            source = Path(folder) / "horizontal.mp4"
            rotated = Path(folder) / "vertical.mp4"
            make_video(source, 3, size=(64, 36))
            subprocess.run(["ffmpeg", "-v", "error", "-display_rotation", "90", "-i", str(source), "-c", "copy",
                            str(rotated)], check=True)
            info = videoio.probe(rotated)
            self.assertEqual((36, 64), (info.width, info.height))
            frame = next(iter(videoio.read_frames(rotated, (info.width, info.height))))
            self.assertEqual((64, 36, 3), frame.shape)


if __name__ == "__main__":
    unittest.main()
