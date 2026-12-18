"""Testes offline do upload_referencias.py. Correr nesta pasta: python -m unittest test_upload_referencias -v."""
import hashlib
import json
import tempfile
import unittest
import urllib.request
from pathlib import Path
from unittest import mock

import upload_referencias as up


def fake_mp4(n: int = 2048) -> bytes:
    return b"\x00\x00\x00\x18ftypmp42" + b"\x00" * (n - 12)


def make_package(root: Path, data: bytes | None = None, sha: str | None = None) -> Path:
    data = data if data is not None else fake_mp4()
    (root / "referencias").mkdir()
    (root / "referencias" / "t.mp4").write_bytes(data)
    (root / "manifesto.json").write_text(json.dumps([{
        "slug": "t", "reference_storage_key": "templates/t/reference.mp4",
        "referencia": {"ficheiro": "referencias/t.mp4", "sha256": sha or hashlib.sha256(data).hexdigest()},
    }]), encoding="utf-8")
    return root


ENV = {"STORAGE_ENDPOINT": "https://s3.example.test", "STORAGE_REGION": "auto", "STORAGE_BUCKET": "b",
       "STORAGE_ACCESS_KEY": "AK", "STORAGE_SECRET_KEY": "SK"}


class SigV4(unittest.TestCase):
    def test_aws_official_get_vanilla_vector(self):
        # Vetor oficial da suite de testes SigV4 da AWS ("get-vanilla"): se isto passar, a assinatura esta correta.
        auth = up.sign_v4(
            "GET", "/", "", {"host": "example.amazonaws.com", "x-amz-date": "20150830T123600Z"},
            hashlib.sha256(b"").hexdigest(), "us-east-1", "service", "AKIDEXAMPLE",
            "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY", "20150830T123600Z")
        self.assertEqual(
            "AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20150830/us-east-1/service/aws4_request, "
            "SignedHeaders=host;x-amz-date, Signature=5fa00fa31553b73ebf1942676e86291e8372ff2a2260956d9b8aae1d763fbf31", auth)


class DryRun(unittest.TestCase):
    def test_simulacao_nao_abre_rede_nem_precisa_de_credenciais(self):
        with tempfile.TemporaryDirectory() as d, mock.patch.object(urllib.request, "urlopen", side_effect=AssertionError("rede!")):
            out = []
            self.assertEqual(0, up.run(make_package(Path(d)), False, False, {}, out.append))
            self.assertTrue(any("SIMULACAO" in l for l in out))

    def test_recusa_ficheiro_alterado(self):
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaisesRegex(up.UploadError, "sha256"):
                up.run(make_package(Path(d), sha="0" * 64), False, False, {}, lambda *_: None)

    def test_recusa_ficheiro_que_nao_e_mp4(self):
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaisesRegex(up.UploadError, "MP4"):
                up.run(make_package(Path(d), data=b"x" * 2048), False, False, {}, lambda *_: None)


class Envio(unittest.TestCase):
    def test_exige_https_fora_de_localhost(self):
        with self.assertRaisesRegex(up.UploadError, "https"):
            up.Bucket({**ENV, "STORAGE_ENDPOINT": "http://s3.example.test"})
        up.Bucket({**ENV, "STORAGE_ENDPOINT": "http://localhost:8333"})

    def test_exige_todas_as_variaveis(self):
        with self.assertRaisesRegex(up.UploadError, "STORAGE_SECRET_KEY"):
            up.Bucket({k: v for k, v in ENV.items() if k != "STORAGE_SECRET_KEY"})

    def test_nao_sobrescreve_chave_existente_com_outro_tamanho(self):
        with tempfile.TemporaryDirectory() as d, mock.patch.object(up.Bucket, "head", return_value=(200, {"content-length": "1"})), \
                mock.patch.object(up.Bucket, "put", side_effect=AssertionError("PUT!")):
            with self.assertRaisesRegex(up.UploadError, "nao sobrescrevo"):
                up.run(make_package(Path(d)), True, False, ENV, lambda *_: None)

    def test_salta_se_ja_existe_igual_e_nao_envia(self):
        with tempfile.TemporaryDirectory() as d, mock.patch.object(up.Bucket, "head", return_value=(200, {"content-length": "2048"})), \
                mock.patch.object(up.Bucket, "put", side_effect=AssertionError("PUT!")):
            self.assertEqual(0, up.run(make_package(Path(d)), True, False, ENV, lambda *_: None))

    def test_falha_se_o_put_falha(self):
        with tempfile.TemporaryDirectory() as d, mock.patch.object(up.Bucket, "head", return_value=(404, {})), \
                mock.patch.object(up.Bucket, "put", return_value=(403, {})):
            with self.assertRaisesRegex(up.UploadError, "PUT"):
                up.run(make_package(Path(d)), True, False, ENV, lambda *_: None)

    def test_a_chave_de_acesso_nunca_e_impressa(self):
        out = []
        with tempfile.TemporaryDirectory() as d, mock.patch.object(up.Bucket, "head", side_effect=[(404, {}), (200, {"content-length": "2048", "etag": ""})]), \
                mock.patch.object(up.Bucket, "put", return_value=(200, {})):
            up.run(make_package(Path(d)), True, False, ENV, out.append)
        text = "\n".join(out)
        self.assertNotIn("AK", text.replace("OK", "").replace("ENVIAR", ""))
        self.assertNotIn("SK", text)


if __name__ == "__main__":
    unittest.main()
