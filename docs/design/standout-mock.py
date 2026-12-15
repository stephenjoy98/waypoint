"""Mockups for finding a vehicle in GTA VI's standout vehicles faster (dark theme, Material Round icons).

Three ways to get to, say, the helicopters without scrolling past 189 cars:
  A  Type chips: chips for the types (and sub-types of the chosen one) filter the list, plus a search field.
  B  Type tiles: the page is a set of tiles, one per type and sub-type with its count; a tile opens its own list.
  C  Folded types: every type is a folded row with its count; open one, then its sub-types, to see the vehicles.

Needs Pillow + cairosvg and ./package/round (npm @material-design-icons/svg). Writes standout-browse-mockups.png
standout-browse-ab-mockup.png (A and B together, the owner's pick, 2026-12-15) and standout-browse-v2-mockup.png
(a page per type with its own kinds as chips, search at the bottom of every page: the owner's changes).
"""
import io
import os
import sys

import cairosvg
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ICONS = os.path.join(sys.argv[1] if len(sys.argv) > 1 else HERE, "package/round/")
K = 2
W, H = 412, 892
BG = (24, 24, 24); ON = (230, 230, 230); VAR = (190, 192, 191); OUTV = (70, 72, 72)
TILE = (40, 41, 42); TILE_HI = (52, 54, 56); SEL = (66, 68, 70); PRI = (230, 230, 230)
YELLOW = (255, 213, 79); GREEN = (129, 199, 132)
FONT = "/usr/share/fonts/opentype/inter/Inter-%s.otf"
_fc, _ic = {}, {}


def f(size, w="Regular"):
    if (size, w) not in _fc:
        _fc[(size, w)] = ImageFont.truetype(FONT % w, int(size * K))
    return _fc[(size, w)]


def icon(img, name, x, y, size=24, color=VAR):
    key = (name, size, color)
    if key not in _ic:
        svg = open(ICONS + name + ".svg").read().replace("<svg", f'<svg fill="rgb{color}"', 1)
        _ic[key] = Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(), output_width=size * K,
                                                          output_height=size * K))).convert("RGBA")
    img.alpha_composite(_ic[key], (int(x * K), int(y * K)))


def R(d, x, y, w, h, r, fill, outline=None):
    d.rounded_rectangle([x * K, y * K, (x + w) * K, (y + h) * K], r * K, fill=fill, outline=outline,
                        width=K if outline else 0)


def T(d, x, y, s, size=16, color=ON, w="Regular", anchor="la"):
    d.text((x * K, y * K), s, font=f(size, w), fill=color, anchor=anchor)


def tw(s, size, w="Regular"):
    return f(size, w).getlength(s) / K


def tile_r(i, n):
    """Corner radii of tile i of n, as the app's tiles: 24 dp outside, 4 dp inside."""
    return (24 if i == 0 else 4, 24 if i == n - 1 else 4)


def tile(d, x, y, w, h, i, n, fill=TILE):
    top, bottom = tile_r(i, n)
    d.rounded_rectangle([x * K, y * K, (x + w) * K, (y + h) * K], bottom * K, fill=fill)
    d.rounded_rectangle([x * K, y * K, (x + w) * K, (y + h / 2) * K], top * K, fill=fill)
    d.rectangle([x * K, (y + h / 3) * K, (x + w) * K, (y + h * 2 / 3) * K], fill=fill)


def status(img, d):
    T(d, 32, 18, "22:14", 15, ON, "Medium")
    for i, n in enumerate(["signal_cellular_alt", "wifi", "battery_full"]):
        if os.path.exists(ICONS + n + ".svg"):
            icon(img, n, 330 + i * 22, 16, 18, ON)


def top_bar(img, d, title, back=True):
    status(img, d)
    if back:
        icon(img, "arrow_back", 16, 62, 24, ON)
    T(d, 60 if back else 16, 62, title, 22, ON, "Medium")
    icon(img, "check_circle", 324, 62, 24, ON)
    icon(img, "undo", 368, 62, 24, ON)


def summary(img, d, y, done=12, total=275):
    """The collection's header card, kept short so the list starts high."""
    R(d, 16, y, W - 32, 64, 20, TILE)
    icon(img, "directions_car", 32, y + 18, 28, YELLOW)
    T(d, 76, y + 13, f"{done} of {total} found", 16, ON, "SemiBold")
    T(d, 76, y + 37, "Unique vehicles parked around Leonida", 12, VAR)
    return y + 64


def chip(img, d, x, y, label, count=None, sel=False, ic=None, small=False):
    h = 30 if small else 34
    size = 13 if small else 14
    text = label + (f"  {count}" if count is not None else "")
    w = tw(text, size, "Medium") + 28 + (24 if ic else 0) + (18 if sel and not ic else 0)
    R(d, x, y, w, h, 8, SEL if sel else BG, None if sel else OUTV)
    tx = x + 14
    if sel and not ic:
        icon(img, "check", x + 8, y + (h - 16) / 2, 16, ON)
        tx += 18
    if ic:
        icon(img, ic, x + 10, y + (h - 18) / 2, 18, ON if sel else VAR)
        tx += 24
    T(d, tx, y + (h - size * 1.2) / 2, label, size, ON, "Medium")
    if count is not None:
        T(d, tx + tw(label + "  ", size, "Medium"), y + (h - size * 1.2) / 2, str(count), size, VAR, "Medium")
    return x + w + 8


def row(img, d, y, name, sub, done=False):
    icon(img, "directions_car", 20, y + 14, 30, YELLOW)
    T(d, 66, y + 10, name, 15, ON)
    T(d, 66, y + 32, sub[:44] + ("…" if len(sub) > 44 else ""), 12, VAR)
    icon(img, "check_box" if done else "check_box_outline_blank", 370, y + 16, 24, PRI if done else VAR)
    return y + 58


def count_header(d, y, title, done, total, small=False, x=16):
    T(d, x, y, title, 13 if small else 14, VAR if small else ON, "Medium" if small else "SemiBold")
    T(d, W - 16, y, f"{done} / {total}", 13, VAR, "Medium", "ra")
    return y + (26 if small else 30)


HELIS = [("Avalanche Supervolito", "One-off Buckingham Supervolito with a custom design", True),
         ("Buckingham Atlantic Volatus", "One-of-a-kind Buckingham Volatus, ocean camo finish", False),
         ("Buckingham Black Dragon Maverick", "Buckingham Maverick with a one-off livery", False),
         ("Buckingham Dragonfly Volatus", "Unique Buckingham Volatus with a pearlescent finish", False),
         ("Nagasaki Bogskimmer Sea Sparrow", "Nagasaki Sea Sparrow with a swamp-themed scheme", False)]
PLANES = [("Bottcher Meteor Duster", "One-of-a-kind Bottcher Duster with a unique livery"),
          ("Buckingham Cellerica Shamal", "Buckingham Shamal owned by Cecilia"),
          ("Buckingham Love Fist Shamal", "Shamal covered in branding for Love Fist")]
TYPES = [("Cars", "directions_car", 9, 189), ("Motorcycles and bicycles", "two_wheeler", 2, 53),
         ("Boats", "directions_boat", 0, 17), ("Aircraft", "flight", 1, 15)]


def screen_a():
    img = Image.new("RGBA", (W * K, H * K), BG)
    d = ImageDraw.Draw(img)
    top_bar(img, d, "Standout vehicles")
    y = summary(img, d, 108) + 12
    R(d, 16, y, W - 32, 48, 24, TILE_HI)
    icon(img, "search", 32, y + 12, 24, VAR)
    T(d, 68, y + 14, "Search 275 vehicles", 15, VAR)
    y += 60
    x = 16
    for lab, ic, cnt, sel in [("All", None, 275, False), ("Cars", "directions_car", 189, False),
                              ("Bikes", "two_wheeler", 53, False), ("Boats", "directions_boat", 17, False),
                              ("Aircraft", "flight", 15, True)]:
        x = chip(img, d, x, y, lab, cnt, sel, ic)
    y += 44
    x = 16
    for lab, cnt, sel in [("Both", 15, False), ("Planes", 10, False), ("Helicopters", 5, True)]:
        x = chip(img, d, x, y, lab, cnt, sel, small=True)
    y += 44
    d.line([(16 * K, y * K), ((W - 16) * K, y * K)], fill=OUTV, width=K)
    y = count_header(d, y + 12, "Helicopters", 1, 5)
    for n, s, done in HELIS:
        y = row(img, d, y, n, s, done)
    T(d, W / 2, y + 14, "The chips stay at the top while you scroll", 12, VAR, anchor="ma")
    return img


def screen_b():
    img = Image.new("RGBA", (W * K, H * K), BG)
    d = ImageDraw.Draw(img)
    top_bar(img, d, "Standout vehicles")
    y = summary(img, d, 108) + 20
    groups = [("Cars", "directions_car", [("Supercars", 21), ("Sports cars", 12), ("Muscle cars", 44), ("Coupes", 22),
                                          ("Sedans", 12), ("SUVs", 18), ("Pickup trucks", 22), ("Off-road", 9),
                                          ("Vans", 16), ("Utility and work", 13)], 189),
              ("Motorcycles and bicycles", "two_wheeler", [("Motorcycles", 47), ("Bicycles", 6)], 53),
              ("Boats and aircraft", None, [("Boats", 17), ("Planes", 10), ("Helicopters", 5)], 32)]
    done_of = {"Muscle cars": 4, "Supercars": 3, "Coupes": 2, "Motorcycles": 2, "Helicopters": 1}
    ics = {"Boats": "directions_boat", "Planes": "flight", "Helicopters": "flight", "Bicycles": "pedal_bike",
           "Motorcycles": "two_wheeler", "Pickup trucks": "local_shipping", "Vans": "airport_shuttle"}
    cw = (W - 32 - 6) / 2
    for gname, gic, subs, total in groups:
        T(d, 16, y, gname, 14, ON, "SemiBold")
        T(d, W - 16, y, f"{sum(done_of.get(s, 0) for s, _ in subs)} / {total}", 13, VAR, "Medium", "ra")
        y += 26
        rows = (len(subs) + 1) // 2
        for i, (s, n) in enumerate(subs):
            cx = 16 + (i % 2) * (cw + 6)
            cy = y + (i // 2) * 58
            r = rows == 1
            R(d, cx, cy, cw, 52, 16 if r else (16 if i // 2 in (0, rows - 1) else 6), TILE_HI if s == "Helicopters" else TILE)
            icon(img, ics.get(s, gic or "directions_car"), cx + 12, cy + 14, 22, YELLOW)
            T(d, cx + 42, cy + 9, s, 14, ON, "Medium")
            T(d, cx + 42, cy + 29, f"{done_of.get(s, 0)} / {n}", 12, VAR)
        y += rows * 58 + 14
    T(d, W / 2, y + 2, "Tap a tile to see just those vehicles", 12, VAR, anchor="ma")
    return img


def screen_c():
    img = Image.new("RGBA", (W * K, H * K), BG)
    d = ImageDraw.Draw(img)
    top_bar(img, d, "Standout vehicles")
    y = summary(img, d, 108) + 16
    n = len(TYPES)
    for i, (name, ic, done, total) in enumerate(TYPES):
        open_ = name == "Aircraft"
        tile(d, 16, y, W - 32, 60, i, n, TILE_HI if open_ else TILE)
        icon(img, ic, 32, y + 18, 24, YELLOW)
        T(d, 70, y + 12, name, 15, ON, "Medium")
        subs = {"Cars": "10 kinds", "Motorcycles and bicycles": "Motorcycles · Bicycles", "Boats": "",
                "Aircraft": "Planes · Helicopters"}[name]
        T(d, 70, y + 33, subs or "17 boats", 12, VAR)
        T(d, W - 64, y + 20, f"{done} / {total}", 13, VAR, "Medium", "ra")
        icon(img, "expand_less" if open_ else "expand_more", W - 56, y + 18, 24, VAR)
        y += 62
        if open_:
            y += 6
            for sname, sdone, stotal, sopen in [("Planes", 0, 10, False), ("Helicopters", 1, 5, True)]:
                R(d, 32, y, W - 48, 44, 14, TILE)
                T(d, 48, y + 13, sname, 14, ON, "Medium")
                T(d, W - 64, y + 14, f"{sdone} / {stotal}", 13, VAR, "Medium", "ra")
                icon(img, "expand_less" if sopen else "expand_more", W - 56, y + 10, 24, VAR)
                y += 50
                if sopen:
                    for hn, hs, hd in HELIS:
                        y = row(img, d, y - 2, hn, hs, hd)
            y += 4
    T(d, W / 2, y + 10, "Everything starts folded; open what you're after", 12, VAR, anchor="ma")
    return img


SUBS = {"Cars": [("Supercars", 3, 21), ("Sports cars", 0, 12), ("Muscle cars", 4, 44), ("Coupes", 2, 22),
                 ("Sedans", 0, 12), ("SUVs", 0, 18), ("Pickup trucks", 0, 22), ("Off-road", 0, 9), ("Vans", 0, 16),
                 ("Utility", 0, 13)],
        "Motorcycles and bicycles": [("Motorcycles", 2, 47), ("Bicycles", 0, 6)],
        "Boats": [("Boats", 0, 17)], "Aircraft": [("Planes", 0, 10), ("Helicopters", 1, 5)]}
SUB_ICON = {"Boats": "directions_boat", "Planes": "flight", "Helicopters": "flight", "Bicycles": "pedal_bike",
            "Motorcycles": "two_wheeler", "Pickup trucks": "local_shipping", "Vans": "airport_shuttle"}


def search_field(img, d, y, text="Search 275 vehicles", typed=False):
    R(d, 16, y, W - 32, 48, 24, TILE_HI)
    icon(img, "search", 32, y + 12, 24, VAR)
    T(d, 68, y + 14, text, 15, ON if typed else VAR)
    if typed:
        icon(img, "close", W - 56, y + 12, 24, VAR)
    return y + 60


def screen_ab_overview():
    """The page as it opens: search, then a tile for every kind, grouped by type. No long list."""
    img = Image.new("RGBA", (W * K, H * K), BG)
    d = ImageDraw.Draw(img)
    top_bar(img, d, "Standout vehicles")
    y = summary(img, d, 108) + 12
    y = search_field(img, d, y)
    cw = (W - 32 - 6) / 2
    groups = [("Cars", SUBS["Cars"]), ("Motorcycles and bicycles", SUBS["Motorcycles and bicycles"]),
              ("Boats and aircraft", SUBS["Boats"] + SUBS["Aircraft"])]
    for gname, subs in groups:
        T(d, 16, y, gname, 14, ON, "SemiBold")
        T(d, W - 16, y, f"{sum(a for _, a, _ in subs)} / {sum(b for _, _, b in subs)}", 13, VAR, "Medium", "ra")
        y += 24
        rows = (len(subs) + 1) // 2
        for i, (sname, done, total) in enumerate(subs):
            cx = 16 + (i % 2) * (cw + 6)
            cy = y + (i // 2) * 50
            R(d, cx, cy, cw, 46, 14, TILE_HI if sname == "Helicopters" else TILE)
            icon(img, SUB_ICON.get(sname, "directions_car"), cx + 12, cy + 12, 22, YELLOW)
            T(d, cx + 42, cy + 14, sname, 14, ON, "Medium")
            T(d, cx + cw - 12, cy + 15, f"{done} / {total}", 12, VAR, "Medium", "ra")
        y += rows * 50 + 10
    T(d, W / 2, y + 2, "Tap a kind to see its vehicles", 12, VAR, anchor="ma")
    return img


def screen_ab_list():
    """After tapping Helicopters: the vehicles, with chips at the top to switch type and kind."""
    img = Image.new("RGBA", (W * K, H * K), BG)
    d = ImageDraw.Draw(img)
    top_bar(img, d, "Helicopters")
    T(d, 60, 92, "Standout vehicles · 1 of 5 found", 13, VAR)
    y = 124
    x = 16
    for lab, ic, cnt, sel in [("All", None, 275, False), ("Cars", "directions_car", 189, False),
                              ("Bikes", "two_wheeler", 53, False), ("Boats", "directions_boat", 17, False),
                              ("Aircraft", "flight", 15, True)]:
        x = chip(img, d, x, y, lab, cnt, sel, ic)
    y += 44
    x = 16
    for lab, cnt, sel in [("Both", 15, False), ("Planes", 10, False), ("Helicopters", 5, True)]:
        x = chip(img, d, x, y, lab, cnt, sel, small=True)
    y += 44
    d.line([(16 * K, y * K), ((W - 16) * K, y * K)], fill=OUTV, width=K)
    y += 8
    for n, s_, done in HELIS:
        y = row(img, d, y, n, s_, done)
    T(d, W / 2, y + 14, "Chips stay at the top · Back returns to the tiles", 12, VAR, anchor="ma")
    return img


def screen_ab_search():
    """Typing in the search field: every kind at once, each result with its kind."""
    img = Image.new("RGBA", (W * K, H * K), BG)
    d = ImageDraw.Draw(img)
    top_bar(img, d, "Standout vehicles")
    y = summary(img, d, 108) + 12
    y = search_field(img, d, y, "volatus", typed=True)
    T(d, 16, y, "2 vehicles", 13, VAR, "Medium")
    y += 26
    for n, kind in [("Buckingham Atlantic Volatus", "Helicopters"), ("Buckingham Dragonfly Volatus", "Helicopters")]:
        y = row(img, d, y, n, f"Aircraft › {kind}")
    y += 10
    T(d, 16, y, "Tiles come back when the search is cleared", 12, VAR)
    return img


def main_ab():
    shots = [("1 · Opens on tiles", "Search, then a tile for every kind", screen_ab_overview()),
             ("2 · A kind's list", "Chips switch type and kind", screen_ab_list()),
             ("3 · Search", "Finds a vehicle by name in any kind", screen_ab_search())]
    gap, top = 40, 110
    out = Image.new("RGBA", ((W * 3 + gap * 4) * K, (H + top + 40) * K), (12, 12, 12))
    d = ImageDraw.Draw(out)
    T(d, gap, 24, "Standout vehicles: tiles + chips (A and B together)", 26, ON, "SemiBold")
    for i, (title, sub, img) in enumerate(shots):
        x = gap + i * (W + gap)
        T(d, x, 66, title, 18, ON, "SemiBold")
        T(d, x + tw(title, 18, "SemiBold") + 12, 69, sub, 14, VAR)
        mask = Image.new("L", img.size, 0)
        ImageDraw.Draw(mask).rounded_rectangle([0, 0, img.width - 1, img.height - 1], 36 * K, fill=255)
        out.paste(img, (x * K, top * K), mask)
    out.convert("RGB").save(os.path.join(HERE, "standout-browse-ab-mockup.png"), optimize=True)


SUPERCARS = [("Cheetah (1010 Murals reward)", "In the garage where the car appears after all 5 murals", True),
             ("Granforma Tsunami Zorrusso", "One-of-a-kind Granforma Zorrusso modified to racing spec", True),
             ("Grotti Dolce Vita RSX", "Custom modded Grotti Itali RSX with an Italian design", False),
             ("Grotti Preziosa Cheetah", "One-off Grotti Cheetah with a stylish retro design", True),
             ("Grotti Status RSX", "Track-ready Grotti Itali RSX with a racing livery", False),
             ("Pegassi Dante's Vitello", "Unique Pegassi Vitello with a custom finish", False),
             ("Pegassi Gold Rope Infernus", "'96 Pegassi Infernus given a custom makeover", False),
             ("Pegassi Gold Rush Tempesta", "Eye-catching Pegassi Tempesta outside a restaurant", False),
             ("Pegassi Lipgloss Vitello", "Pegassi Vitello with a flamboyant custom design", False)]


def bottom_search(img, d, text, typed=False, y=None):
    """The search bar: in the same place on every page, at the bottom where the thumb is."""
    y = H - 92 if y is None else y
    R(d, 0, y - 12, W, 76, 0, BG)
    R(d, 16, y, W - 32, 52, 26, (58, 60, 62))
    icon(img, "search", 32, y + 14, 24, ON if typed else VAR)
    T(d, 68, y + 16, text, 15, ON if typed else VAR)
    if typed:
        icon(img, "close", W - 56, y + 14, 24, VAR)
    d.rounded_rectangle([(W / 2 - 54) * K, (H - 14) * K, (W / 2 + 54) * K, (H - 10) * K], 2 * K, fill=VAR)


def screen_v2_tiles():
    img = Image.new("RGBA", (W * K, H * K), BG)
    d = ImageDraw.Draw(img)
    top_bar(img, d, "Standout vehicles")
    y = summary(img, d, 108) + 18
    cw = (W - 32 - 6) / 2
    for gname, subs in [("Cars", SUBS["Cars"]), ("Motorcycles and bicycles", SUBS["Motorcycles and bicycles"]),
                        ("Boats and aircraft", SUBS["Boats"] + SUBS["Aircraft"])]:
        T(d, 16, y, gname, 14, ON, "SemiBold")
        T(d, W - 16, y, f"{sum(a for _, a, _ in subs)} / {sum(b for _, _, b in subs)}", 13, VAR, "Medium", "ra")
        y += 24
        for i, (sname, done, total) in enumerate(subs):
            cx = 16 + (i % 2) * (cw + 6)
            cy = y + (i // 2) * 50
            R(d, cx, cy, cw, 46, 14, TILE_HI if sname == "Supercars" else TILE)
            icon(img, SUB_ICON.get(sname, "directions_car"), cx + 12, cy + 12, 22, YELLOW)
            T(d, cx + 42, cy + 14, sname, 14, ON, "Medium")
            T(d, cx + cw - 12, cy + 15, f"{done} / {total}", 12, VAR, "Medium", "ra")
        y += (len(subs) + 1) // 2 * 50 + 10
    bottom_search(img, d, "Search 275 vehicles")
    return img


def screen_v2_cars():
    img = Image.new("RGBA", (W * K, H * K), BG)
    d = ImageDraw.Draw(img)
    top_bar(img, d, "Cars")
    T(d, 60, 92, "Standout vehicles · 9 of 189 found", 13, VAR)
    y = 124
    x = 16
    for lab, cnt, sel in [("All", 189, False), ("Supercars", 21, True), ("Sports cars", 12, False),
                          ("Muscle cars", 44, False)]:
        x = chip(img, d, x, y, lab, cnt, sel)
    y += 46
    d.line([(16 * K, y * K), ((W - 16) * K, y * K)], fill=OUTV, width=K)
    y = count_header(d, y + 12, "Supercars", 3, 21)
    for n, s_, done in SUPERCARS:
        if y > H - 160:
            break
        y = row(img, d, y, n, s_, done)
    bottom_search(img, d, "Search 189 cars")
    return img


def screen_v2_search():
    img = Image.new("RGBA", (W * K, H * K), BG)
    d = ImageDraw.Draw(img)
    top_bar(img, d, "Cars")
    T(d, 60, 92, "Standout vehicles · 9 of 189 found", 13, VAR)
    y = 124
    T(d, 16, y, "3 cars", 13, VAR, "Medium")
    y += 26
    for n, kind in [("Pegassi Dante's Vitello", "Supercars"), ("Pegassi Lipgloss Vitello", "Supercars"),
                    ("Pegassi Splattered Vitello", "Supercars")]:
        y = row(img, d, y, n, kind)
    T(d, 16, y + 8, "Searches the page you're on (all 275 from the first page)", 12, VAR)
    kb = H - 300
    R(d, 0, kb, W, H - kb, 0, (44, 46, 48))
    for r_ in range(4):
        for c_ in range(10 if r_ < 3 else 5):
            kx = 6 + c_ * 40 + (r_ == 1) * 20 + (r_ == 3) * 60
            R(d, kx, kb + 16 + r_ * 62, (36 if r_ < 3 else 52), 50, 8, (70, 72, 74))
    bottom_search(img, d, "vitello", typed=True, y=kb - 64)
    T(d, W / 2, kb + 270, "keyboard", 12, VAR, anchor="ma")
    return img


def main_v2():
    shots = [("1 · Opens on tiles", "Tap a kind to open its type's page", screen_v2_tiles()),
             ("2 · Cars, Supercars picked", "The type's own kinds as chips", screen_v2_cars()),
             ("3 · Search, same place", "Bottom bar on every page", screen_v2_search())]
    gap, top = 40, 110
    out = Image.new("RGBA", ((W * 3 + gap * 4) * K, (H + top + 40) * K), (12, 12, 12))
    d = ImageDraw.Draw(out)
    T(d, gap, 24, "Standout vehicles: tiles, a page per type, search at the bottom", 26, ON, "SemiBold")
    for i, (title, sub, img) in enumerate(shots):
        x = gap + i * (W + gap)
        T(d, x, 66, title, 18, ON, "SemiBold")
        T(d, x + tw(title, 18, "SemiBold") + 12, 69, sub, 14, VAR)
        mask = Image.new("L", img.size, 0)
        ImageDraw.Draw(mask).rounded_rectangle([0, 0, img.width - 1, img.height - 1], 36 * K, fill=255)
        out.paste(img, (x * K, top * K), mask)
    out.convert("RGB").save(os.path.join(HERE, "standout-browse-v2-mockup.png"), optimize=True)


def main():
    shots = [("A · Type chips", "Filter by type, then kind; search by name", screen_a()),
             ("B · Type tiles", "A tile for each kind opens its own list", screen_b()),
             ("C · Folded types", "Open a type, then a kind, to see its vehicles", screen_c())]
    gap, top = 40, 110
    out = Image.new("RGBA", ((W * 3 + gap * 4) * K, (H + top + 40) * K), (12, 12, 12))
    d = ImageDraw.Draw(out)
    T(d, gap, 24, "Standout vehicles: getting to a type fast", 26, ON, "SemiBold")
    for i, (title, sub, img) in enumerate(shots):
        x = gap + i * (W + gap)
        T(d, x, 66, title, 18, ON, "SemiBold")
        T(d, x + tw(title, 18, "SemiBold") + 12, 69, sub, 14, VAR)
        mask = Image.new("L", img.size, 0)
        ImageDraw.Draw(mask).rounded_rectangle([0, 0, img.width - 1, img.height - 1], 36 * K, fill=255)
        out.paste(img, (x * K, top * K), mask)
    out.convert("RGB").save(os.path.join(HERE, "standout-browse-mockups.png"), optimize=True)


if __name__ == "__main__":
    main()
    main_ab()
    main_v2()
