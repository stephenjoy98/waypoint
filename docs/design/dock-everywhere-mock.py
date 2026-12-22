"""Mockup: app-common's dock in every app. Home always left in the pill, Settings always right; apps choose the
tabs between and any round buttons beside the pill."""
import io
from PIL import Image, ImageDraw, ImageFont
import cairosvg

D = "/tmp/claude-0/s/420563722613/scratchpad/dock"
ICONS = "/tmp/claude-0/s/420563722613/scratchpad/winter/node_modules/@material-design-icons/svg/round"
F = lambda w, s: ImageFont.truetype(f"/usr/share/fonts/opentype/inter/Inter-{w}.otf", s)
DP = 2.625


def icon(name, size, colour):
    svg = open(f"{ICONS}/{name}.svg").read().replace("<svg", f'<svg fill="rgb{colour}"', 1)
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(), output_width=size, output_height=size))).convert("RGBA")


def dp(v): return int(round(v * DP))


def shadow(im, box, radius):
    sh = Image.new("RGBA", im.size, (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle([box[0], box[1] + dp(3), box[2], box[3] + dp(3)], radius=radius, fill=(0, 0, 0, 60))
    from PIL import ImageFilter
    sh = sh.filter(ImageFilter.GaussianBlur(dp(5)))
    im.paste(sh, (0, 0), sh)


def dock(im, tabs, selected, actions, dark):
    """tabs: icon names, first = home, last = settings. actions: icon names of round buttons right of the pill."""
    cont = (43, 43, 46) if dark else (233, 231, 236)
    sel = (74, 68, 88) if dark else (220, 216, 240)
    on_sel = (232, 222, 248) if dark else (29, 25, 43)
    var = (202, 196, 208) if dark else (73, 69, 79)
    H, slot, pad, gap = dp(64), dp(88), dp(8), dp(12)
    pill_w = pad * 2 + slot * len(tabs)
    total = pill_w + len(actions) * (H + gap)
    x0 = (im.width - total) // 2
    y1 = im.height - dp(24) - dp(12)
    y0 = y1 - H
    im2 = im.convert("RGBA")
    shadow(im2, (x0, y0, x0 + pill_w, y1), H // 2)
    for k in range(len(actions)):
        ax = x0 + pill_w + gap + k * (H + gap)
        shadow(im2, (ax, y0, ax + H, y1), H // 2)
    d = ImageDraw.Draw(im2)
    d.rounded_rectangle([x0, y0, x0 + pill_w, y1], radius=H // 2, fill=cont)
    for i, t in enumerate(tabs):
        sx = x0 + pad + i * slot
        if i == selected:
            d.rounded_rectangle([sx + dp(4), y0 + dp(8), sx + slot - dp(4), y1 - dp(8)], radius=dp(24), fill=sel)
        ic = icon(t, dp(26) if i == selected else dp(24), on_sel if i == selected else var)
        im2.paste(ic, (sx + (slot - ic.width) // 2, y0 + (H - ic.height) // 2), ic)
    for k, a in enumerate(actions):
        ax = x0 + pill_w + gap + k * (H + gap)
        d.ellipse([ax, y0, ax + H, y1], fill=cont)
        ic = icon(a, dp(24), var)
        im2.paste(ic, (ax + (H - ic.width) // 2, y0 + (H - ic.height) // 2), ic)
    return im2.convert("RGB"), y0


def cover(im, box, colour=None):
    d = ImageDraw.Draw(im)
    c = colour or im.getpixel((box[0] - 6, box[1] + 4))
    d.rectangle(box, fill=c)


def lift(im, box, dy):
    part = im.crop(box)
    bg = im.getpixel((box[0] - 4, box[1] - 4))
    ImageDraw.Draw(im).rectangle(box, fill=bg)
    im.paste(part, (box[0], box[1] - dy))


panels = []
# Waypoint: as it is (reference)
wp = Image.open(f"{D}/waypoint.png").convert("RGB")
panels.append((wp, "Waypoint (as now)", "Map · Collections · Settings + Search"))

# Mycopi: Contacts | Settings; gear leaves the top bar; Fill in all lifts above the dock
my = Image.open(f"{D}/mycopi.png").convert("RGB")
cover(my, (960, 170, 1050, 255))
lift(my, (660, 2140, 1060, 2300), dp(76))
my, _ = dock(my, ["contacts", "settings"], 0, [], False)
panels.append((my, "Mycopi", "Contacts · Settings"))

# Location Ticker: Map | Timeline | Settings in place of the bottom bar
hm = Image.open(f"{D}/heatmap.png").convert("RGB")
bar_top = 2125
ImageDraw.Draw(hm).rectangle([0, bar_top, 1080, 2400], fill=hm.getpixel((540, 1500)))
hm, _ = dock(hm, ["place", "date_range", "settings"], 0, [], True)
panels.append((hm, "Location Ticker", "Map · Timeline · Settings"))

# Toolkit: Tools | Settings
tk = Image.open(f"{D}/toolkit.png").convert("RGB")
cover(tk, (960, 170, 1050, 255))
ImageDraw.Draw(tk).rectangle([20, 2040, 720, 2340], fill=tk.getpixel((540, 1900)))
tk, _ = dock(tk, ["handyman", "settings"], 0, [], False)
panels.append((tk, "Toolkit", "Tools · Settings"))

# Cookbook Recipes: Recipes | Settings; Add recipe above the dock
rc = Image.open(f"{D}/recipes1.png").convert("RGB")
lift(rc, (630, 2140, 1060, 2300), dp(76))
rc, _ = dock(rc, ["menu_book", "settings"], 0, [], False)
panels.append((rc, "Cookbook Recipes", "Recipes · Settings (was in the menu)"))

# Confetti Lab: Editor | Settings
cf = Image.open(f"{D}/c-06-where-it-starts.png").convert("RGB")
cover(cf, (960, 170, 1050, 255))
cf, _ = dock(cf, ["celebration", "settings"], 0, [], False)
panels.append((cf, "Confetti Lab", "Editor · Settings"))

s = 0.30
pw, ph = int(1080 * s), int(2400 * s)
gap, top = 60, 260
out = Image.new("RGB", (gap + 3 * (pw + gap), top + 2 * (ph + 110)), (24, 26, 32))
d = ImageDraw.Draw(out)
d.text((gap, 34), "One dock in every app (app-common)", font=F("SemiBold", 46), fill=(240, 242, 248))
for k, line in enumerate(["Always the same: home tab on the left, Settings on the right; same pill, springs, haptics, snow.",
                          "Each app decides: tabs in between, round buttons beside it. The top bar's gear goes."]):
    d.text((gap, 100 + k * 36), line, font=F("Regular", 24), fill=(170, 176, 190))
for i, (p, t, sub) in enumerate(panels):
    r, c = divmod(i, 3)
    x = gap + c * (pw + gap); y = top + r * (ph + 110)
    d.text((x, y - 4), t, font=F("SemiBold", 28), fill=(225, 228, 238))
    d.text((x, y + 32), sub, font=F("Regular", 21), fill=(160, 166, 180))
    out.paste(p.resize((pw, ph), Image.LANCZOS), (x, y + 70))
out.save(f"{D}/dock-everywhere-mockup.png")
