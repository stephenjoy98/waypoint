#!/usr/bin/env python3
"""Game logos for the game picker, from the pictures in docs/design/game-logos/ (supplied by the owner).

Each logo's plain background (black, or white for GTA V) is keyed out by a flood fill from the picture's edges, so
the inside of the letters stays; GTA IV's corner mark is cut off first. The result is trimmed, scaled to at most
256 x 192 px (64 x 48 dp at xxxhdpi) and written as assets/packs/<id>/logo.png. A pack without a logo.png shows
the plain map tile in the picker. Rerun when a logo changes:

    python3 tools/make_game_logos.py
"""
import os

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "docs", "design", "game-logos")
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "packs")

# source file, background to key out ("black"/"white"), crop box as fractions (left, top, right, bottom), packs
LOGOS = [
    ("gta6-source.png", "black", (0, 0, 1, 1), ["gta6"]),
    ("gta5-source.jpg", "white", (0, 0, 1, 1), ["gta5"]),
    # The episodes share the base game's logo; the picker shows their names beside it.
    ("gta4-source.webp", "black", (0, 0, 1, 0.9), ["gta4", "gta4-tlad", "gta4-tbogt"]),
]
MAX_W, MAX_H = 256, 192
FILL = (255, 0, 255, 0)  # a colour no logo uses, to find the filled background


def key_out(im: Image.Image, background: str) -> Image.Image:
    """Makes the background that touches the picture's edges transparent."""
    im = im.convert("RGBA")
    w, h = im.size
    px = im.load()

    def is_bg(p):
        return max(p[:3]) < 40 if background == "black" else min(p[:3]) > 225

    edges = [(x, y) for x in range(0, w, 4) for y in (0, h - 1)] + [(x, y) for y in range(0, h, 4) for x in (0, w - 1)]
    for xy in edges:
        if is_bg(px[xy]):
            ImageDraw.floodfill(im, xy, FILL, thresh=60)
    for y in range(h):
        for x in range(w):
            if px[x, y] == FILL:
                px[x, y] = (0, 0, 0, 0)
    return im


def main():
    for name, background, (l, t, r, b), packs in LOGOS:
        im = Image.open(os.path.join(SRC, name))
        w, h = im.size
        im = im.crop((int(l * w), int(t * h), int(r * w), int(b * h)))
        im = key_out(im, background)
        im = im.crop(im.getchannel("A").getbbox())
        im.thumbnail((MAX_W, MAX_H), Image.LANCZOS)
        for pack in packs:
            path = os.path.join(ASSETS, pack, "logo.png")
            im.save(path, optimize=True)
            print(f"{path}: {im.size[0]}x{im.size[1]}")


if __name__ == "__main__":
    main()
