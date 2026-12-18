"""Prepara os ficheiros finais do catalogo a partir dos clips aprovados. So PyAV (sem ffmpeg no PATH), so le a pasta de
entrada e escreve na de saida: nao toca em rede, storage, base de dados nem em segredos.

Uso (a pasta de saida tem de estar vazia ou nao existir):
    python -I preparar_media.py <pasta_clips_aprovados> <pasta_saida>

Saida:
    referencias/<slug>.mp4  1080x1920, H.264, AAC, COM som. Vai para o storage PRIVADO (reference_storage_key). Nao e exposto.
    previews/<slug>.mp4     720x1280, H.264 leve, COM som (AAC 96 kbps). Vai para um URL https publico (preview_url): o site
                            toca-o mudo e em loop na grelha e deixa ligar o som no player da trend (PreviewVideo.tsx).
    manifesto.json          slug, chave de storage, tamanho, sha256, resolucao e duracao de cada ficheiro.

Regras: o clip que ja esta em 1080x1920 e com debito <= 20 Mbps e copiado SEM recodificar (o P1 foi o que testei no fal);
os outros sao reescalados para 1080x1920 (os takes de 1076x1928 tem 0,8 % de diferenca horizontal, imperceptivel).
"""
from __future__ import annotations

import hashlib
import json
import shutil
import sys
from pathlib import Path

import av

# (ficheiro do piloto, slug, titulo e restantes campos estao no SQL; aqui so o mapeamento ficheiro -> slug)
CLIPS = {
    "p1-onda-de-ombros.mp4": "onda-de-ombros",
    "p2-vira-e-olha.mp4": "vira-e-olha",
    "p3-neon-sem-cortes.mp4": "neon-sem-cortes",
    "p4-reencontro.mp4": "reencontro",
    "p5-postal-da-falesia.mp4": "postal-da-falesia",
    "p6-danca-da-consoada.mp4": "danca-da-consoada",
}
REF_W, REF_H = 1080, 1920
PRE_W, PRE_H = 720, 1280
PRE_AUDIO_BPS = 96_000   # o preview leva o som da referencia, mais leve (a referencia fica a 160 kbps)
MAX_COPY_MBPS = 20.0
MAX_SECONDS = 10.0  # template_max_duration (V8) e app.pricing.max-video-seconds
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
            "seconds": round(seconds, 2), "audio": a.codec_context.name if a else None,
            "mbps": round(path.stat().st_size * 8 / seconds / 1e6, 1),
        }


def transcode(src: Path, dst: Path, width: int, height: int, crf: int, with_audio: bool, maxrate: str | None = None,
              audio_bitrate: int = 160_000) -> None:
    """Recodifica video (e audio) mantendo a duracao e a sincronia: os timestamps originais sao preservados."""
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
            aout.bit_rate = audio_bitrate
            resampler = av.AudioResampler(format="fltp", layout="stereo", rate=44100)

        # O ultimo pacote (vazio) obriga o descodificador a largar os fotogramas que tem em fila (B-frames): nao o saltar.
        for packet in inp.demux(*[s for s in (vin, ain) if s is not None]):
            for frame in packet.decode():
                if packet.stream.type == "video":
                    scaled = frame.reformat(width=width, height=height, format="yuv420p", interpolation="LANCZOS")
                    scaled.pts, scaled.time_base = frame.pts, frame.time_base
                    out.mux(vout.encode(scaled))
                else:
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
    for name, slug in CLIPS.items():
        src = src_dir / name
        if not src.is_file():
            problems.append(f"{name}: ficheiro em falta")
            continue
        p = probe(src)
        if p["codec"] != "h264" or p["audio"] is None or p["seconds"] > MAX_SECONDS:
            problems.append(f"{name}: precisa de h264 com audio e <= {MAX_SECONDS:.0f} s ({p})")
            continue
        ref, pre = out_dir / "referencias" / f"{slug}.mp4", out_dir / "previews" / f"{slug}.mp4"
        if (p["width"], p["height"]) == (REF_W, REF_H) and p["mbps"] <= MAX_COPY_MBPS:
            shutil.copyfile(src, ref)
            how = "copia sem recodificar"
        else:
            transcode(src, ref, REF_W, REF_H, crf=18, with_audio=True, maxrate="14M")
            how = "recodificado 1080x1920 (crf 18, teto 14 Mbps)"
        transcode(ref, pre, PRE_W, PRE_H, crf=26, with_audio=True, maxrate="1.6M", audio_bitrate=PRE_AUDIO_BPS)
        pr, pp = probe(ref), probe(pre)
        for label, info, w, h, want_audio in (("referencia", pr, REF_W, REF_H, True), ("preview", pp, PRE_W, PRE_H, True)):
            if (info["width"], info["height"]) != (w, h):
                problems.append(f"{slug} {label}: {info['width']}x{info['height']} em vez de {w}x{h}")
            if bool(info["audio"]) != want_audio:
                problems.append(f"{slug} {label}: audio={info['audio']} (esperado: {'sim' if want_audio else 'nao'})")
            if abs(info["seconds"] - p["seconds"]) > 0.1:
                problems.append(f"{slug} {label}: duracao {info['seconds']} s vs original {p['seconds']} s")
            if info["frames"] != p["frames"]:
                problems.append(f"{slug} {label}: {info['frames']} fotogramas vs {p['frames']} no original")
        manifest.append({
            "slug": slug, "origem": name, "como": how,
            "reference_storage_key": f"{KEY_PREFIX}/{slug}/reference.mp4",
            "referencia": {"ficheiro": f"referencias/{slug}.mp4", "bytes": ref.stat().st_size, "sha256": sha256(ref), **pr},
            "preview": {"ficheiro": f"previews/{slug}.mp4", "bytes": pre.stat().st_size, "sha256": sha256(pre), **pp},
        })
        print(f"{slug}: {how} | ref {pr['width']}x{pr['height']} {pr['seconds']}s {pr['mbps']} Mbps | preview {pp['mbps']} Mbps {pre.stat().st_size/1e6:.1f} MB")

    (out_dir / "manifesto.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=1), encoding="utf-8")
    if problems:
        print("\nPROBLEMAS:\n - " + "\n - ".join(problems))
        return 1
    print(f"\nOK: {len(manifest)} templates em {out_dir}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
