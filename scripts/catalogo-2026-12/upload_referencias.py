"""Envia os videos de REFERENCIA (privados) para o bucket S3-compativel. So biblioteca padrao, sem dependencias.

Por defeito e SIMULACAO: valida cada ficheiro contra o manifesto e mostra o que faria. Nao abre nenhuma ligacao de rede.
So envia com --enviar. Nunca sobrescreve: se a chave ja existe com outro tamanho, para com erro (--substituir para forcar).

Credenciais SO por variaveis de ambiente (nunca de ficheiro, para nao apontar ao bucket errado por engano):
    STORAGE_ENDPOINT  STORAGE_REGION  STORAGE_BUCKET  STORAGE_ACCESS_KEY  STORAGE_SECRET_KEY  [STORAGE_PATH_STYLE=true|false]
O endpoint tem de ser https (excecao: localhost, para testes). A chave de acesso nunca e impressa.

Uso:
    python -I upload_referencias.py <pasta_pacote>              # simulacao
    python -I upload_referencias.py <pasta_pacote> --enviar     # envia (VALIDACAO HUMANA)
"""
from __future__ import annotations

import datetime as dt
import hashlib
import hmac
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

CONTENT_TYPE = "video/mp4"
MAX_BYTES = 100 * 1024 * 1024


class UploadError(Exception):
    pass


def _hmac(key: bytes, msg: str) -> bytes:
    return hmac.new(key, msg.encode("utf-8"), hashlib.sha256).digest()


def sign_v4(method: str, canonical_uri: str, query: str, headers: dict[str, str], payload_hash: str,
            region: str, service: str, access_key: str, secret_key: str, amz_date: str) -> str:
    """AWS Signature V4. `headers` = cabecalhos a assinar (nomes em minusculas, incluindo host e x-amz-date)."""
    names = sorted(headers)
    canonical_headers = "".join(f"{n}:{' '.join(headers[n].split())}\n" for n in names)
    signed = ";".join(names)
    canonical_request = "\n".join([method, canonical_uri, query, canonical_headers, signed, payload_hash])
    day = amz_date[:8]
    scope = f"{day}/{region}/{service}/aws4_request"
    to_sign = "\n".join(["AWS4-HMAC-SHA256", amz_date, scope, hashlib.sha256(canonical_request.encode()).hexdigest()])
    k = _hmac(("AWS4" + secret_key).encode(), day)
    for part in (region, service, "aws4_request"):
        k = _hmac(k, part)
    signature = hmac.new(k, to_sign.encode(), hashlib.sha256).hexdigest()
    return f"AWS4-HMAC-SHA256 Credential={access_key}/{scope}, SignedHeaders={signed}, Signature={signature}"


class Bucket:
    def __init__(self, env: dict[str, str]):
        missing = [k for k in ("STORAGE_ENDPOINT", "STORAGE_REGION", "STORAGE_BUCKET", "STORAGE_ACCESS_KEY", "STORAGE_SECRET_KEY") if not env.get(k)]
        if missing:
            raise UploadError("Faltam variaveis de ambiente: " + ", ".join(missing))
        self.endpoint = urllib.parse.urlparse(env["STORAGE_ENDPOINT"])
        local = self.endpoint.hostname in ("localhost", "127.0.0.1")
        if self.endpoint.scheme != "https" and not local:
            raise UploadError("O endpoint tem de ser https (so localhost pode ser http).")
        self.region, self.bucket = env["STORAGE_REGION"], env["STORAGE_BUCKET"]
        self.access, self.secret = env["STORAGE_ACCESS_KEY"], env["STORAGE_SECRET_KEY"]
        self.path_style = env.get("STORAGE_PATH_STYLE", "false").lower() == "true"

    def _target(self, key: str) -> tuple[str, str, str]:
        quoted = urllib.parse.quote(key, safe="/-_.~")
        host = self.endpoint.netloc
        if self.path_style:
            uri = f"/{self.bucket}/{quoted}"
        else:
            host, uri = f"{self.bucket}.{host}", f"/{quoted}"
        return f"{self.endpoint.scheme}://{host}{uri}", host, uri

    def request(self, method: str, key: str, body: bytes = b"") -> tuple[int, dict[str, str]]:
        url, host, uri = self._target(key)
        payload_hash = hashlib.sha256(body).hexdigest()
        amz_date = dt.datetime.now(dt.timezone.utc).strftime("%Y%m%dT%H%M%SZ")
        headers = {"host": host, "x-amz-content-sha256": payload_hash, "x-amz-date": amz_date}
        auth = sign_v4(method, uri, "", headers, payload_hash, self.region, "s3", self.access, self.secret, amz_date)
        req = urllib.request.Request(url, data=body if method == "PUT" else None, method=method)
        for n in ("x-amz-content-sha256", "x-amz-date"):
            req.add_header(n, headers[n])
        req.add_header("Authorization", auth)
        if method == "PUT":
            req.add_header("Content-Type", CONTENT_TYPE)
        try:
            with urllib.request.urlopen(req, timeout=300) as r:
                return r.status, {k.lower(): v for k, v in r.headers.items()}
        except urllib.error.HTTPError as e:
            return e.code, {k.lower(): v for k, v in e.headers.items()}

    def head(self, key: str) -> tuple[int, dict[str, str]]:
        return self.request("HEAD", key)

    def put(self, key: str, body: bytes) -> tuple[int, dict[str, str]]:
        return self.request("PUT", key, body)

    def delete(self, key: str) -> int:  # so para limpar testes
        return self.request("DELETE", key)[0]


def validar_ficheiro(pasta: Path, item: dict) -> bytes:
    path = pasta / item["referencia"]["ficheiro"]
    if not path.is_file():
        raise UploadError(f"{item['slug']}: ficheiro em falta ({path})")
    size = path.stat().st_size
    if size > MAX_BYTES:
        raise UploadError(f"{item['slug']}: {size} bytes passa o limite de {MAX_BYTES}")
    data = path.read_bytes()
    if data[4:8] != b"ftyp":
        raise UploadError(f"{item['slug']}: nao parece um MP4 (sem 'ftyp')")
    if hashlib.sha256(data).hexdigest() != item["referencia"]["sha256"]:
        raise UploadError(f"{item['slug']}: o ficheiro mudou desde o manifesto (sha256 diferente)")
    return data


def run(pasta: Path, enviar: bool, substituir: bool, env: dict[str, str], out=print) -> int:
    manifest = json.loads((pasta / "manifesto.json").read_text(encoding="utf-8"))
    dados = {m["slug"]: validar_ficheiro(pasta, m) for m in manifest}
    for m in manifest:
        out(f"{m['slug']}: {len(dados[m['slug']])/1e6:.1f} MB -> {m['reference_storage_key']}  (sha256 ok, MP4 ok)")
    if not enviar:
        out(f"\nSIMULACAO: {len(manifest)} ficheiros validados, nada enviado. Para enviar: --enviar")
        return 0
    bucket = Bucket(env)
    out(f"\nA ENVIAR para {bucket.endpoint.netloc} / bucket '{bucket.bucket}' (region {bucket.region})")
    for m in manifest:
        key, body = m["reference_storage_key"], dados[m["slug"]]
        status, hdr = bucket.head(key)
        if status == 200:
            if int(hdr.get("content-length", -1)) == len(body):
                out(f"  {key}: ja la esta com o mesmo tamanho, salto")
                continue
            if not substituir:
                raise UploadError(f"{key} ja existe com outro tamanho; nao sobrescrevo (use --substituir)")
        elif status not in (403, 404):  # 403 em alguns S3 quando a chave nao existe e nao ha permissao de listagem
            raise UploadError(f"HEAD {key} devolveu HTTP {status}")
        status, hdr = bucket.put(key, body)
        if status not in (200, 201):
            raise UploadError(f"PUT {key} falhou: HTTP {status}")
        status, hdr = bucket.head(key)
        if status != 200 or int(hdr.get("content-length", -1)) != len(body):
            raise UploadError(f"{key}: verificacao falhou (HTTP {status}, tamanho {hdr.get('content-length')})")
        etag = hdr.get("etag", "").strip('"')
        if len(etag) == 32 and etag != hashlib.md5(body).hexdigest():
            raise UploadError(f"{key}: ETag nao corresponde ao conteudo enviado")
        out(f"  {key}: enviado e verificado")
    out("\nOK. Passo seguinte: 1-inserir-templates.sql")
    return 0


def main(argv: list[str]) -> int:
    args = [a for a in argv[1:] if not a.startswith("--")]
    flags = {a for a in argv[1:] if a.startswith("--")}
    if len(args) != 1 or not flags <= {"--enviar", "--substituir"}:
        print(__doc__)
        return 2
    try:
        return run(Path(args[0]), "--enviar" in flags, "--substituir" in flags, dict(os.environ))
    except UploadError as e:
        print(f"ERRO: {e}")
        return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
