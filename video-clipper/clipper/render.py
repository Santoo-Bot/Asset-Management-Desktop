"""Render klip dengan ffmpeg: cold open + potong jeda + reframe 9:16 + subtitle + normalisasi audio."""

from __future__ import annotations

import json
import shutil
import subprocess
from dataclasses import dataclass, field
from pathlib import Path

from .captions import CaptionStyle, build_ass
from .face import crop_keyframes, track_faces, x_expression
from .moments import ClipPlan
from .transcript import Transcript, Word

LAYOUTS = ("blur", "crop", "face")


@dataclass
class RenderOptions:
    layout: str = "blur"  # blur = video utuh di atas latar blur | crop = potong tengah | face = ikuti wajah
    silence: float = 0.7  # jeda lebih dari ini (detik) dipotong; 0 = matikan
    style: CaptionStyle = field(default_factory=CaptionStyle)
    crf: int = 20
    preset: str = "veryfast"
    loudnorm: bool = True


def require_ffmpeg() -> None:
    for tool in ("ffmpeg", "ffprobe"):
        if not shutil.which(tool):
            raise SystemExit(f"{tool} tidak ditemukan. Install ffmpeg dulu (lihat README) lalu coba lagi.")


def probe(path: Path) -> dict:
    out = subprocess.run(
        ["ffprobe", "-v", "error", "-print_format", "json", "-show_streams", "-show_format", str(path)],
        capture_output=True, text=True, check=True,
    ).stdout
    data = json.loads(out)
    video = next((s for s in data["streams"] if s.get("codec_type") == "video"), None)
    if video is None:
        raise SystemExit(f"{path.name} tidak punya stream video")
    w, h = int(video["width"]), int(video["height"])
    rot = 0
    for sd in video.get("side_data_list", []) or []:
        if "rotation" in sd:
            rot = int(sd["rotation"])
    rot = int(video.get("tags", {}).get("rotate", rot))
    if abs(rot) % 180 == 90:
        w, h = h, w
    return {
        "width": w,
        "height": h,
        "duration": float(data["format"].get("duration", 0) or 0),
        "has_audio": any(s.get("codec_type") == "audio" for s in data["streams"]),
    }


def build_pieces(plan: ClipPlan, words: list[Word], silence: float, pad: float = 0.15) -> list[tuple[float, float]]:
    """Daftar potongan sumber (detik) sesuai urutan tayang: [cold open] + isi klip tanpa jeda panjang."""
    pieces: list[tuple[float, float]] = []
    if plan.cold_open:
        pieces.append((float(plan.cold_open[0]), float(plan.cold_open[1])))
    main = [(plan.start, plan.end)]
    if silence > 0:
        ws = [w for w in words if w.end > plan.start and w.start < plan.end]
        main = []
        seg_start = plan.start
        for a, b in zip(ws, ws[1:]):
            if b.start - a.end > silence:
                main.append((seg_start, min(a.end + pad, plan.end)))
                seg_start = max(b.start - pad, plan.start)
        main.append((seg_start, plan.end))
        main = [(s, e) for s, e in main if e - s > 0.25] or [(plan.start, plan.end)]
    pieces += [(round(s, 3), round(e, 3)) for s, e in main]
    return pieces


def remap_words(words: list[Word], pieces: list[tuple[float, float]]) -> tuple[list[Word], float]:
    """Pindahkan timestamp kata dari waktu sumber ke waktu klip hasil potongan."""
    out: list[Word] = []
    offset = 0.0
    for s, e in pieces:
        for w in words:
            if w.end <= s or w.start >= e:
                continue
            ws, we = max(w.start, s), min(w.end, e)
            if we - ws >= 0.04:
                out.append(Word(round(offset + ws - s, 3), round(offset + we - s, 3), w.text))
        offset += e - s
    return out, round(offset, 3)


def map_time(t: float, pieces: list[tuple[float, float]]) -> list[float]:
    """Semua waktu output untuk satu waktu sumber (bisa muncul 2x: di cold open dan di isi)."""
    out, offset = [], 0.0
    for s, e in pieces:
        if s <= t < e:
            out.append(offset + t - s)
        offset += e - s
    return out


def _even(x: float) -> int:
    return int(x) // 2 * 2


def reframe_filter(layout: str, w: int, h: int, x_expr: str | None = None) -> str:
    """Filter [cv] -> [rv] berukuran 1080x1920."""
    if layout == "blur":
        return (
            "[cv]split[bgi][fgi];"
            "[bgi]scale=270:480:force_original_aspect_ratio=increase,crop=270:480,"
            "boxblur=10:2,scale=1080:1920,eq=brightness=-0.08:saturation=1.1[bg];"
            "[fgi]scale=1080:1920:force_original_aspect_ratio=decrease:force_divisible_by=2[fg];"
            "[bg][fg]overlay=(W-w)/2:(H-h)/2,setsar=1[rv]"
        )
    if w / h > 9 / 16:
        cw, ch = _even(h * 9 / 16), _even(h)
    else:
        cw, ch = _even(w), _even(w * 16 / 9)
    y = (h - ch) // 2
    x = f"'{x_expr}'" if (layout == "face" and x_expr) else str((w - cw) // 2)
    return f"[cv]crop={cw}:{ch}:{x}:{y},scale=1080:1920:flags=lanczos,setsar=1[rv]"


def build_filtergraph(
    pieces: list[tuple[float, float]], lo: float, reframe: str, ass_name: str, loudnorm: bool
) -> str:
    k = len(pieces)
    parts = []
    if k > 1:
        parts.append("[0:v]split=%d%s" % (k, "".join(f"[v{i}]" for i in range(k))))
        parts.append("[0:a]asplit=%d%s" % (k, "".join(f"[a{i}]" for i in range(k))))
    else:
        parts += ["[0:v]null[v0]", "[0:a]anull[a0]"]
    for i, (s, e) in enumerate(pieces):
        rs, re_ = s - lo, e - lo
        parts.append(f"[v{i}]trim=start={rs:.3f}:end={re_:.3f},setpts=PTS-STARTPTS[pv{i}]")
        parts.append(f"[a{i}]atrim=start={rs:.3f}:end={re_:.3f},asetpts=PTS-STARTPTS[pa{i}]")
    parts.append("".join(f"[pv{i}][pa{i}]" for i in range(k)) + f"concat=n={k}:v=1:a=1[cv][ca]")
    parts.append(reframe)
    parts.append(f"[rv]ass={ass_name}[outv]")
    audio = "loudnorm=I=-14:TP=-1.5:LRA=11," if loudnorm else ""
    parts.append(f"[ca]{audio}aresample=48000[outa]")
    return ";".join(parts)


def render_clip(src: Path, plan: ClipPlan, tr: Transcript, opts: RenderOptions, out_path: Path, info: dict) -> Path:
    if not info["has_audio"]:
        raise SystemExit("Video sumber tidak punya audio.")
    pieces = build_pieces(plan, tr.words, opts.silence)
    lo = max(0.0, min(s for s, _ in pieces))
    hi = max(e for _, e in pieces)
    near = tr.words_between(lo, hi)
    mapped, total = remap_words(near, pieces)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    ass_path = out_path.with_suffix(".ass")
    ass_path.write_text(build_ass(mapped, plan.hook_text, total, opts.style), encoding="utf-8")

    x_expr = None
    if opts.layout == "face":
        w, h = info["width"], info["height"]
        crop_w = min(1.0, (h * 9 / 16) / w)
        samples = [(to, c) for ts, c in track_faces(src, lo, hi) for to in map_time(ts, pieces)]
        keys = crop_keyframes(samples, crop_w)
        x_expr = x_expression(keys, w)
        print(f"[face] {len(samples)} deteksi wajah, {len(keys)} posisi kamera")

    graph = build_filtergraph(
        pieces, lo, reframe_filter(opts.layout, info["width"], info["height"], x_expr), ass_path.name, opts.loudnorm
    )
    cmd = [
        "ffmpeg", "-y", "-hide_banner", "-loglevel", "error", "-stats",
        "-ss", f"{lo:.3f}", "-t", f"{hi - lo + 0.1:.3f}", "-i", str(src.resolve()),
        "-filter_complex", graph,
        "-map", "[outv]", "-map", "[outa]",
        "-c:v", "libx264", "-preset", opts.preset, "-crf", str(opts.crf), "-pix_fmt", "yuv420p",
        "-c:a", "aac", "-b:a", "160k", "-movflags", "+faststart",
        out_path.name,
    ]
    # Jalankan dari folder output supaya path file .ass aman di Windows (tanpa C:\ yang perlu di-escape).
    subprocess.run(cmd, cwd=out_path.parent, check=True)
    return out_path
