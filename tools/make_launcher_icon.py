"""Makes Waypoint's launcher icon from the owner's logo image (docs/design/logo-source.jpg): the image itself, not a redraw.

    python3 -I tools/make_launcher_icon.py docs/design/logo-source.jpg app/src/main/res docs/design

The logo is a full-bleed square: a dark map with a red pin and yellow dots (an older version was a rounded tile on a
dark backdrop, which still works: outside the tile the map is extended from its nearest edge). It is the adaptive
icon's foreground, scaled so the pin is the same share of the visible icon as in the owner's rounded-tile version
(docs/design/logo-tile.jpg: the pin is 62% of the tile's height; owner's request, "keep this ratio"). The monochrome
(themed) icon is the pin: its body solid, the white ring cut out, the dark disc solid with the arrow cut out. Also
writes docs/design/icon-256.png (the 66 dp safe zone, as app-common's apps list asks) for the list, and docs/design/icon-preview.png. Rerun it if the logo changes.
"""
import os
import sys

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

src, res, docs = sys.argv[1], sys.argv[2], sys.argv[3]
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}

img = np.asarray(Image.open(src).convert("RGB")).astype(float)
h, w, _ = img.shape
backdrop = img[5, 5].sum()
tile = np.abs(img.sum(2) - backdrop) > 18
if not (tile[:, :8].any() or tile[:8, :].any()):  # a backdrop around a tile
    pass
else:  # full-bleed: the whole image is the map
    tile = np.ones(tile.shape, bool)
ys, xs = np.nonzero(tile)
left, right, top, bottom = xs.min(), xs.max(), ys.min(), ys.max()
r, g, b = img[..., 0], img[..., 1], img[..., 2]
red = ndimage.binary_opening((r > 150) & (g < 110) & (b < 110), iterations=2)
lab, _ = ndimage.label(red)
body = lab == (np.bincount(lab.ravel())[1:].argmax() + 1)
pin = ndimage.binary_fill_holes(body)
py, px = np.nonzero(pin)
cx, cy = (px.min() + px.max()) / 2, (py.min() + py.max()) / 2
reach = np.sqrt((px - cx) ** 2 + (py - cy) ** 2).max() + 6  # the pin's farthest point, plus its soft edge

# Inside the rounded tile (eroded a little past its anti-aliased rim); everything else takes its nearest tile pixel.
inside = ndimage.binary_erosion(ndimage.binary_fill_holes(tile), iterations=4)
_, (iy, ix) = ndimage.distance_transform_edt(~inside, return_indices=True)
filled = img[iy, ix]

# 1 dp in source pixels: the pin is PIN_SHARE of the 72 dp a launcher shows, as in the owner's tile.
PIN_SHARE = 467 / 750
dp = (py.max() - py.min()) / PIN_SHARE / 72
half = 54 * dp
box = (cx - half, cy - half, cx + half, cy + half)
pad = int(half) + 2
canvas = np.pad(filled, ((pad, pad), (pad, pad), (0, 0)), mode="edge")
layer = Image.fromarray(canvas.clip(0, 255).astype(np.uint8)).crop(tuple(int(round(v + pad)) for v in box))

# Monochrome: alpha only.
lum = img.mean(axis=2)
white = pin & ~body & (lum > 150)
wl, n = ndimage.label(white)
sizes = np.bincount(wl.ravel())
ring = wl == (sizes[1:].argmax() + 1)
arrow = white & ~ring
yellow = (r > 190) & (g > 150) & (b < 120)
alpha = np.zeros((h, w))
# The yellow dots are left out: their glow turns into uneven blobs in one colour.
alpha[pin] = 1.0
alpha[ring] = 0.0
alpha[arrow] = 0.0
alpha = ndimage.gaussian_filter(alpha, 0.7)
mono_src = np.pad(np.dstack([np.full((h, w, 3), 255.0), alpha[..., None] * 255]), ((pad, pad), (pad, pad), (0, 0)))
mono = Image.fromarray(mono_src.clip(0, 255).astype(np.uint8), "RGBA").crop(tuple(int(round(v + pad)) for v in box))

for name, scale in DENSITIES.items():
    size = int(108 * scale)
    d = os.path.join(res, f"mipmap-{name}")
    os.makedirs(d, exist_ok=True)
    layer.resize((size, size), Image.LANCZOS).save(os.path.join(d, "ic_launcher_foreground.png"))
    mono.resize((size, size), Image.LANCZOS).save(os.path.join(d, "ic_launcher_monochrome.png"))

# The tile's own colour behind it (About's header draws the foreground over this).
bg = np.median(img[inside & ~pin & ~yellow], axis=0).astype(int)
hexbg = "#FF%02X%02X%02X" % tuple(bg)
open(os.path.join(res, "values", "ic_launcher_background.xml"), "w").write(
    f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">{hexbg}</color>\n</resources>\n'
)
os.makedirs(os.path.join(res, "mipmap-anydpi-v26"), exist_ok=True)
open(os.path.join(res, "mipmap-anydpi-v26", "ic_launcher.xml"), "w").write('''<?xml version="1.0" encoding="utf-8"?>
<!-- Waypoint's launcher icon: the owner's logo, made by tools/make_launcher_icon.py. -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />
</adaptive-icon>
''')

# 256 px for app-common's apps list: the 66 dp safe zone (the list rounds the corners).
full = layer.resize((1080, 1080), Image.LANCZOS)
full.crop((210, 210, 870, 870)).resize((256, 256), Image.LANCZOS).save(os.path.join(docs, "icon-256.png"))
# The 72 dp square a launcher shows, for the preview.
visible = full.crop((180, 180, 900, 900))


def masked(im, size, shape):
    im = im.resize((size, size), Image.LANCZOS)
    m = Image.new("L", (size * 4, size * 4))
    dr = ImageDraw.Draw(m)
    if shape == "circle":
        dr.ellipse((0, 0, size * 4 - 1, size * 4 - 1), fill=255)
    else:
        dr.rounded_rectangle((0, 0, size * 4 - 1, size * 4 - 1), radius=size * 4 * 0.24, fill=255)
    out = Image.new("RGBA", (size, size))
    out.paste(im, (0, 0), m.resize((size, size), Image.LANCZOS))
    return out


# Preview: circle, squircle, and the themed icon (monochrome tinted on a pale tone), as launchers show them.
prev = Image.new("RGB", (900, 330), "#202124")
for i, (im, shape) in enumerate([(visible, "circle"), (visible, "square")]):
    t = masked(im, 240, shape)
    prev.paste(t, (40 + i * 290, 45), t)
themed = Image.new("RGBA", (720, 720), (0xD3, 0xE3, 0xFD, 255))
mtint = mono.resize((1080, 1080), Image.LANCZOS).crop((180, 180, 900, 900))
ink = Image.new("RGBA", mtint.size, (0x0B, 0x1D, 0x47, 255))
themed.paste(ink, (0, 0), mtint.split()[3])
t = masked(themed, 240, "circle")
prev.paste(t, (620, 45), t)
prev.save(os.path.join(docs, "icon-preview.png"))
print("background", hexbg, "dp", round(dp, 2))
