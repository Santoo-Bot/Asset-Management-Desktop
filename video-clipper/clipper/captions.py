"""Subtitle ASS: caption kata-per-kata (kata aktif menyala) + banner hook di atas."""

from __future__ import annotations

from dataclasses import dataclass

from .transcript import Word

W, H = 1080, 1920


@dataclass
class CaptionStyle:
    font: str = "Arial Black"
    size: int = 84
    color: str = "#FFFFFF"
    highlight: str = "#FFE600"
    outline: int = 7
    uppercase: bool = True
    words_per_chunk: int = 3
    max_chunk_chars: int = 18
    margin_v: int = 500  # jarak caption dari bawah layar (menghindari tombol TikTok/Reels)
    hook_size: int = 68
    hook_text_color: str = "#111111"
    hook_box_color: str = "#FFFFFF"
    hook_margin_v: int = 300  # jarak banner hook dari atas
    hook_seconds: float = 0.0  # 0 = tampil sepanjang klip


def ass_color(hex_color: str, alpha: int = 0) -> str:
    h = hex_color.lstrip("#")
    if len(h) != 6:
        raise ValueError(f"warna harus format #RRGGBB, bukan {hex_color!r}")
    r, g, b = h[0:2], h[2:4], h[4:6]
    return f"&H{alpha:02X}{b}{g}{r}".upper()


def ass_time(t: float) -> str:
    t = max(0.0, t)
    cs = int(round(t * 100))
    h, cs = divmod(cs, 360000)
    m, cs = divmod(cs, 6000)
    s, cs = divmod(cs, 100)
    return f"{h}:{m:02d}:{s:02d}.{cs:02d}"


def _esc(text: str) -> str:
    return text.replace("\\", "/").replace("{", "(").replace("}", ")").replace("\n", " ")


def chunk_words(words: list[Word], per_chunk: int, max_chars: int, max_gap: float = 0.6) -> list[list[Word]]:
    """Kelompokkan kata jadi potongan 1-3 kata; pecah juga kalau ada jeda atau akhir kalimat."""
    chunks: list[list[Word]] = []
    cur: list[Word] = []
    for w in words:
        if cur:
            text_len = sum(len(x.text) + 1 for x in cur) + len(w.text)
            gap = w.start - cur[-1].end
            if len(cur) >= per_chunk or text_len > max_chars or gap > max_gap or cur[-1].text[-1:] in ".?!,":
                chunks.append(cur)
                cur = []
        cur.append(w)
    if cur:
        chunks.append(cur)
    return chunks


def build_ass(words: list[Word], hook_text: str, duration: float, style: CaptionStyle) -> str:
    st = style
    header = f"""[Script Info]
ScriptType: v4.00+
PlayResX: {W}
PlayResY: {H}
WrapStyle: 0
ScaledBorderAndShadow: yes

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Cap,{st.font},{st.size},{ass_color(st.color)},{ass_color(st.highlight)},&H00000000,&H64000000,-1,0,0,0,100,100,1,0,1,{st.outline},2,2,70,70,{st.margin_v},1
Style: Hook,{st.font},{st.hook_size},{ass_color(st.hook_text_color)},{ass_color(st.hook_text_color)},{ass_color(st.hook_box_color)},&H64000000,-1,0,0,0,100,100,0,0,3,16,0,8,90,90,{st.hook_margin_v},1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
"""
    lines: list[str] = []
    hl = ass_color(st.highlight)

    def fmt(word: str) -> str:
        return _esc(word.upper() if st.uppercase else word)

    chunks = chunk_words(words, st.words_per_chunk, st.max_chunk_chars)
    for ci, chunk in enumerate(chunks):
        nxt = chunks[ci + 1][0].start if ci + 1 < len(chunks) else None
        chunk_end = chunk[-1].end + 0.35
        if nxt is not None:
            # tutup celah kecil supaya caption tidak berkedip, tapi jangan menimpa potongan berikutnya
            chunk_end = nxt if nxt - chunk[-1].end < 0.5 else min(chunk_end, nxt)
        chunk_end = min(chunk_end, duration)
        for wi, w in enumerate(chunk):
            start = w.start
            end = chunk[wi + 1].start if wi + 1 < len(chunk) else chunk_end
            if end <= start:
                continue
            parts = []
            for k, x in enumerate(chunk):
                if k == wi:
                    parts.append(f"{{\\c{hl}\\fscx112\\fscy112}}{fmt(x.text)}{{\\r}}")
                else:
                    parts.append(fmt(x.text))
            lines.append(f"Dialogue: 0,{ass_time(start)},{ass_time(end)},Cap,,0,0,0,,{' '.join(parts)}")

    if hook_text.strip():
        hook_end = duration if st.hook_seconds <= 0 else min(st.hook_seconds, duration)
        pop = "{\\fad(120,0)\\fscx85\\fscy85\\t(0,180,\\fscx100\\fscy100)}"
        lines.append(f"Dialogue: 1,{ass_time(0)},{ass_time(hook_end)},Hook,,0,0,0,,{pop}{_esc(hook_text.strip())}")

    return header + "\n".join(lines) + "\n"
