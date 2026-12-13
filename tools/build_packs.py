"""Builds Waypoint's map packs: the item lists bundled in the app and the map files published as release assets.

    python3 -I tools/build_packs.py --gtadb PATH [--items] [--tiles OUT_DIR]

--items   writes app/src/main/assets/packs/<pack>/pack.json for every pack:
          - GTA VI: the collectibles of GTAVIMap by jeanropke (used with permission), read from
            https://jeanropke.github.io/GTAVIMap/ (data/datasets.json, data/gtavi/*.json and the English names in
            locales/en.json), plus gtadb.org's landmarks;
          - GTA IV and GTA V: gtadb.org's landmarks.
--tiles   writes gta4-map.pmtiles, gta5-satellite.pmtiles and gta5-map.pmtiles from gtadb.org's map tiles, for the
          "maps-N" release (see CLAUDE.md, "Map packs"). Nothing from them goes into the repo or the APK.

gtadb.org's data, photos and tiles are CC BY 4.0 ("gtadb.org and all contributors") and are read from a checkout
of https://github.com/rolux/gtadb.org (PATH), as gtadb asks, never from the live site:
    git clone --depth 1 --filter=blob:none --sparse https://github.com/rolux/gtadb.org PATH
    git -C PATH sparse-checkout set map/data maps/tiles/4/original maps/tiles/5/satellite maps/tiles/5/radar
"""
import argparse
import json
import os
import re
import sys
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "packs")
GTAVIMAP = "https://jeanropke.github.io/GTAVIMap/"
GTAVIMAP_MEDIA = "https://map-tiles.b-cdn.net/"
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
    "native_kenton_relics": ("diamond", "#BA68C8"),
    "native_book_swaps": ("menu_book", "#AED581"),
    "native_1010_murals": ("palette", "#FF8A65"),
    "native_style_magazines": ("auto_stories", "#F48FB1"),
    "native_tattoo_magazines": ("auto_stories", "#CE93D8"),
    "native_stunt_jumps": ("two_wheeler", "#64B5F6"),
    "native_base_jumps": ("paragliding", "#4FC3F7"),
    "native_knife_flights": ("flight", "#9575CD"),
}
LANDMARK_STYLE = ("location_city", "#90A4AE")

GTADB_CREDIT = {"name": "gtadb.org", "text": "Landmarks and map tiles · CC BY 4.0, gtadb.org and all contributors",
                "url": "https://gtadb.org/"}
GTAVIMAP_CREDIT = {"name": "GTAVIMap by jeanropke", "text": "Maps, collectibles and pictures, used with permission",
                   "url": GTAVIMAP}


def fetch_json(url):
    req = urllib.request.Request(url, headers={"User-Agent": "waypoint-build-packs"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)


def clean(text):
    return re.sub(r"\s+", " ", text or "").strip()


def r1(v):
    return round(float(v), 1)


def landmarks(gtadb, version):
    """gtadb.org's landmarks of one game as one collection: [key, x, y, name, real-world counterpart]."""
    data = json.load(open(os.path.join(gtadb, "map", "data", str(version), "landmarks.json"), encoding="utf-8"))
    items = []
    for lid, e in sorted(data.items(), key=lambda kv: int(kv[0].lstrip("L"))):
        name, real = clean(e[0]), clean(e[3])
        if not name or len(e[1]) != 2:  # not placed on the map yet
            continue
        x, y = e[1]
        items.append([f"gtadb_{lid}", r1(x), r1(y), name, real and f"Real world: {real}", None])
    icon, color = LANDMARK_STYLE
    return {"id": "landmarks", "name": "Places", "collections": [
        {"id": "gtadb_landmarks", "name": "Landmarks", "icon": icon, "color": color, "visible": version != 6,
         "items": items}]}


def gtavimap_sections():
    """GTAVIMap's collectibles, grouped as on the site, with their English names."""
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
                sec["collections"].append({"id": gkey, "name": name, "icon": icon, "color": color, "visible": True,
                                           "items": items})
    order = list(SECTIONS)
    return sorted(sections.values(), key=lambda s: order.index(s["id"]) if s["id"] in order else len(order))


def packs(gtadb):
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
        "sections": gtavimap_sections() + [landmarks(gtadb, 6)],
        "credits": [GTAVIMAP_CREDIT, GTADB_CREDIT],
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
        "sections": [landmarks(gtadb, 5)],
        "credits": [GTADB_CREDIT],
    }
    yield {
        "id": "gta4", "name": "Grand Theft Auto IV", "short": "GTA IV", "region": "Liberty City",
        "projection": GTADB_PROJECTION,
        "layers": [
            {"id": "map", "name": "Map", "url": f"pmtiles://{MAPS_RELEASE}gta4-map.pmtiles",
             "minzoom": 2, "maxzoom": 7, "background": "#000000"},
        ],
        "center": [0, 0], "zoom": 5, "minZoom": 3, "maxZoom": 9,
        "pictureBase": None,
        "sections": [landmarks(gtadb, 4)],
        "credits": [GTADB_CREDIT],
    }


def write_items(gtadb):
    for p in packs(gtadb):
        d = os.path.join(ASSETS, p["id"])
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, "pack.json"), "w", encoding="utf-8") as f:
            json.dump(p, f, ensure_ascii=False, separators=(",", ":"))
        n = sum(len(c["items"]) for s in p["sections"] for c in s["collections"])
        print(f"{p['id']}: {n} items in {sum(len(s['collections']) for s in p['sections'])} collections")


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
    ap.add_argument("--gtadb", required=True, help="checkout of github.com/rolux/gtadb.org")
    ap.add_argument("--items", action="store_true")
    ap.add_argument("--tiles", metavar="OUT_DIR")
    a = ap.parse_args()
    if not a.items and not a.tiles:
        ap.error("nothing to do: pass --items and/or --tiles")
    if a.items:
        write_items(a.gtadb)
    if a.tiles:
        write_tiles(a.gtadb, a.tiles)


if __name__ == "__main__":
    sys.exit(main())
