import json
import shutil
import subprocess
import sys
import types
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from clipper import ai  # noqa: E402
from clipper.captions import CaptionStyle, ass_color, ass_time, build_ass, chunk_words  # noqa: E402
from clipper.face import crop_keyframes, x_expression  # noqa: E402
from clipper.hooks import make_hook_text, score_hook, topic_hooks  # noqa: E402
from clipper.moments import ClipPlan, find_moments, snap_to_words  # noqa: E402
from clipper.render import (  # noqa: E402
    RenderOptions, build_filtergraph, build_pieces, map_time, probe, reframe_filter, remap_words, render_clip,
)
from clipper.transcript import Transcript, Word, interpolate_words, parse_srt  # noqa: E402

SRT = """1
00:00:00,000 --> 00:00:03,000
Halo semuanya, selamat datang di podcast.

2
00:00:03,200 --> 00:00:06,000
Jadi tadi kita bahas kerjaan kantor.

3
00:00:06,100 --> 00:00:09,500
Ternyata kesalahan terbesar anak muda itu bukan gaji kecil.

4
00:00:09,600 --> 00:00:12,500
Aku pernah hampir bangkrut gara-gara paylater.

5
00:00:14,500 --> 00:00:18,000
Kenapa kamu harus berhenti pakai paylater sekarang juga?

6
00:00:18,100 --> 00:00:21,000
Karena bunganya diam-diam bikin kamu miskin.
"""


@pytest.fixture
def tr():
    return parse_srt(SRT)


# ----------------------------------------------------------------- hooks

def test_score_hook_rewards_strong_and_penalizes_weak():
    strong = score_hook("Kenapa kamu harus berhenti pakai paylater sekarang?")
    weak = score_hook("Halo semuanya selamat datang kembali di channel aku hari ini")
    assert strong.score >= 70
    assert weak.score < 40
    assert any("pembuka lemah" in b for b in weak.bad)


def test_score_hook_long_text_penalized():
    long = score_hook(" ".join(["kata"] * 25))
    assert long.score < 30
    assert any("terlalu panjang" in b for b in long.bad)


def test_make_hook_text_strips_weak_opener_and_truncates():
    out = make_hook_text("jadi eh ternyata orang kaya itu nggak pernah nabung di bank sama sekali loh guys")
    assert out.startswith("Ternyata")
    assert out.endswith("...")
    assert len(out.rstrip(".").split()) == 10


def test_topic_hooks_sorted_and_filled():
    rows = topic_hooks("investasi saham", 5)
    assert len(rows) == 5
    assert all("investasi saham" in t.lower() for t, _, _ in rows)
    scores = [s.score for _, _, s in rows]
    assert scores == sorted(scores, reverse=True)


# ----------------------------------------------------------------- transcript

def test_parse_srt_and_sentences(tr):
    assert len(tr.segments) == 6
    assert tr.duration == 21.0
    assert tr.segments[2].words[0].text == "Ternyata"
    assert tr.segments[2].words[-1].end == 9.5
    assert len(tr.sentences()) == 6


def test_parse_vtt():
    vtt = "WEBVTT\n\n00:01.000 --> 00:02.500\n<v Andi>Halo dunia</v>\n"
    t = parse_srt(vtt)
    assert t.segments[0].start == 1.0 and t.segments[0].text == "Halo dunia"


def test_interpolate_words_cover_segment():
    ws = interpolate_words(10.0, 12.0, "satu dua tiga")
    assert ws[0].start == 10.0 and ws[-1].end == 12.0
    assert all(a.end <= b.start + 1e-6 for a, b in zip(ws, ws[1:]))


def test_transcript_json_roundtrip(tmp_path, tr):
    p = tmp_path / "t.json"
    tr.save(p)
    back = Transcript.from_json(json.loads(p.read_text()))
    assert back.words[5].text == tr.words[5].text


# ----------------------------------------------------------------- moments

def test_find_moments_skips_weak_intro(tr):
    plans = find_moments(tr, n=1, min_len=8, max_len=16)
    assert len(plans) == 1
    p = plans[0]
    assert p.start >= 5.9  # tidak mulai dari "Halo semuanya"
    assert 8 <= p.end - p.start <= 16.5
    assert p.hook_text and p.caption and p.hashtags


def test_find_moments_no_overlap(tr):
    plans = find_moments(tr, n=3, min_len=5, max_len=10)
    spans = sorted((p.start, p.end) for p in plans)
    assert all(a[1] <= b[0] for a, b in zip(spans, spans[1:]))


def test_snap_to_words(tr):
    # 6.5 jatuh di tengah kata "Ternyata", 12.0 di tengah "paylater." -> keduanya ikut utuh
    s, e = snap_to_words(tr, 6.5, 12.0)
    assert 6.0 <= s <= 6.1 and 12.5 <= e <= 12.75
    # padding akhir tidak boleh menabrak kata berikutnya
    s2, e2 = snap_to_words(tr, 6.2, 9.0)
    assert e2 < 9.6


# ----------------------------------------------------------------- render helpers

def _plan(**kw):
    base = dict(index=1, start=6.0, end=21.0, title="t", hook_text="Hook")
    base.update(kw)
    return ClipPlan(**base)


def test_build_pieces_cuts_long_silence(tr):
    pieces = build_pieces(_plan(), tr.words, silence=0.7)
    assert len(pieces) == 2  # jeda 2 detik antara 12.5 dan 14.5 dipotong
    assert pieces[0][1] < 13 and pieces[1][0] > 14


def test_build_pieces_cold_open_first(tr):
    pieces = build_pieces(_plan(cold_open=[14.5, 18.0]), tr.words, silence=0)
    assert pieces == [(14.5, 18.0), (6.0, 21.0)]


def test_remap_words_and_map_time(tr):
    pieces = [(14.5, 18.0), (6.0, 21.0)]
    mapped, total = remap_words(tr.words_between(6, 21), pieces)
    assert total == pytest.approx(18.5)
    assert mapped[0].text == "Kenapa" and mapped[0].start == pytest.approx(0.0)
    assert all(0 <= w.start < w.end <= total + 1e-6 for w in mapped)
    assert map_time(15.0, pieces) == pytest.approx([0.5, 12.5])


def test_filtergraph_shape():
    g = build_filtergraph([(1, 2), (3, 4)], 1.0, reframe_filter("blur", 1920, 1080), "x.ass", True)
    assert "split=2[v0][v1]" in g and "concat=n=2:v=1:a=1[cv][ca]" in g
    assert "trim=start=2.000:end=3.000" in g and "ass=x.ass[outv]" in g and "loudnorm" in g


def test_reframe_crop_vertical_source():
    f = reframe_filter("crop", 1080, 1920)
    assert "crop=1080:1920:0:0" in f


# ----------------------------------------------------------------- face

def test_crop_keyframes_holds_then_cuts():
    samples = [(t / 3, 0.30) for t in range(9)] + [(3 + t / 3, 0.75) for t in range(9)]
    keys = crop_keyframes(samples, crop_w=0.3164)
    assert len(keys) == 2
    assert keys[0][0] == 0.0 and keys[1][0] == pytest.approx(3.0)
    assert keys[1][1] > keys[0][1]


def test_crop_keyframes_ignores_short_jitter():
    samples = [(t / 3, 0.5) for t in range(12)]
    samples[5] = (5 / 3, 0.9)  # satu frame salah deteksi
    assert len(crop_keyframes(samples, 0.3)) == 1


def test_x_expression():
    expr = x_expression([(0.0, 0.1), (2.0, 0.5), (4.0, 0.6)], 1920)
    assert expr == "if(lt(t,2.000),192,if(lt(t,4.000),960,1152))"


# ----------------------------------------------------------------- captions

def test_ass_helpers():
    assert ass_color("#FFE600") == "&H0000E6FF"
    assert ass_time(3661.239) == "1:01:01.24"


def test_chunk_words_breaks_on_punctuation_and_size():
    ws = [Word(i, i + 0.5, t) for i, t in enumerate("satu dua, tiga empat lima enam".split())]
    chunks = chunk_words(ws, per_chunk=3, max_chars=30)
    assert [len(c) for c in chunks] == [2, 3, 1]


def test_build_ass_contains_hook_and_highlight():
    ws = [Word(0.0, 0.4, "halo"), Word(0.4, 0.9, "dunia{x}")]
    ass = build_ass(ws, "Hook {keren}", 2.0, CaptionStyle())
    assert "Style: Hook" in ass and "(keren)" in ass
    assert ass.count("Dialogue: 0") == 2 and "\\c&H0000E6FF" in ass
    assert "HALO" in ass and "{x}" not in ass


# ----------------------------------------------------------------- AI (mock, tanpa jaringan)

def test_clips_from_ai_validates(tr):
    data = {"clips": [
        {"start": 6.2, "end": 21.0, "hook_text": "Ternyata ini musuh gajimu", "hook_alternatives": ["A", "B"],
         "title": "Musuh gaji anak muda", "cold_open_start": 14.5, "cold_open_end": 18.0,
         "caption": "Setuju?", "hashtags": ["keuangan", "#paylater"], "virality_score": 91, "reason": "relatable"},
        {"start": 7.0, "end": 12.0, "hook_text": "overlap", "hook_alternatives": [], "title": "x",
         "cold_open_start": -1, "cold_open_end": -1, "caption": "", "hashtags": [], "virality_score": 50, "reason": ""},
        {"start": 500, "end": 560, "hook_text": "di luar video", "hook_alternatives": [], "title": "x",
         "cold_open_start": -1, "cold_open_end": -1, "caption": "", "hashtags": [], "virality_score": 40, "reason": ""},
    ]}
    plans = ai.clips_from_ai(data, tr, min_len=8, max_len=30)
    assert len(plans) == 1
    p = plans[0]
    assert p.source == "ai" and p.score == 91 and p.cold_open == [14.5, 18.0]
    assert p.hashtags == ["#keuangan", "#paylater"]


def test_call_uses_structured_output_and_fallbacks(monkeypatch):
    captured = {}

    class FakeMessages:
        def create(self, **kw):
            captured.update(kw)
            block = types.SimpleNamespace(type="text", text='{"hooks": []}')
            return types.SimpleNamespace(stop_reason="end_turn", content=[block])

    class FakeClient:
        def __init__(self):
            self.beta = types.SimpleNamespace(messages=FakeMessages())

    fake = types.ModuleType("anthropic")
    fake.Anthropic = FakeClient
    for name in ("AuthenticationError", "RateLimitError", "APIStatusError", "APIConnectionError"):
        setattr(fake, name, type(name, (Exception,), {}))
    monkeypatch.setitem(sys.modules, "anthropic", fake)

    assert ai._call("sys", "user", ai.HOOKS_SCHEMA, "claude-opus-5-5", "medium") == {"hooks": []}
    assert captured["model"] == "claude-opus-5-5"
    assert captured["fallbacks"] == "default"
    assert captured["output_config"]["format"]["type"] == "json_schema"


def test_call_refusal_raises(monkeypatch):
    class FakeMessages:
        def create(self, **kw):
            return types.SimpleNamespace(stop_reason="refusal", content=[])

    fake = types.ModuleType("anthropic")
    fake.Anthropic = lambda: types.SimpleNamespace(beta=types.SimpleNamespace(messages=FakeMessages()))
    for name in ("AuthenticationError", "RateLimitError", "APIStatusError", "APIConnectionError"):
        setattr(fake, name, type(name, (Exception,), {}))
    monkeypatch.setitem(sys.modules, "anthropic", fake)
    with pytest.raises(ai.AIError):
        ai._call("s", "u", ai.HOOKS_SCHEMA, "m", "low")


# ----------------------------------------------------------------- render end-to-end (butuh ffmpeg)

needs_ffmpeg = pytest.mark.skipif(not shutil.which("ffmpeg"), reason="ffmpeg tidak terpasang")


@pytest.fixture
def sample_video(tmp_path):
    src = tmp_path / "src.mp4"
    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc2=size=640x360:rate=30:duration=22",
         "-f", "lavfi", "-i", "sine=frequency=300:duration=22", "-c:v", "libx264", "-preset", "ultrafast",
         "-c:a", "aac", "-shortest", str(src)],
        check=True,
    )
    return src


@needs_ffmpeg
@pytest.mark.parametrize("layout", ["blur", "crop", "face"])
def test_render_clip_end_to_end(tmp_path, tr, sample_video, layout, monkeypatch):
    import clipper.render as render_mod

    # Simulasikan wajah yang pindah dari kiri ke kanan supaya jalur crop dinamis ikut teruji.
    fake_faces = [(6 + i / 3, 0.25 if i < 15 else 0.75) for i in range(45)]
    monkeypatch.setattr(render_mod, "track_faces", lambda *a, **k: fake_faces)

    plan = _plan(cold_open=[14.5, 18.0], hook_text="Ternyata ini musuh gajimu")
    out = tmp_path / f"out_{layout}.mp4"
    render_clip(sample_video, plan, tr, RenderOptions(layout=layout), out, probe(sample_video))
    info = probe(out)
    assert (info["width"], info["height"]) == (1080, 1920)
    # 15 dtk isi - ~1.7 dtk jeda dipotong + 3.5 dtk cold open
    assert 16.0 < info["duration"] < 18.5
    assert out.with_suffix(".ass").exists()
