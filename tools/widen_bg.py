#!/usr/bin/env python3
"""Превращает квадратные фоны в широкие 16:9 (2560x1440).

Крайние части картинки (деревья, кусты, забор по краям) остаются как есть, а между ними вставляется
зеркальная «лента» из центра: небо, холмы, забор и луг. Эта середина в игре почти всегда закрыта полем
или меню, поэтому повторение не бросается в глаза. Зеркальные стыки без шва.

Запуск:  python widen_bg.py папка_с_квадратными_фонами папка_результата
"""
import os
import sys

from PIL import Image

H = 1440
W = 2560
CUT_L = 580              # слева оставляем столько пикселей (в масштабе высоты 1440)
TILES = 5                # сколько лент вставляем: обычная, зеркальная, обычная, зеркальная, обычная
TILE_W = (W - 2 * CUT_L) // TILES     # 280


def widen(src):
    im = src.convert('RGB').resize((H, H), Image.LANCZOS)
    left = im.crop((0, 0, CUT_L, H))
    right = im.crop((H - CUT_L, 0, H, H))
    tile = im.crop((CUT_L, 0, CUT_L + TILE_W, H))
    mirror = tile.transpose(Image.FLIP_LEFT_RIGHT)
    out = Image.new('RGB', (W, H))
    out.paste(left, (0, 0))
    x = CUT_L
    for i in range(TILES):
        out.paste(tile if i % 2 == 0 else mirror, (x, 0))
        x += TILE_W
    out.paste(right, (x, 0))
    return out


if __name__ == '__main__':
    src_dir, out_dir = sys.argv[1], sys.argv[2]
    os.makedirs(out_dir, exist_ok=True)
    for name in sorted(os.listdir(src_dir)):
        if name.startswith('background') and name.endswith('.png'):
            widen(Image.open(os.path.join(src_dir, name))).save(os.path.join(out_dir, name), optimize=True)
            print(name)
