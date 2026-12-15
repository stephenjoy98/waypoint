"""Mockups for a floating dock (dark theme, Material Round icons), after the owner's request of 2026-12-15:
"make the dock and the search bar floating, or add a search icon on the floating dock which opens the search panel
with the keyboard".

  A   Floating dock and floating search bar: both float over the page, which scrolls on behind them.
  B   Floating dock with a search button beside it; the page scrolls behind the dock.
  B2  What B's search button opens: the search panel with the keyboard up, results as you type.

Uses the drawing helpers of standout-mock.py. Needs Pillow + cairosvg and ./package/round (npm
@material-design-icons/svg), or that folder as the first argument. Writes floating-dock-mockup.png.
"""
import importlib.util
import os

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("sm", os.path.join(HERE, "standout-mock.py"))
sm = importlib.util.module_from_spec(spec)
spec.loader.exec_module(sm)
K, W, H = sm.K, sm.W, sm.H
R, T, icon, tile = sm.R, sm.T, sm.icon, sm.tile
BG, ON, VAR, TILE, SEL = (18, 18, 18), sm.ON, sm.VAR, sm.TILE, sm.SEL
DOCK = (44, 45, 47)
CARDS = [("Jack of Hearts", "0 / 36"), ("Los Santos Corkers", "0 / 24"), ("Los Santos Panic", "0 / 24"),
         ("Vice City Narcos", "0 / 24"), ("Vice City Manatees", "0 / 24"), ("Liberty City Wrath", "0 / 24"),
         ("Port Gellhorn Beasts", "0 / 24"), ("Ambrosia Caribous", "0 / 24")]


def page(img, d):
    """The Collections tab as it is today, drawn down to the bottom edge (it scrolls behind what floats)."""
    sm.status(img, d)
    T(d, W - 24, 74, "GTA VI", 17, ON, "Medium", "ra")
    icon(img, "expand_more", W - 22, 72, 20, ON)
    T(d, 16, 132, "Collections", 32, ON, "Medium")
    R(d, 16, 186, W - 32, 92, 28, TILE)
    d.ellipse([36 * K, 202 * K, 96 * K, 262 * K], outline=(70, 70, 70), width=7 * K)
    T(d, 66, 232, "0%", 14, ON, "Medium", "mm")
    T(d, 112, 206, "2 of 2,802 found", 19, ON, "Medium")
    T(d, 112, 232, "0 collections complete", 15, VAR)
    T(d, 112, 254, "Grand Theft Auto VI · Leonida", 12, VAR)
    T(d, 16, 300, "Collectible cards", 15, ON, "Medium")
    T(d, W - 16, 300, "0 / 482", 13, VAR, anchor="ra")
    y = 326
    for i, (name, n) in enumerate(CARDS):
        tile(d, 16, y, W - 32, 58, i, len(CARDS))
        icon(img, "style", 32, y + 17, 24, (255, 213, 79))
        T(d, 72, y + 12, name, 15, ON)
        T(d, W - 32, y + 12, n, 14, VAR, anchor="ra")
        R(d, 72, y + 38, W - 104, 4, 2, (60, 60, 60))
        y += 60


def scrim(img, top):
    """A short fade at the bottom so the floating parts stay readable over the page."""
    fade = Image.new("RGBA", (W * K, (H - top) * K))
    fd = ImageDraw.Draw(fade)
    for i in range((H - top) * K):
        a = int(230 * min(1, i / ((H - top) * K * 0.55)))
        fd.line([(0, i), (W * K, i)], fill=BG + (a,))
    img.alpha_composite(fade, (0, top * K))


def dock(img, d, x, y, w, selected=1, labels=False):
    """The floating dock: a pill with the three tabs, the selected one in a lighter pill."""
    R(d, x, y, w, 64, 32, DOCK)
    tabs = [("map", "Map"), ("checklist", "Collections"), ("settings", "Settings")]
    step = w / len(tabs)
    for i, (ic, label) in enumerate(tabs):
        cx = x + step * i + step / 2
        if i == selected:
            R(d, cx - 30, y + 10, 60, 44, 22, SEL)
        icon(img, ic, cx - 12, y + 20, 24, ON if i == selected else VAR)


def search_pill(img, d, x, y, w, hint):
    R(d, x, y, w, 56, 28, DOCK)
    icon(img, "search", x + 18, y + 16, 24, VAR)
    T(d, x + 56, y + 17, hint, 16, VAR)


def phone(label, caption):
    img = Image.new("RGBA", (W * K, H * K), BG + (255,))
    return img, ImageDraw.Draw(img), label, caption


def option_a():
    img, d, *_ = phone("A", "")
    page(img, d)
    scrim(img, 700)
    search_pill(img, d, 16, 728, W - 32, "Search all of GTA VI")
    dock(img, d, 60, 800, W - 120)
    return img


def option_b():
    img, d, *_ = phone("B", "")
    page(img, d)
    scrim(img, 760)
    dock(img, d, 24, 800, W - 120)
    R(d, W - 84, 800, 64, 64, 32, DOCK)
    icon(img, "search", W - 64, 820, 24, ON)
    return img


def option_b2():
    img, d, *_ = phone("B2", "")
    sm.status(img, d)
    R(d, 16, 56, W - 32, 56, 28, DOCK)
    icon(img, "arrow_back", 32, 72, 24, ON)
    T(d, 70, 73, "gauntlet", 16, ON)
    d.line([(150 * K, 72 * K), (150 * K, 94 * K)], fill=ON, width=2 * K)
    icon(img, "close", W - 56, 72, 24, VAR)
    T(d, 16, 132, "7 found in GTA VI", 14, VAR, "Medium")
    rows = [("Pewter Gauntlet", "Kenton's Relics", "inventory_2"), ("Bravado Gauntlet Hellfire", "Randy Vehicle", "directions_car"),
            ("Bravado Bullion Gauntlet", "Standout vehicles", "directions_car"), ("Gauntlet Classic", "Standout vehicles", "directions_car")]
    y = 160
    for name, sub, ic in rows:
        icon(img, ic, 24, y + 12, 28, (255, 213, 79) if ic == "directions_car" else VAR)
        T(d, 72, y + 6, name, 16, ON)
        T(d, 72, y + 28, sub, 13, VAR)
        R(d, W - 46, y + 12, 22, 22, 4, None, VAR)
        y += 62
    # keyboard
    R(d, 0, 560, W, H - 560, 0, (38, 38, 40))
    keys = ["qwertyuiop", "asdfghjkl", "zxcvbnm"]
    for r, row in enumerate(keys):
        kw = (W - 24) / 10
        x0 = 12 + (10 - len(row)) * kw / 2
        for i, ch in enumerate(row):
            R(d, x0 + i * kw + 2, 600 + r * 62, kw - 4, 50, 8, (62, 62, 66))
            T(d, x0 + i * kw + kw / 2, 625 + r * 62, ch, 20, ON, anchor="mm")
    R(d, 110, 790, W - 220, 50, 25, (62, 62, 66))
    return img


def main():
    shots = [(option_a(), "A  Floating dock and search bar",
              "Both float; the page runs on behind them"),
             (option_b(), "B  Floating dock + search button",
              "One tap opens search with the keyboard"),
             (option_b2(), "B2  What the search button opens",
              "Search panel, keyboard up, results as you type")]
    pad, head = 40, 140
    sheet = Image.new("RGB", ((W * len(shots) + pad * (len(shots) + 1)) * K, (H + head + pad) * K), (250, 250, 250))
    d = ImageDraw.Draw(sheet)
    T(d, pad, 28, "Floating dock: two ways (Collections tab)", 26, (30, 30, 30), "SemiBold")
    for i, (img, title, sub) in enumerate(shots):
        x = pad + i * (W + pad)
        T(d, x, 78, title, 18, (30, 30, 30), "SemiBold")
        T(d, x, 104, sub, 14, (90, 90, 90))
        mask = Image.new("L", img.size, 0)
        ImageDraw.Draw(mask).rounded_rectangle([0, 0, img.size[0], img.size[1]], 36 * K, fill=255)
        sheet.paste(img.convert("RGB"), (x * K, head * K), mask)
    sheet.save(os.path.join(HERE, "floating-dock-mockup.png"))


if __name__ == "__main__":
    main()
