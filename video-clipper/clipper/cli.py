"""Command line: clip, render, hooks, score."""

from __future__ import annotations

import argparse
import json
import re
import sys
from dataclasses import asdict
from pathlib import Path

from .ai import DEFAULT_MODEL, AIError, hooks_ai, plan_clips_ai
from .captions import CaptionStyle
from .hooks import score_hook, topic_hooks
from .moments import ClipPlan, find_moments
from .render import LAYOUTS, RenderOptions, probe, render_clip, require_ffmpeg
from .transcript import Transcript, load_transcript, transcribe


def _fmt_ts(t: float) -> str:
    m, s = divmod(int(t), 60)
    h, m = divmod(m, 60)
    return f"{h}:{m:02d}:{s:02d}" if h else f"{m}:{s:02d}"


def slug(text: str, n: int = 40) -> str:
    s = re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")
    return s[:n].rstrip("-") or "klip"


# --------------------------------------------------------------------------- sumber & transkrip

def resolve_source(source: str, out_dir: Path) -> Path:
    if re.match(r"https?://", source):
        try:
            from yt_dlp import YoutubeDL
        except ImportError as exc:
            raise SystemExit("Untuk download dari link, install dulu: pip install yt-dlp") from exc
        dl = out_dir / "_unduhan"
        dl.mkdir(parents=True, exist_ok=True)
        opts = {
            "format": "bv*[height<=1080][ext=mp4]+ba[ext=m4a]/b[height<=1080][ext=mp4]/bv*[height<=1080]+ba/b",
            "merge_output_format": "mp4",
            "outtmpl": str(dl / "%(title).70s [%(id)s].%(ext)s"),
            "noplaylist": True,
        }
        print(f"[unduh] {source}")
        with YoutubeDL(opts) as ydl:
            info = ydl.extract_info(source, download=True)
            reqs = info.get("requested_downloads") or []
            path = Path(reqs[0]["filepath"]) if reqs and reqs[0].get("filepath") else Path(ydl.prepare_filename(info))
        return path
    path = Path(source)
    if not path.exists():
        raise SystemExit(f"File tidak ditemukan: {source}")
    return path


def get_transcript(args, src: Path, work: Path) -> tuple[Transcript, Path]:
    cache = work / "transcript.json"
    if args.transcript:
        tr = load_transcript(args.transcript)
        tr.save(cache)
        print(f"[transkrip] dipakai dari {args.transcript} ({len(tr.segments)} segmen)")
    elif cache.exists():
        tr = load_transcript(cache)
        print(f"[transkrip] pakai cache {cache}")
    else:
        tr = transcribe(src, model_size=args.whisper_model, language=args.lang)
        tr.save(cache)
    if not tr.segments:
        raise SystemExit("Transkrip kosong: tidak ada ucapan yang terdeteksi.")
    return tr, cache


def make_plans(args, tr: Transcript) -> list[ClipPlan]:
    cold = not args.no_cold_open
    if args.ai != "off":
        try:
            print(f"[AI] {args.model} sedang memilih momen viral & menulis hook...")
            plans = plan_clips_ai(tr, args.clips, args.min, args.max, args.niche, args.model, cold)
            if plans:
                return plans
            print("[AI] tidak ada klip valid dari AI, pindah ke mode heuristik")
        except AIError as exc:
            if args.ai == "on":
                raise SystemExit(f"[AI] gagal: {exc}")
            print(f"[AI] tidak dipakai ({exc}) -> pakai mode heuristik offline")
    return find_moments(tr, args.clips, args.min, args.max, args.niche, cold)


# --------------------------------------------------------------------------- output

def write_posting(plans: list[ClipPlan], files: dict[int, Path], work: Path, src: Path) -> Path:
    lines = [
        f"# Paket Posting - {src.stem}",
        "",
        "| # | File | Durasi | Skor viral | Hook di layar |",
        "|---|------|--------|-----------|----------------|",
    ]
    for p in plans:
        f = files.get(p.index)
        lines.append(f"| {p.index} | {f.name if f else '-'} | {p.duration:.0f}s | {p.score} | {p.hook_text} |")
    for p in plans:
        hs = score_hook(p.hook_text)
        f = files.get(p.index)
        lines += [
            "",
            f"## Klip {p.index} - {p.title}",
            "",
            f"- **File:** `{f.name if f else '(belum dirender)'}`",
            f"- **Sumber:** {_fmt_ts(p.start)}-{_fmt_ts(p.end)}  |  **Durasi:** {p.duration:.0f} detik"
            + ("  |  pakai cold open" if p.cold_open else ""),
            f"- **Skor viral:** {p.score}/100 ({'AI' if p.source == 'ai' else 'heuristik'}) - {p.reason}",
            f"- **Hook di layar:** {p.hook_text}  (skor hook {hs.score}/100, {hs.grade})",
        ]
        if p.hook_alternatives:
            lines.append("- **Hook alternatif (A/B test):**")
            lines += [f"  - {h}  ({score_hook(h).score}/100)" for h in p.hook_alternatives]
        lines += [
            f"- **Judul (YouTube Shorts):** {p.title}",
            f"- **Caption (TikTok/Reels):** {p.caption}",
            f"- **Hashtag:** {' '.join(p.hashtags)}",
        ]
    lines += [
        "",
        "## Checklist sebelum posting",
        "",
        "- [ ] Tonton 3 detik pertama tanpa suara: apakah teks hook sudah bikin penasaran?",
        "- [ ] Tambahkan hashtag / tag / link yang diwajibkan campaign (cek brief campaign).",
        "- [ ] Upload sebagai video baru (bukan repost), pakai musik trending pelan kalau diizinkan.",
        "- [ ] Balas 5-10 komentar pertama dalam 1 jam pertama.",
        "- [ ] Catat views 24 jam & 72 jam di spreadsheet: hook mana yang menang?",
        "",
    ]
    path = work / "POSTING.md"
    path.write_text("\n".join(lines), encoding="utf-8")
    return path


def save_plan(path: Path, src: Path, transcript_path: Path, opts: RenderOptions, plans: list[ClipPlan]) -> None:
    data = {
        "version": 1,
        "source": str(src.resolve()),
        "transcript": str(transcript_path.resolve()),
        "settings": {"layout": opts.layout, "silence": opts.silence, "style": asdict(opts.style)},
        "clips": [p.to_dict() for p in plans],
    }
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")


def render_all(src: Path, tr: Transcript, plans: list[ClipPlan], opts: RenderOptions, work: Path, only: set[int]) -> dict[int, Path]:
    require_ffmpeg()
    info = probe(src)
    files: dict[int, Path] = {}
    todo = [p for p in plans if not only or p.index in only]
    for p in todo:
        out = work / f"clip_{p.index:02d}_{slug(p.hook_text)}.mp4"
        print(f"\n[render {p.index}/{len(plans)}] {p.hook_text}  ({p.duration:.0f}s, layout {opts.layout})")
        render_clip(src, p, tr, opts, out, info)
        files[p.index] = out
    for p in plans:  # klip yang tidak dirender ulang tetap dicantumkan di POSTING.md
        if p.index not in files:
            existing = sorted(work.glob(f"clip_{p.index:02d}_*.mp4"))
            if existing:
                files[p.index] = existing[0]
    return files


def print_plans(plans: list[ClipPlan]) -> None:
    print(f"\n{'#':>2}  {'skor':>4}  {'mulai':>7}  {'durasi':>6}  hook")
    for p in plans:
        co = " [cold open]" if p.cold_open else ""
        print(f"{p.index:>2}  {p.score:>4}  {_fmt_ts(p.start):>7}  {p.duration:>5.0f}s  {p.hook_text}{co}")


def options_from_args(args) -> RenderOptions:
    style = CaptionStyle(
        font=args.font,
        size=args.font_size,
        highlight=args.highlight,
        uppercase=not args.no_uppercase,
        words_per_chunk=args.words,
        hook_seconds=args.hook_seconds,
    )
    return RenderOptions(layout=args.layout, silence=args.silence, style=style)


def parse_only(value: str) -> set[int]:
    return {int(x) for x in value.split(",") if x.strip()} if value else set()


# --------------------------------------------------------------------------- perintah

def cmd_clip(args) -> int:
    out_root = args.out
    src = resolve_source(args.source, out_root)
    work = out_root / slug(src.stem, 60)
    work.mkdir(parents=True, exist_ok=True)
    tr, tr_path = get_transcript(args, src, work)
    plans = make_plans(args, tr)
    if not plans:
        raise SystemExit("Tidak ada momen yang cocok. Coba perkecil --min atau perbesar --max.")
    opts = options_from_args(args)
    plan_path = work / "clips.json"
    save_plan(plan_path, src, tr_path, opts, plans)
    print_plans(plans)
    if args.plan_only:
        write_posting(plans, {}, work, src)
        print(f"\nRencana disimpan di {plan_path}\nEdit hook_text / start / end kalau perlu, lalu jalankan:")
        print(f'  python -m clipper render "{plan_path}"')
        return 0
    files = render_all(src, tr, plans, opts, work, parse_only(args.only))
    posting = write_posting(plans, files, work, src)
    print(f"\nSelesai! {len(files)} klip di folder: {work}\nCaption, judul & hashtag: {posting}")
    return 0


def cmd_render(args) -> int:
    data = json.loads(args.plan.read_text(encoding="utf-8"))
    src = Path(data["source"])
    tr = load_transcript(Path(data["transcript"]))
    st = data.get("settings", {})
    style = CaptionStyle(**{k: v for k, v in st.get("style", {}).items() if k in CaptionStyle.__dataclass_fields__})
    opts = RenderOptions(layout=st.get("layout", "blur"), silence=st.get("silence", 0.7), style=style)
    plans = [ClipPlan.from_dict(c) for c in data["clips"]]
    work = args.plan.parent
    files = render_all(src, tr, plans, opts, work, parse_only(args.only))
    posting = write_posting(plans, files, work, src)
    print(f"\nSelesai! {len(files)} klip di folder: {work}\nCaption, judul & hashtag: {posting}")
    return 0


def cmd_hooks(args) -> int:
    text = args.topic
    if Path(text).is_file():
        text = Path(text).read_text(encoding="utf-8")
    if args.ai != "off":
        try:
            rows = hooks_ai(text, args.n, args.niche, args.model)
            rows.sort(key=lambda r: r["score"], reverse=True)
            print(f"\n{len(rows)} hook dari AI (diurutkan dari skor tertinggi):\n")
            for i, r in enumerate(rows, 1):
                print(f"{i:>2}. [{r['score']:>3}] {r['text']}\n      rumus: {r['formula']} - {r['why']}")
            return 0
        except AIError as exc:
            if args.ai == "on":
                raise SystemExit(f"[AI] gagal: {exc}")
            print(f"[AI] tidak dipakai ({exc}) -> pakai template rumus offline")
    print(f"\nHook dari template rumus untuk topik '{args.topic}':\n")
    for i, (t, f, sc) in enumerate(topic_hooks(args.topic, args.n), 1):
        print(f"{i:>2}. [{sc.score:>3}] {t}\n      rumus: {f.name} - {f.why}")
    print("\nTips: ganti kata-kata umum dengan detail spesifik (angka, nama, hasil nyata) supaya lebih nendang.")
    return 0


def cmd_score(args) -> int:
    for text in args.texts:
        sc = score_hook(text)
        print(f"\n\"{text}\"\n  Skor: {sc.score}/100  ->  {sc.grade}")
        for g in sc.good:
            print(f"  + {g}")
        for b in sc.bad:
            print(f"  - {b}")
    return 0


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(
        prog="python -m clipper",
        description="AI Clipper: video panjang -> klip vertikal siap posting, lengkap dengan hook.",
    )
    sub = p.add_subparsers(dest="cmd", required=True)

    c = sub.add_parser("clip", help="potong video panjang jadi beberapa klip viral")
    c.add_argument("source", help="path file video, atau link (YouTube, dll.)")
    c.add_argument("-n", "--clips", type=int, default=5, help="jumlah klip (default 5)")
    c.add_argument("--min", type=float, default=20, help="durasi minimal klip, detik (default 20)")
    c.add_argument("--max", type=float, default=60, help="durasi maksimal klip, detik (default 60)")
    c.add_argument("--niche", default="", help="niche/target audiens, mis. 'bisnis anak muda'")
    c.add_argument("--ai", choices=["auto", "on", "off"], default="auto", help="pakai AI Claude (default auto)")
    c.add_argument("--model", default=DEFAULT_MODEL, help=f"model AI (default {DEFAULT_MODEL})")
    c.add_argument("--lang", default=None, help="bahasa video, mis. id atau en (default deteksi otomatis)")
    c.add_argument("--whisper-model", default="small", help="tiny/base/small/medium/large-v3 (default small)")
    c.add_argument("--transcript", type=Path, help="pakai transkrip sendiri (.srt/.vtt/.json)")
    c.add_argument("--out", type=Path, default=Path("hasil"), help="folder output (default ./hasil)")
    c.add_argument("--plan-only", action="store_true", help="hanya buat rencana klip (clips.json), belum render")
    c.add_argument("--only", default="", help="render klip nomor tertentu saja, mis. 1,3")
    c.add_argument("--layout", choices=LAYOUTS, default="blur",
                   help="blur = video utuh + latar blur (aman untuk podcast 2 orang), crop = potong tengah, "
                        "face = crop mengikuti wajah (butuh opencv)")
    c.add_argument("--silence", type=float, default=0.7, help="potong jeda > N detik (0 = matikan, default 0.7)")
    c.add_argument("--no-cold-open", action="store_true", help="jangan putar teaser di awal klip")
    c.add_argument("--hook-seconds", type=float, default=0, help="lama teks hook tampil (0 = sepanjang klip)")
    c.add_argument("--font", default="Arial Black", help="font caption (default Arial Black)")
    c.add_argument("--font-size", type=int, default=84)
    c.add_argument("--highlight", default="#FFE600", help="warna kata aktif (default kuning #FFE600)")
    c.add_argument("--words", type=int, default=3, help="kata per baris caption (default 3)")
    c.add_argument("--no-uppercase", action="store_true", help="caption tidak huruf kapital semua")
    c.set_defaults(func=cmd_clip)

    r = sub.add_parser("render", help="render ulang dari clips.json (setelah kamu edit hook/timing)")
    r.add_argument("plan", type=Path, help="path ke clips.json")
    r.add_argument("--only", default="", help="render klip nomor tertentu saja, mis. 2,4")
    r.set_defaults(func=cmd_render)

    h = sub.add_parser("hooks", help="bikin banyak hook untuk topik / naskah / file teks")
    h.add_argument("topic", help="topik atau isi konten (atau path file .txt)")
    h.add_argument("-n", type=int, default=10, help="jumlah hook (default 10)")
    h.add_argument("--niche", default="")
    h.add_argument("--ai", choices=["auto", "on", "off"], default="auto")
    h.add_argument("--model", default=DEFAULT_MODEL)
    h.set_defaults(func=cmd_hooks)

    s = sub.add_parser("score", help="nilai kekuatan hook (0-100) + saran perbaikan")
    s.add_argument("texts", nargs="+", help="satu atau beberapa kalimat hook")
    s.set_defaults(func=cmd_score)
    return p


def main(argv: list[str] | None = None) -> int:
    for stream in (sys.stdout, sys.stderr):
        try:
            stream.reconfigure(encoding="utf-8", errors="replace")
        except (AttributeError, ValueError):
            pass
    args = build_parser().parse_args(argv)
    return args.func(args)
