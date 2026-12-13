"""Draws Waypoint's placeholder launcher icon (a green Material "location_on" pin on #1C1C1C) until there is a logo.

    python3 -I tools/make_placeholder_icon.py ICONS_DIR app/src/main/res docs/design

ICONS_DIR is npm @material-design-icons/svg's round/ folder. Writes res/mipmap-*/ic_launcher_foreground.png and
ic_launcher_monochrome.png, res/mipmap-anydpi-v26/ic_launcher.xml and docs/design/icon-256.png. Replace with
tools/make_launcher_icon.py once the logo is chosen.
"""
import io
import os
import sys

import cairosvg
from PIL import Image

icons, res, docs = sys.argv[1], sys.argv[2], sys.argv[3]
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}


def pin(px, color):
    svg = open(os.path.join(icons, "location_on.svg")).read().replace("<svg", f'<svg fill="{color}"', 1)
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(), output_width=px, output_height=px))).convert("RGBA")


for name, scale in DENSITIES.items():
    size = int(108 * scale)
    d = os.path.join(res, f"mipmap-{name}")
    os.makedirs(d, exist_ok=True)
    for fname, color in (("ic_launcher_foreground.png", "#81C784"), ("ic_launcher_monochrome.png", "#FFFFFF")):
        canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        p = pin(int(size * 0.5), color)
        canvas.alpha_composite(p, ((size - p.width) // 2, (size - p.height) // 2))
        canvas.save(os.path.join(d, fname))
os.makedirs(os.path.join(res, "mipmap-anydpi-v26"), exist_ok=True)
open(os.path.join(res, "mipmap-anydpi-v26", "ic_launcher.xml"), "w").write('''<?xml version="1.0" encoding="utf-8"?>
<!-- Waypoint's placeholder launcher icon, made by tools/make_placeholder_icon.py (until there is a logo). -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />
</adaptive-icon>
''')
square = Image.new("RGBA", (256, 256), (28, 28, 28, 255))
p = pin(160, "#81C784")
square.alpha_composite(p, (48, 48))
square.convert("RGB").save(os.path.join(docs, "icon-256.png"))
