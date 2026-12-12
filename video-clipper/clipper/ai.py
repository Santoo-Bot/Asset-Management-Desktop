"""Mode AI: Claude memilih momen paling viral dan menulis hook, judul, caption, dan hashtag."""

from __future__ import annotations

import json

from .hooks import PLAYBOOK_PROMPT, score_hook
from .moments import ClipPlan, default_caption, default_hashtags, resolve_overlaps, snap_to_words
from .transcript import Transcript

DEFAULT_MODEL = "claude-opus-5-5"


class AIError(RuntimeError):
    pass


SYSTEM_CLIPS = f"""\
Kamu adalah editor video short-form dan social media strategist kelas dunia. Spesialisasimu: memotong
podcast, wawancara, dan video panjang menjadi klip TikTok / Reels / YouTube Shorts yang ditonton sampai
habis. Klienmu dibayar per 1000 views, jadi yang penting adalah: hook yang menghentikan scroll di 1-3
detik pertama, retensi tinggi, dan klip yang memancing komentar dan share.

{PLAYBOOK_PROMPT}
Tulis semua teks (hook, judul, caption) dalam bahasa yang sama dengan transkrip, gaya lisan yang natural.
Timestamp harus diambil dari transkrip (dalam detik)."""

CLIPS_SCHEMA = {
    "type": "object",
    "properties": {
        "clips": {
            "type": "array",
            "items": {
                "type": "object",
                "properties": {
                    "start": {"type": "number", "description": "detik mulai klip, di awal sebuah kalimat"},
                    "end": {"type": "number", "description": "detik akhir klip, setelah payoff selesai diucapkan"},
                    "hook_text": {"type": "string", "description": "teks hook di layar, maksimal 10 kata"},
                    "hook_alternatives": {
                        "type": "array",
                        "items": {"type": "string"},
                        "description": "3 hook alternatif dengan rumus berbeda untuk A/B test",
                    },
                    "title": {"type": "string", "description": "judul untuk YouTube Shorts, maksimal 70 karakter"},
                    "cold_open_start": {
                        "type": "number",
                        "description": "detik mulai kalimat teaser yang diputar di awal, atau -1 jika tanpa cold open",
                    },
                    "cold_open_end": {"type": "number", "description": "detik akhir teaser, atau -1"},
                    "caption": {"type": "string", "description": "caption posting 1-2 kalimat + ajakan komentar"},
                    "hashtags": {"type": "array", "items": {"type": "string"}},
                    "virality_score": {"type": "integer", "description": "perkiraan potensi viral 1-100"},
                    "reason": {"type": "string", "description": "kenapa momen ini berpotensi viral, 1 kalimat"},
                },
                "required": [
                    "start", "end", "hook_text", "hook_alternatives", "title", "cold_open_start",
                    "cold_open_end", "caption", "hashtags", "virality_score", "reason",
                ],
                "additionalProperties": False,
            },
        }
    },
    "required": ["clips"],
    "additionalProperties": False,
}

HOOKS_SCHEMA = {
    "type": "object",
    "properties": {
        "hooks": {
            "type": "array",
            "items": {
                "type": "object",
                "properties": {
                    "text": {"type": "string"},
                    "formula": {"type": "string"},
                    "why": {"type": "string"},
                },
                "required": ["text", "formula", "why"],
                "additionalProperties": False,
            },
        }
    },
    "required": ["hooks"],
    "additionalProperties": False,
}


def _call(system: str, user: str, schema: dict, model: str, effort: str) -> dict:
    try:
        import anthropic
    except ImportError as exc:
        raise AIError("paket 'anthropic' belum terpasang (pip install anthropic)") from exc

    try:
        client = anthropic.Anthropic()
        resp = client.beta.messages.create(
            model=model,
            max_tokens=16000,
            betas=["server-side-fallback-2026-07-01"],
            fallbacks="default",
            output_config={"effort": effort, "format": {"type": "json_schema", "schema": schema}},
            system=system,
            messages=[{"role": "user", "content": user}],
        )
    except anthropic.AuthenticationError as exc:
        raise AIError("kunci API tidak valid / belum login (jalankan: ant auth login, atau set ANTHROPIC_API_KEY)") from exc
    except anthropic.RateLimitError as exc:
        raise AIError("kena rate limit API, coba lagi sebentar lagi") from exc
    except anthropic.APIStatusError as exc:
        raise AIError(f"API error {exc.status_code}: {exc.message}") from exc
    except anthropic.APIConnectionError as exc:
        raise AIError("tidak bisa terhubung ke API (cek koneksi internet)") from exc
    except TypeError as exc:  # kredensial tidak ditemukan sama sekali
        raise AIError(f"kredensial API tidak ditemukan: {exc}") from exc

    if resp.stop_reason == "refusal":
        raise AIError("permintaan ditolak oleh model")
    if resp.stop_reason == "max_tokens":
        raise AIError("jawaban AI terpotong (max_tokens); kurangi jumlah klip")
    text = next((b.text for b in resp.content if b.type == "text"), "")
    try:
        return json.loads(text)
    except json.JSONDecodeError as exc:
        raise AIError("jawaban AI bukan JSON yang valid") from exc


def format_transcript(tr: Transcript) -> str:
    return "\n".join(f"[{s.start:.1f}-{s.end:.1f}] {s.text}" for s in tr.sentences())


def plan_clips_ai(
    tr: Transcript,
    n: int = 5,
    min_len: float = 20.0,
    max_len: float = 60.0,
    niche: str = "",
    model: str = DEFAULT_MODEL,
    cold_open: bool = True,
) -> list[ClipPlan]:
    user = (
        f"Berikut transkrip video (durasi {tr.duration:.0f} detik). Pilih {n} momen terbaik untuk dijadikan "
        f"klip vertikal berdurasi {min_len:.0f}-{max_len:.0f} detik, tidak saling tumpang tindih, urutkan dari "
        f"potensi viral tertinggi."
        + (f" Niche/target audiens: {niche}." if niche else "")
        + ("" if cold_open else " Jangan gunakan cold open (isi -1).")
        + "\n\n<transkrip>\n"
        + format_transcript(tr)
        + "\n</transkrip>"
    )
    data = _call(SYSTEM_CLIPS, user, CLIPS_SCHEMA, model, effort="high")
    return clips_from_ai(data, tr, min_len, max_len, niche, cold_open)


def clips_from_ai(
    data: dict, tr: Transcript, min_len: float, max_len: float, niche: str = "", cold_open: bool = True
) -> list[ClipPlan]:
    """Validasi jawaban AI: jepit ke durasi video, rapikan ke batas kata, buang yang tumpang tindih."""
    plans: list[ClipPlan] = []
    total = tr.duration
    for c in data.get("clips", []):
        s, e = max(0.0, float(c["start"])), min(total, float(c["end"]))
        if e - s < min_len * 0.6:
            e = min(total, s + min_len)
        if e - s > max_len * 1.15:
            e = s + max_len
        if e <= s:
            continue
        s, e = snap_to_words(tr, s, e)
        if any(s < p.end and e > p.start for p in plans):
            continue
        co = None
        cs, ce = float(c.get("cold_open_start", -1)), float(c.get("cold_open_end", -1))
        if cold_open and cs >= 0 and ce > cs and ce - cs <= 10 and 0 <= cs < total:
            co = [round(cs, 3), round(min(ce, total), 3)]
        hook = c["hook_text"].strip() or c["title"].strip()
        text = tr.text_between(s, e)
        plans.append(
            ClipPlan(
                index=0,
                start=s,
                end=e,
                title=c["title"].strip() or hook,
                hook_text=hook,
                caption=c["caption"].strip() or default_caption(hook),
                hashtags=[h if h.startswith("#") else f"#{h}" for h in c["hashtags"]] or default_hashtags(text, niche),
                score=int(max(1, min(100, c.get("virality_score", 50)))),
                reason=c["reason"].strip(),
                cold_open=co,
                hook_alternatives=[h.strip() for h in c.get("hook_alternatives", []) if h.strip()][:3],
                source="ai",
            )
        )
    resolve_overlaps(plans)
    plans.sort(key=lambda p: p.score, reverse=True)
    for k, p in enumerate(plans, 1):
        p.index = k
    return plans


SYSTEM_HOOKS = f"""\
Kamu adalah copywriter hook short-form terbaik di Indonesia. Kamu menulis hook untuk TikTok, Reels, dan
YouTube Shorts yang menghentikan scroll dalam 1-3 detik.

{PLAYBOOK_PROMPT}"""


def hooks_ai(topic: str, n: int = 10, niche: str = "", model: str = DEFAULT_MODEL) -> list[dict]:
    user = (
        f"Tulis {n} hook berbeda (masing-masing maksimal 10 kata, rumus berbeda-beda) untuk konten berikut."
        + (f" Niche/target audiens: {niche}." if niche else "")
        + f"\n\n<konten>\n{topic}\n</konten>"
    )
    data = _call(SYSTEM_HOOKS, user, HOOKS_SCHEMA, model, effort="medium")
    rows = data.get("hooks", [])
    for r in rows:
        r["score"] = score_hook(r["text"]).score
    return rows
