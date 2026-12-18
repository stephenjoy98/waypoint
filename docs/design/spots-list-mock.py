"""Mockup 1.17.0: fixed sheet top with only the spots list scrolling (cards, scrollbar), and arrows beside Mark found
that step through the spots, flying the map there with a slight zoom out and back in."""
import io, sys
import cairosvg
from PIL import Image, ImageDraw, ImageFont, ImageEnhance, ImageFilter

ICONS = "icons/package/round"
S = 2.625
FONT = "/usr/share/fonts/opentype/inter/Inter-%s.otf"
PRIMARY = (61, 90, 152); ON = (27, 27, 31); VAR = (69, 70, 79); SURF = (250, 249, 253); CARD = (236, 236, 243)
OUTLINE = (118, 119, 128); PCONT = (216, 226, 255); ONPC = (0, 26, 66)
def dp(v): return int(v * S)
_fc = {}
def f(size, w="Regular"):
    k = (size, w)
    if k not in _fc: _fc[k] = ImageFont.truetype(FONT % w, int(size * S))
    return _fc[k]
def text(d, x, y, s, size, fill=ON, w="Regular", anchor="la"):
    d.text((dp(x), dp(y)), s, font=f(size, w), fill=fill, anchor=anchor)
def rr(d, x, y, w, h, r, fill=None, outline=None, width=1):
    d.rounded_rectangle([dp(x), dp(y), dp(x + w), dp(y + h)], dp(r), fill=fill, outline=outline, width=dp(width) if outline else 0)
def icon(img, name, x, y, size, colour):
    png = cairosvg.svg2png(bytestring=open(f"{ICONS}/{name}.svg").read().encode(), output_width=dp(size), output_height=dp(size))
    im = Image.open(io.BytesIO(png)).convert("RGBA")
    solid = Image.new("RGBA", im.size, colour + (255,)); solid.putalpha(im.split()[3])
    img.alpha_composite(solid, (dp(x), dp(y)))

BLIP = Image.open("/home/user/waypoint/app/src/main/assets/packs/gta6/blips/gtabase_random_events.png").convert("RGBA")
base = Image.open("shotsd3/04b-sheet-small.png").convert("RGBA")
W, H = base.size  # 1080 x 2400 = 411 x 914 dp
WD = W / S

SPOTS = [("Here", "A man fills a bathtub with gasoline at the gas station", "You're looking at it"),
         ("2", "A man is filling his bathtub with gasoline", "2.7 km · west"),
         ("3", "A man fills a bathtub with gasoline in the yard", "3.7 km · west"),
         ("4", "A hillbilly fills a tub with gas in the bed of a truck", "3.9 km · west"),
         ("5", "The clerk tells a man over the loudspeaker", "7.2 km · south"),
         ("6", "A man fills the bed of his pickup with gas", "7.6 km · south")]

def pin(img, cx, cy, size, ring=None):
    b = BLIP.resize((dp(size), dp(size)), Image.LANCZOS)
    img.alpha_composite(b, (int(dp(cx) - b.width / 2), int(dp(cy) - b.height / 2)))
    if ring:
        d = ImageDraw.Draw(img); r = dp(size * 0.7); x, y = dp(cx), dp(cy)
        d.ellipse([x - r, y - r, x + r, y + r], outline=PRIMARY, width=dp(2.5))
        bx, by, br = x + r * 0.707, y - r * 0.707, dp(9.5)
        d.ellipse([bx - br, by - br, bx + br, by + br], fill=PRIMARY)
        d.text((bx, by), ring, font=f(11, "Bold"), fill=(255, 255, 255), anchor="mm")

def phone(map_shift, current, dim, scroll):
    img = Image.new("RGBA", (W, H))
    tex = base.crop((0, dp(150), W, dp(640))).resize((int(W * 1.6), int(dp(490) * 1.6 * 1.5)), Image.LANCZOS)
    ox, oy = 160 + map_shift[0] // 2 * -1, 100 + map_shift[1] // 2 * -1
    img.alpha_composite(tex.crop((ox, oy, ox + W, oy + int(H * 0.72))))
    d = ImageDraw.Draw(img)
    # header cards from the screenshot (top 140 dp)
    img.alpha_composite(base.crop((0, 0, W, dp(140))), (0, 0))
    sheet_top = 330
    pin(img, WD / 2, 210, 30 if current else 24, None if current == 0 else str(current + 1))
    if dim:
        img.alpha_composite(Image.new("RGBA", (W, dp(sheet_top + 30)), (0, 0, 0, 82)))
    d = ImageDraw.Draw(img)
    rr(d, 0, sheet_top, WD, 914 - sheet_top + 40, 28, fill=SURF)
    rr(d, WD / 2 - 16, sheet_top + 14, 32, 4, 2, fill=(196, 198, 208))
    y = sheet_top + 34
    # badge + title
    b = BLIP.resize((dp(40), dp(40)), Image.LANCZOS); img.alpha_composite(b, (dp(16), dp(y)))
    text(d, 68, y - 1, "Gasoline Bath", 22, ON, "Regular")
    text(d, 68, y + 26, "Random events · 1 of 487 found", 14, VAR)
    y += 56
    text(d, 16, y, "A man fills a bathtub with gasoline at the gas station.", 14, ON)
    text(d, 16, y + 20, "It explodes when a car crashes into it.", 14, ON)
    y += 52
    # buttons: Mark found, the arrows (connected), Next nearby
    rr(d, 16, y, 134, 40, 20, fill=PRIMARY)
    icon(img, "check_circle", 32, y + 11, 18, (255, 255, 255)); text(d, 56, y + 20, "Mark found", 14, (255, 255, 255), "Medium", "lm")
    ax = 158; SC = (220, 226, 243)
    # a connected pair (app-common's ConnectedButtonGroup look): outer corners round, inner corners small, 2 dp apart
    rr(d, ax, y, 48, 40, 20, fill=SC); rr(d, ax + 24, y, 24, 40, 6, fill=SC)
    rr(d, ax + 50, y, 48, 40, 20, fill=SC); rr(d, ax + 50, y, 24, 40, 6, fill=SC)
    icon(img, "chevron_left", ax + 12, y + 8, 24, ON if current else (160, 162, 172)); icon(img, "chevron_right", ax + 62, y + 8, 24, ON)
    rr(d, 264, y, 132, 40, 20, outline=OUTLINE)
    icon(img, "navigation", 280, y + 11, 18, PRIMARY); text(d, 304, y + 20, "Next nearby", 14, PRIMARY, "Medium", "lm")
    y += 56
    # the spots header (fixed)
    text(d, 16, y, "At 6 spots", 16, ON, "Medium")
    text(d, 16, y + 22, "Ticking it here ticks them all", 12, VAR)
    icon(img, "zoom_out_map", 318, y + 8, 18, PRIMARY); text(d, 342, y + 17, "Show all", 14, PRIMARY, "Medium", "lm")
    y += 48
    list_top, list_bottom = y, 914 - 24
    # list of cards, clipped, scrolled
    layer = Image.new("RGBA", (W, dp(list_bottom - list_top)), (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    ry = -scroll
    for i, (n, t, sub) in enumerate(SPOTS):
        sel = i == current
        ld.rounded_rectangle([dp(16), dp(ry), dp(WD - 26), dp(ry + 60)], dp(16 if sel else 12), fill=PCONT if sel else CARD)
        cx, cy = dp(40), dp(ry + 30)
        if n == "Here":
            bb = BLIP.resize((dp(26), dp(26)), Image.LANCZOS); layer.alpha_composite(bb, (cx - dp(13), cy - dp(13)))
        else:
            ld.ellipse([cx - dp(12), cy - dp(12), cx + dp(12), cy + dp(12)], fill=PRIMARY)
            ld.text((cx, cy), n, font=f(12, "Bold"), fill=(255, 255, 255), anchor="mm")
        tt = t if len(t) <= 40 else t[:39] + "…"
        ld.text((dp(62), dp(ry + 12)), tt, font=f(14, "Medium" if sel else "Regular"), fill=ONPC if sel else ON)
        ld.text((dp(62), dp(ry + 33)), sub, font=f(12), fill=ONPC if sel else VAR)
        ry += 64
    img.alpha_composite(layer, (0, dp(list_top)))
    d = ImageDraw.Draw(img)
    # fade at the edges where the list scrolls under
    # scrollbar
    total = len(SPOTS) * 64 - 4; view = list_bottom - list_top
    th = view * view / total; ty = list_top + (view - th) * (scroll / (total - view))
    rr(d, WD - 16, list_top, 4, view, 2, fill=(225, 225, 232))
    rr(d, WD - 16, ty, 4, th, 2, fill=(118, 119, 128))
    rr(d, WD / 2 - 54, 914 - 10, 108, 4, 2, fill=(30, 30, 30))
    return img

def label(d, x, y, s, size=40, fill=(30, 30, 30), w="SemiBold"):
    d.text((x, y), s, font=ImageFont.truetype(FONT % w, size), fill=fill)

a = phone((0, 0), 0, True, 0)
b = phone((-160, -260), 2, False, 70)
# zoom sketch: three small frames of the map
def frame(scale, shift):
    m = base.crop((0, dp(160), W, dp(350)))
    if scale != 1:
        w2, h2 = int(m.width * scale), int(m.height * scale)
        m = m.resize((w2, h2), Image.LANCZOS)
        c = Image.new("RGBA", (W, dp(190)), (200, 210, 200, 255)); c.alpha_composite(m, ((W - w2) // 2 + shift, (dp(190) - h2) // 2)); m = c
    return m

pw = 720; ph = int(H * pw / W)
out = Image.new("RGB", (pw * 2 + 820 + 160, ph + 560), (245, 245, 247))
d = ImageDraw.Draw(out)
label(d, 40, 40, "Waypoint 1.17.0 mockup: only the list scrolls; arrows step through the spots", 46)
out.paste(a.resize((pw, ph)).convert("RGB"), (40, 220)); label(d, 40, 150, "Opens: the top stays put, the list scrolls", 34)
out.paste(b.resize((pw, ph)).convert("RGB"), (pw + 80, 220)); label(d, pw + 80, 150, "› pressed twice: at spot 3, its card lit", 34)
# right column: motion and notes
x0 = pw * 2 + 140
label(d, x0, 150, "Moving between spots (about 0.8 s)", 34)
fw = 760; fh = int(dp(190) * fw / W)
for i, (sc, txt) in enumerate([(1.0, "1. Here, at your zoom"), (0.55, "2. Zooms out a little as it moves"), (1.0, "3. Zooms back in on the next spot")]):
    fr = frame(sc, 0 if i == 0 else (-60 if i == 1 else 0)).resize((fw, fh)).convert("RGB")
    yy = 230 + i * (fh + 80)
    out.paste(fr, (x0, yy + 44)); label(d, x0, yy, txt, 28, (60, 60, 70), "Medium")
ny = 230 + 3 * (fh + 80) + 10
notes = ["• The picture, title, description and buttons stay put;",
         "  only the spots list scrolls, inside the sheet.",
         "• Each spot is its own card; the one you're at is lit.",
         "  A scrollbar on the right shows where you are in the list.",
         "• ‹ › beside Mark found go to the previous / next spot,",
         "  in the list's order (nearest first), and wrap around.",
         "  The map flies there: out a little, across, back in.",
         "  The sheet stays on this thing; the list keeps its order.",
         "• Tapping a card goes there the same way.",
         "• Only things found at several spots get the arrows",
         "  and the list; other items look as they do today.",
         "• Small sheet: arrows stay beside Mark found."]
for i, n in enumerate(notes):
    label(d, x0, ny + i * 44, n, 27, (50, 50, 60), "Regular")
out.save("list-arrows-mockup.png")
print(out.size)
