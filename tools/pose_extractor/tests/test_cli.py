import contextlib
import io
import tempfile
import unittest
from pathlib import Path

import extract_lesson


class CommandLineTest(unittest.TestCase):

    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.video = Path(self.folder.name) / "clase.mp4"
        self.video.write_bytes(b"")

    def tearDown(self):
        self.folder.cleanup()

    def parse(self, *extra: str):
        parser = extract_lesson.build_parser()
        args = parser.parse_args([str(self.video), "--bpm", "100", "--first-count", "1", "--id", "salsa-prueba",
                                  "--title", "Prueba", *extra])
        extract_lesson.check_args(parser, args)
        return args

    def test_la_clave_es_opcional_y_acepta_2_3_o_3_2(self):
        self.assertIsNone(self.parse().clave)
        self.assertEqual("3-2", self.parse("--clave", "3-2").clave)
        with contextlib.redirect_stderr(io.StringIO()) as stderr, self.assertRaises(SystemExit):
            self.parse("--clave", "23")
        self.assertIn("--clave", stderr.getvalue())

    def test_la_clave_solo_aplica_a_salsa(self):
        with contextlib.redirect_stderr(io.StringIO()) as stderr, self.assertRaises(SystemExit):
            self.parse("--style", "bachata", "--clave", "2-3")
        self.assertIn("--clave solo aplica a --style salsa", stderr.getvalue())
        self.assertEqual("bachata", self.parse("--style", "bachata").style)


if __name__ == "__main__":
    unittest.main()
