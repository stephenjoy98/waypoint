"""Mockup for the Leonida collectibles tracker: Map, Collections, item sheet (dark theme, Material Round icons).

Inputs (not in the repo, fetch before running): ./package/round (npm @material-design-icons/svg),
./site/d/*.json (GTAVIMap data/gtavi/*.json), ./tiles/day_z12.png (5x7 day tiles at z12 from x=2038,y=2040),
./tiles/flamingo.webp (GTAVIMap media). Needs Pillow + cairosvg."""
import io, json, glob, os, random
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import cairosvg

HERE = os.path.dirname(os.path.abspath(__file__))
K = 2
W, H = 412, 892
BG = (18, 18, 18); ON = (227, 227, 227); VAR = (196, 199, 197); OUTV = (68, 71, 70)
C_LOW = (26, 26, 26); C = (30, 31, 32); C_HI = (40, 42, 44); C_HIST = (51, 53, 55)
PRI = (227, 227, 227); ONPRI = (27, 27, 27); SEC_C = (71, 71, 71)
FONT = "/usr/share/fonts/opentype/inter/Inter-Regular.otf"
FONT_M = "/usr/share/fonts/opentype/inter/Inter-Medium.otf"
FONT_SB = "/usr/share/fonts/opentype/inter/Inter-SemiBold.otf"
ICONS = os.path.join(HERE, "package/round/")
_fc = {}
def f(size, w="r"):
    if (size, w) not in _fc:
        _fc[(size, w)] = ImageFont.truetype({"r": FONT, "m": FONT_M, "b": FONT_SB}[w], int(size * K))
    return _fc[(size, w)]
_ic = {}
def icon(img, name, x, y, size=24, color=VAR):
    key = (name, size, color)
    if key not in _ic:
        svg = open(ICONS + name + ".svg").read().replace("<svg", f'<svg fill="rgb{color}"', 1)
        png = cairosvg.svg2png(bytestring=svg.encode(), output_width=size * K, output_height=size * K)
        _ic[key] = Image.open(io.BytesIO(png)).convert("RGBA")
    img.alpha_composite(_ic[key], (int(x * K), int(y * K)))
def R(d, x, y, w, h, r, fill, outline=None):
    d.rounded_rectangle([x * K, y * K, (x + w) * K, (y + h) * K], r * K, fill=fill, outline=outline, width=K if outline else 0)
def T(d, x, y, s, size=16, color=ON, w="r", anchor="la"):
    d.text((x * K, y * K), s, font=f(size, w), fill=color, anchor=anchor)
def tw(s, size, w="r"):
    return f(size, w).getlength(s) / K

# Collections: (file, name, icon, colour)
CATS = [
    ("native-collectible-cards", "Collectible cards", "style", (229, 115, 115)),
    ("native-cocaine-flamingos", "Cocaine flamingos", "flutter_dash", (240, 98, 146)),
    ("native-doubloons", "Doubloons", "paid", (255, 202, 40)),
    ("native-stunt-jumps", "Stunt jumps", "two_wheeler", (100, 181, 246)),
    ("native-luxury-watches", "Luxury watches", "watch", (77, 208, 225)),
    ("native-scoop-containers", "Scoop containers", "inventory_2", (161, 136, 127)),
    ("native-aerial-stunts", "Aerial stunts", "flight", (149, 117, 205)),
]
def markers(fname):
    out = []
    for g in json.load(open(os.path.join(HERE, "site/d", fname + ".json"))):
        if g.get("collectible") and g.get("mapRegion", "main") == "main":
            out += g["markers"]
    return out

MAP = Image.open(os.path.join(HERE, "tiles/day_z12.png")).convert("RGBA")
CROPX, CROPY = 380, 0
def game_px(x, y):
    tx = (127 + (x + 15872) / 24576) * 16
    ty = (127 + (13312 - y) / 24576) * 16
    return (tx - 2038) * 256 - CROPX, (ty - 2040) * 256 - CROPY

def status(d, img):
    T(d, 24, 14, "9:41", 14, ON, "m")
    for i, n in enumerate(["signal_cellular_alt", "wifi", "battery_full"]):
        if os.path.exists(ICONS + n + ".svg"):
            icon(img, n, 340 + i * 20, 12, 16, ON)

def navbar(img, d, sel):
    R(d, 0, H - 80, W, 80, 0, C)
    items = [("map", "Map"), ("checklist", "Collections"), ("settings", "Settings")]
    for i, (ic, lab) in enumerate(items):
        cx = W / 6 + i * W / 3
        if i == sel:
            R(d, cx - 32, H - 68, 64, 32, 16, SEC_C)
        icon(img, ic, cx - 12, H - 64, 24, ON if i == sel else VAR)
        T(d, cx, H - 28, lab, 12, ON if i == sel else VAR, "b" if i == sel else "m", "ma")

def map_layer(img, done_ratio=0.3, highlight=None):
    img.alpha_composite(MAP.crop((CROPX, CROPY, CROPX + W * K, CROPY + H * K)))
    rnd = random.Random(4)
    pins = []
    for fname, name, ic, col in CATS[:5]:
        for m in markers(fname):
            px, py = game_px(m["x"], m["y"])
            if 20 < px < W * K - 20 and 260 < py < H * K - 220:
                pins.append((px, py, ic, col, rnd.random() < done_ratio, m["key"]))
    d = ImageDraw.Draw(img)
    for px, py, ic, col, done, key in pins:
        r = 15 if key != highlight else 21
        fill = col if not done else (90, 90, 90)
        d.ellipse([px - r - 3, py - r - 3, px + r + 3, py + r + 3], fill=(18, 18, 18, 255))
        d.ellipse([px - r, py - r, px + r, py + r], fill=fill)
        s = r * 2 * 0.62 / K
        icon(img, "check" if done else ic, px / K - s / 2, py / K - s / 2, s, (255, 255, 255) if not done else (200, 200, 200))
    return pins

def top_bar(img, d):
    R(d, 16, 40, W - 32, 56, 28, C_HI)
    icon(img, "sports_esports", 32, 56, 24, ON)
    T(d, 68, 58, "GTA VI", 16, ON, "m")
    icon(img, "expand_more", 68 + tw("GTA VI", 16, "m") + 2, 56, 20, VAR)
    d.line([(150 * K, 52 * K), (150 * K, 84 * K)], fill=OUTV, width=K)
    icon(img, "search", 164, 56, 24, VAR)
    T(d, 198, 58, "Search", 16, VAR)
    d.ellipse([(W - 64) * K, 48 * K, (W - 24) * K, 88 * K], fill=(60, 110, 80))
    T(d, W - 44, 60, "S", 16, ON, "m", "ma")
    chips = [("Showing 5", "filter_list", True), ("Cards", None, False), ("Flamingos", None, False),
             ("Doubloons", None, False), ("Stunt jumps", None, False)]
    x = 16
    for lab, ic, sel in chips:
        w = tw(lab, 14, "m") + (52 if ic else 32)
        R(d, x, 108, w, 32, 8, SEC_C if sel else C, None if sel else OUTV)
        if ic:
            icon(img, ic, x + 8, 114, 18, ON)
        T(d, x + (32 if ic else 16), 115, lab, 14, ON, "m")
        x += w + 8

def screen_map():
    img = Image.new("RGBA", (W * K, H * K), BG + (255,))
    map_layer(img)
    d = ImageDraw.Draw(img)
    # scrim for status bar
    R(d, 0, 0, W, 36, 0, (18, 18, 18, 200))
    status(d, img); top_bar(img, d)
    # progress pill
    R(d, 16, H - 152, 196, 56, 16, C_HI)
    T(d, 32, H - 144, "712 of 2,527 collected", 14, ON, "m")
    R(d, 32, H - 118, 164, 6, 3, OUTV); R(d, 32, H - 118, 164 * 712 / 2527, 6, 3, PRI)
    # FABs
    for i, ic in enumerate(["dark_mode", "layers"]):
        R(d, W - 72, H - 224 + i * 72, 56, 56, 16, C_HI)
        icon(img, ic, W - 56, H - 208 + i * 72, 24, ON)
    navbar(img, d, 0)
    return img

def screen_collections():
    img = Image.new("RGBA", (W * K, H * K), BG + (255,))
    d = ImageDraw.Draw(img)
    status(d, img)
    T(d, 16, 64, "Collections", 28, ON)
    icon(img, "search", W - 48, 70, 24, VAR)
    # overall card
    R(d, 16, 120, W - 32, 112, 24, C_HI)
    cx, cy, r = 72, 176, 34
    d.arc([(cx - r) * K, (cy - r) * K, (cx + r) * K, (cy + r) * K], 0, 360, fill=OUTV, width=8 * K)
    d.arc([(cx - r) * K, (cy - r) * K, (cx + r) * K, (cy + r) * K], -90, -90 + 360 * 0.28, fill=PRI, width=8 * K)
    T(d, cx, 167, "28%", 16, ON, "b", "ma")
    T(d, 124, 146, "712 of 2,527 collected", 18, ON, "m")
    T(d, 124, 174, "1 collection complete", 14, VAR)
    T(d, 124, 196, "Saved on this phone · backed up", 14, VAR)
    # list as tiles
    y = 256
    T(d, 32, y, "Exploration and collectibles", 14, VAR, "m"); y += 28
    data = [(482, 131), (125, 38), (99, 41), (130, 22), (39, 39), (309, 88), (242, 12)]
    n = len(CATS)
    for i, ((fname, name, ic, col), (tot, got)) in enumerate(zip(CATS, data)):
        h = 72
        top, bot = (24 if i == 0 else 4), (24 if i == n - 1 else 4)
        im2 = Image.new("RGBA", ((W - 32) * K, h * K), (0, 0, 0, 0))
        dd = ImageDraw.Draw(im2)
        dd.rounded_rectangle([0, 0, (W - 32) * K - 1, h * K - 1], 4 * K, fill=C_HI)
        if top > 4:
            dd.rectangle([0, 0, (W - 32) * K, 30 * K], fill=(0, 0, 0, 0))
            dd.rounded_rectangle([0, 0, (W - 32) * K - 1, h * K - 1], top * K, fill=C_HI)
            dd.rounded_rectangle([0, 36 * K, (W - 32) * K - 1, h * K - 1], 4 * K, fill=C_HI)
        if bot > 4:
            dd.rectangle([0, 36 * K, (W - 32) * K, h * K], fill=(0, 0, 0, 0))
            dd.rounded_rectangle([0, 0, (W - 32) * K - 1, h * K - 1], bot * K, fill=C_HI)
            dd.rounded_rectangle([0, 0, (W - 32) * K - 1, 36 * K], 4 * K, fill=C_HI)
        img.alpha_composite(im2, (16 * K, int(y * K)))
        d.ellipse([32 * K, (y + 16) * K, 72 * K, (y + 56) * K], fill=col)
        icon(img, ic, 42, y + 26, 20, (255, 255, 255))
        T(d, 88, y + 14, name, 16, ON, "m")
        full = got == tot
        T(d, W - 32, y + 15, f"{got} / {tot}", 14, ON if full else VAR, "m", "ra")
        R(d, 88, y + 46, W - 32 - 88 - (36 if full else 0), 6, 3, OUTV)
        R(d, 88, y + 46, (W - 32 - 88 - (36 if full else 0)) * got / tot, 6, 3, PRI)
        if full:
            icon(img, "check_circle", W - 56, y + 37, 24, (129, 199, 132))
        y += h + 2
    navbar(img, d, 1)
    return img

def screen_sheet():
    img = Image.new("RGBA", (W * K, H * K), BG + (255,))
    pins = map_layer(img, highlight=None)
    d = ImageDraw.Draw(img)
    R(d, 0, 0, W, 36, 0, (18, 18, 18, 200))
    status(d, img); top_bar(img, d)
    ov = Image.new("RGBA", img.size, (0, 0, 0, 110)); img.alpha_composite(ov)
    d = ImageDraw.Draw(img)
    top = 372
    R(d, 0, top, W, H - top + 40, 28, C_LOW)
    R(d, W / 2 - 16, top + 12, 32, 4, 2, OUTV)
    shot = Image.open(os.path.join(HERE, "tiles/flamingo.webp")).convert("RGB").resize(((W - 32) * K, int((W - 32) * 9 / 16) * K))
    m = Image.new("L", shot.size, 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, shot.size[0] - 1, shot.size[1] - 1], 16 * K, fill=255)
    shot.putalpha(m); img.alpha_composite(shot, (16 * K, (top + 32) * K))
    y = top + 32 + int((W - 32) * 9 / 16) + 16
    d.ellipse([16 * K, y * K, 56 * K, (y + 40) * K], fill=CATS[1][3])
    icon(img, "flutter_dash", 26, y + 10, 20, (255, 255, 255))
    T(d, 68, y, "Cocaine flamingo 1", 20, ON, "m")
    T(d, 68, y + 26, "Cocaine flamingos · 38 of 125", 14, VAR)
    y += 60
    # Collected button (filled) + secondary
    R(d, 16, y, 184, 48, 24, PRI)
    icon(img, "check_circle", 36, y + 12, 24, ONPRI)
    T(d, 68, y + 14, "Mark collected", 16, ONPRI, "m")
    R(d, 208, y, W - 224, 48, 24, None, OUTV)
    icon(img, "skip_next" if os.path.exists(ICONS + "skip_next.svg") else "expand_more", 226, y + 12, 24, ON)
    T(d, 258, y + 14, "Next nearby", 16, ON, "m")
    y += 64
    T(d, 16, y, "Tap a pin to see it; long-press to tick it off without opening.", 14, VAR)
    T(d, 16, y + 22, "Picture and location: GTAVIMap by jeanropke.", 14, VAR)
    return img

def screen_games():
    img = Image.new("RGBA", (W * K, H * K), BG + (255,))
    map_layer(img)
    d = ImageDraw.Draw(img)
    R(d, 0, 0, W, 36, 0, (18, 18, 18, 200)); status(d, img); top_bar(img, d)
    img.alpha_composite(Image.new("RGBA", img.size, (0, 0, 0, 110))); d = ImageDraw.Draw(img)
    top = 420
    R(d, 0, top, W, H - top + 40, 28, C_LOW)
    R(d, W / 2 - 16, top + 12, 32, 4, 2, OUTV)
    T(d, 24, top + 36, "Your games", 22, ON)
    y = top + 80
    # GTA VI tile (selected)
    R(d, 16, y, W - 32, 88, 24, SEC_C)
    th = MAP.crop((700, 300, 1020, 620)).resize((56 * K, 56 * K))
    m = Image.new("L", th.size, 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, th.size[0] - 1, th.size[1] - 1], 12 * K, fill=255)
    th.putalpha(m); img.alpha_composite(th, (32 * K, (y + 16) * K))
    T(d, 104, y + 16, "Grand Theft Auto VI", 16, ON, "m")
    T(d, 104, y + 40, "Leonida · 2 maps · 20 collections", 14, VAR)
    R(d, 104, y + 66, 180, 6, 3, OUTV); R(d, 104, y + 66, 180 * 0.28, 6, 3, PRI)
    T(d, 296, y + 61, "28%", 14, ON, "m")
    icon(img, "check_circle", W - 56, y + 32, 24, ON)
    y += 104
    R(d, 16, y, W - 32, 72, 24, None, OUTV)
    d.ellipse([32 * K, (y + 16) * K, 72 * K, (y + 56) * K], fill=C_HI)
    icon(img, "add", 40, y + 24, 24, ON)
    T(d, 88, y + 16, "Add a map pack", 16, ON, "m")
    T(d, 88, y + 40, "More games as you play them", 14, VAR)
    navbar(img, d, 0)
    return img

def screen_about():
    img = Image.new("RGBA", (W * K, H * K), BG + (255,))
    d = ImageDraw.Draw(img)
    status(d, img)
    icon(img, "arrow_back", 16, 52, 24, ON)
    T(d, 56, 52, "About", 22, ON)
    R(d, 16, 100, W - 32, 128, 24, C_HI)
    R(d, 32, 120, 56, 56, 16, (28, 28, 28))
    icon(img, "location_on", 44, 132, 32, (129, 199, 132))
    T(d, 104, 122, "Waypoint", 22, ON, "m")
    T(d, 104, 152, "Version 1.0.0 · stable", 14, VAR)
    wrap_y = 192
    T(d, 32, wrap_y, "Track collectibles on game maps, offline.", 14, VAR)
    y = 252
    T(d, 32, y, "Credits", 14, VAR, "m"); y += 28
    rows = [("favorite", "Inspired by GTAVIMap", "by jeanropke · maps, items and pictures used with permission"),
            ("map", "gtadb.org", "Geographic information about Grand Theft Auto"),
            ("code", "Open source", "GPL-3.0 · github.com/stephenjoy98/waypoint")]
    for i, (ic, a, b) in enumerate(rows):
        h = 76
        r_top = 24 if i == 0 else 4; r_bot = 24 if i == len(rows) - 1 else 4
        R(d, 16, y, W - 32, h, 4, C_HI)
        if i == 0: R(d, 16, y, W - 32, h - 20, 24, C_HI); R(d, 16, y + 30, W - 32, h - 30, 4, C_HI)
        if i == len(rows) - 1: R(d, 16, y + 20, W - 32, h - 20, 24, C_HI); R(d, 16, y, W - 32, h - 30, 4, C_HI)
        icon(img, ic, 36, y + 26, 24, VAR)
        T(d, 76, y + 14, a, 16, ON, "m")
        yy = y + 38
        words = b.split(); line = ""
        for w_ in words:
            t = (line + " " + w_).strip()
            if tw(t, 14) > W - 32 - 76 - 52 and line:
                T(d, 76, yy, line, 14, VAR); yy += 18; line = w_
            else: line = t
        T(d, 76, yy, line, 14, VAR)
        icon(img, "open_in_new", W - 56, y + 26, 20, VAR)
        y += h + 2
    y += 20
    R(d, 16, y, W - 32, 92, 24, C)
    for k, s_ in enumerate(["Fan-made and unofficial. Not affiliated with or",
                            "endorsed by Rockstar Games or Take-Two Interactive.",
                            "Game names and images belong to their owners."]):
        T(d, 32, y + 16 + k * 20, s_, 14, VAR)
    navbar(img, d, 2)
    return img

def label(img, s):
    out = Image.new("RGBA", (img.size[0], img.size[1] + 64 * K), BG + (255,))
    out.alpha_composite(img, (0, 64 * K))
    d = ImageDraw.Draw(out)
    T(d, W / 2, 20, s, 20, ON, "m", "ma")
    return out

if __name__ == "__main__":
    shots = [label(screen_map(), "Map"), label(screen_collections(), "Collections"), label(screen_sheet(), "Item sheet"),
             label(screen_games(), "Game picker"), label(screen_about(), "About · credits")]
    gap = 32 * K
    sheet = Image.new("RGBA", (sum(s.size[0] for s in shots) + gap * (len(shots) + 1), shots[0].size[1] + gap * 2), (10, 10, 10, 255))
    x = gap
    for s in shots:
        m = Image.new("L", s.size, 0)
        ImageDraw.Draw(m).rounded_rectangle([0, 64 * K, s.size[0] - 1, s.size[1] - 1], 32 * K, fill=255)
        ImageDraw.Draw(m).rectangle([0, 0, s.size[0], 60 * K], fill=255)
        sheet.paste(s, (x, gap), m); x += s.size[0] + gap
    sheet.convert("RGB").save(os.path.join(HERE, "leonida-tracker-mockup.png"))
    print("ok")
