"""Mockup: item sheet button row (Next nearby right, arrows centred, wraps left on narrow screens) and card tiles in a
collection's list. Drawn over the owner's own screenshots (1008 x 2244)."""
from PIL import Image, ImageDraw, ImageFont

D = "/tmp/claude-0/s/420563722613/scratchpad/m3"
F = lambda w, s: ImageFont.truetype(f"/usr/share/fonts/opentype/inter/Inter-{w}.otf", s)
BG = (27, 27, 27)
sheet = Image.open(f"{D}/sheet.png").convert("RGB")
W = sheet.width
ROW = (1325, 1440)  # the button row band
mark = sheet.crop((36, ROW[0], 346, ROW[1]))
arrows = sheet.crop((361, ROW[0] - 9, 556, ROW[1] - 9))  # lifted 9 px in the app: drawn level here
nxt = sheet.crop((569, ROW[0], 887, ROW[1]))
RIGHT = W - 36


def blank_row(im, y0, y1):
    ImageDraw.Draw(im).rectangle([0, y0, W, y1], fill=BG)


# Wide: Mark found left, Next nearby right, arrows centred between them
wide = sheet.copy()
blank_row(wide, ROW[0] - 12, ROW[1])
wide.paste(mark, (36, ROW[0]))
nx = RIGHT - nxt.width
wide.paste(nxt, (nx, ROW[0]))
wide.paste(arrows, (346 + (nx - 346 - arrows.width) // 2, ROW[0]))

# Narrow: Mark found and the arrows (centred in the room left), Next nearby on the next line, at the left
narrow = Image.new("RGB", sheet.size, BG)
narrow.paste(sheet.crop((0, 0, W, ROW[0] - 12)), (0, 0))
narrow.paste(mark, (36, ROW[0]))
narrow.paste(arrows, (346 + (RIGHT - 346 - arrows.width) // 2, ROW[0]))
line2 = ROW[1] - 12 + 20
narrow.paste(nxt, (36, line2))
shift = line2 + nxt.height - ROW[1]
narrow.paste(sheet.crop((0, ROW[1], W, sheet.height - shift)), (0, ROW[1] + shift))

# Collection list: every row its own card, as a tile group (2 dp gaps, 4 dp inner corners)
lst = Image.open(f"{D}/list.png").convert("RGB")
PAGE = (19, 19, 19)
TILE = (40, 40, 42)
tiles = lst.copy()
d = ImageDraw.Draw(tiles)
first, step, rows = 410, 136, 12
d.rectangle([0, first - step // 2 - 70, W, first + step * rows - step // 2], fill=PAGE)


def recolour(im):
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            c = px[x, y]
            if max(abs(c[0] - PAGE[0]), abs(c[1] - PAGE[1]), abs(c[2] - PAGE[2])) < 10:
                px[x, y] = TILE
    return im


for k in range(-1, rows):
    cy = first + k * step
    top, bot = cy - step // 2 + 2, cy + step // 2 - 2
    d.rounded_rectangle([36, top, RIGHT, bot], radius=10, fill=TILE)
    src_top, src_bot = cy - step // 2 + 4, cy + step // 2 - 4
    left = recolour(lst.crop((30, src_top, 834, src_bot)))
    box = recolour(lst.crop((905, src_top, 968, src_bot)))
    tiles.paste(left, (30 + 36, src_top))
    tiles.paste(box, (905 - 25, src_top))
# the app bar stays on top of the list
tiles.paste(lst.crop((0, 0, W, 288)), (0, 0))
# the dock stays on top too
tiles.paste(lst.crop((0, 1955, W, lst.height)), (0, 1955))


def board(panels, title, sub):
    s = 0.4
    pw, ph = int(W * s), int(sheet.height * s)
    gap, top = 40, 190
    out = Image.new("RGB", (gap + len(panels) * (pw + gap), top + ph + 120), (24, 26, 32))
    dd = ImageDraw.Draw(out)
    dd.text((gap, 40), title, font=F("SemiBold", 46), fill=(240, 242, 248))
    dd.text((gap, 106), sub, font=F("Regular", 26), fill=(170, 178, 192))
    for i, (p, cap) in enumerate(panels):
        x = gap + i * (pw + gap)
        mk = Image.new("L", (pw, ph), 0)
        ImageDraw.Draw(mk).rounded_rectangle([0, 0, pw - 1, ph - 1], 30, fill=255)
        out.paste(p.resize((pw, ph), Image.LANCZOS), (x, top), mk)
        yy = top + ph + 18
        for line in cap:
            dd.text((x, yy), line, font=F("Regular", 24), fill=(200, 206, 218))
            yy += 32
    return out


b = board(
    [(sheet, ["Sheet now: the arrows sit a", "little high; space on the right"]),
     (wide, ["Sheet: Next nearby on the right,", "arrows in the middle, all level"]),
     (narrow, ["Narrow screen or big text:", "Next nearby on the next line, left"]),
     (lst, ["List now: rows on the page"]),
     (tiles, ["List: each row a card, one", "tile group like Collections"])],
    "Waypoint: sheet buttons and list cards",
    "Drawn over your screenshots. The row only wraps when the three don't fit on one line.",
)
b.save(f"{D}/sheet-buttons-list-mockup.png")
print(b.size)
