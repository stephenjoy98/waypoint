"""Builds Waypoint's map packs: the item lists bundled in the app and the map files published as release assets.

    python3 -I tools/build_packs.py [--items] [--tiles OUT_DIR --gtadb PATH]

--items   writes app/src/main/assets/packs/<pack>/pack.json for every pack:
          - GTA VI: the collectibles of GTAVIMap by jeanropke, read from
            https://jeanropke.github.io/GTAVIMap/ (data/datasets.json, data/gtavi/*.json and the English names in
            locales/en.json). Each collection keeps GTAVIMap's own marker icon (its
            "blip", the closest to the game's), composed the way the site composes it and written to
            assets/packs/gta6/blips/<icon>.png;
            Plus, from GTABase's GTA VI map (https://www.gtabase.com/gta-6/map/, with GTABase's permission on
            condition that we use our own maps, 2026-12-15): its standout vehicles as a collection of their own,
            and its pictures of the vehicles Randy and Moses ask for and of Wyman's car parts;
          - GTA IV, The Lost and Damned and The Ballad of Gay Tony (one pack each, as GTAIVMap's game modes): the
            collectables, activities, missions and entertainment of GTAIVMap by jeanropke
            (https://jeanropke.github.io/GTAIVMap/), with its checklists (a marker with several things to tick, as
            a contact's missions) and its marker pins;
          - GTA V: the story-mode collectibles, missions, strangers and freaks, random events, activities, secrets
            and properties of GTAVMap by jeanropke (https://jeanropke.github.io/GTAVMap/), with its mission
            checklists and its icons in their HUD colours.
--tiles   writes gta4-map.pmtiles, gta5-satellite.pmtiles and gta5-map.pmtiles from gtadb.org's map tiles, for the
          "maps-N" release (see CLAUDE.md, "Map packs"). Nothing from them goes into the repo or the APK.

No landmarks: the owner asked for collectibles only (2026-12-15).
gtadb.org's map tiles are CC BY 4.0 ("gtadb.org and all contributors") and are read from a checkout
of https://github.com/rolux/gtadb.org (PATH), as gtadb asks, never from the live site:
    git clone --depth 1 --filter=blob:none --sparse https://github.com/rolux/gtadb.org PATH
    git -C PATH sparse-checkout set map/data maps/tiles/4/original maps/tiles/5/satellite maps/tiles/5/radar
"""
import argparse
import html as htmllib
import json
import os
import re
import sys
import urllib.error
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "packs")
GTAVIMAP = "https://jeanropke.github.io/GTAVIMap/"
GTAVIMAP_MEDIA = "https://map-tiles.b-cdn.net/"
GTAIVMAP = "https://jeanropke.github.io/GTAIVMap/"
GTAIVMAP_MEDIA = "https://jeanropke.b-cdn.net/assets/maps/gta4/"
GTAVMAP = "https://jeanropke.github.io/GTAVMap/"
GTABASE = "https://www.gtabase.com"
GTABASE_MAP = GTABASE + "/images/gta-6/maps/gtab-map/"
# The release that holds the map files built with --tiles.
MAPS_RELEASE = "https://github.com/stephenjoy98/waypoint/releases/download/maps-1/"

# gtadb's maps: a 32768 x 32768 square of game units centred on (0, 0); its zoom 0 is 4 x 4 tiles of 256 px, so its
# zoom z is web-map zoom z + 2 and the square is the whole web-map world.
GTADB_PROJECTION = {"type": "square", "zeroX": 16384, "zeroY": 16384, "size": 32768}
# GTAVIMap's maps: game units placed in web-map tiles at zoom 8, the tile (127, 127) starting at (-15872, 13312),
# 24576 game units per tile.
GTAVIMAP_PROJECTION = {"type": "tiles", "zoom": 8, "originX": 127, "originY": 127,
                       "left": -15872, "top": 13312, "size": 24576}

# Sections of GTAVIMap's collectibles, in the order shown, with an icon (Material Round) and colour for each.
SECTIONS = {
    "collectible_cards": ("Collectible cards", "style", "#E57373"),
    "exploration": ("Exploration", "explore", "#F06292"),
    "stunts": ("Stunts", "two_wheeler", "#64B5F6"),
    "sports": ("Sports and activities", "sports_basketball", "#81C784"),
    "racing": ("Races", "flag", "#FFB74D"),
    "vehicles": ("Vehicles", "directions_car", "#4DD0E1"),
    "illegal_operations": ("Illegal operations", "local_police", "#9575CD"),
    "missions": ("Missions", "assignment", "#A1887F"),
    "waink_locations": ("WAINK locations", "photo_camera", "#FFD54F"),
}
# Icons for collections whose own kind is clearer than their section's.
COLLECTION_ICONS = {
    "native_cocaine_flamingos": ("flutter_dash", "#F06292"),
    "native_doubloons": ("paid", "#FFCA28"),
    "native_luxury_watches": ("watch", "#4DD0E1"),
    "native_scoop_containers": ("inventory_2", "#A1887F"),
    "native_scoop_crates": ("inventory_2", "#BCAAA4"),
    "native_kenton_relics": ("diamond", "#BA68C8"),
    "native_book_swaps": ("menu_book", "#AED581"),
    "native_1010_murals": ("palette", "#FF8A65"),
    "native_style_magazines": ("auto_stories", "#F48FB1"),
    "native_tattoo_magazines": ("auto_stories", "#CE93D8"),
    "native_stunt_jumps": ("two_wheeler", "#64B5F6"),
    "native_base_jumps": ("paragliding", "#4FC3F7"),
    "native_knife_flights": ("flight", "#9575CD"),
}

GTADB_CREDIT = {"name": "gtadb.org", "text": "Map tiles · CC BY 4.0, gtadb.org and all contributors",
                "url": "https://gtadb.org/"}
GTABASE_CREDIT = {"name": "GTABase", "text": "Standout vehicles, hidden packages, yellow boxes, easter eggs, random events, side missions and more; vehicle pictures",
                  "url": "https://www.gtabase.com/gta-6/map/"}
GTAVIMAP_CREDIT = {"name": "GTAVIMap by jeanropke", "text": "Maps, collectibles and pictures",
                   "url": GTAVIMAP}


GTAIVMAP_CREDIT = {"name": "GTAIVMap by jeanropke",
                   "text": "Collectables, activities, missions, marker icons and pictures",
                   "url": GTAIVMAP}


GTAVMAP_CREDIT_V = {"name": "GTAVMap by jeanropke", "text": "Collectibles, missions, activities and marker icons",
                    "url": GTAVMAP}


def open_url(req, timeout=60, tries=5):
    """urlopen, trying again (after 5, 10, 20, 40 s) when a site is briefly down or busy (5xx, 429, no answer)."""
    import time
    for attempt in range(tries):
        try:
            return urllib.request.urlopen(req, timeout=timeout)
        except urllib.error.HTTPError as e:
            if attempt == tries - 1 or (e.code < 500 and e.code != 429):
                raise
        except (urllib.error.URLError, TimeoutError, ConnectionError):
            if attempt == tries - 1:
                raise
        time.sleep(5 * 2 ** attempt)


def fetch_json(url):
    req = urllib.request.Request(url, headers={"User-Agent": "waypoint-build-packs"})
    with open_url(req, timeout=60) as r:
        return json.load(r)


def fetch_bytes(url):
    req = urllib.request.Request(url, headers={"User-Agent": "waypoint-build-packs"})
    with open_url(req, timeout=60) as r:
        return r.read()


class Blips:
    """GTAVIMap's marker icons ("blips"), composed as the site composes them.

    The site's script holds a table of icons: a sprite (images/icons/<sprite>.png), maybe a background tile, their
    colours and scales. A sprite or background is tinted by scaling a colour by each pixel's brightness; the
    background is drawn first, then the sprite (black on a background unless the table says otherwise), centred on a
    96 px square. An icon that isn't in the table is its image as it is.
    """

    def __init__(self, out):
        self.out = out
        self.done = {}
        html = fetch_bytes(GTAVIMAP).decode()
        script = re.search(r'src="\.?/?(assets/index-[^"]+\.js)"', html).group(1)
        js = fetch_bytes(GTAVIMAP + script).decode()
        # Found by its shape, not its (minified) names: background scale, foreground colour, the colour names (from
        # "shop"), then the icon table, as an object literal or as JSON.parse(`...`).
        m = re.search(r"\w+=([\d.]+),\w+=`(#[0-9a-fA-F]{6})`,\w+=(\{shop:.*?\}),\w+=(?:JSON\.parse\(`(.*?)`\)|(\{.*?\}\})[,;])", js)
        if not m:
            raise SystemExit("GTAVIMap's blip table wasn't found in " + script)
        def obj(text):
            text = text.replace("`", '"')
            return json.loads(re.sub(r'([{,])([A-Za-z_$][\w$]*):', r'\1"\2":', text))
        self.background_scale = float(m.group(1))
        self.foreground = m.group(2)
        self.colours = obj(m.group(3))
        self.table = json.loads(m.group(4)) if m.group(4) else obj(m.group(5))

    def image(self, name):
        from PIL import Image
        import io
        return Image.open(io.BytesIO(fetch_bytes(f"{GTAVIMAP}images/icons/{name}.png"))).convert("RGBA")

    @staticmethod
    def tint(im, colour):
        if not colour:
            return im
        c = [int(colour[i:i + 2], 16) for i in (1, 3, 5)]
        px = im.load()
        out = im.copy()
        po = out.load()
        for y in range(im.height):
            for x in range(im.width):
                r, g, b, a = px[x, y]
                t = (r + g + b) / 765
                po[x, y] = (round(c[0] * t), round(c[1] * t), round(c[2] * t), a)
        return out

    def draw(self, canvas, im, scale, colour, x=0, y=0):
        from PIL import Image
        size = canvas.width
        w = h = round(size * scale)
        im = self.tint(im, colour).resize((w, h), Image.LANCZOS)
        canvas.alpha_composite(im, (round((size - w) / 2 + x * size / 64), round((size - h) / 2 + y * size / 64)))

    def compose(self, name):
        from PIL import Image
        t = self.table.get(name)
        if not t:
            im = self.image(name)
            return im.resize((96, 96), Image.LANCZOS) if im.size != (96, 96) else im
        canvas = Image.new("RGBA", (96, 96))
        bg = self.image(t["background"]) if t.get("background") else None
        scale = t.get("scale", self.background_scale if bg else 1)
        if bg:
            bc = t.get("backgroundColor")
            self.draw(canvas, bg, t.get("backgroundScale", scale), bc and self.colours.get(bc, bc))
        fc = t.get("foregroundColor", self.foreground if bg else None)
        self.draw(canvas, self.image(t.get("sprite", name)), scale, fc and self.colours.get(fc, fc))
        return canvas

    def path(self, name):
        """The blip's path in the pack (blips/<name>.png), written the first time it's asked for."""
        if name not in self.done:
            os.makedirs(self.out, exist_ok=True)
            self.compose(name).save(os.path.join(self.out, f"{name}.png"), optimize=True)
            self.done[name] = f"blips/{name}.png"
        return self.done[name]


def clean(text):
    return re.sub(r"\s+", " ", text or "").strip()


def r1(v):
    return round(float(v), 1)


# Standout vehicles by type and sub-type, from the "Vehicle Class" on each vehicle's GTABase page (kept in
# tools/data/gtabase-vehicle-classes.json, page slug -> class; only new vehicles are fetched). In this order.
VEHICLE_GROUPS = {
    "Super": ("Cars", "Supercars"), "Sports": ("Cars", "Sports cars"), "Muscle": ("Cars", "Muscle cars"),
    "Coupes": ("Cars", "Coupes"), "Sedans": ("Cars", "Sedans"), "SUVs": ("Cars", "SUVs"),
    "Pickups": ("Cars", "Pickup trucks"), "Off-Road": ("Cars", "Off-road"), "Vans": ("Cars", "Vans"),
    "Utility": ("Cars", "Utility"), "Commercial": ("Cars", "Utility"),
    "Motorcycles": ("Motorcycles and bicycles", "Motorcycles"), "Cycles": ("Motorcycles and bicycles", "Bicycles"),
    "Boats": ("Boats and aircraft", "Boats"),
    "Planes": ("Boats and aircraft", "Planes"), "Helicopters": ("Boats and aircraft", "Helicopters"),
}
VEHICLE_CLASSES = os.path.join(ROOT, "tools", "data", "gtabase-vehicle-classes.json")

# A line or two under a collection's name. GTAVIMap's and GTAVMap's own ("base.<id>.desc") are used when they have
# one; these fill the gaps and replace the ones that only make sense on those sites. Facts only, nothing guessed.
DESCRIPTIONS = {
    "gta6": {
        "native_doubloons": "Gold doubloons hidden around Leonida. Pawn shops buy them.",
        "native_meteorites": "Meteorites scattered across Leonida. Pawn shops buy them.",
        "native_cocaine_flamingos": "Cocaine Flamingos hidden around Leonida.",
        "native_luxury_watches": "Luxury watches to find around Leonida.",
        "native_scoop_crates": "Scoop crates around Leonida.",
        "native_kenton_relics": "Relics for Kenton's collection.",
        "native_world_basketball_hoops": "Basketball hoops around Leonida.",
        "native_world_pool_tables": "Pool tables around Leonida.",
        "randy_vehicles": "Vehicles Randy asks you to bring him.",
        "moses_vehicles": "Vehicles Moses asks you to bring him.",
        "native_base_jumps": "Base jumps around Leonida.",
        "native_stunt_jumps": "Stunt jumps around Leonida: land the jump to complete it.",
        "gtabase_standout_vehicles": "Unique vehicles parked around Leonida, by type. One that turns up at one of "
                                     "several spots counts once: tick it at any of them.",
        "gtabase_hidden_packages": "Hidden packages around Leonida: cash, drugs and other loot to pick up.",
        "native_yellow_loot_boxes": "Yellow boxes with random loot: each player can find something different inside "
                                    "(a card, cash, jewellery...). Pictures and where to look from GTABase.",
        "gtabase_easter_eggs": "Easter eggs, secrets and references hidden around Leonida.",
        "gtabase_vice_city_portal": "The Vice City portal easter egg, step by step: start at the Badger R&D Tower and "
                                    "follow the steps in order.",
        "gtabase_side_missions": "Side missions and strangers. One that turns up at several spots counts once: tick "
                                 "it at any of them.",
        "gtabase_random_events": "Random events around Leonida. The same event can happen at several spots; it "
                                 "counts once: tick it at any of them.",
        "gtabase_gang_compounds": "Gang compounds with armed guards that can be robbed for a big payout.",
        "gtabase_fishing_spots": "Fishing hotspots and the fish caught there, with the lure to use. A fish found at "
                                 "several spots counts once.",
        "gtabase_car_meets": "Car meets around Leonida, mostly at night.",
        "gtabase_parking_garages": "Parking garages around Leonida.",
        "gtabase_nightclubs": "Nightclubs and clubs around Leonida.",
    },
    "gta5": {
        "stunt_jumps": "Perform the jump and land correctly.",
    },
    "gta4": {
        "pigeons": "Pigeons (the \"flying rats\") to shoot around Liberty City.",
        "stunts": "Unique stunt jumps: land the jump to complete it.",
        "base_under_bridges": "Fly a helicopter under each bridge. Optional; not needed for 100%.",
    },
    "gta4-tlad": {"stunts": "Unique stunt jumps: land the jump to complete it.",
                  "seagulls": "Seagulls to shoot around Liberty City."},
    "gta4-tbogt": {"stunts": "Unique stunt jumps: land the jump to complete it.",
                   "seagulls": "Seagulls to shoot around Liberty City."},
}
CARD_SET_DESC = "A set of trading cards to collect around Leonida. Pawn shops buy cards."


def site_desc(text):
    """A site's collection text without what only applies there (importing a save, marking by hand)."""
    text = re.sub(r"\s*(Import your save[^.]*\.|Mark this point manually[^.]*\.)", "", clean(text))
    return text.strip() or None


def describe(pack_id, sections, en=None):
    """Sets each collection's "desc": ours from DESCRIPTIONS, else the site's own (en: its English locale)."""
    ours = DESCRIPTIONS.get(pack_id, {})
    for sec in sections:
        for col in sec["collections"]:
            desc = ours.get(col["id"])
            if not desc and col["id"].startswith("native_cards_"):
                desc = CARD_SET_DESC
            if not desc and en:
                desc = site_desc(en.get(f"base.{col['id']}.desc"))
                if desc and desc.lower().rstrip(".") == col["name"].lower():
                    desc = None
            if desc:
                col["desc"] = desc
            else:
                col.pop("desc", None)
    return sections


def gtavimap_sections():
    """GTAVIMap's collectibles, grouped as on the site, with their English names and marker icons."""
    blips = Blips(os.path.join(ASSETS, "gta6", "blips"))
    en = fetch_json(GTAVIMAP + "locales/en.json")
    datasets = fetch_json(GTAVIMAP + "data/datasets.json")["datasets"]
    sections = {}
    seen = set()
    for ds in datasets:
        groups = fetch_json(GTAVIMAP + ds["path"])
        if not isinstance(groups, list):
            continue
        for g in groups:
            if not g.get("collectible") or g.get("mapRegion", "main") != "main" or not g.get("markers"):
                continue
            gkey, section = g["key"], g.get("group") or "exploration"
            sname, sicon, scolor = SECTIONS.get(section, (clean(en.get(f"base.{section}.name")) or section, "place", "#90A4AE"))
            icon, color = COLLECTION_ICONS.get(gkey, (sicon, scolor))
            name = clean(en.get(f"base.{gkey}.name")) or gkey.replace("native_", "").replace("_", " ").capitalize()
            marker_name = clean(en.get(f"base.{gkey}.marker_name"))
            marker_desc = clean(en.get(f"base.{gkey}.marker_desc"))
            items = []
            for i, m in enumerate(g["markers"], 1):
                key = m["key"]
                if key in seen:
                    key = f"{gkey}:{key}"
                seen.add(key)
                title = clean(en.get(f"base.{m['key']}.name")) or (f"{marker_name} {i}" if marker_name else f"{name} {i}")
                desc = clean(en.get(f"base.{m['key']}.desc")) or marker_desc
                items.append([key, r1(m["x"]), r1(m["y"]), title, desc or None, m.get("screenshot")])
            sec = sections.setdefault(section, {"id": section, "name": sname, "collections": []})
            existing = next((c for c in sec["collections"] if c["id"] == gkey), None)
            if existing:
                existing["items"] += items
            else:
                col = {"id": gkey, "name": name, "icon": icon, "color": color, "visible": True, "items": items}
                if g.get("icon"):
                    col["blip"] = blips.path(g["icon"])
                sec["collections"].append(col)
    order = list(SECTIONS)
    out = sorted(sections.values(), key=lambda s: order.index(s["id"]) if s["id"] in order else len(order))
    return describe("gta6", out, en)


class GtaBase:
    """GTABase's GTA VI map data: markers.js holds the markers as JSON with letters and digits swapped by a fixed key,
    which the site's map.js applies when it loads (the key is found there by shape). Only the markers and their
    pictures are used, never GTABase's map tiles (the condition of GTABase's permission). Markers use game units, the
    same as GTAVIMap's (checked on the flamingos and doubloons both sites have)."""

    PLAIN = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"

    def __init__(self):
        def get(url):
            req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (waypoint-build-packs)"})
            with open_url(req, timeout=60) as r:
                return r.read()
        # The files without the page's ?v= are stale cached copies, so take the links from the map page.
        page = get(GTABASE + "/gta-6/map/").decode("utf-8", "replace")
        self.page = page
        markers_v = re.search(r"gtab-map/markers\.js\?v=(\w+)", page)
        if not markers_v:
            sys.exit("GTABase: the map page has no markers.js link")
        key = re.search(r'"([0-9A-Za-z]{62})"\.charAt\(\w+\)\]\s*=\s*"' + self.PLAIN[:10],
                        get(f"{GTABASE_MAP}map.js?v={markers_v.group(1)}").decode())
        if not key:
            sys.exit("GTABase: the marker key wasn't found in map.js")
        js = get(f"{GTABASE_MAP}markers.js?v={markers_v.group(1)}").decode("utf-8")
        data = json.loads(re.search(r'GTAB_MARKERS_DATA = (".*?");\n', js, re.S).group(1))
        self.markers = json.loads(data.translate(str.maketrans(key.group(1), self.PLAIN)))
        self.get = lambda name: get(GTABASE_MAP + name)

    @staticmethod
    def picture(m):
        """The marker's main picture as a full URL, or None."""
        p = m.get("image")
        return (p if p.startswith("http") else GTABASE + p) if p else None

    def standout_vehicles(self, blips_dir):
        """Standout vehicles: one pin per spot. A vehicle that turns up in one of several spots has one progress key
        for all of them (as GTABase counts it), so ticking it at one spot ticks the others."""
        found = [m for m in self.markers if m.get("category") == "standout-vehicle"]
        spots = {}
        for m in found:
            spots.setdefault(m.get("vid") or m["id"], []).append(m)
        classes = self.vehicle_classes(found)
        order = list(dict.fromkeys(VEHICLE_GROUPS.values()))
        def group(m):
            g = VEHICLE_GROUPS.get(classes.get(self.slug(m)))
            return [g[0]] + ([g[1]] if g[1] else []) if g else ["Other"]
        def rank(m):
            g = VEHICLE_GROUPS.get(classes.get(self.slug(m)))
            return order.index(g) if g else len(order)
        items = []
        for m in sorted(found, key=lambda m: (rank(m), m["name"].lower(), m["id"])):
            desc = clean(m.get("description"))
            if desc and desc.startswith("Set:") and ";" in desc:
                set_name, rest = desc.split(";", 1)
                rest = rest.strip()
                desc = f"{rest}{'' if rest.endswith(('.', '!', '?')) else '.'} {set_name.strip()}."
            item = [m["id"].replace("-", "_"), r1(m["x"]), r1(m["y"]), clean(m["name"]), desc or None, self.picture(m)]
            same = spots[m.get("vid") or m["id"]]
            if len(same) > 1:
                item.append([[None, [[f"standout_vehicle_v{m['vid']}", item[3]]]]])
            else:
                item.append(None)
            item.append(group(m))
            items.append(item)
        os.makedirs(blips_dir, exist_ok=True)
        from io import BytesIO
        from PIL import Image
        icon = Image.open(BytesIO(self.get("icons/game-icon-standout-vehicle.webp"))).convert("RGBA")
        icon.resize((96, 96), Image.LANCZOS).save(os.path.join(blips_dir, "gtabase_standout_vehicle.png"), optimize=True)
        return {"id": "gtabase_standout_vehicles", "name": "Standout vehicles", "icon": "directions_car",
                "color": "#FFD54F", "visible": True, "blip": "blips/gtabase_standout_vehicle.png",
                "desc": DESCRIPTIONS["gta6"]["gtabase_standout_vehicles"], "items": items}

    def tile_blip(self, feature, out):
        """GTABase's own icon for a map feature as a 96 px pin picture in [out]: its icon file when the feature has
        one, or else the Material symbol on its colour that its feature tile shows, drawn the same way."""
        from io import BytesIO
        from PIL import Image
        tile = re.search(r'<a class="gtab-tile" href="/gta-6/map/\?feature=' + re.escape(feature) + r'"(.*?)</a>',
                         self.page, re.S)
        if not tile:
            # GTABase takes tiles off its page now and then (car meets, December 2026) while the pins stay on the map.
            # That is no reason to stop every other update: the pin picture made before is still right.
            if os.path.exists(out):
                print(f"GTABase: no map tile for {feature}; keeping its pin picture")
                return
            sys.exit(f"GTABase: no map tile for {feature}")
        body = tile.group(1)
        img = re.search(r'src="([^"]*game-icon-[^"?]+)', body)
        if img:
            icon = Image.open(BytesIO(self.get(img.group(1).split("gtab-map/", 1)[1]))).convert("RGBA")
            icon.resize((96, 96), Image.LANCZOS).save(out, optimize=True)
            return
        import cairosvg
        colour = re.search(r"background:(#[0-9a-fA-F]{3,8})", body).group(1)
        path = re.search(r'<path d="([^"]+)"', body).group(1)
        # A rounded tile in the feature's colour with the white symbol, like GTABase's tiles and its icon files.
        svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="96" height="96" viewBox="0 0 96 96">'
               f'<rect x="4" y="4" width="88" height="88" rx="22" fill="{colour}" stroke="#1C1C1C" stroke-width="4"/>'
               f'<g transform="translate(18 78) scale(0.0625)"><path d="{path}" fill="#FFFFFF"/></g></svg>')
        Image.open(BytesIO(cairosvg.svg2png(bytestring=svg.encode()))).save(out, optimize=True)

    def collection(self, spec, blips_dir):
        """One of GTABase's map features as a collection (see GTABASE_COLLECTIONS). With "once", every spot of the
        same thing (same name) shares one progress key, as GTABase counts them."""
        cid, category, feature, name, icon, color, once = spec
        found = [m for m in self.markers if m.get("category") == category]
        def same(m):
            return m["name"]
        spots = {}
        for m in found:
            spots.setdefault(same(m), []).append(m)
        def key(m):
            return re.sub(r"[^a-z0-9]+", "_", same(m).lower()).strip("_")
        items = []
        # GTABase's order (the portal's ids follow its steps), then by name for the rest.
        ordered = found if category == "vice-city-portal" else sorted(found, key=lambda m: (m["name"].lower(), m["id"]))
        for step, m in enumerate(ordered, 1):
            desc = clean(" ".join(
                (p.strip() + ("" if p.strip().endswith((".", "!", "?")) else "."))
                for p in clean(m.get("description")).split(";") if p.strip()))
            title = clean(m["name"])
            if category == "vice-city-portal":
                title = f"Step {step}: {title}"  # Lists sort by name (numbers in order), so the steps stay in order.
            item = [m["id"].replace("-", "_"), r1(m["x"]), r1(m["y"]), title, desc or None, self.picture(m)]
            group = spots[same(m)]
            if once and len(group) > 1:
                item.append([[None, [[f"{cid}_{key(m)}", item[3]]]]])
            items.append(item)
        os.makedirs(blips_dir, exist_ok=True)
        blip = f"{cid}.png"
        self.tile_blip(feature, os.path.join(blips_dir, blip))
        return {"id": cid, "name": name, "icon": icon, "color": color, "visible": True, "blip": f"blips/{blip}",
                "desc": DESCRIPTIONS["gta6"][cid], "items": items}

    def merge_yellow_boxes(self, collection, reach=30.0):
        """GTAVIMap's yellow loot boxes and GTABase's are mostly the same boxes (most within a few metres), so they are
        one collection: each of GTAVIMap's boxes takes the picture and the where-to-look of GTABase's nearest box within
        [reach] game units, and GTABase's boxes with none of GTAVIMap's near them are added."""
        found = [m for m in self.markers if m.get("category") == "yellow-loot-box"]
        items = collection["items"]
        best = {}
        extra = []
        for m in found:
            near = min(items, key=lambda it: (it[1] - m["x"]) ** 2 + (it[2] - m["y"]) ** 2, default=None)
            d2 = (near[1] - m["x"]) ** 2 + (near[2] - m["y"]) ** 2 if near else float("inf")
            if d2 > reach * reach:
                extra.append(m)
            elif near[0] not in best or d2 < best[near[0]][0]:
                best[near[0]] = (d2, m)
        for it in items:
            if it[0] in best:
                m = best[it[0]][1]
                it[5] = it[5] or self.picture(m)
                desc = clean(m.get("description"))
                if desc:
                    it[4] = desc
        start = len(items)
        for i, m in enumerate(sorted(extra, key=lambda m: m["id"])):
            items.append([m["id"].replace("-", "_"), r1(m["x"]), r1(m["y"]), f"Yellow Loot Box {start + i + 1}",
                          clean(m.get("description")) or None, self.picture(m)])
        collection["desc"] = DESCRIPTIONS["gta6"]["native_yellow_loot_boxes"]

    @staticmethod
    def slug(m):
        """The vehicle's GTABase page name ("marthas-vamos"), or None when the marker has no page."""
        return (m.get("url") or "").rstrip("/").rsplit("/", 1)[-1] or None

    def vehicle_classes(self, found):
        """Page slug -> "Vehicle Class" for the markers' vehicles: the saved ones, and new ones read from their pages
        (then saved), so a rebuild fetches only vehicles GTABase added."""
        known = json.load(open(VEHICLE_CLASSES)) if os.path.exists(VEHICLE_CLASSES) else {}
        added = False
        for m in found:
            slug = self.slug(m)
            if not slug or slug in known:
                continue
            url = m["url"] if m["url"].startswith("http") else GTABASE + m["url"]
            req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (waypoint-build-packs)"})
            try:
                with open_url(req, timeout=60) as r:
                    page = r.read().decode("utf-8", "replace")
            except OSError as e:
                print(f"GTABase: {url}: {e}", file=sys.stderr)
                continue
            text = re.sub(r"\s*\|[\s|]*", "|", re.sub(r"<[^>]+>", "|", page))
            c = re.search(r"\|Vehicle Class\|([^|]+)\|", text)
            if c:
                known[slug] = htmllib.unescape(c.group(1))
                added = True
        if added:
            os.makedirs(os.path.dirname(VEHICLE_CLASSES), exist_ok=True)
            with open(VEHICLE_CLASSES, "w") as f:
                json.dump(known, f, indent=1, sort_keys=True)
        return known

    def add_pictures(self, collection, category, reach=200.0):
        """Gives the collection's items without a picture the picture of the GTABase marker of [category] with the
        same name (word for word, in any order: "'96 Pegassi Infernus" is "Pegassi '96 Infernus (Randy's request)"),
        or else of the nearest one within [reach] game units."""
        def words(name):
            return frozenset(re.findall(r"[a-z0-9]+", re.sub(r"\(.*?\)", "", name.lower())))
        cands = [m for m in self.markers if m.get("category") == category and m.get("image")]
        by_name = {words(m["name"]): m for m in cands}
        for item in collection["items"]:
            if item[5] or not cands:
                continue
            if words(item[3]) in by_name:
                item[5] = self.picture(by_name[words(item[3])])
                continue
            m = min(cands, key=lambda m: (m["x"] - item[1]) ** 2 + (m["y"] - item[2]) ** 2)
            if (m["x"] - item[1]) ** 2 + (m["y"] - item[2]) ** 2 <= reach ** 2:
                item[5] = self.picture(m)


# GTABase map features added to GTA VI (owner, 2026-12-18), by section:
# (collection id, GTABase category, its map tile's feature name, name, fallback icon, colour, counts once per kind).
# "once": GTABase counts each kind once however many spots it turns up at (random events, side missions, fish).
GTABASE_COLLECTIONS = {
    "exploration": [
        ("gtabase_hidden_packages", "hidden-package", "hidden-packages", "Hidden packages", "inventory_2", "#FFCA28", False),
        ("gtabase_easter_eggs", "easter-egg", "easter-eggs", "Easter eggs", "auto_awesome", "#6C5CE7", False),
        ("gtabase_vice_city_portal", "vice-city-portal", "vice-city-portal", "Vice City portal", "auto_awesome", "#FF3D9A", False),
    ],
    "missions": [
        ("gtabase_side_missions", "side-mission", "side-mission", "Side missions", "assignment", "#EC407A", True),
        ("gtabase_random_events", "random-event", "random-event", "Random events", "groups", "#7C5CFF", True),
    ],
    "illegal_operations": [
        ("gtabase_gang_compounds", "gang-compound", "gang-compound", "Gang compounds", "local_police", "#7C5CFF", False),
    ],
    "sports": [
        ("gtabase_fishing_spots", "fishing", "fishing", "Fishing spots", "sports_basketball", "#B39DDB", True),
    ],
    "vehicles": [
        ("gtabase_car_meets", "car-meet", "car-meet", "Car meets", "directions_car", "#7C5CFF", False),
    ],
    "places": [
        ("gtabase_parking_garages", "parking-garage", "parking-garage", "Parking garages", "place", "#7C5CFF", False),
        ("gtabase_nightclubs", "nightclub", "nightclub", "Nightclubs", "place", "#9FA8DA", False),
    ],
}


def with_gtabase(sections):
    """GTA VI's sections with GTABase's standout vehicles added to Vehicles, and vehicle pictures filled in."""
    gb = GtaBase()
    for sec in sections:
        for col in sec["collections"]:
            if col["id"] in ("randy_vehicles", "moses_vehicles"):
                gb.add_pictures(col, "vehicle-request", reach=400.0)
            elif col["id"] == "native_wyman_cars":
                gb.add_pictures(col, "wyman-car")
            elif col["id"] == "native_yellow_loot_boxes":
                gb.merge_yellow_boxes(col)
        if sec["id"] == "vehicles":
            sec["collections"] = [c for c in sec["collections"] if c["id"] != "gtabase_standout_vehicles"]
            sec["collections"].append(gb.standout_vehicles(os.path.join(ASSETS, "gta6", "blips")))
    if not any(sec["id"] == "places" for sec in sections):
        sections.append({"id": "places", "name": "Places", "collections": []})
    blips = os.path.join(ASSETS, "gta6", "blips")
    for sec in sections:
        specs = GTABASE_COLLECTIONS.get(sec["id"], [])
        ids = {spec[0] for spec in specs}
        sec["collections"] = [c for c in sec["collections"] if c["id"] not in ids]
        # A category GTABase emptied (car meets became random events, December 2026) is left out, not shown with nothing
        # in it. Whether so much may go at once is for tools/pack_changes.py to say.
        sec["collections"] += [c for c in (gb.collection(spec, blips) for spec in specs) if c["items"]]
    return sections


# GTAIVMap: what it counts (and so what Waypoint tracks), in this order.
GTAIV_SECTIONS = [("collectables", "Collectables"), ("activities", "Activities"), ("missions", "Missions"),
                  ("entertainment", "Entertainment")]
GTAIV_MODES = {"base": ("gta4", "Grand Theft Auto IV", "GTA IV"),
               "tlad": ("gta4-tlad", "GTA IV: The Lost and Damned", "TLAD"),
               "tbogt": ("gta4-tbogt", "GTA IV: The Ballad of Gay Tony", "TBoGT")}
# The checklist kinds GTAIVMap ticks; anything else on a marker is information only.
GTAIV_CHECK_KINDS = {"missions", "vehicles", "events"}


class GtaIvMap:
    """GTAIVMap's data, read once, and its marker pins.

    Its datasets each belong to a game mode (base, tlad, tbogt). A mode shows its own datasets and the base ones,
    keeping groups and markers whose "modes" (the group's, else the dataset's) include it and whose "excludeModes"
    don't. A marker with a checklist counts its items (keys shared between markers count once, as a friend's
    "eating" at every diner); a marker without one counts itself. That gives the site's own numbers.

    A pin is the site's: a 72 x 92 teardrop cut from images/markers-base.png (20 colours a row, in the site's colour
    order) with the group's 60 px icon at (6, 10).
    """

    COLOURS = ("red.orange.green.cyan.pink.dark_red.blue.olive.purple.teal.salmon.peach.lime.light_blue.magenta.rose."
               "white.gray.dark_gray.black.yellow.gold.brown.navy.lavender.mint.coral.beige.crimson.burgundy.rust."
               "chocolate.forest_green.emerald.turquoise.indigo.violet.plum.steel_blue.cream").split(".")

    def __init__(self):
        from PIL import Image
        import io
        self.en = fetch_json(GTAIVMAP + "locales/en.json")
        self.datasets = [(d, fetch_json(GTAIVMAP + d["path"])) for d in fetch_json(GTAIVMAP + "data/datasets.json")["datasets"]]
        self.base = Image.open(io.BytesIO(fetch_bytes(GTAIVMAP + "images/markers-base.png"))).convert("RGBA")
        self.icons = {}

    def text(self, key):
        return clean(self.en.get(key)) or None

    def cell(self, colour):
        i = self.COLOURS.index(colour) if colour in self.COLOURS else 0
        per_row = self.base.width // 72
        return self.base.crop(((i % per_row) * 72, (i // per_row) * 92, (i % per_row) * 72 + 72, (i // per_row) * 92 + 92))

    def pin(self, out_dir, icon, colour):
        """Writes the pin for an icon and colour into the pack's blips folder; returns its path in the pack."""
        from PIL import Image
        import io
        name = f"{icon}-{colour}"
        path = os.path.join(out_dir, f"{name}.png")
        if not os.path.exists(path):
            im = self.cell(colour).copy()
            if icon not in self.icons:
                try:
                    self.icons[icon] = Image.open(io.BytesIO(fetch_bytes(f"{GTAIVMAP}images/icons/{icon}.png"))).convert("RGBA")
                except Exception:
                    self.icons[icon] = None  # the site shows the bare pin then too
            if self.icons[icon] is not None:
                im.alpha_composite(self.icons[icon].resize((60, 60), Image.LANCZOS), (6, 10))
            os.makedirs(out_dir, exist_ok=True)
            im.save(path, optimize=True)
        return f"blips/{name}.png"

    def colour_hex(self, colour):
        r, g, b, _ = self.cell(colour).getpixel((36, 28))
        return "#%02X%02X%02X" % (r, g, b)

    def sections(self, mode, pack_id):
        out_dir = os.path.join(ASSETS, pack_id, "blips")
        sections = {t: {"id": t, "name": n, "collections": []} for t, n in GTAIV_SECTIONS}
        seen = set()
        for ds, groups in self.datasets:
            if ds["type"] not in sections or ds["mode"] not in ("base", mode) or not isinstance(groups, list):
                continue
            for g in groups:
                gmodes = g.get("modes") or [ds["mode"]]
                ns = g.get("i18nNamespace") or ds["mode"]
                name = self.text(f"{ns}.{g.get('i18nKey', g['key'])}.name") or g["key"].replace("_", " ").capitalize()
                items = []
                for i, m in enumerate(g.get("markers", []), 1):
                    if mode not in (m.get("modes") or gmodes) or mode in (m.get("excludeModes") or []):
                        continue
                    mns = m.get("i18nNamespace") or ns
                    mkey = m.get("i18nKey", m["key"])
                    title = clean(m.get("title")) or self.text(f"{mns}.{mkey}.name") or f"{name} {i}"
                    desc = self.text(f"{mns}.{mkey}.desc")
                    checks = []
                    for c in m.get("checklist") or []:
                        if c.get("kind") not in GTAIV_CHECK_KINDS or not c.get("items"):
                            continue
                        label = self.text(c["labelKey"]) if c.get("labelKey") else None
                        checks.append([label, [[it["key"], self.text(it["labelKey"]) if it.get("labelKey") else clean(it["label"])]
                                               for it in c["items"]]])
                    key = m["key"] if m["key"] not in seen else f"{g['key']}:{m['key']}"
                    seen.add(key)
                    pic = (m.get("screenshot") or "").lstrip("/") or None
                    item = [key, r1(m["x"]), r1(m["y"]), title, desc, pic]
                    if checks:
                        item.append(checks)
                    items.append(one_check(item))
                if not items:
                    continue
                cols = sections[ds["type"]]["collections"]
                existing = next((c for c in cols if c["id"] == g["key"]), None)
                if existing:
                    existing["items"] += items
                    continue
                colour = g.get("marker_color") or "red"
                icon = g.get("icon") or g["key"]
                cols.append({"id": g["key"], "name": name, "icon": "place", "color": self.colour_hex(colour),
                             "visible": True, "blip": self.pin(out_dir, icon, colour), "anchor": "bottom",
                             "items": items})
        return describe(pack_id, [s for s in sections.values() if s["collections"]])


def one_check(item):
    """An item whose checklist has a single entry and no title of its own takes the entry's label as its title."""
    if len(item) > 6 and not item[3] and sum(len(c[1]) for c in item[6]) == 1:
        item[3] = item[6][0][1][0][1]
    return item


class GtaVMap:
    """GTAVMap's story-mode collectibles, missions and activities.

    Its groups (data/story/*.json) each have a "group" (the sidebar heading), an icon and maybe a HUD colour (an
    index into the site's colour table, found in its script by shape). Only groups marked "collectible" are kept: the
    site counts those. A marker with a checklist (missions with several parts) counts its parts; one without counts
    itself. An icon is images/icons/<icon>.png, tinted as the site tints it (each pixel's brightness times the
    colour), on a dark disc so the white icons read on a light page as well as on the map.
    """

    SECTIONS = ["collectables", "story_missions", "story_strangers", "story_random_events", "story_activities",
                "story_secrets", "story_properties"]

    def __init__(self):
        self.en = fetch_json(GTAVMAP + "locales/en.json")
        html = fetch_bytes(GTAVMAP).decode()
        script = re.search(r'src="\.?/?(assets/index-[^"]+\.js)"', html).group(1)
        js = fetch_bytes(GTAVMAP + script).decode()
        m = re.search(r"\w+=`((?:#[0-9a-fA-F]{6}\.){20,}#[0-9a-fA-F]{6})`\.split\(`\.`\)", js)
        if not m:
            raise SystemExit("GTAVMap's colour table wasn't found in " + script)
        self.hud = m.group(1).split(".")
        self.datasets = [fetch_json(GTAVMAP + d["path"]) for d in fetch_json(GTAVMAP + "data/datasets.json")["datasets"]]
        self.icons = {}

    def text(self, key):
        return clean(self.en.get(key)) or None

    def colour(self, index):
        return self.hud[index] if isinstance(index, int) and 0 <= index < len(self.hud) else None

    def blip(self, out_dir, icon, colour):
        from PIL import Image, ImageDraw
        import io
        name = f"{icon}-{colour[1:].lower()}" if colour else icon
        path = os.path.join(out_dir, f"{name}.png")
        if not os.path.exists(path):
            if icon not in self.icons:
                self.icons[icon] = Image.open(io.BytesIO(fetch_bytes(f"{GTAVMAP}images/icons/{icon}.png"))).convert("RGBA")
            canvas = Image.new("RGBA", (96, 96))
            ImageDraw.Draw(canvas).ellipse((2, 2, 93, 93), fill=(23, 30, 38, 225))
            im = Blips.tint(self.icons[icon], colour).resize((64, 64), Image.LANCZOS)
            canvas.alpha_composite(im, (16, 16))
            os.makedirs(out_dir, exist_ok=True)
            canvas.save(path, optimize=True)
        return f"blips/{name}.png"

    def sections(self, pack_id):
        out_dir = os.path.join(ASSETS, pack_id, "blips")
        sections = {k: {"id": k, "name": self.text(f"base.{k}.name") or k, "collections": []} for k in self.SECTIONS}
        seen = set()
        for groups in self.datasets:
            for g in groups if isinstance(groups, list) else []:
                if not g.get("collectible") or g.get("group") not in sections:
                    continue
                gkey = g.get("i18nKey", g["key"])
                name = self.text(f"base.{gkey}.name") or g["key"].replace("_", " ").capitalize()
                items = []
                for i, m in enumerate(g.get("markers", []), 1):
                    mkey = m.get("i18nKey", m["key"])
                    title = self.text(f"base.{mkey}.name")
                    dkey = m.get("descriptionI18nKey") or g.get("markerDescriptionI18nKey") or mkey
                    desc = self.text(f"base.{dkey}.desc")
                    checks = []
                    for c in m.get("checklist") or []:
                        if c.get("items"):
                            checks.append([None, [[it["key"], self.text(it["labelKey"]) if it.get("labelKey")
                                                   else clean(it.get("label"))] for it in c["items"]]])
                    key = m["key"] if m["key"] not in seen else f"{g['key']}:{m['key']}"
                    seen.add(key)
                    item = [key, r1(m["x"]), r1(m["y"]), title, desc, None]
                    if checks:
                        item.append(checks)
                    item = one_check(item)
                    if not item[3]:
                        item[3] = f"{name} {i}"
                    items.append(item)
                if not items:
                    continue
                colour = self.colour(g.get("color"))
                sections[g["group"]]["collections"].append({
                    "id": g["key"], "name": name, "icon": "place", "color": (colour or "#FEFEFE").upper(),
                    "visible": True, "blip": self.blip(out_dir, g.get("icon") or "districts", colour), "items": items})
        return describe(pack_id, [s for s in sections.values() if s["collections"]], self.en)


def gtaiv_packs():
    iv = GtaIvMap()
    for mode, (pack_id, name, short) in GTAIV_MODES.items():
        yield {
            "id": pack_id, "name": name, "short": short, "region": "Liberty City",
            "projection": GTADB_PROJECTION,
            "layers": [
                {"id": "map", "name": "Map", "url": f"pmtiles://{MAPS_RELEASE}gta4-map.pmtiles",
                 "minzoom": 2, "maxzoom": 7, "background": "#000000"},
            ],
            "center": [0, 0], "zoom": 5, "minZoom": 3, "maxZoom": 9,
            "pictureBase": GTAIVMAP_MEDIA,
            "sections": iv.sections(mode, pack_id),
            "credits": [GTAIVMAP_CREDIT, GTADB_CREDIT],
        }


def packs():
    yield {
        "id": "gta6", "name": "Grand Theft Auto VI", "short": "GTA VI", "region": "Leonida",
        "projection": GTAVIMAP_PROJECTION,
        "layers": [
            {"id": "day", "name": "Day", "url": "pmtiles://https://map-tiles.b-cdn.net/assets/gtavi/day_v3.pmtiles",
             "minzoom": 8, "maxzoom": 17, "background": "#4B97B0"},
            {"id": "night", "name": "Night", "url": "pmtiles://https://map-tiles.b-cdn.net/assets/gtavi/night_v3.pmtiles",
             "minzoom": 8, "maxzoom": 17, "background": "#0E2233"},
        ],
        "center": [-2000, 1500], "zoom": 11.5, "minZoom": 9, "maxZoom": 18.5,
        "pictureBase": GTAVIMAP_MEDIA,
        "sections": with_gtabase(gtavimap_sections()),
        "credits": [GTAVIMAP_CREDIT, GTABASE_CREDIT],
    }
    yield {
        "id": "gta5", "name": "Grand Theft Auto V", "short": "GTA V", "region": "Los Santos and Blaine County",
        "projection": GTADB_PROJECTION,
        "layers": [
            {"id": "satellite", "name": "Satellite", "url": f"pmtiles://{MAPS_RELEASE}gta5-satellite.pmtiles",
             "minzoom": 2, "maxzoom": 8, "background": "#0F3554"},
            {"id": "map", "name": "Map", "url": f"pmtiles://{MAPS_RELEASE}gta5-map.pmtiles",
             "minzoom": 2, "maxzoom": 8, "background": "#2B4B60"},
        ],
        "center": [-200, 1200], "zoom": 4.5, "minZoom": 3, "maxZoom": 10,
        "pictureBase": None,
        "sections": GtaVMap().sections("gta5"),
        "credits": [GTAVMAP_CREDIT_V, GTADB_CREDIT],
    }
    yield from gtaiv_packs()

def write_items():
    for p in packs():
        d = os.path.join(ASSETS, p["id"])
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, "pack.json"), "w", encoding="utf-8") as f:
            json.dump(p, f, ensure_ascii=False, separators=(",", ":"))
        n = sum(len(c["items"]) for s in p["sections"] for c in s["collections"])
        print(f"{p['id']}: {n} items in {sum(len(s['collections']) for s in p['sections'])} collections")
    # What the app compares with the data branch's manifest to download only what changed (tools/data_manifest.py).
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import data_manifest
    m = data_manifest.write(ASSETS)
    print(f"manifest.json: data version {m['version']}")


def write_tiles(gtadb, out):
    from pmtiles.tile import zxy_to_tileid, TileType, Compression
    from pmtiles.writer import Writer

    os.makedirs(out, exist_ok=True)
    for name, version, tileset in (("gta4-map", 4, "original"), ("gta5-satellite", 5, "satellite"),
                                   ("gta5-map", 5, "radar")):
        src = os.path.join(gtadb, "maps", "tiles", str(version), tileset)
        tiles = []
        for zdir in sorted(os.listdir(src), key=int):
            for fn in os.listdir(os.path.join(src, zdir)):
                m = re.fullmatch(r"(\d+),(\d+),(\d+)\.jpg", fn)
                if m:
                    z, y, x = map(int, m.groups())
                    # gtadb's zoom z is web-map zoom z + 2; its rows and columns are the web map's.
                    tiles.append((zxy_to_tileid(z + 2, x, y), os.path.join(src, zdir, fn)))
        tiles.sort()
        path = os.path.join(out, name + ".pmtiles")
        with open(path, "wb") as f:
            w = Writer(f)
            for tid, fp in tiles:
                w.write_tile(tid, open(fp, "rb").read())
            zooms = sorted({int(z) for z in os.listdir(src)})
            w.finalize(
                {"tile_type": TileType.JPEG, "tile_compression": Compression.NONE,
                 "min_zoom": zooms[0] + 2, "max_zoom": zooms[-1] + 2,
                 "min_lon_e7": -1800000000, "min_lat_e7": -850511287, "max_lon_e7": 1800000000,
                 "max_lat_e7": 850511287, "center_zoom": zooms[0] + 3, "center_lon_e7": 0, "center_lat_e7": 0},
                {"attribution": "gtadb.org and all contributors (CC BY 4.0)", "name": name},
            )
        print(f"{name}.pmtiles: {len(tiles)} tiles, {os.path.getsize(path) / 1e6:.1f} MB")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--gtadb", help="checkout of github.com/rolux/gtadb.org (for --tiles)")
    ap.add_argument("--items", action="store_true")
    ap.add_argument("--tiles", metavar="OUT_DIR")
    a = ap.parse_args()
    if not a.items and not a.tiles:
        ap.error("nothing to do: pass --items and/or --tiles")
    if a.items:
        write_items()
    if a.tiles:
        if not a.gtadb:
            ap.error("--tiles needs --gtadb")
        write_tiles(a.gtadb, a.tiles)


if __name__ == "__main__":
    sys.exit(main())
