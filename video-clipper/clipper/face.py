"""Reframe otomatis: lacak wajah pembicara lalu tentukan posisi crop 9:16 (dengan 'cut', bukan goyang)."""

from __future__ import annotations

from pathlib import Path
from statistics import median


def track_faces(src: Path, lo: float, hi: float, sample_fps: float = 3.0) -> list[tuple[float, float]]:
    """Kembalikan [(detik_sumber, pusat_x_wajah 0..1)]. Kosong kalau OpenCV tidak ada / tidak ada wajah."""
    try:
        import cv2
    except ImportError:
        print("[face] opencv-python-headless belum terpasang, crop di tengah saja")
        return []
    if not hasattr(cv2, "CascadeClassifier"):
        print('[face] OpenCV versi ini tidak punya detektor Haar. Jalankan: pip install "opencv-python-headless<5"')
        return []
    cap = cv2.VideoCapture(str(src))
    if not cap.isOpened():
        return []
    fps = cap.get(cv2.CAP_PROP_FPS) or 30.0
    cap.set(cv2.CAP_PROP_POS_MSEC, lo * 1000)
    cascade = cv2.CascadeClassifier(cv2.data.haarcascades + "haarcascade_frontalface_default.xml")
    step = max(1, int(round(fps / sample_fps)))
    out: list[tuple[float, float]] = []
    idx = 0
    while True:
        if not cap.grab():
            break
        t = cap.get(cv2.CAP_PROP_POS_MSEC) / 1000.0
        if t > hi:
            break
        if idx % step == 0:
            ok, frame = cap.retrieve()
            if ok:
                h, w = frame.shape[:2]
                sw = 480
                small = cv2.resize(frame, (sw, max(1, int(h * sw / w))))
                gray = cv2.cvtColor(small, cv2.COLOR_BGR2GRAY)
                faces = cascade.detectMultiScale(gray, scaleFactor=1.1, minNeighbors=5, minSize=(28, 28))
                if len(faces):
                    x, _, fw, fh = max(faces, key=lambda f: f[2] * f[3])
                    out.append((t, (x + fw / 2) / sw))
        idx += 1
    cap.release()
    return out


def crop_keyframes(
    samples: list[tuple[float, float]],
    crop_w: float,
    jump: float = 0.12,
    hold: float = 0.8,
) -> list[tuple[float, float]]:
    """Ubah sampel pusat wajah (waktu output) jadi keyframe posisi kiri crop (0..1).

    Kamera diam di satu posisi dan baru 'cut' ke posisi baru kalau wajah bergeser > `jump`
    selama minimal `hold` detik. Hasilnya terlihat seperti editan manusia, bukan kamera goyang.
    """
    def left(c: float) -> float:
        return round(min(max(c - crop_w / 2, 0.0), 1.0 - crop_w), 4)

    if not samples:
        return [(0.0, left(0.5))]
    samples = sorted(samples)
    xs = [c for _, c in samples]
    smooth = [median(xs[max(0, i - 2) : i + 3]) for i in range(len(xs))]
    cur = smooth[0]
    keys = [(0.0, left(cur))]
    pending: float | None = None
    for (t, _), c in zip(samples, smooth):
        if abs(c - cur) > jump:
            if pending is None:
                pending = t
            elif t - pending >= hold:
                cur = c
                keys.append((round(pending, 3), left(cur)))
                pending = None
        else:
            pending = None
    return keys


def x_expression(keys: list[tuple[float, float]], src_w: int) -> str:
    """Ekspresi ffmpeg untuk posisi x crop per frame: if(lt(t,T1),X0,if(lt(t,T2),X1,X2))."""
    px = [int(x * src_w) // 2 * 2 for _, x in keys]
    expr = str(px[-1])
    for i in range(len(keys) - 1, 0, -1):
        expr = f"if(lt(t,{keys[i][0]:.3f}),{px[i - 1]},{expr})"
    return expr
