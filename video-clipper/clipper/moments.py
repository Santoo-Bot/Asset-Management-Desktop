"""Rencana klip (ClipPlan) dan pemilih momen viral secara heuristik (offline, tanpa AI)."""

from __future__ import annotations

import re
from collections import Counter
from dataclasses import asdict, dataclass, field

from .hooks import engagement, make_hook_text, score_hook
from .transcript import Segment, Transcript

# Kalimat yang dimulai kata-kata ini biasanya kelanjutan dari kalimat sebelumnya (konteks hilang).
CONTINUATION_STARTS = {
    "dan", "terus", "trus", "makanya", "karena", "soalnya", "jadi", "nah", "itu", "tadi", "and",
    "because", "so", "which", "yang",
}
STOPWORDS = set(
    """yang dan di ke dari itu ini ada aku kamu saya gue gua lo lu dia kita kami mereka akan sudah udah
    sih kan ya juga aja saja bisa tidak nggak gak ga enggak dengan untuk buat pada karena jadi tapi kalau
    kalo atau lebih sama banget gitu kayak seperti tuh deh dong lagi masih mau apa gimana kenapa terus
    the a an to of and is it in that you i we they for on with this be are was so but just like""".split()
)


@dataclass
class ClipPlan:
    index: int
    start: float
    end: float
    title: str
    hook_text: str
    caption: str = ""
    hashtags: list[str] = field(default_factory=list)
    score: int = 0
    reason: str = ""
    cold_open: list[float] | None = None  # [start, end] atau None
    hook_alternatives: list[str] = field(default_factory=list)
    source: str = "heuristic"

    @property
    def duration(self) -> float:
        extra = (self.cold_open[1] - self.cold_open[0]) if self.cold_open else 0.0
        return self.end - self.start + extra

    def to_dict(self) -> dict:
        return asdict(self)

    @classmethod
    def from_dict(cls, d: dict) -> "ClipPlan":
        known = {k: d[k] for k in cls.__dataclass_fields__ if k in d}
        return cls(**known)


def _first_word(seg: Segment) -> str:
    return re.sub(r"[^\w]", "", seg.text.split()[0].lower()) if seg.text.split() else ""


def keywords(text: str, k: int = 3) -> list[str]:
    toks = [re.sub(r"[^\w]", "", t.lower()) for t in text.split()]
    toks = [t for t in toks if len(t) > 3 and t not in STOPWORDS and not t.isdigit()]
    return [w for w, _ in Counter(toks).most_common(k)]


def default_hashtags(text: str, niche: str = "") -> list[str]:
    tags = [f"#{w}" for w in keywords(text, 3)]
    if niche:
        tags.insert(0, "#" + re.sub(r"\s+", "", niche.lower()))
    tags += ["#fyp", "#podcastclips"]
    seen, out = set(), []
    for t in tags:
        if t not in seen:
            seen.add(t)
            out.append(t)
    return out[:6]


def default_caption(hook: str) -> str:
    return f"{hook.rstrip('.')} \U0001F447 Setuju nggak? Tulis pendapatmu di komentar."


def snap_to_words(tr: Transcript, start: float, end: float) -> tuple[float, float]:
    """Rapikan start/end ke batas kata: kata yang terpotong ikut masuk utuh, plus padding kecil
    yang tidak sampai menabrak kata sebelum/sesudahnya."""
    words = tr.words
    if not words:
        return start, end
    first = next((i for i, w in enumerate(words) if w.end > start), len(words) - 1)
    last = max((i for i, w in enumerate(words) if w.start < end), default=first)
    last = max(last, first)
    s, e = words[first].start, words[last].end
    prev_end = words[first - 1].end if first > 0 else 0.0
    next_start = words[last + 1].start if last + 1 < len(words) else e + 1.0
    s -= min(0.08, max(0.0, s - prev_end - 0.02))
    e += min(0.25, max(0.0, next_start - e - 0.02))
    return round(max(0.0, s), 3), round(e, 3)


def resolve_overlaps(plans: list[ClipPlan]) -> list[ClipPlan]:
    """Pastikan klip tidak tumpang tindih setelah padding (potong ekor klip yang lebih awal)."""
    ordered = sorted(plans, key=lambda p: p.start)
    for a, b in zip(ordered, ordered[1:]):
        if a.end > b.start:
            a.end = round(b.start, 3)
    return plans


def find_moments(
    tr: Transcript,
    n: int = 5,
    min_len: float = 20.0,
    max_len: float = 60.0,
    niche: str = "",
    cold_open: bool = True,
) -> list[ClipPlan]:
    """Cari `n` momen terbaik yang tidak saling tumpang tindih."""
    sents = [s for s in tr.sentences() if s.text.strip()]
    if not sents:
        return []
    hook_sc = [score_hook(s.text).score for s in sents]
    eng_sc = [engagement(s.text) for s in sents]

    candidates: list[tuple[float, int, int]] = []
    for i in range(len(sents)):
        opener = hook_sc[i]
        if len(sents[i].words) < 4 and i + 1 < len(sents):
            opener = max(opener, score_hook(sents[i].text + " " + sents[i + 1].text).score)
        cont_pen = 12 if _first_word(sents[i]) in CONTINUATION_STARTS else 0
        for j in range(i, len(sents)):
            dur = sents[j].end - sents[i].start
            if dur > max_len:
                break
            if dur < min_len:
                continue
            body = eng_sc[i : j + 1]
            density = sum(body) / len(body)
            peak = max(body)
            n_words = sum(len(s.words) for s in sents[i : j + 1])
            pace = n_words / max(dur, 1)
            score = 0.45 * opener + 0.30 * density + 0.15 * peak - cont_pen
            score += 5 if re.search(r"[.?!…]$", sents[j].text.strip()) else -5
            score += 4 if 2.0 <= pace <= 4.2 else 0
            score += 3 if 25 <= dur <= 50 else 0
            score += 0.10 * eng_sc[j]  # payoff di akhir
            candidates.append((score, i, j))

    candidates.sort(reverse=True)
    chosen: list[tuple[float, int, int]] = []
    for score, i, j in candidates:
        if len(chosen) >= n:
            break
        s, e = sents[i].start, sents[j].end
        if any(s < sents[cj].end and e > sents[ci].start for _, ci, cj in chosen):
            continue
        chosen.append((score, i, j))

    plans: list[ClipPlan] = []
    for score, i, j in chosen:
        window = sents[i : j + 1]
        start, end = snap_to_words(tr, window[0].start, window[-1].end)
        text = " ".join(s.text for s in window)

        # Kalimat paling kuat sebagai hook teks + kandidat cold open.
        best_k = max(range(len(window)), key=lambda k: hook_sc[i + k] + 0.3 * eng_sc[i + k])
        best = window[best_k]
        hook = make_hook_text(best.text)
        co = None
        best_dur = best.end - best.start
        if (
            cold_open
            and best_k > 0
            and 1.5 <= best_dur <= 7.0
            and hook_sc[i + best_k] >= max(60, hook_sc[i] + 15)
        ):
            co = [round(best.start - 0.05, 3), round(best.end + 0.15, 3)]

        alts = []
        for k in sorted(range(len(window)), key=lambda k: -hook_sc[i + k])[:4]:
            cand = make_hook_text(window[k].text)
            if cand != hook and cand not in alts:
                alts.append(cand)
        plans.append(
            ClipPlan(
                index=0,
                start=start,
                end=end,
                title=hook,
                hook_text=hook,
                caption=default_caption(hook),
                hashtags=default_hashtags(text, niche),
                score=int(max(0, min(100, score))),
                reason=f"hook pembuka {hook_sc[i]}/100, kepadatan isi {sum(eng_sc[i:j+1])/(j-i+1):.0f}/100",
                cold_open=co,
                hook_alternatives=alts[:3],
                source="heuristic",
            )
        )
    resolve_overlaps(plans)
    plans.sort(key=lambda p: p.score, reverse=True)
    for k, p in enumerate(plans, 1):
        p.index = k
    return plans
