"""Prepara os 7 videos do fundador (reproducoes por IA de videos virais) para o catalogo. So PyAV + numpy (sem ffmpeg no
PATH), so le a pasta de entrada e escreve na de saida: nao toca em rede, storage, base de dados nem em segredos.

Uso (a pasta de saida tem de estar vazia ou nao existir):
    python -I preparar_media_fundador.py <pasta_com_os_7_videos> <pasta_saida>

Saida (mesmo formato do preparar_media.py, por isso o upload_referencias.py tambem a le):
    referencias/<slug>.mp4          formato original (so cortado se passar de 10 s), COM som. Storage PRIVADO.
    previews/<slug>.mp4             720x1280, H.264 leve, SEM audio, para o URL https publico. Os horizontais levam barras
                                    pretas (cabem inteiros no cartao vertical em vez de serem cortados ao meio).
    subir-no-railway/<slug>/reference.mp4   copia pronta a arrastar para a pasta `template` do bucket.
    manifesto.json                  slug, chave de storage, tamanho, sha256, resolucao, duracao e fotogramas.

Corte: a base de dados recusa mais de 10 s (template_max_duration, V8). Os clips maiores sao cortados aos primeiros
MAX_SECONDS - 0,05 s; o video e o som acabam juntos e o som nunca passa do ultimo fotograma. Os que ja cabem so sao copiados.
"""
from __future__ import annotations

import hashlib
import json
import shutil
import sys
from pathlib import Path

import av
import numpy as np

# (ficheiro na pasta de entrada, slug). Titulo, categoria e restantes campos estao na migracao V27.
CLIPS = [
    ("preview.mp4", "dupla-no-teclado"),
    ("preview (1).mp4", "cantor-e-o-rato"),
    ("preview (2).mp4", "pontape-de-bicicleta"),
    ("preview-v1.mp4", "detido-com-estilo"),
    ("preview-v1 (1).mp4", "cachorros-no-teclado"),
    ("preview-v2.mp4", "chegada-ao-evento"),
    ("preview-v4.mp4", "dueto-no-microfone"),
]
PRE_W, PRE_H = 720, 1280
MAX_SECONDS = 10.0  # template_max_duration (V8) e app.pricing.max-video-seconds
CUT_SECONDS = MAX_SECONDS - 0.05  # folga: o contentor pode arredondar a duracao para cima
KEY_PREFIX = "template"


def probe(path: Path) -> dict:
    with av.open(str(path)) as c:
        v = c.streams.video[0]
        a = c.streams.audio[0] if c.streams.audio else None
        seconds = float(c.duration) / 1_000_000
        frames = sum(1 for _ in c.decode(v))  # contagem real: apanha fotogramas perdidos que a duracao nao mostra
        return {
            "frames": frames,
            "width": v.width, "height": v.height, "fps": float(v.average_rate), "codec": v.codec_context.name,
            "seconds": round(seconds, 3), "audio": a.codec_context.name if a else None,
            "mbps": round(path.stat().st_size * 8 / seconds / 1e6, 1),
        }


def cut_frames(total_frames: int, fps: float) -> int | None:
    """Numero de fotogramas a manter, ou None se o clip ja cabe em MAX_SECONDS."""
    limit = int(CUT_SECONDS * fps)
    return limit if total_frames > limit else None


def letterboxed(frame: av.VideoFrame, out_w: int, out_h: int) -> av.VideoFrame:
    """Cabe o fotograma inteiro em out_w x out_h com barras pretas (sem cortar nem esticar)."""
    scale = min(out_w / frame.width, out_h / frame.height)
    w, h = max(2, int(round(frame.width * scale / 2)) * 2), max(2, int(round(frame.height * scale / 2)) * 2)
    small = frame.reformat(width=w, height=h, format="rgb24", interpolation="LANCZOS").to_ndarray()
    canvas = np.zeros((out_h, out_w, 3), dtype=np.uint8)
    y0, x0 = (out_h - h) // 2, (out_w - w) // 2
    canvas[y0:y0 + h, x0:x0 + w] = small
    out = av.VideoFrame.from_ndarray(canvas, format="rgb24")
    out.pts, out.time_base = frame.pts, frame.time_base
    return out.reformat(format="yuv420p")


def transcode(src: Path, dst: Path, width: int, height: int, crf: int, with_audio: bool, maxrate: str | None = None,
              max_frames: int | None = None, letterbox: bool = False) -> None:
    """Recodifica video (e audio) mantendo a sincronia: os timestamps originais sao preservados. Se max_frames, corta ai."""
    with av.open(str(src)) as inp, av.open(str(dst), "w", options={"movflags": "+faststart"}) as out:
        vin = inp.streams.video[0]
        vout = out.add_stream("libx264", rate=vin.average_rate)
        vout.width, vout.height, vout.pix_fmt = width, height, "yuv420p"
        opts = {"crf": str(crf), "preset": "slow", "profile": "high"}
        if maxrate:
            opts.update({"maxrate": maxrate, "bufsize": str(int(float(maxrate.rstrip("M")) * 2)) + "M"})
        vout.options = opts

        ain = inp.streams.audio[0] if (with_audio and inp.streams.audio) else None
        aout = resampler = None
        if ain is not None:
            aout = out.add_stream("aac", rate=44100)
            aout.layout = "stereo"
            aout.bit_rate = 160_000
            resampler = av.AudioResampler(format="fltp", layout="stereo", rate=44100)

        # Fim do corte em segundos: o som so entra se o fotograma de audio TERMINAR antes do ultimo fotograma de video.
        cut_s = (max_frames / float(vin.average_rate)) if max_frames else None
        kept = 0
        # O ultimo pacote (vazio) obriga o descodificador a largar os fotogramas que tem em fila (B-frames): nao o saltar.
        for packet in inp.demux(*[s for s in (vin, ain) if s is not None]):
            for frame in packet.decode():
                if packet.stream.type == "video":
                    if max_frames is not None and kept >= max_frames:
                        continue
                    kept += 1
                    if letterbox:
                        scaled = letterboxed(frame, width, height)
                    else:
                        scaled = frame.reformat(width=width, height=height, format="yuv420p", interpolation="LANCZOS")
                    scaled.pts, scaled.time_base = frame.pts, frame.time_base
                    out.mux(vout.encode(scaled))
                else:
                    if cut_s is not None:
                        start = float(frame.pts * frame.time_base)
                        if start + frame.samples / frame.sample_rate > cut_s:
                            continue
                    for rf in resampler.resample(frame):
                        out.mux(aout.encode(rf))
        out.mux(vout.encode(None))
        if aout is not None:
            for rf in resampler.resample(None):
                out.mux(aout.encode(rf))
            out.mux(aout.encode(None))


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def prepare_one(src: Path, slug: str, out_dir: Path) -> tuple[dict, list[str]]:
    """Gera referencia e preview de um clip. Devolve (entrada do manifesto, problemas)."""
    problems: list[str] = []
    p = probe(src)
    if p["codec"] != "h264" or p["audio"] is None:
        return {}, [f"{src.name}: precisa de h264 com audio ({p})"]
    keep = cut_frames(p["frames"], p["fps"])
    expected = keep if keep is not None else p["frames"]
    horizontal = p["width"] > p["height"]
    ref, pre = out_dir / "referencias" / f"{slug}.mp4", out_dir / "previews" / f"{slug}.mp4"

    if keep is None:
        shutil.copyfile(src, ref)
        how = "copia sem recodificar (ja cabe em 10 s)"
    else:
        transcode(src, ref, p["width"], p["height"], crf=18, with_audio=True, maxrate="8M", max_frames=keep)
        how = f"cortado aos primeiros {keep} fotogramas ({keep / p['fps']:.2f} s) e recodificado (crf 18, teto 8 Mbps)"
    transcode(ref, pre, PRE_W, PRE_H, crf=26, with_audio=False, maxrate="1.6M", letterbox=horizontal)

    pr, pp = probe(ref), probe(pre)
    checks = (("referencia", pr, p["width"], p["height"], True), ("preview", pp, PRE_W, PRE_H, False))
    for label, info, w, h, want_audio in checks:
        if (info["width"], info["height"]) != (w, h):
            problems.append(f"{slug} {label}: {info['width']}x{info['height']} em vez de {w}x{h}")
        if bool(info["audio"]) != want_audio:
            problems.append(f"{slug} {label}: audio={info['audio']} (esperado: {'sim' if want_audio else 'nao'})")
        if info["frames"] != expected:
            problems.append(f"{slug} {label}: {info['frames']} fotogramas em vez de {expected}")
        if info["seconds"] > MAX_SECONDS:
            problems.append(f"{slug} {label}: {info['seconds']} s passa o limite de {MAX_SECONDS:.0f} s")
    if keep is not None and pr["seconds"] > CUT_SECONDS + 0.001:
        problems.append(f"{slug} referencia: {pr['seconds']} s depois do corte (limite {CUT_SECONDS:.2f} s)")

    entry = {
        "slug": slug, "origem": src.name, "como": how, "horizontal_com_barras_no_preview": horizontal,
        "reference_storage_key": f"{KEY_PREFIX}/{slug}/reference.mp4",
        "original": p,
        "referencia": {"ficheiro": f"referencias/{slug}.mp4", "bytes": ref.stat().st_size, "sha256": sha256(ref), **pr},
        "preview": {"ficheiro": f"previews/{slug}.mp4", "bytes": pre.stat().st_size, "sha256": sha256(pre), **pp},
    }
    return entry, problems


def main(argv: list[str]) -> int:
    if len(argv) != 3:
        print(__doc__)
        return 2
    src_dir, out_dir = Path(argv[1]), Path(argv[2])
    if out_dir.exists() and any(out_dir.iterdir()):
        print(f"ERRO: {out_dir} nao esta vazia. Nao sobrescrevo nada.")
        return 2
    (out_dir / "referencias").mkdir(parents=True, exist_ok=True)
    (out_dir / "previews").mkdir(parents=True, exist_ok=True)

    manifest, problems = [], []
    for name, slug in CLIPS:
        src = src_dir / name
        if not src.is_file():
            problems.append(f"{name}: ficheiro em falta")
            continue
        try:
            entry, probs = prepare_one(src, slug, out_dir)
        except (av.error.FFmpegError, OSError, ValueError, IndexError) as e:  # video corrompido, disco cheio, sem faixa...
            problems.append(f"{name}: falhou a preparar ({type(e).__name__}: {e})")
            continue
        problems += probs
        if not entry:
            continue
        manifest.append(entry)
        drag = out_dir / "subir-no-railway" / slug
        drag.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(out_dir / entry["referencia"]["ficheiro"], drag / "reference.mp4")
        r, pv = entry["referencia"], entry["preview"]
        print(f"{slug}: {entry['como']} | ref {r['width']}x{r['height']} {r['seconds']}s {r['frames']}f {r['mbps']} Mbps "
              f"| preview {pv['mbps']} Mbps {pv['bytes'] / 1e6:.1f} MB")

    (out_dir / "manifesto.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=1), encoding="utf-8")
    if problems:
        print("\nPROBLEMAS:\n - " + "\n - ".join(problems))
        return 1
    print(f"\nOK: {len(manifest)} templates em {out_dir}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
