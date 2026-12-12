"""Model transkrip (kata + segmen bertimestamp), loader SRT/VTT/JSON, dan transkripsi Whisper."""

from __future__ import annotations

import json
import re
import sys
from dataclasses import asdict, dataclass, field
from pathlib import Path


@dataclass
class Word:
    start: float
    end: float
    text: str


@dataclass
class Segment:
    start: float
    end: float
    text: str
    words: list[Word] = field(default_factory=list)


_SENTENCE_END = re.compile(r"[.?!…]+[\"')\]]*$")


@dataclass
class Transcript:
    segments: list[Segment]
    language: str = ""

    @property
    def words(self) -> list[Word]:
        return [w for s in self.segments for w in s.words]

    @property
    def duration(self) -> float:
        return self.segments[-1].end if self.segments else 0.0

    def words_between(self, start: float, end: float) -> list[Word]:
        return [w for w in self.words if w.end > start and w.start < end]

    def text_between(self, start: float, end: float) -> str:
        return " ".join(w.text for w in self.words_between(start, end))

    def sentences(self, max_words: int = 28) -> list[Segment]:
        """Pecah transkrip jadi kalimat berdasarkan tanda baca di akhir kata.

        Kalimat yang terlalu panjang (tanpa tanda baca) dipotong tiap `max_words` kata.
        """
        out: list[Segment] = []
        cur: list[Word] = []
        for w in self.words:
            cur.append(w)
            if _SENTENCE_END.search(w.text) or len(cur) >= max_words:
                out.append(_segment_from_words(cur))
                cur = []
        if cur:
            out.append(_segment_from_words(cur))
        return out

    def to_json(self) -> dict:
        return {"language": self.language, "segments": [asdict(s) for s in self.segments]}

    @classmethod
    def from_json(cls, data: dict) -> "Transcript":
        segs = []
        for s in data["segments"]:
            words = [Word(**w) for w in s.get("words", [])]
            seg = Segment(start=s["start"], end=s["end"], text=s["text"], words=words)
            if not seg.words:
                seg.words = interpolate_words(seg.start, seg.end, seg.text)
            segs.append(seg)
        return cls(segments=segs, language=data.get("language", ""))

    def save(self, path: Path) -> None:
        path.write_text(json.dumps(self.to_json(), ensure_ascii=False, indent=1), encoding="utf-8")


def _segment_from_words(words: list[Word]) -> Segment:
    return Segment(
        start=words[0].start,
        end=words[-1].end,
        text=" ".join(w.text for w in words),
        words=list(words),
    )


def interpolate_words(start: float, end: float, text: str) -> list[Word]:
    """Bagi durasi segmen ke tiap kata sebanding panjang hurufnya (untuk SRT tanpa timing per kata)."""
    tokens = text.split()
    if not tokens:
        return []
    total = sum(len(t) + 1 for t in tokens)
    dur = max(end - start, 0.01)
    words, t = [], start
    for tok in tokens:
        d = dur * (len(tok) + 1) / total
        words.append(Word(round(t, 3), round(t + d, 3), tok))
        t += d
    words[-1].end = end
    return words


# --------------------------------------------------------------------------- loaders

_TS = re.compile(
    r"(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{1,3})\s*-->\s*(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{1,3})"
)
_TAG = re.compile(r"<[^>]+>|\{[^}]+\}")


def _ts(h, m, s, ms) -> float:
    return int(h or 0) * 3600 + int(m) * 60 + int(s) + int(ms.ljust(3, "0")) / 1000


def parse_srt(text: str) -> Transcript:
    """Parse SRT atau WebVTT."""
    segs: list[Segment] = []
    for block in re.split(r"\n\s*\n", text.replace("\r\n", "\n").replace("\r", "\n")):
        lines = block.strip().split("\n")
        for i, line in enumerate(lines):
            m = _TS.search(line)
            if not m:
                continue
            start = _ts(*m.group(1, 2, 3, 4))
            end = _ts(*m.group(5, 6, 7, 8))
            body = " ".join(_TAG.sub("", ln).strip() for ln in lines[i + 1 :]).strip()
            if body and end > start:
                segs.append(Segment(start, end, body, interpolate_words(start, end, body)))
            break
    segs.sort(key=lambda s: s.start)
    return Transcript(segments=segs)


def load_transcript(path: Path) -> Transcript:
    suffix = path.suffix.lower()
    raw = path.read_text(encoding="utf-8-sig")
    if suffix == ".json":
        return Transcript.from_json(json.loads(raw))
    if suffix in (".srt", ".vtt"):
        return parse_srt(raw)
    raise ValueError(f"Format transkrip tidak dikenal: {path.name} (pakai .json, .srt, atau .vtt)")


# --------------------------------------------------------------------------- whisper

def transcribe(
    media: Path,
    model_size: str = "small",
    language: str | None = None,
    device: str = "auto",
) -> Transcript:
    """Transkripsi dengan faster-whisper, lengkap dengan timestamp per kata."""
    try:
        from faster_whisper import WhisperModel
    except ImportError as exc:  # pragma: no cover - tergantung instalasi user
        raise SystemExit(
            "faster-whisper belum terpasang. Jalankan: pip install faster-whisper\n"
            "Atau berikan transkrip sendiri dengan --transcript file.srt"
        ) from exc

    print(f"[transkrip] memuat model Whisper '{model_size}' (pertama kali akan diunduh)...")
    model = WhisperModel(model_size, device=device, compute_type="default")
    segments, info = model.transcribe(
        str(media),
        language=language or None,
        word_timestamps=True,
        vad_filter=True,
        beam_size=5,
    )
    total = getattr(info, "duration", 0) or 0
    out: list[Segment] = []
    for s in segments:
        words = [Word(round(w.start, 3), round(w.end, 3), w.word.strip()) for w in (s.words or []) if w.word.strip()]
        if not words:
            continue
        out.append(Segment(round(s.start, 3), round(s.end, 3), s.text.strip(), words))
        if total:
            sys.stdout.write(f"\r[transkrip] {min(s.end / total, 1):.0%}")
            sys.stdout.flush()
    print()
    lang = getattr(info, "language", "") or (language or "")
    print(f"[transkrip] selesai: {len(out)} segmen, bahasa terdeteksi: {lang}")
    return Transcript(segments=out, language=lang)
