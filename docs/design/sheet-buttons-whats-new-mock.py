"""Mockups: (1) item sheet buttons without the gap; (2) a short What's new sheet after an update."""
import io, re
from PIL import Image, ImageDraw, ImageFont
import cairosvg

D = "/tmp/claude-0/s/420563722613/scratchpad/m4"
ICONS = "/tmp/claude-0/s/420563722613/scratchpad/winter/node_modules/@material-design-icons/svg/round"
F = lambda w, s: ImageFont.truetype(f"/usr/share/fonts/opentype/inter/Inter-{w}.otf", s)
BG = (27, 27, 27)
sheet = Image.open(f"{D}/sheet.png").convert("RGB")
W, H = sheet.size
Y0, Y1 = 1888, 1978
R = (Y1 - Y0) // 2 - 1


def icon(name, size, colour):
    svg = open(f"{ICONS}/{name}.svg").read().replace("<svg", f'<svg fill="rgb{colour}"', 1)
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(), output_width=size, output_height=size))).convert("RGBA")


mark_content = sheet.crop((88, Y0 + 8, 318, Y1 - 8))
chev_l = sheet.crop((715, Y0 + 15, 760, Y1 - 15))
chev_r = sheet.crop((872, Y0 + 15, 917, Y1 - 15))
GREY = (71, 71, 71)


def row(im, mark_right, arrows_left):
    d = ImageDraw.Draw(im)
    d.rectangle([0, Y0 - 14, W, Y1 + 4], fill=BG)
    d.rounded_rectangle([36, Y0, mark_right, Y1 - 1], radius=R, fill=(255, 255, 255))
    im.paste(mark_content, ((36 + mark_right - mark_content.width) // 2, Y0 + 8))
    mid = (arrows_left + 971) // 2
    # connected pair: round outside, small inside corners, 6 px gap
    for a, b, outer_left in ((arrows_left, mid - 3, True), (mid + 3, 971, False)):
        if outer_left:
            d.rounded_rectangle([a, Y0, a + 2 * R, Y1 - 1], radius=R, fill=GREY)
            d.rounded_rectangle([a + R, Y0, b, Y1 - 1], radius=12, fill=GREY)
        else:
            d.rounded_rectangle([b - 2 * R, Y0, b, Y1 - 1], radius=R, fill=GREY)
            d.rounded_rectangle([a, Y0, b - R, Y1 - 1], radius=12, fill=GREY)
    im.paste(chev_l, ((arrows_left + mid - 3 - chev_l.width) // 2, Y0 + 15))
    im.paste(chev_r, ((mid + 3 + 971 - chev_r.width) // 2, Y0 + 15))


a = sheet.copy(); row(a, 647, 661)          # A: Mark found fills to the arrows
b = sheet.copy(); row(b, 498, 512)          # B: half and half


def board(panels, title, sub, scale=0.42):
    pw, ph = int(panels[0][0].width * scale), int(panels[0][0].height * scale)
    gap, top = 40, 190
    out = Image.new("RGB", (gap + len(panels) * (pw + gap), top + ph + 40), (24, 26, 32))
    pw = pw
    dd = ImageDraw.Draw(out)
    dd.text((gap, 40), title, font=F("SemiBold", 46), fill=(240, 242, 248))
    dd.text((gap, 105), sub, font=F("Regular", 28), fill=(170, 176, 190))
    for i, (p, label) in enumerate(panels):
        x = gap + i * (pw + gap)
        dd.text((x, top - 50), label, font=F("Medium", 28), fill=(220, 224, 235))
        out.paste(p.resize((pw, ph), Image.LANCZOS), (x, top))
    return out


crop = lambda im: im.crop((0, 1560, W, H))
board([(crop(sheet), "Now (1.18.1)"), (crop(a), "A · Mark found fills the row (recommended)"),
       (crop(b), "B · half and half")],
      "Sheet buttons: no gap", "The ‹ › arrows keep their size on the right; the space goes to Mark found.",
      scale=0.62).save(f"{D}/sheet-buttons-gap-mockup.png")

# ---------- What's new ----------
log = open("/home/user/waypoint/CHANGELOG.md").read()
NEW = """## [1.19.0] - 2026-12-22

### Changed

- Mark found fills the sheet's row up to the ‹ › arrows, with no gap between them.
- What's new after an update is short: the main points of each version, with the full notes a tap away.

### Removed

- The snow button beside search in the dock: Settings → Look → Winter turns the snow on or off.

"""
log = log.replace("## [1.18.1]", NEW + "## [1.18.1]", 1)


def parse(text):
    rel, out = None, []
    for line in text.splitlines():
        m = re.match(r"## \[(\d+\.\d+\.\d+)\](?: - (.*))?", line)
        if m:
            rel = {"v": m[1], "date": m[2], "sec": []}; out.append(rel); continue
        if line.startswith("### ") and rel:
            rel["sec"].append([line[4:], []]); continue
        if line.startswith("- ") and rel and rel["sec"]:
            rel["sec"][-1][1].append(line[2:]); continue
        if line.startswith("  ") and line.strip() and rel and rel["sec"] and rel["sec"][-1][1]:
            rel["sec"][-1][1][-1] += " " + line.strip()
    return out


def short(item, n=200):
    s = re.split(r"(?<=[a-z\)])[.:;] |, so | \(", item)[0].rstrip(".")
    if len(s) > n:
        s = s[:n].rsplit(" ", 1)[0].rstrip(",;") + "…"
    return s


rels = [r for r in parse(log) if r["v"] in ("1.19.0", "1.18.1", "1.18.0")]
SURF = (36, 36, 38); ON = (230, 230, 232); VAR = (190, 190, 196); PRI = (200, 200, 255)


def sheet_frame():
    im = Image.new("RGB", (1008, 2244), (18, 18, 18))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 1008, 2244], fill=(12, 12, 12))
    return im, d


def draw_before():
    im, d = sheet_frame()
    top = 260
    d.rounded_rectangle([0, top, 1008, 2300], radius=60, fill=SURF)
    d.rounded_rectangle([462, top + 30, 546, top + 42], radius=6, fill=(110, 110, 115))
    y = top + 90
    d.text((66, y), "What's new", font=F("Regular", 64), fill=ON); y += 110
    for r in rels:
        d.text((66, y), f"Version {r['v']} · {r['date']}", font=F("Medium", 44), fill=ON); y += 70
        for t, items in r["sec"]:
            d.text((66, y), t, font=F("Medium", 38), fill=PRI); y += 56
            for it in items:
                words = it.split(); line = ""; lines = []
                for w_ in words:
                    if d.textlength(line + " " + w_, font=F("Regular", 38)) > 820: lines.append(line); line = w_
                    else: line = (line + " " + w_).strip()
                lines.append(line)
                d.text((70, y), "•", font=F("Regular", 38), fill=ON)
                for ln in lines:
                    d.text((110, y), ln, font=F("Regular", 38), fill=ON); y += 50
                y += 10
        y += 20
    return im


SEC_ICON = {"Added": "add_circle", "Changed": "autorenew", "Fixed": "build", "Removed": "remove_circle"}


def draw_after():
    im, d = sheet_frame()
    top = 700
    d.rounded_rectangle([0, top, 1008, 2300], radius=60, fill=SURF)
    d.rounded_rectangle([462, top + 30, 546, top + 42], radius=6, fill=(110, 110, 115))
    y = top + 90
    im.paste(icon("celebration", 76, PRI), (66, y + 4), icon("celebration", 76, PRI))
    d.text((170, y - 4), "Updated to 1.19.0", font=F("Regular", 56), fill=ON)
    d.text((170, y + 66), "3 versions since you last looked", font=F("Regular", 36), fill=VAR)
    y += 170
    shown = 0
    for r in rels:
        d.text((66, y), r["v"], font=F("SemiBold", 34), fill=PRI)
        y += 54
        for t, items in r["sec"]:
            for it in items:
                if shown >= 6: break
                ic = icon(SEC_ICON.get(t, "circle"), 44, VAR)
                im.paste(ic, (66, y + 2), ic)
                words = short(it).split(); lines = [""]
                for w_ in words:
                    t2 = (lines[-1] + " " + w_).strip()
                    if d.textlength(t2, font=F("Regular", 38)) > 800: lines.append(w_)
                    else: lines[-1] = t2
                if len(lines) > 2: lines = lines[:2]; lines[1] = lines[1].rstrip(",") + "…"
                for ln in lines:
                    d.text((130, y), ln, font=F("Regular", 38), fill=ON); y += 50
                y += 14; shown += 1
        y += 18
    total = sum(len(i) for r in rels for _, i in r["sec"])
    if total > shown:
        d.text((66, y - 6), f"and {total - shown} more", font=F("Regular", 36), fill=VAR); y += 60
    y += 30
    # buttons: See all notes (outlined) · Got it (filled)
    bw = (1008 - 132 - 24) // 2
    d.rounded_rectangle([66, y, 66 + bw, y + 130], radius=65, outline=(140, 140, 146), width=3)
    tx = "All the notes"; d.text((66 + (bw - d.textlength(tx, font=F("Medium", 40))) / 2, y + 40), tx, font=F("Medium", 40), fill=ON)
    x2 = 66 + bw + 24
    d.rounded_rectangle([x2, y, x2 + bw, y + 130], radius=65, fill=(230, 230, 236))
    tx = "Got it"; d.text((x2 + (bw - d.textlength(tx, font=F("Medium", 40))) / 2, y + 40), tx, font=F("Medium", 40), fill=(24, 24, 28))
    return im


board([(draw_before(), "Now: every note in full"), (draw_after(), "After: one short line each")],
      "What's new after an update, shorter",
      "First phrase of each note, 6 at most, newest first; All the notes shows them in full.",
      scale=0.45).save(f"{D}/whats-new-short-mockup.png")


# ---------- Round 2: each in the middle of its half; arrows a little bigger ----------
def row2(im, arrows_first):
    d = ImageDraw.Draw(im)
    d.rectangle([0, Y0 - 14, W, Y1 + 4], fill=BG)
    left_col, right_col = (36, W // 2 - 6), (W // 2 + 6, W - 36)
    mark_w = 337                 # Mark found as it is now
    btn_w = 176                  # each arrow: 152 px now, ~15% wider
    pair_w = 2 * btn_w + 6
    a_col, m_col = (left_col, right_col) if arrows_first else (right_col, left_col)
    mx = (m_col[0] + m_col[1] - mark_w) // 2
    d.rounded_rectangle([mx, Y0, mx + mark_w, Y1 - 1], radius=R, fill=(255, 255, 255))
    im.paste(mark_content, (mx + (mark_w - mark_content.width) // 2, Y0 + 8))
    ax = (a_col[0] + a_col[1] - pair_w) // 2
    l0, l1, r0, r1 = ax, ax + btn_w, ax + btn_w + 6, ax + pair_w
    d.rounded_rectangle([l0, Y0, l0 + 2 * R, Y1 - 1], radius=R, fill=GREY)
    d.rounded_rectangle([l0 + R, Y0, l1, Y1 - 1], radius=12, fill=GREY)
    d.rounded_rectangle([r1 - 2 * R, Y0, r1, Y1 - 1], radius=R, fill=GREY)
    d.rounded_rectangle([r0, Y0, r1 - R, Y1 - 1], radius=12, fill=GREY)
    im.paste(chev_l, ((l0 + l1 - chev_l.width) // 2, Y0 + 15))
    im.paste(chev_r, ((r0 + r1 - chev_r.width) // 2, Y0 + 15))
    # faint guide: the middle line between the halves
    return im


def guides(im):
    g = im.copy(); d = ImageDraw.Draw(g)
    for y in range(Y0 - 30, Y1 + 30, 14):
        d.line([(W // 2, y), (W // 2, y + 6)], fill=(90, 90, 96), width=2)
    return g


c = guides(row2(sheet.copy(), True))
e = guides(row2(sheet.copy(), False))
board([(crop(sheet), "Now (1.18.1)"), (crop(c), "As asked: arrows left, Mark found right"),
       (crop(e), "Same, Mark found kept on the left")],
      "Sheet buttons: each centred in its half",
      "The ‹ › arrows are ~15% wider; Mark found keeps its size. (Dotted line: the middle, not drawn in the app.)",
      scale=0.62).save(f"{D}/sheet-buttons-centred-mockup.png")
