"""Mesin hook: rumus hook, penilai kekuatan hook, dan generator hook offline.

Semua aturan di sini juga dipakai sebagai "playbook" untuk AI (lihat PLAYBOOK_PROMPT),
jadi mode offline dan mode AI menilai hook dengan standar yang sama.
"""

from __future__ import annotations

import re
from dataclasses import dataclass, field

# --------------------------------------------------------------------------- kosakata

QUESTION_WORDS = [
    "kenapa", "mengapa", "gimana", "bagaimana", "apa", "apakah", "siapa", "berapa",
    "kapan", "di mana", "dimana", "kok", "masa sih", "why", "how", "what", "who", "when",
]
POWER_WORDS = [
    # Indonesia
    "rahasia", "ternyata", "jangan", "berhenti", "stop", "kesalahan", "salah", "bohong", "fakta",
    "jarang", "nggak ada yang", "gak ada yang", "ga ada yang", "tidak ada yang", "gila", "parah",
    "nyesel", "menyesal", "bangkrut", "kaya raya", "miliar", "miliaran", "juta", "jutaan", "gagal",
    "sukses", "cara", "trik", "terbukti", "sebenarnya", "sebenernya", "bahaya", "hati-hati", "mitos",
    "jujur", "bongkar", "terungkap", "sadar", "kaget", "mustahil", "satu-satunya", "paling",
    "terbesar", "terburuk", "terbaik", "pertama kali", "hancur", "gratis", "uang", "duit", "cuan",
    "gaji", "utang", "hutang", "miskin", "orang kaya", "dipecat", "resign", "penjara", "semua orang", "kebanyakan orang",
    "nggak pernah", "gak pernah", "tidak pernah", "harusnya", "seharusnya", "diam",
    # English
    "secret", "never", "mistake", "wrong", "truth", "lie", "nobody", "crazy", "insane", "regret",
    "broke", "million", "billion", "fail", "proven", "actually", "danger", "myth", "honest",
    "exposed", "shocking", "impossible", "worst", "best", "first time", "money", "free",
]
DIRECT_ADDRESS = ["kamu", "lo", "lu", "elo", "loe", "kalian", "anda", "you", "your"]
CONTRAST_WORDS = ["tapi", "tetapi", "padahal", "ternyata", "justru", "malah", "namun", "bukan", "but", "instead"]
STORY_OPENERS = [
    "aku pernah", "gue pernah", "gw pernah", "saya pernah", "waktu itu", "dulu aku", "dulu gue",
    "dulu saya", "pas aku", "pas gue", "hari itu", "aku hampir", "gue hampir", "saya hampir",
    "aku nyaris", "gara-gara", "pov", "i once", "when i was", "i almost",
]
WEAK_OPENER_PHRASES = [
    "selamat datang", "jadi gini", "hari ini kita", "di video ini", "sebelum mulai",
    "jangan lupa subscribe", "assalamualaikum", "welcome back", "in this video",
]
WEAK_FIRST_WORDS = {
    "jadi", "oke", "ok", "okay", "nah", "eh", "em", "emm", "hmm", "hai", "halo", "so", "um", "uh",
    "well", "guys", "ya", "yah", "terus", "trus", "dan", "and", "hello", "hi",
}
FILLER_WORDS = {"eh", "em", "emm", "hmm", "anu", "um", "uh", "erm", "like", "kayak", "gitu"}
NUMBER_WORDS = [
    "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan", "sepuluh",
    "seratus", "seribu", "sejuta", "puluh", "ratus", "ribu", "juta", "miliar", "triliun", "persen",
    "one", "two", "three", "five", "ten", "hundred", "thousand", "million", "billion", "percent",
]
URGENCY_WORDS = [
    "sekarang", "sekarang juga", "mulai sekarang", "sebelum terlambat", "segera", "detik ini",
    "hari ini juga", "now", "today", "before it's too late",
]
EMOTION_WORDS = [
    "marah", "sedih", "nangis", "ketawa", "bahagia", "takut", "malu", "kesel", "benci", "cinta",
    "sakit", "stres", "depresi", "bangga", "haha", "wkwk", "anjir", "astaga", "ya ampun", "wow",
    "love", "hate", "cry", "angry", "scared", "laugh",
]


def _rx(words: list[str]) -> re.Pattern:
    alts = "|".join(sorted((re.escape(w) for w in words), key=len, reverse=True))
    return re.compile(rf"(?<![\w-])(?:{alts})(?![\w-])", re.IGNORECASE)


_RX_Q = _rx(QUESTION_WORDS)
_RX_POWER = _rx(POWER_WORDS)
_RX_YOU = _rx(DIRECT_ADDRESS)
_RX_CONTRAST = _rx(CONTRAST_WORDS)
_RX_STORY = _rx(STORY_OPENERS)
_RX_NUMWORD = _rx(NUMBER_WORDS)
_RX_URGENT = _rx(URGENCY_WORDS)
_RX_EMOTION = _rx(EMOTION_WORDS)
_RX_DIGIT = re.compile(r"\d")


def _norm(word: str) -> str:
    return re.sub(r"[^\w-]", "", word.lower())


# --------------------------------------------------------------------------- penilai

@dataclass
class HookScore:
    score: int
    good: list[str] = field(default_factory=list)
    bad: list[str] = field(default_factory=list)

    @property
    def grade(self) -> str:
        if self.score >= 80:
            return "A (siap pakai)"
        if self.score >= 65:
            return "B (bagus, bisa dipertajam)"
        if self.score >= 50:
            return "C (lumayan, kurang nendang)"
        return "D (lemah, tulis ulang)"


def score_hook(text: str) -> HookScore:
    """Nilai 0-100 seberapa kuat sebuah kalimat sebagai hook 1-3 detik pertama."""
    words = [w for w in text.split() if _norm(w)]
    n = len(words)
    if n == 0:
        return HookScore(0, bad=["kosong"])
    s = 32
    good: list[str] = []
    bad: list[str] = []

    if 4 <= n <= 12:
        s += 12
        good.append("panjang pas (4-12 kata, kebaca dalam 2 detik)")
    elif n < 4:
        s += 4
    elif n <= 18:
        s -= 2
        bad.append("agak panjang, padatkan jadi <= 12 kata")
    else:
        s -= 12
        bad.append("terlalu panjang, penonton keburu scroll")

    triggers = 0
    if "?" in text or _RX_Q.search(text):
        triggers += 1
        s += 12
        good.append("membuka pertanyaan (curiosity gap)")
    if _RX_DIGIT.search(text) or _RX_NUMWORD.search(text):
        triggers += 1
        s += 8
        good.append("ada angka/spesifik")
    power = {m.group(0).lower() for m in _RX_POWER.finditer(text)}
    if power:
        triggers += 1
        s += min(len(power), 3) * 6
        good.append("kata pemicu: " + ", ".join(sorted(power)[:4]))
    if _RX_YOU.search(text):
        triggers += 1
        s += 7
        good.append("bicara langsung ke penonton")
    if _RX_CONTRAST.search(text):
        triggers += 1
        s += 7
        good.append("ada kontras/plot twist")
    if _RX_STORY.search(text):
        triggers += 1
        s += 10
        good.append("cerita personal / taruhan tinggi")
    if _RX_URGENT.search(text):
        triggers += 1
        s += 5
        good.append("ada urgensi (FOMO)")
    if triggers >= 2:
        s += 10 if triggers >= 3 else 6
        good.append(f"kombinasi {triggers} pemicu sekaligus")
    if "!" in text:
        s += 3

    first = _norm(words[0])
    low = text.lower()
    if first in WEAK_FIRST_WORDS or any(low.startswith(p) for p in WEAK_OPENER_PHRASES):
        s -= 15
        bad.append(f"pembuka lemah ('{words[0]}'), langsung masuk ke inti")
    fillers = sum(1 for w in words if _norm(w) in FILLER_WORDS)
    if fillers and fillers / n > 0.12:
        s -= 10
        bad.append("banyak kata pengisi (eh, em, kayak, gitu)")
    if not (power or "?" in text or _RX_Q.search(text) or _RX_CONTRAST.search(text) or _RX_STORY.search(text)):
        bad.append("belum ada rasa penasaran: tambahkan pertanyaan, kontras, atau kata pemicu")

    return HookScore(max(0, min(100, s)), good, bad)


def engagement(text: str) -> float:
    """Skor 0-100 seberapa 'nendang' isi sebuah kalimat (emosi, konflik, angka, punchline)."""
    s = 0.0
    s += min(len({m.group(0).lower() for m in _RX_POWER.finditer(text)}), 3) * 10
    s += min(len(_RX_EMOTION.findall(text)), 2) * 10
    if _RX_DIGIT.search(text) or _RX_NUMWORD.search(text):
        s += 8
    if "?" in text:
        s += 8
    if _RX_CONTRAST.search(text):
        s += 8
    if "!" in text:
        s += 6
    if _RX_YOU.search(text):
        s += 5
    if _RX_STORY.search(text):
        s += 8
    return min(100.0, s)


def make_hook_text(sentence: str, max_words: int = 10) -> str:
    """Ubah kalimat dari transkrip jadi teks hook di layar: buang pembuka lemah, padatkan."""
    words = sentence.split()
    while len(words) > 1 and (_norm(words[0]) in WEAK_FIRST_WORDS or _norm(words[0]) in FILLER_WORDS):
        words.pop(0)
    if not words:
        return sentence.strip()
    truncated = len(words) > max_words
    text = " ".join(words[:max_words]).strip(" ,;:-")
    text = re.sub(r"[.,;:]+$", "", text)
    if truncated and not text.endswith(("?", "!")):
        text += "..."
    return text[:1].upper() + text[1:]


# --------------------------------------------------------------------------- rumus hook

@dataclass(frozen=True)
class Formula:
    name: str
    template: str  # {topik} diganti topik
    example: str
    why: str


FORMULAS: list[Formula] = [
    Formula("Curiosity Gap", "Ternyata {topik} itu bukan soal yang kamu kira",
            "Ternyata orang kaya nggak nabung kayak kita", "Otak benci informasi yang menggantung."),
    Formula("Kesalahan Umum", "Kesalahan {topik} yang bikin kamu rugi tanpa sadar",
            "Kesalahan nabung yang bikin kamu tetap miskin", "Takut rugi lebih kuat dari ingin untung."),
    Formula("Larangan", "Jangan mulai {topik} sebelum tahu ini",
            "Jangan ambil KPR sebelum tahu ini", "Perintah negatif memicu rasa waspada."),
    Formula("Berhenti", "Berhenti salah kaprah soal {topik}",
            "Berhenti olahraga pagi kalau tujuanmu ini", "Menantang kebiasaan penonton."),
    Formula("Angka Spesifik", "3 hal soal {topik} yang nggak diajarin di sekolah",
            "3 kalimat yang bikin HRD langsung terima kamu", "Angka = janji yang jelas dan terukur."),
    Formula("Rahasia Orang Dalam", "Rahasia {topik} yang jarang dibahas orang",
            "Rahasia restoran yang nggak mau kamu tahu", "Rasa eksklusif: kamu dapat info orang dalam."),
    Formula("Kontrarian", "Unpopular opinion: {topik} itu overrated",
            "Unpopular opinion: kerja keras itu overrated", "Opini berlawanan memancing debat di komentar."),
    Formula("Cerita Personal", "Aku hampir kehilangan semuanya gara-gara {topik}",
            "Aku hampir bangkrut gara-gara satu keputusan ini", "Cerita + taruhan tinggi = ditonton sampai habis."),
    Formula("Transformasi", "Gimana {topik} ngubah hidupnya dalam 6 bulan",
            "Dari utang 200 juta jadi punya 3 usaha", "Before-after menjanjikan hasil nyata."),
    Formula("Pertanyaan Langsung", "Kenapa {topik} selalu gagal di Indonesia?",
            "Kenapa orang pintar sering miskin?", "Pertanyaan memaksa otak mencari jawaban."),
    Formula("Callout", "Kalau kamu masih {topik}, video ini buat kamu",
            "Kalau gajimu habis sebelum tanggal 20, dengerin ini", "Penonton merasa 'ini gue banget'."),
    Formula("Fakta Mengejutkan", "Fakta {topik} yang bikin aku kaget",
            "90% orang salah cara minum air putih", "Kejutan menghentikan jempol."),
    Formula("Peringatan", "Hati-hati, {topik} bisa jadi jebakan",
            "Hati-hati, paylater bisa jadi jebakan", "Naluri melindungi diri."),
    Formula("Pengakuan", "Jujur, aku nyesel baru tahu ini soal {topik}",
            "Jujur, aku nyesel baru tahu ini umur 30", "Kejujuran terasa autentik, bukan iklan."),
    Formula("Mitos vs Fakta", "Mitos {topik} yang masih dipercaya banyak orang",
            "Mitos diet yang masih dipercaya banyak orang", "Penonton ingin tahu apakah mereka termasuk yang salah."),
    Formula("Mayoritas Tidak Sadar", "Kebanyakan orang nggak sadar soal {topik}",
            "Kebanyakan orang nggak sadar HP-nya nguping", "Memisahkan penonton dari 'kebanyakan orang'."),
    Formula("Perbandingan", "{topik}: cara orang biasa vs cara orang sukses",
            "Cara orang biasa vs orang kaya pakai gaji pertama", "Kontras visual dan mental yang jelas."),
    Formula("Reaksi Studio", "Jawabannya soal {topik} bikin semua orang diam",
            "Jawabannya bikin satu studio diam", "Janji momen emosional (khas klip podcast)."),
    Formula("Cara Cepat", "Cara paling gampang buat {topik}",
            "Cara paling gampang bangun pagi tanpa alarm", "Janji jalan pintas yang konkret."),
    Formula("Prediksi", "Dalam 5 tahun, {topik} bakal berubah total",
            "Dalam 5 tahun, pekerjaan ini bakal hilang", "Rasa takut ketinggalan (FOMO)."),
    Formula("Taruhan Tinggi", "Satu keputusan soal {topik} yang ngubah segalanya",
            "Satu telepon yang ngubah hidupnya selamanya", "Taruhan besar bikin penasaran akhir cerita."),
    Formula("Debat", "Setuju nggak? {topik} itu cuma buang waktu",
            "Setuju nggak? Kuliah itu cuma buang waktu", "Mengundang komentar = sinyal algoritma."),
]


def topic_hooks(topic: str, n: int = 10) -> list[tuple[str, Formula, HookScore]]:
    """Hook offline dari template rumus, diurutkan dari skor tertinggi."""
    topic = topic.strip()
    rows = []
    for f in FORMULAS:
        text = f.template.format(topik=topic)
        if text.startswith(topic):
            text = text[:1].upper() + text[1:]
        rows.append((text, f, score_hook(text)))
    rows.sort(key=lambda r: r[2].score, reverse=True)
    return rows[:n]


# --------------------------------------------------------------------------- playbook untuk AI

PLAYBOOK_PROMPT = """\
ATURAN HOOK (wajib dipatuhi):
1. Hook = 1-3 detik pertama. Penonton memutuskan scroll atau berhenti di sini. Klip harus DIBUKA
   dengan kalimat paling kuat, bukan dengan basa-basi ("jadi", "oke", "nah", salam, perkenalan).
2. Teks hook di layar maksimal 10 kata (idealnya 5-8), bahasa lisan sehari-hari, langsung ke inti.
3. Hook yang kuat memakai minimal satu pemicu: curiosity gap (informasi menggantung), kontras/plot twist,
   angka spesifik, peringatan/kesalahan, opini kontrarian, taruhan tinggi, cerita personal, callout
   ("kalau kamu..."), atau janji hasil konkret.
4. Teks hook harus MENAMBAH rasa penasaran, bukan mengulang kalimat pertama yang diucapkan. Jangan
   membocorkan punchline-nya.
5. Jujur: hook tidak boleh menjanjikan sesuatu yang tidak ada di klip (clickbait palsu merusak retensi
   dan bisa membuat klip ditolak di campaign).
6. Rumus favorit: "Ternyata ...", "Kesalahan ... yang ...", "Jangan ... sebelum ...", "Kenapa ...?",
   "Rahasia ... yang jarang ...", "Aku hampir ... gara-gara ...", "Kebanyakan orang nggak sadar ...",
   "Jawabannya bikin ...", "Unpopular opinion: ...", angka spesifik ("3 hal ...", "90% orang ...").

ATURAN MEMILIH MOMEN:
- Satu klip = satu ide utuh: ada pembuka kuat, isi, dan payoff/punchline di akhir. Jangan berhenti di
  tengah kalimat atau sebelum jawaban keluar.
- Prioritaskan: opini berani/kontroversial, cerita dengan emosi, angka/fakta mengejutkan, nasihat
  praktis yang konkret, momen lucu, konflik/debat, pengakuan jujur.
- Klip harus bisa dipahami tanpa menonton video aslinya (tanpa konteks yang hilang).
- Bila kalimat paling kuat ada di tengah/akhir klip, pakai "cold open": putar kalimat itu (2-6 detik)
  di awal sebagai teaser, lalu klip berjalan normal.
"""
