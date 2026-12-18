"""Mockup: the item sheet and map for something seen at several spots (repeated random events, side missions,
fish). Today | Proposed sheet (other spots listed, highlighted on the map) | Proposed "Show all on map"."""
import io
import math
import sys

import cairosvg
from PIL import Image, ImageDraw, ImageFilter, ImageFont, ImageEnhance

ICONS = sys.argv[1]
MAP = sys.argv[2]
PIC = sys.argv[3]
BLIP = sys.argv[4]
OUT = sys.argv[5]
MAP_OUT = sys.argv[6]  # a screenshot further out, for "Show all"

S = 2.625  # px per dp on the emulator (1080 x 2400)
W, H = 1080, 2400
FONT = "/usr/share/fonts/opentype/inter/Inter-%s.otf"
_fc = {}

PRIMARY = (61, 90, 152)
ON = (27, 27, 31)
VAR = (69, 70, 79)
SURF = (250, 248, 255)
CARD = (238, 237, 244)
OUTLINE = (118, 119, 128)
HILITE = (61, 90, 152)


def f(size, w="Regular"):
    k = (size, w)
    if k not in _fc:
        _fc[k] = ImageFont.truetype(FONT % w, int(size * S))
    return _fc[k]


def dp(v):
    return int(v * S)


def text(d, x, y, s, size, fill=ON, w="Regular", anchor="la", maxw=None):
    fo = f(size, w)
    if maxw:
        while d.textlength(s, font=fo) > dp(maxw) and len(s) > 1:
            s = s[:-2].rstrip() + "…"
    d.text((dp(x), dp(y)), s, font=fo, fill=fill, anchor=anchor)


def rr(d, x, y, w, h, r, fill=None, outline=None, width=1):
    d.rounded_rectangle([dp(x), dp(y), dp(x + w), dp(y + h)], dp(r), fill=fill, outline=outline, width=dp(width) if outline else 0)


def icon(img, name, x, y, size, colour):
    svg = open(f"{ICONS}/{name}.svg").read()
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=dp(size), output_height=dp(size))
    im = Image.open(io.BytesIO(png)).convert("RGBA")
    solid = Image.new("RGBA", im.size, colour + (255,))
    solid.putalpha(im.split()[3])
    img.alpha_composite(solid, (dp(x), dp(y)))


blip = Image.open(BLIP).convert("RGBA")


def pin(img, cx, cy, size, grey=False):
    b = blip.resize((dp(size), dp(size)), Image.LANCZOS)
    if grey:
        g = ImageEnhance.Color(b).enhance(0)
        g = ImageEnhance.Brightness(g).enhance(1.25)
        a = b.split()[3].point(lambda v: v * 0.55)
        g.putalpha(a)
        b = g
    img.alpha_composite(b, (int(cx - b.width / 2), int(cy - b.height / 2)))


def badge(img, d, cx, cy, n):
    r = dp(11)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=PRIMARY, outline=(255, 255, 255), width=dp(2))
    d.text((cx, cy + dp(0.5)), str(n), font=f(11, "Bold"), fill=(255, 255, 255), anchor="mm")


def ring(d, cx, cy, size):
    r = dp(size / 2 + 6)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=HILITE, width=dp(3))


def map_base(zoom_out=False):
    # The map part of a real screenshot (below its own top cards, above the dock).
    m = Image.open(MAP_OUT if zoom_out else MAP).convert("RGBA").crop((0, 430, 1080, 2150)).resize((W, 1840))
    # While a sheet is open the app greys every other pin: grey the base map's pins (and the map) a little.
    m = ImageEnhance.Color(m.convert("RGB")).enhance(0.25).convert("RGBA")
    m.alpha_composite(Image.new("RGBA", m.size, (255, 255, 255, 90)))
    out = Image.new("RGBA", (W, H), SURF + (255,))
    out.alpha_composite(m, (0, 0))
    return out


def status(d):
    text(d, 20, 14, "1:46", 14, ON, "Medium")


def top_cards(img, d):
    rr(d, 6, 22, 128, 42, 14, (236, 236, 242))
    icon(img, "sports_esports", 16, 33, 20, ON)
    text(d, 44, 33, "GTA VI", 14, ON, "Medium")
    icon(img, "expand_more", 106, 33, 20, ON)
    rr(d, 142, 22, 196, 42, 14, (236, 236, 242))
    text(d, 154, 28, "0 of 5,705 found", 13, ON, "Medium")
    rr(d, 154, 50, 172, 4, 2, (200, 200, 206))


def sheet(img, d, top, rows, today=False, peek=False):
    rr(d, 0, top, W / S, H / S, 28, SURF)
    rr(d, W / S / 2 - 16, top + 8, 32, 4, 2, (120, 120, 128))
    y = top + 24
    if not peek:
        pic = Image.open(PIC).convert("RGBA")
        pw, ph = int(W - dp(32)), dp(170)
        pic = pic.resize((pw, int(pic.height * pw / pic.width)))
        pic = pic.crop((0, (pic.height - ph) // 2, pw, (pic.height - ph) // 2 + ph))
        mask = Image.new("L", pic.size, 0)
        ImageDraw.Draw(mask).rounded_rectangle([0, 0, pic.width, pic.height], dp(16), fill=255)
        img.paste(pic, (dp(16), dp(y)), mask)
        y += 184
    pin(img, dp(30), dp(y + 16), 30)
    text(d, 52, y, "UFO Abduction (abandoned car)", 19, ON, "SemiBold", maxw=300)
    text(d, 52, y + 26, "Side missions · 0 of 17 found", 13, VAR)
    y += 52
    if peek:
        rr(d, 16, y, 164, 34, 17, (226, 230, 247))
        icon(img, "place", 26, y + 7, 20, PRIMARY)
        text(d, 52, y + 8, "8 spots on the map", 13, PRIMARY, "Medium")
        rr(d, 188, y, 112, 34, 17, None, OUTLINE, 1)
        icon(img, "close", 200, y + 7, 20, ON)
        text(d, 226, y + 8, "Just this", 13, ON, "Medium")
        return
    desc = ("An abandoned car sits on the roadside, all doors wide open, emitting strange electronic noises."
            if not today else
            "An abandoned car sits on the roadside, all doors wide open, emitting strange electronic noises. "
            "Seen at 8 spots; it counts once.")
    words, line, ly = desc.split(), "", y
    for wd in words:
        t = (line + " " + wd).strip()
        if d.textlength(t, font=f(14)) > dp(370):
            text(d, 16, ly, line, 14, ON); ly += 20; line = wd
        else:
            line = t
    text(d, 16, ly, line, 14, ON)
    y = ly + 32
    rr(d, 16, y, 128, 40, 20, PRIMARY)
    icon(img, "check_circle", 30, y + 10, 20, (255, 255, 255))
    text(d, 56, y + 11, "Mark found", 14, (255, 255, 255), "Medium")
    rr(d, 152, y, 136, 40, 20, None, OUTLINE, 1)
    icon(img, "navigation", 166, y + 10, 20, ON)
    text(d, 192, y + 11, "Next nearby", 14, ON, "Medium")
    y += 56
    if today:
        text(d, 16, y, "Long-press a pin on the map to tick it off without opening it.", 12, VAR)
        text(d, 16, y + 20, "From GTABase", 12, VAR)
        return
    # New: the other spots, nearest first, numbered like their pins on the map.
    rr(d, 16, y, W / S - 32, 52 + 56 * len(rows) + 44, 20, CARD)
    text(d, 32, y + 16, "Also at 7 other spots", 15, ON, "SemiBold")
    text(d, 32, y + 36, "Ticking it here ticks them all", 12, VAR)
    icon(img, "zoom_out_map", W / S - 148, y + 18, 18, PRIMARY)
    text(d, W / S - 126, y + 19, "Show all", 13, PRIMARY, "Medium")
    ry = y + 60
    for n, (where, dist) in rows:
        badge(img, d, dp(44), dp(ry + 20), n)
        text(d, 66, ry + 4, where, 14, ON, maxw=230)
        text(d, 66, ry + 23, dist, 12, VAR)
        icon(img, "chevron_right", W / S - 52, ry + 10, 22, VAR)
        ry += 56
    text(d, 66, ry + 10, "See all 7", 14, PRIMARY, "Medium")


def phone(kind):
    img = map_base(zoom_out=(kind == "all"))
    d = ImageDraw.Draw(img)
    cx, cy = W // 2, dp(200)
    rows = [(2, ("A car sits on the road, doors open", "290 m · north-east")),
            (3, ("A car running with the door open", "870 m · north")),
            (4, ("Another spot: a person floats up", "930 m · south"))]
    if kind == "today":
        for (x, y) in [(150, 120), (900, 330), (700, 160), (260, 300)]:
            pin(img, dp(x / S * 1) if False else x, y + 120, 26, grey=True)
        pin(img, cx, cy, 44)
    elif kind == "sheet":
        # The open one big; its other spots in full colour, ringed and numbered; the rest grey.
        for (x, y) in [(150, 240), (980, 420), (60, 600)]:
            pin(img, x, y, 26, grey=True)
        pin(img, cx, cy, 44)
        for n, (x, y) in [(2, (cx + 170, cy - 60)), (3, (cx - 230, cy + 70)), (4, (cx + 40, cy + 330))]:
            ring(d, x, y, 34)
            pin(img, x, y, 34)
            badge(img, d, x + dp(16), y - dp(16), n)
        # Spots off screen: a small arrow at the edge with their numbers.
        for n, (x, y, ic) in [("5–7", (W - dp(40), dp(150), "north_east")), ("8", (dp(40), dp(300), "west"))]:
            rr(d, x / S - 26, y / S - 14, 52, 28, 14, PRIMARY)
            icon(img, ic, x / S - 22, y / S - 9, 18, (255, 255, 255))
            text(d, x / S + 2, y / S - 8, n, 12, (255, 255, 255), "Bold")
    else:
        # "Show all": the map zooms out to fit every spot; all are numbered.
        spots = [(0, 0), (106, 2405), (117, 261), (1253, -733), (289, 1512), (269, -887), (51, 867), (4380, 702)]
        sc = 0.072 * S
        ox, oy = dp(70), dp(240)
        for i, (ux, uy) in enumerate(spots, 1):
            x, y = int(ox + ux * sc), int(oy + uy * sc * 0.6)
            if i == 1:
                pin(img, x, y, 40)
            else:
                ring(d, x, y, 30)
                pin(img, x, y, 30)
            badge(img, d, x + dp(15), y - dp(15), i)
    status(d)
    top_cards(img, d)
    if kind == "today":
        sheet(img, d, 345, rows, today=True)
    elif kind == "sheet":
        sheet(img, d, 345, rows)
    else:
        sheet(img, d, 700, rows, peek=True)
    return img


def label(img, s):
    out = Image.new("RGB", (img.width, img.height + 120), (255, 255, 255))
    out.paste(img.convert("RGB"), (0, 120))
    ImageDraw.Draw(out).text((30, 30), s, font=ImageFont.truetype(FONT % "SemiBold", 54), fill=(20, 20, 20))
    return out


panels = [label(phone("today"), "Today"), label(phone("sheet"), "Proposed: other spots"),
          label(phone("all"), "Proposed: Show all")]
gap = 60
out = Image.new("RGB", (sum(p.width for p in panels) + gap * 2, panels[0].height), (255, 255, 255))
x = 0
for p in panels:
    out.paste(p, (x, 0)); x += p.width + gap
out = out.resize((out.width // 2, out.height // 2), Image.LANCZOS)
out.save(OUT, optimize=True)
print(out.size)
