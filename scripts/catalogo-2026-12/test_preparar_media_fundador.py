"""Testes offline do preparar_media_fundador.py com videos sinteticos (sem rede, sem ficheiros do fundador).
Correr nesta pasta: python -m unittest test_preparar_media_fundador -v."""
import contextlib
import io
import tempfile
import unittest
from fractions import Fraction
from pathlib import Path

import av
import numpy as np

import preparar_media_fundador as pm


def make_clip(path: Path, width: int, height: int, seconds: float, fps: int = 24, audio: bool = True) -> int:
    """Escreve um clip h264 + aac sintetico (gradiente que muda a cada fotograma). Devolve o numero de fotogramas."""
    n = int(seconds * fps)
    with av.open(str(path), "w") as out:
        v = out.add_stream("libx264", rate=fps)
        v.width, v.height, v.pix_fmt = width, height, "yuv420p"
        v.options = {"crf": "30", "preset": "ultrafast"}
        a = None
        if audio:
            a = out.add_stream("aac", rate=44100)
            a.layout = "stereo"
        xs = np.linspace(0, 255, width, dtype=np.uint8)
        for i in range(n):
            img = np.zeros((height, width, 3), dtype=np.uint8)
            img[:, :, 0] = np.roll(xs, i * 5)[None, :]
            img[:, :, 1] = 200
            img[:, :, 2] = (i * 7) % 255
            frame = av.VideoFrame.from_ndarray(img, format="rgb24")
            frame.pts, frame.time_base = i, Fraction(1, fps)
            out.mux(v.encode(frame))
        out.mux(v.encode(None))
        if a is not None:
            total, pos = int(seconds * 44100), 0
            while pos < total:
                size = min(1024, total - pos)
                t = (np.arange(pos, pos + size) / 44100.0)
                tone = (0.2 * np.sin(2 * np.pi * 440 * t)).astype(np.float32)
                af = av.AudioFrame.from_ndarray(np.stack([tone, tone]), format="fltp", layout="stereo")
                af.sample_rate, af.pts = 44100, pos
                af.time_base = Fraction(1, 44100)
                out.mux(a.encode(af))
                pos += size
            out.mux(a.encode(None))
    return n


class CutFrames(unittest.TestCase):
    def test_clip_that_fits_is_not_cut(self):
        self.assertIsNone(pm.cut_frames(168, 24.0))      # 7 s
        self.assertIsNone(pm.cut_frames(238, 24.0))      # exatamente o limite

    def test_long_clip_is_cut_below_10_seconds(self):
        self.assertEqual(pm.cut_frames(240, 24.0), 238)  # 10,0 s -> 9,92 s
        self.assertEqual(pm.cut_frames(360, 24.0), 238)  # 15 s
        self.assertEqual(pm.cut_frames(450, 30.0), 298)  # 15 s a 30 fps
        self.assertLess(298 / 30.0, pm.MAX_SECONDS)


class Transcode(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.dir = Path(self.tmp.name)

    def test_trim_keeps_exact_frames_and_audio_does_not_outlast_video(self):
        src = self.dir / "src.mp4"
        make_clip(src, 320, 568, 12.0)
        dst = self.dir / "dst.mp4"
        pm.transcode(src, dst, 320, 568, crf=30, with_audio=True, max_frames=238)
        info = pm.probe(dst)
        self.assertEqual(info["frames"], 238)
        self.assertIsNotNone(info["audio"])
        self.assertLess(info["seconds"], pm.MAX_SECONDS)
        with av.open(str(dst)) as c:
            audio_end = max(float(p.pts * p.time_base) for p in c.demux(c.streams.audio[0]) if p.pts is not None)
        self.assertLessEqual(audio_end, 238 / 24 + 0.05)

    def test_preview_size_keeps_the_original_shape(self):
        self.assertEqual(pm.preview_size(1280, 720), (960, 540))
        self.assertEqual(pm.preview_size(1280, 668), (960, 500))   # altura par, sem barras
        self.assertEqual(pm.preview_size(720, 1280), (pm.PRE_W, pm.PRE_H))
        self.assertEqual(pm.preview_size(1080, 1920), (pm.PRE_W, pm.PRE_H))


class PrepareOne(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.dir = Path(self.tmp.name)
        (self.dir / "out" / "referencias").mkdir(parents=True)
        (self.dir / "out" / "previews").mkdir(parents=True)

    def test_long_horizontal_clip_is_cut_and_previewed_without_bars(self):
        src = self.dir / "long.mp4"
        make_clip(src, 640, 360, 15.0)
        entry, problems = pm.prepare_one(src, "teste-longo", self.dir / "out")
        self.assertEqual(problems, [])
        self.assertEqual(entry["referencia"]["frames"], 238)
        self.assertEqual(entry["preview"]["frames"], 238)
        self.assertLess(entry["referencia"]["seconds"], pm.MAX_SECONDS)
        self.assertTrue(entry["preview_horizontal"])
        self.assertEqual(entry["reference_storage_key"], "template/teste-longo/reference.mp4")
        self.assertEqual((entry["referencia"]["width"], entry["referencia"]["height"]), (640, 360))
        self.assertEqual((entry["preview"]["width"], entry["preview"]["height"]), (960, 540))  # formato original, sem barras
        self.assertEqual(entry["preview"]["audio"], "aac")  # o preview leva o som (o player da trend deixa ligá-lo)

    def test_short_vertical_clip_is_copied_untouched(self):
        src = self.dir / "short.mp4"
        make_clip(src, 360, 640, 7.0)
        entry, problems = pm.prepare_one(src, "teste-curto", self.dir / "out")
        self.assertEqual(problems, [])
        self.assertEqual((self.dir / "out" / "referencias" / "teste-curto.mp4").read_bytes(), src.read_bytes())
        self.assertIn("copia", entry["como"])
        self.assertFalse(entry["preview_horizontal"])

    def test_clip_without_audio_is_rejected_with_a_clear_message(self):
        src = self.dir / "mudo.mp4"
        make_clip(src, 360, 640, 2.0, audio=False)
        entry, problems = pm.prepare_one(src, "teste-mudo", self.dir / "out")
        self.assertEqual(entry, {})
        self.assertEqual(len(problems), 1)
        self.assertIn("audio", problems[0])


class Main(unittest.TestCase):
    def run_main(self, *args):
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            code = pm.main(["x", *args])
        return code, buf.getvalue()

    def test_refuses_a_non_empty_output_folder(self):
        with tempfile.TemporaryDirectory() as src, tempfile.TemporaryDirectory() as out:
            (Path(out) / "algo.txt").write_text("nao apagar")
            code, text = self.run_main(src, out)
            self.assertEqual(code, 2)
            self.assertIn("nao esta vazia", text)
            self.assertEqual((Path(out) / "algo.txt").read_text(), "nao apagar")

    def test_missing_inputs_are_reported_not_silently_skipped(self):
        with tempfile.TemporaryDirectory() as src, tempfile.TemporaryDirectory() as parent:
            code, text = self.run_main(src, str(Path(parent) / "novo"))
            self.assertEqual(code, 1)
            self.assertEqual(text.count("ficheiro em falta"), len(pm.CLIPS))

    def test_slugs_are_unique_and_valid(self):
        import re
        slugs = [s for _, s in pm.CLIPS]
        self.assertEqual(len(slugs), len(set(slugs)))
        for s in slugs:
            self.assertRegex(s, r"^[a-z0-9-]+$")


if __name__ == "__main__":
    unittest.main()
