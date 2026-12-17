#!/usr/bin/env python3
"""Рисует наряды (скины) лисы и гуся из базовых картинок fox.png и goose.png.

Запуск (нужны numpy, scipy, Pillow):  python gen_skins.py папка_с_fox_и_goose папка_результата
Результат: <id>_fox.png и <id>_goose.png, 256x256 с прозрачным фоном.
Хотите свой наряд: нарисуйте картинку 256x256 в том же стиле и положите в папку skins под нужным именем.
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy.ndimage import distance_transform_edt

S = 256
SS = 4                        # рисуем в 4 раза крупнее и уменьшаем: края получаются гладкими


# ------------------------------------------------------------------ базовые операции
def load(src, name):
    return Image.open(os.path.join(src, name)).convert('RGBA')


def outline_mask(im, depth=7):
    """Белая обводка вокруг фигуры: пиксели ближе depth к прозрачному краю."""
    a = np.asarray(im)[:, :, 3] > 40
    d = distance_transform_edt(a)
    return d <= depth


def recolor(im, fn):
    """fn(rgb float 0..1 (N,3), lum (N,), kind dict) -> новый rgb. Обводку не трогаем."""
    arr = np.asarray(im).astype(np.float32) / 255
    rgb = arr[:, :, :3]
    alpha = arr[:, :, 3]
    lum = rgb @ np.array([0.299, 0.587, 0.114], np.float32)
    mx = rgb.max(2)
    mn = rgb.min(2)
    sat = (mx - mn) / (mx + 1e-6)
    ring = outline_mask(im)
    kinds = {
        'white': (sat < 0.18) & (lum > 0.78),
        'dark': (sat < 0.25) & (lum < 0.5),
        'orange': sat >= 0.35,
        'ring': ring,
    }
    new = fn(rgb, lum, kinds)
    keep = ring & kinds['white']
    new = np.where(keep[:, :, None], rgb, new)
    out = np.dstack([np.clip(new, 0, 1), alpha])
    return Image.fromarray((out * 255).astype(np.uint8), 'RGBA')


def place(im, scale, dx, dy):
    """Уменьшает картинку и сдвигает на холсте 256x256 (чтобы осталось место для шапки и зонтика)."""
    w = int(S * scale)
    small = im.resize((w, w), Image.LANCZOS)
    canvas = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    canvas.alpha_composite(small, (int(dx), int(dy)))
    return canvas


def tf(p, scale, dx, dy):
    return (p[0] * scale + dx, p[1] * scale + dy)


class Painter:
    """Рисует поверх картинки в крупном масштабе, потом уменьшает."""

    def __init__(self):
        self.im = Image.new('RGBA', (S * SS, S * SS), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    def poly(self, pts, fill, outline=None, width=0):
        pts = [(x * SS, y * SS) for x, y in pts]
        if outline:
            self.d.polygon(pts, fill=outline)
            self.d.line(pts + [pts[0]], fill=outline, width=int(width * SS), joint='curve')
        self.d.polygon(pts, fill=fill)

    def ellipse(self, cx, cy, rx, ry, fill, outline=None, width=0):
        if outline:
            self.d.ellipse([(cx - rx - width) * SS, (cy - ry - width) * SS, (cx + rx + width) * SS, (cy + ry + width) * SS], fill=outline)
        self.d.ellipse([(cx - rx) * SS, (cy - ry) * SS, (cx + rx) * SS, (cy + ry) * SS], fill=fill)

    def line(self, pts, fill, width):
        self.d.line([(x * SS, y * SS) for x, y in pts], fill=fill, width=int(width * SS), joint='curve')

    def star(self, cx, cy, r, fill):
        pts = []
        for i in range(8):
            a = -math.pi / 2 + i * math.pi / 4
            rr = r if i % 2 == 0 else r * 0.3
            pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
        self.poly(pts, fill)

    def result(self):
        return self.im.resize((S, S), Image.LANCZOS)


def rot(pts, ang, cx, cy):
    c, s = math.cos(ang), math.sin(ang)
    return [(cx + (x * c - y * s), cy + (x * s + y * c)) for x, y in pts]


# ------------------------------------------------------------------ аксессуары
WHITE = (255, 255, 255, 255)


def santa_hat(p, cx, cy, size, ang):
    """Новогодняя шапка: основание в точке (cx, cy), наклон ang (радианы), кончик загибается назад."""
    k = size / 70.0
    local = [(-34, 0), (34, 0), (38, -26), (52, -48), (70, -56), (82, -44), (70, -38), (60, -32), (40, -70), (20, -86), (-14, -78), (-30, -40)]
    # более простая форма: конус с загнутым кончиком
    cone = [(-32, 2), (32, 2), (30, -34), (40, -62), (62, -76), (78, -66), (66, -56), (52, -58), (34, -82), (4, -92), (-20, -70), (-30, -34)]
    cone = [(x * k, y * k) for x, y in cone]
    p.poly(rot(cone, ang, cx, cy), (214, 40, 48, 255), outline=WHITE, width=1.6)
    # тень на конусе
    shade = [(-32, 2), (-12, 2), (-14, -40), (-20, -70), (-30, -34)]
    p.poly(rot([(x * k, y * k) for x, y in shade], ang, cx, cy), (170, 24, 36, 255))
    brim = rot([(-42 * k, -9 * k), (42 * k, -9 * k), (42 * k, 9 * k), (-42 * k, 9 * k)], ang, cx, cy)
    p.poly(brim, (252, 252, 252, 255), outline=(200, 205, 214, 255), width=1.2)
    for off in (-34, -17, 0, 17, 34):
        bx, by = rot([(off * k, 0)], ang, cx, cy)[0]
        p.ellipse(bx, by, 9 * k, 9 * k, (252, 252, 252, 255))
    tx, ty = rot([(64 * k, -62 * k)], ang, cx, cy)[0]
    p.ellipse(tx, ty, 10 * k, 10 * k, (252, 252, 252, 255), outline=(205, 210, 220, 255), width=1)


def umbrella(p, cx, cy, w, ang, color=(214, 52, 60, 255), alt=(250, 244, 236, 255)):
    """Зонтик-трость: купол с центром (cx, cy), ширина w, наклон ang."""
    segs = 6
    hh = w * 0.42
    for i in range(segs):
        a0 = math.pi + math.pi * i / segs
        a1 = math.pi + math.pi * (i + 1) / segs
        pts = [(0, 0)]
        for j in range(9):
            a = a0 + (a1 - a0) * j / 8
            pts.append((math.cos(a) * w / 2, math.sin(a) * hh))
        # скругляем нижний край дугой между спицами
        p.poly(rot(pts, ang, cx, cy), color if i % 2 == 0 else alt, outline=(60, 40, 44, 255), width=0.8)
    # ручка
    hand = [(0, 0), (0, w * 0.62), (w * 0.08, w * 0.7), (w * 0.17, w * 0.62)]
    p.line(rot(hand, ang, cx, cy), (70, 50, 54, 255), 3.2)
    tip = rot([(0, -hh), (0, -hh - w * 0.07)], ang, cx, cy)
    p.line(tip, (70, 50, 54, 255), 2.4)


def sou_wester(p, cx, cy, size, ang):
    """Жёлтая дождевая шляпа-зюйдвестка (для гуся)."""
    k = size / 60.0
    dome = [(-28 * k, 0)]
    for j in range(13):
        a = math.pi + math.pi * j / 12
        dome.append((math.cos(a) * 28 * k, math.sin(a) * 30 * k))
    dome.append((28 * k, 0))
    p.poly(rot(dome, ang, cx, cy), (252, 204, 38, 255), outline=(120, 90, 10, 255), width=1.0)
    brim = [(-40 * k, 2 * k), (40 * k, 2 * k), (52 * k, 18 * k), (-30 * k, 14 * k)]
    p.poly(rot(brim, ang, cx, cy), (240, 184, 20, 255), outline=(120, 90, 10, 255), width=1.0)
    band = [(-28 * k, -6 * k), (28 * k, -6 * k), (28 * k, 0), (-28 * k, 0)]
    p.poly(rot(band, ang, cx, cy), (214, 52, 60, 255))


def wreath(p, cx, cy, rx, ry, ang, seed=1):
    rnd = np.random.default_rng(seed)
    cols = [(244, 120, 170, 255), (255, 214, 64, 255), (255, 255, 255, 255), (150, 110, 230, 255), (236, 64, 60, 255)]
    n = 11
    for i in range(n):
        a = ang + math.pi + math.pi * i / (n - 1) * 1.0
        x = cx + math.cos(a) * rx
        y = cy + math.sin(a) * ry
        p.ellipse(x - 4, y + 4, 10, 4.6, (70, 160, 70, 255))
    for i in range(n):
        a = ang + math.pi + math.pi * i / (n - 1)
        x = cx + math.cos(a) * rx
        y = cy + math.sin(a) * ry
        col = cols[i % len(cols)]
        for q in range(5):
            qa = q * 2 * math.pi / 5
            p.ellipse(x + math.cos(qa) * 6.2, y + math.sin(qa) * 6.2, 5.2, 5.2, col, outline=(255, 255, 255, 230), width=0.8)
        p.ellipse(x, y, 3.8, 3.8, (250, 200, 40, 255))


def sparkles(p, pts, color, size):
    for x, y, r in pts:
        p.star(x, y, size * r, color)


def composite(base, over):
    out = base.copy()
    out.alpha_composite(over)
    return out


# ------------------------------------------------------------------ рецепты цвета
def goose_brown(rgb, lum, k):
    out = rgb.copy()
    dark = np.array([100, 62, 36], np.float32) / 255
    white = np.array([232, 210, 178], np.float32) / 255
    t = np.clip((lum - 0.2) / 0.7, 0, 1)[:, :, None]
    mixed = dark * (1 - t) + white * t
    m = (k['dark'] | k['white'])[:, :, None]
    return np.where(m, mixed, out)


def goose_white(rgb, lum, k):
    out = rgb.copy()
    t = np.clip((lum - 0.2) / 0.7, 0, 1)[:, :, None]
    dark = np.array([176, 190, 210], np.float32) / 255
    mixed = dark * (1 - t) + np.array([1, 1, 1], np.float32) * t
    return np.where((k['dark'] | k['white'])[:, :, None], mixed, out)


def goose_black(rgb, lum, k):
    out = rgb.copy()
    t = np.clip((lum - 0.2) / 0.7, 0, 1)[:, :, None]
    dark = np.array([14, 14, 20], np.float32) / 255
    light = np.array([74, 76, 90], np.float32) / 255
    mixed = dark * (1 - t) + light * t
    return np.where((k['dark'] | k['white'])[:, :, None], mixed, out)


def fox_silver(rgb, lum, k):
    out = rgb.copy()
    gray = np.array([54, 58, 70], np.float32) / 255
    light = np.array([196, 202, 214], np.float32) / 255
    t = np.clip((lum - 0.25) / 0.6, 0, 1)[:, :, None]
    mixed = gray * (1 - t) + light * t
    return np.where(k['orange'][:, :, None], mixed * 0.95, out)


def gold(rgb, lum, k):
    t = np.clip(lum, 0, 1)[:, :, None]
    lo = np.array([128, 84, 8], np.float32) / 255
    mid = np.array([236, 178, 30], np.float32) / 255
    hi = np.array([255, 240, 150], np.float32) / 255
    a = np.clip(t * 2, 0, 1)
    b = np.clip(t * 2 - 1, 0, 1)
    col = lo * (1 - a) + mid * a
    col = col * (1 - b) + hi * b
    return col


def crystal(rgb, lum, k):
    t = np.clip(lum, 0, 1)[:, :, None]
    lo = np.array([30, 100, 190], np.float32) / 255
    hi = np.array([226, 250, 255], np.float32) / 255
    return lo * (1 - t) + hi * t


def starry(rgb, lum, k):
    t = np.clip(lum, 0, 1)[:, :, None]
    lo = np.array([22, 26, 84], np.float32) / 255
    hi = np.array([170, 186, 255], np.float32) / 255
    return lo * (1 - t) + hi * t


def sunset(rgb, lum, k):
    h, w = lum.shape
    x = np.linspace(0, 1, w)[None, :, None]
    warm = np.clip(rgb * np.array([1.05, 0.88, 0.62], np.float32) + np.array([0.08, 0.02, 0.0], np.float32), 0, 1)
    tl = np.clip(lum, 0, 1)[:, :, None]
    cool = np.array([34, 44, 112], np.float32) / 255 * (1 - tl) + np.array([206, 220, 255], np.float32) / 255 * tl
    t = np.clip((x - 0.35) / 0.3, 0, 1)
    return warm * (1 - t) + cool * t


def keep(rgb, lum, k):
    return rgb


# ------------------------------------------------------------------ сборка всех нарядов
def build(src, out_dir):
    fox = load(src, 'fox.png')
    goose = load(src, 'goose.png')
    os.makedirs(out_dir, exist_ok=True)

    def save(name, im):
        im.save(os.path.join(out_dir, name), optimize=True)

    # --- цветовые разновидности ---
    save('brown_goose.png', recolor(goose, goose_brown))
    save('white_goose.png', recolor(goose, goose_white))
    save('black_goose.png', recolor(goose, goose_black))
    save('silver_fox.png', recolor(fox, fox_silver))

    # --- золотые (редкие) ---
    gf = recolor(fox, gold)
    gg = recolor(goose, gold)
    for name, im, pts in (('golden_fox.png', gf, [(60, 70, 1.0), (190, 60, 0.7), (200, 190, 0.9), (110, 220, 0.6)]),
                          ('golden_goose.png', gg, [(60, 60, 0.8), (205, 70, 1.0), (170, 210, 0.7), (40, 150, 0.6)])):
        p = Painter()
        sparkles(p, pts, (255, 255, 255, 235), 11)
        save(name, composite(im, p.result()))

    # --- хрустальные (за все достижения) ---
    for name, im, pts in (('crystal_fox.png', recolor(fox, crystal), [(60, 60, 1.0), (195, 50, 0.8), (205, 200, 0.9), (95, 225, 0.6)]),
                          ('crystal_goose.png', recolor(goose, crystal), [(55, 55, 0.8), (210, 60, 1.0), (175, 215, 0.8), (35, 160, 0.6)])):
        p = Painter()
        sparkles(p, pts, (255, 255, 255, 240), 12)
        save(name, composite(im, p.result()))

    # --- звёздные (вечер) ---
    for kind, im in (('fox', fox), ('goose', goose)):
        base = recolor(im, starry)
        p = Painter()
        pts = [(70, 70, 1.0), (185, 90, 0.8), (130, 170, 0.9), (200, 200, 0.6), (50, 190, 0.7)] if kind == 'fox' else \
              [(150, 70, 0.9), (190, 140, 1.0), (120, 190, 0.8), (210, 60, 0.6), (70, 160, 0.6)]
        sparkles(p, pts, (255, 224, 120, 245), 9)
        save('starry_%s.png' % kind, composite(base, p.result()))

    # --- закатные (смена суток) ---
    for kind, im in (('fox', fox), ('goose', goose)):
        base = recolor(im, sunset)
        p = Painter()
        p.ellipse(40, 40, 15, 15, (255, 214, 96, 255), outline=(255, 255, 255, 200), width=1)       # солнце слева
        p.ellipse(216, 40, 15, 15, (236, 232, 200, 255), outline=(255, 255, 255, 200), width=1)      # луна справа
        p.ellipse(222, 36, 12, 12, (80, 96, 170, 255))
        save('sunset_%s.png' % kind, composite(base, p.result()))

    # --- новогодние ---
    sc, dx, dy = 0.84, 14, 36
    fb = place(fox, sc, dx, dy)
    p = Painter()
    h = tf((120, 78), sc, dx, dy)
    santa_hat(p, h[0], h[1], 52, math.radians(18))
    save('santa_fox.png', composite(fb, p.result()))
    gb = place(goose, sc, dx, dy)
    p = Painter()
    h = tf((52, 92), sc, dx, dy)
    santa_hat(p, h[0] + 2, h[1] + 4, 46, math.radians(12))
    save('santa_goose.png', composite(gb, p.result()))

    # --- дождевые ---
    sc, dx, dy = 0.8, 6, 46
    fb = place(fox, sc, dx, dy)
    p = Painter()
    umbrella(p, 150, 74, 150, math.radians(-12))
    save('rain_fox.png', composite(fb, p.result()))
    gb = place(goose, sc, dx, dy)
    p = Painter()
    h = tf((52, 92), sc, dx, dy)
    sou_wester(p, h[0] + 1, h[1] + 3, 50, math.radians(-8))
    save('rain_goose.png', composite(gb, p.result()))

    # --- цветочные (сад) ---
    for kind, im, head in (('fox', fox, (118, 82)), ('goose', goose, (50, 98))):
        p = Painter()
        wreath(p, head[0], head[1] + 6, 40 if kind == 'fox' else 26, 28 if kind == 'fox' else 18, math.radians(-10 if kind == 'fox' else 0))
        save('flower_%s.png' % kind, composite(im, p.result()))


if __name__ == '__main__':
    build(sys.argv[1], sys.argv[2])
    print('готово')
