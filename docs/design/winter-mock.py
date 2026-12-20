"""Winter theme mockup: snow caps on cards and falling snow, drawn over Waypoint's own CI screenshots."""
import math, random, io, sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont
import cairosvg

D = sys.argv[1] if len(sys.argv) > 1 else "."
SS = 3  # supersample for the caps
INTER = "/usr/share/fonts/opentype/inter/Inter-%s.otf"


def font(w, s):
    return ImageFont.truetype(INTER % w, s)


def icon(name, size, color):
    svg = open(f"{D}/node_modules/@material-design-icons/svg/round/{name}.svg").read()
    svg = svg.replace("<svg ", f'<svg fill="{color}" ', 1)
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=size, output_height=size)
    return Image.open(io.BytesIO(png)).convert("RGBA")


def find_top(im, x0, x1, y, r):
    """Walks up from inside the shape until the colour changes: the shape's top edge."""
    tops = []
    for cx in (x0 + r + 6, (x0 + x1) // 2 - 40, x1 - r - 6):
        c = im.getpixel((cx, y + 22))
        yy = y + 22
        while yy > y - 40:
            p = im.getpixel((cx, yy - 1))
            if sum(abs(a - b) for a, b in zip(p, c)) > 30:
                break
            yy -= 1
        tops.append(yy)
    tops.sort()
    return tops[1]


def edge(x, x0, x1, r, top):
    """Top outline of a rounded rectangle at x."""
    if x < x0 + r:
        dx = x0 + r - x
        return top + r - math.sqrt(max(r * r - dx * dx, 0))
    if x > x1 - r:
        dx = x - (x1 - r)
        return top + r - math.sqrt(max(r * r - dx * dx, 0))
    return top


def cap(base, x0, x1, top, r, rng, dark):
    """A drift of snow along a card's top edge, a little overhang and drips, with a soft shadow."""
    W, H = base.size
    a = x0 + r * 0.30
    b = x1 - r * 0.30
    w = b - a
    lumps = [(rng.uniform(a, b), rng.uniform(40, 90), rng.uniform(0.35, 0.8)) for _ in range(max(3, int(w / 70)))]
    hmax = 34 if w > 300 else 24
    pts_top, pts_bot = [], []
    n = int(w / 3)
    for i in range(n + 1):
        x = a + w * i / n
        t = (x - a) / w
        taper = max(math.sin(math.pi * min(max(t, 0), 1)), 0) ** 0.45
        h = 0.55 * math.sin(math.pi * t)
        for lx, lw, lh in lumps:
            h += lh * math.exp(-((x - lx) / lw) ** 2)
        h = min(h, 1.25) / 1.25
        e = edge(x, x0, x1, r, top)
        pts_top.append((x, e - (5 + hmax * h) * taper))
        pts_bot.append((x, e + 9 * taper + 1))
    poly = pts_top + pts_bot[::-1]
    m = Image.new("L", (W * SS, H * SS), 0)
    md = ImageDraw.Draw(m)
    md.polygon([(x * SS, y * SS) for x, y in poly], fill=255)
    # drips hanging over the edge
    for _ in range(max(1, int(w / 180))):
        dx = rng.uniform(x0 + r + 20, x1 - r - 20) if x1 - x0 > 2 * r + 60 else (x0 + x1) / 2
        dl = rng.uniform(12, 22)
        dw = rng.uniform(16, 24)
        md.ellipse([(dx - dw / 2) * SS, (top + dl - dw) * SS, (dx + dw / 2) * SS, (top + dl) * SS], fill=255)
        md.polygon([((dx - dw * 0.9) * SS, top * SS), ((dx + dw * 0.9) * SS, top * SS),
                    ((dx + dw / 2) * SS, (top + dl - dw / 2) * SS), ((dx - dw / 2) * SS, (top + dl - dw / 2) * SS)], fill=255)
    m = m.resize((W, H), Image.LANCZOS)
    # shadow on the card
    sh = Image.new("L", (W, H), 0)
    sh.paste(m, (0, 5))
    sh = sh.filter(ImageFilter.GaussianBlur(6)).point(lambda v: int(v * (0.45 if dark else 0.30)))
    base.paste(Image.new("RGB", (W, H), (10, 16, 28)), (0, 0), sh)
    # a thin blue-grey edge so the snow shows on light pages too
    if not dark:
        rim = m.filter(ImageFilter.MaxFilter(5))
        card = Image.new("L", (W, H), 0)
        ImageDraw.Draw(card).rounded_rectangle([x0, top, x1, top + 3 * r], radius=r, fill=255)
        rim = Image.composite(Image.new("L", (W, H), 0), rim, card)
        base.paste(Image.new("RGB", (W, H), (168, 184, 206)), (0, 0), rim)
    # underside, blue-grey
    base.paste(Image.new("RGB", (W, H), (236, 242, 250) if not dark else (170, 186, 206)), (0, 0), m)
    # body: the same shape lifted a little so a blue-grey rim stays at the bottom
    lift = Image.new("L", (W, H), 0)
    lift.paste(m, (0, -4))
    inner = Image.composite(lift, Image.new("L", (W, H), 0), m)
    base.paste(Image.new("RGB", (W, H), (250, 252, 255)), (0, 0), inner)


def snow(base, rng, count, dark, avoid=None):
    W, H = base.size
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    shadow = Image.new("L", (W, H), 0)
    d = ImageDraw.Draw(layer)
    sd = ImageDraw.Draw(shadow)
    for _ in range(count):
        x, y = rng.uniform(0, W), rng.uniform(110, H)
        depth = rng.random()
        rr = 2 + depth * 6.5
        al = int(110 + depth * 140)
        if not dark:
            d.ellipse([x - rr - 1.5, y - rr - 1.5, x + rr + 1.5, y + rr + 1.5], fill=(160, 176, 200, int(al * 0.8)))
        d.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(255, 255, 255, al))
        sd.ellipse([x - rr, y - rr + 1, x + rr, y + rr + 1], fill=int(al * (0.35 if not dark else 0.2)))
    shadow = shadow.filter(ImageFilter.GaussianBlur(2))
    base.paste(Image.new("RGB", (W, H), (60, 70, 90)), (0, 0), shadow)
    near = layer.filter(ImageFilter.GaussianBlur(0.8))
    base.paste(near, (0, 0), near)


def winterise(path, shapes, flakes, dark, seed, after=None):
    im = Image.open(path).convert("RGB")
    rng = random.Random(seed)
    if after:
        im = after(im)
    for x0, x1, y, r in shapes:
        top = find_top(im, x0, x1, y, r)
        cap(im, x0, x1, top, r, rng, dark)
    snow(im, rng, flakes, dark)
    return im


def winter_tile(im):
    """Settings: a new highlighted 'Winter' tile between 'Colours from wallpaper' and 'Material expressive'."""
    HL = (216, 226, 255)
    tile = im.crop((0, 982, im.width, 1188))  # the Colours tile and the gap below
    px = tile.load()
    for yy in range(tile.height - 5):
        for xx in range(tile.width):
            if px[xx, yy] == (255, 255, 255):
                px[xx, yy] = HL
    td = ImageDraw.Draw(tile)
    td.rectangle([70, 8, 860, 192], fill=HL)
    ic = icon("ac_unit", 66, "#35373d")
    tile.paste(ic, (72, 101 - 33), ic)
    td.text((180, 40), "Winter", font=font("Regular", 42), fill=(27, 27, 31))
    badge = im.crop((370, 1625, 492, 1681))
    tile.paste(badge, (180 + int(td.textlength("Winter", font=font("Regular", 42))) + 20, 44))
    td.text((180, 104), "Snow falls and settles on", font=font("Regular", 36), fill=(70, 70, 78))
    td.text((180, 148), "the cards, Dec to Feb", font=font("Regular", 36), fill=(70, 70, 78))
    out = Image.new("RGB", im.size)
    out.paste(im.crop((0, 0, im.width, 1188)), (0, 0))
    out.paste(tile, (0, 1188))
    out.paste(im.crop((0, 1188, im.width, im.height - tile.height)), (0, 1188 + tile.height))
    return out


map_dark = winterise(f"{D}/15b.png", [
    (44, 430, 150, 48), (454, 1036, 150, 48),
    (44, 372, 336, 42), (396, 770, 336, 42), (794, 1050, 336, 42),
    (892, 1036, 1410, 70), (892, 1036, 1740, 60), (892, 1036, 1920, 60),
    (44, 836, 2136, 100), (872, 1036, 2136, 82)], 150, True, 7)

coll = winterise(f"{D}/10-collections.png", [
    (42, 1038, 549, 63), (42, 1038, 990, 63),
    (42, 834, 2160, 96), (870, 1038, 2160, 82)], 120, False, 11)

sett = winterise(f"{D}/13-settings.png", [
    (33, 1047, 659, 63), (33, 1047, 1582 + 206, 63), (33, 1047, 1976 + 206, 63)], 110, False, 5,
    after=winter_tile)


def board(panels, captions, title, sub):
    s = 0.42
    pw, ph = int(1080 * s), int(2400 * s)
    gap, top = 46, 210
    W = gap + len(panels) * (pw + gap)
    out = Image.new("RGB", (W, top + ph + 150), (24, 26, 32))
    d = ImageDraw.Draw(out)
    d.text((gap, 46), title, font=font("SemiBold", 52), fill=(240, 242, 248))
    d.text((gap, 118), sub, font=font("Regular", 30), fill=(170, 178, 192))
    for i, (p, c) in enumerate(zip(panels, captions)):
        x = gap + i * (pw + gap)
        sm = p.resize((pw, ph), Image.LANCZOS)
        mk = Image.new("L", (pw, ph), 0)
        ImageDraw.Draw(mk).rounded_rectangle([0, 0, pw - 1, ph - 1], 34, fill=255)
        out.paste(sm, (x, top), mk)
        yy = top + ph + 22
        for line in c:
            d.text((x, yy), line, font=font("Regular", 26), fill=(200, 206, 218))
            yy += 36
    return out


b = board([map_dark, coll, sett],
          [["Map: snow on the chips, the map", "buttons and the dock; flakes fall"],
           ["Pages: a drift on top of each card", "group; flakes fall behind the cards"],
           ["Settings, Look: Winter (NEW)", "On / off; on by default Dec to Feb"]],
          "Waypoint: winter theme",
          "Flakes drift down slowly and sway; a little snow settles on the top of each card, chip and button")
b.save(f"{D}/winter-theme-mockup.png")
for n, p in (("map", map_dark), ("coll", coll), ("sett", sett)):
    p.save(f"{D}/full-{n}.png")
