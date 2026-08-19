#!/usr/bin/env python3
"""Kick Codeoxy — ikon/banner üretici.

Tek kaynak geometri: 108x108 ızgara (Android adaptive icon kanvası).
Tüm boyalı alanlar merkeze (54,54) uzaklığı <= 36 olacak şekilde çizildi,
böylece dairesel/squircle maskede hiçbir şey kırpılmıyor.
"""
import os, math
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.dirname(os.path.abspath(__file__))
# KickColors ile birebir aynı token'lar (core/theme/Color.kt).
BG      = (0x0B, 0x0E, 0x0F)   # Background
ACCENT  = (0x53, 0xFC, 0x18)   # Accent
LIGHT   = (0xF5, 0xF5, 0xF5)   # TextPrimary
DIM     = (0x9B, 0xA1, 0xA6)   # TextSecondary

# ---------------------------------------------------------------- geometri
# Gövde (K'nın dikey ayağı) — sol üst ve sol alt köşeden 6x6 "piksel" ısırık.
STEM = [(35, 29), (42, 29), (42, 79), (35, 79), (35, 73), (29, 73), (29, 35), (35, 35)]

# Kol (chevron) — merkez hattı (50,33)->(72,54)->(50,75), kalınlık 12, miter.
CHEVRON = [(54.144, 28.660), (80.690, 54.0), (54.144, 79.340),
           (45.856, 70.660), (63.310, 54.0), (45.856, 37.340)]

# İmza pikseli — sağ alt boşlukta duran ayrık kare.
PIXEL = [(70, 70), (79, 70), (79, 79), (70, 79)]

CONTENT_BBOX = (29.0, 28.660, 80.690, 79.340)   # boyalı alanın sınırları

SS = 8  # supersampling


def draw_mark(size, scale=1.0, two_tone=True, mono_color=None, offset=(0, 0)):
    """108'lik ızgarayı `size` piksele basar. scale, merkez etrafında büyütür."""
    S = size * SS
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    k = S / 108.0

    def tx(pts):
        out = []
        for (x, y) in pts:
            x = (x - 54) * scale + 54 + offset[0]
            y = (y - 54) * scale + 54 + offset[1]
            out.append((x * k, y * k))
        return out

    if mono_color:
        for poly in (STEM, CHEVRON, PIXEL):
            d.polygon(tx(poly), fill=mono_color)
    else:
        d.polygon(tx(STEM), fill=LIGHT if two_tone else ACCENT)
        d.polygon(tx(CHEVRON), fill=ACCENT)
        d.polygon(tx(PIXEL), fill=ACCENT)

    return img.resize((size, size), Image.LANCZOS)


def rounded_square(size, radius_ratio, color):
    S = size * SS
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(img).rounded_rectangle([0, 0, S - 1, S - 1],
                                          radius=int(S * radius_ratio), fill=color)
    return img.resize((size, size), Image.LANCZOS)


def legacy_icon(size):
    """API 23-25 için klasik mipmap PNG: koyu yuvarlak kare + %25 büyütülmüş işaret."""
    base = rounded_square(size, 0.18, BG + (255,))
    base.alpha_composite(draw_mark(size, scale=1.25))
    return base


def circle_icon(size):
    S = size * SS
    m = Image.new("L", (S, S), 0)
    ImageDraw.Draw(m).ellipse([0, 0, S - 1, S - 1], fill=255)
    base = Image.new("RGBA", (size, size), BG + (255,))
    base.alpha_composite(draw_mark(size))
    base.putalpha(m.resize((size, size), Image.LANCZOS))
    return base


# ---------------------------------------------------------------- banner
POPPINS_B = "/usr/share/fonts/truetype/google-fonts/Poppins-Bold.ttf"
POPPINS_M = "/usr/share/fonts/truetype/google-fonts/Poppins-Medium.ttf"


def tracked_text(d, xy, text, font, fill, tracking=0.0):
    x, y = xy
    for ch in text:
        d.text((x, y), ch, font=font, fill=fill)
        x += d.textlength(ch, font=font) + tracking
    return x - tracking


def tracked_width(d, text, font, tracking=0.0):
    w = sum(d.textlength(ch, font=font) for ch in text)
    return w + tracking * (len(text) - 1)


def banner(w=320, h=180):
    """Leanback banner. Google şartnamesi: 320x180 px (xhdpi)."""
    s = w / 320.0
    img = Image.new("RGBA", (w, h), BG + (255,))
    d = ImageDraw.Draw(img)

    f1 = ImageFont.truetype(POPPINS_B, int(36 * s))   # kick
    f2 = ImageFont.truetype(POPPINS_B, int(20 * s))   # CODEOXY
    f3 = ImageFont.truetype(POPPINS_M, int(9 * s))    # unofficial client

    t1, t2, t3 = "kick", "CODEOXY", "UNOFFICIAL CLIENT"
    tr2, tr3 = 4.2 * s, 1.8 * s
    text_w = max(tracked_width(d, t1, f1),
                 tracked_width(d, t2, f2, tr2),
                 tracked_width(d, t3, f3, tr3))

    # İşareti içeriğin gerçek sınır kutusuna göre ölçekle: 108'lik kanvastaki
    # boşluk banner'da işe yaramıyor, optik denge bozuluyor.
    box = 108 * (78 * s) / (CONTENT_BBOX[2] - CONTENT_BBOX[0])
    mark_size = int(box)
    gap = int(20 * s)
    cx_mark = (CONTENT_BBOX[0] + CONTENT_BBOX[2]) / 2
    cy_mark = (CONTENT_BBOX[1] + CONTENT_BBOX[3]) / 2
    mark_w = (CONTENT_BBOX[2] - CONTENT_BBOX[0]) / 108 * mark_size
    mark_h = (CONTENT_BBOX[3] - CONTENT_BBOX[1]) / 108 * mark_size

    total = mark_w + gap + text_w
    x0 = (w - total) / 2

    # İçeriği kanvasın ortasına kaydır, sonra kırpılmış konuma yerleştir.
    mk = draw_mark(mark_size, offset=(54 - cx_mark, 54 - cy_mark))
    img.alpha_composite(mk, (int(x0 - (mark_size - mark_w) / 2),
                             int((h - mark_size) / 2)))

    tx = x0 + mark_w + gap
    l1, l2, l3 = 42 * s, 26 * s, 15 * s
    ty = (h - (l1 + l2 + l3)) / 2 - 2 * s
    tracked_text(d, (tx, ty), t1, f1, ACCENT)
    tracked_text(d, (tx + 1.5 * s, ty + l1), t2, f2, LIGHT, tr2)
    tracked_text(d, (tx + 1.5 * s, ty + l1 + l2 + 4 * s), t3, f3, DIM, tr3)
    return img


# ---------------------------------------------------------------- yazma
def w(path, im):
    p = os.path.join(OUT, path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p)
    print(p, im.size)


if __name__ == "__main__":
    for name, px in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96),
                     ("xxhdpi", 144), ("xxxhdpi", 192)]:
        w(f"res/mipmap-{name}/ic_launcher.png", legacy_icon(px))
        w(f"res/mipmap-{name}/ic_launcher_round.png", circle_icon(px))

    w("res/drawable-xhdpi/tv_banner.png", banner(320, 180))
    w("res/drawable-xxhdpi/tv_banner.png", banner(480, 270))

    w("export/ic_launcher_512.png", legacy_icon(512))
    w("export/mark_1024_transparent.png", draw_mark(1024))
    w("export/tv_banner_1280x720.png", banner(1280, 720))
