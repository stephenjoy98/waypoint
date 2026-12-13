# CLAUDE.md — Waypoint

Working notes for Claude. Read this first; it captures decisions and context from earlier sessions so work can
continue after the conversation history is compacted. README.md describes features for users.

## The project

**Waypoint** (name and repo by the user, 2026-12-13): an Android app that tracks collectibles on game maps, with
progress kept on the phone. Built as a **foundation for several games**: each game is a *map pack*. First pack:
Grand Theft Auto VI (Leonida). Same owner and the **same rules as `stephenjoy98/heat-map`, `stephenjoy98/mycopi`
and `stephenjoy98/recipes`**: mockup first (approved before code), before/after pictures, SemVer, beta/stable CI,
wide dialogs, Material Round icons (no emoji), the shared theme, About page and apps list from **app-common**
(git submodule `app-common/`, Gradle module `:common`; change shared things there, never fork them). Copy
structure, CI, docs and the self-updater from recipes/Mycopi.

- Owner **@stephenjoy98** (Canada). Repo **`stephenjoy98/waypoint`**, public, default branch `main`. Licence
  GPL-3.0-or-later + NOTICE section 7 exception (Google Play services, Firebase, Google Identity).
- Planned package `io.github.stephenjoy98.waypoint`, single `app` module, APK `waypoint-X.Y.Z.apk`; add to
  `stephenjoy98/apps`. Toolchain as recipes (Kotlin 2.2.21, AGP 8.13.0, Gradle 8.14.3, compileSdk 36, targetSdk 35,
  minSdk 26, Compose BOM 2025.09.01).
- Commit messages end with the session's Co-Authored-By / Claude-Session trailers. No model names in commits or code.

## Credits and permissions (user, 2026-12-13): must stay in README, NOTICE and About

- **jeanropke (GTAVIMap) gave permission** to use its maps, data and pictures. Credit as: "Inspired by GTAVIMap by
  jeanropke" with a link to https://jeanropke.github.io/GTAVIMap/.
- **Credit gtadb.org** (https://gtadb.org/, "geographic information about Grand Theft Auto").
- **GTABase** (https://www.gtabase.com/gta-6/map/): permission asked, **no reply yet**. Its marker data
  (`/images/gta-6/maps/gtab-map/markers.js`, ~8,700 markers) is deliberately obfuscated: do not decode or use it
  until they agree; ask them for a clean export then.
- Disclaimer everywhere: fan-made, unofficial, not affiliated with Rockstar Games / Take-Two; no "GTA" in the app
  name. No map tiles or pictures committed to the repo or bundled in the APK: loaded at runtime, cached on the phone.

## GTAVIMap source facts (read 2026-12-13)

- Tiles: raster JPEG **PMTiles**, 256 px, z8–17, bounds lon −1.40625..0, lat 0..1.4061.
  Day `https://map-tiles.b-cdn.net/assets/gtavi/day_v3.pmtiles` (309 MB), night `.../night_v3.pmtiles` (285 MB);
  version list in `https://jeanropke.github.io/GTAVIMap/data/tile-versions.json` (`latest`), old versions may be
  removed. CORS open, range requests. Read through MapLibre Native's `pmtiles://` source.
- Data: `data/datasets.json` lists 51 dataset files `data/gtavi/*.json`: arrays of groups
  `{key, group, icon, scale, collectible, collectionSize, mapRegion, markers: [{key, screenshot, x, y, z}]}`.
  Collectible groups: 2,527 markers across 20 files (cards 482, scoop containers 309, aerial stunts 242,
  stunt jumps 130, flamingos 125, doubloons 99 …). Pictures: `https://map-tiles.b-cdn.net/` + `screenshot`.
- Game → map: Web Mercator tile space at base zoom 8 with origin tile (127, 127), left −15872, top 13312, size 24576
  game units per z8 tile: `tx = 127 + (x + 15872) / 24576`, `ty = 127 + (13312 − y) / 24576` (z8 tile units; × 2^(z−8)
  for zoom z), then the usual tile → lon/lat.
- The site saves progress in localStorage, with "Export storage" / "Import storage" (format to check when building
  the import).

## Design status

- `docs/design/waypoint-1.0-mockup.png` (drawn by `docs/design/mock.py`; inputs listed at its top): Map (game
  picker + search bar, filter chips, pins, day/night and layers buttons, progress pill), Collections, Item sheet,
  Game picker ("Add a map pack"), About with credits. **Waiting for the user's approval.** No logo yet (placeholder
  pin icon).

## Planned architecture (to confirm after approval)

- `pack/`: `MapPack` (id, name, map layers with tile URL + projection, datasets), `PackRegistry`; adapters per source
  (`GtaviMapSource` first).
- `progress/`: per pack, per item key set of collected items, JSON in filesDir with atomic writes; export/import; import
  of GTAVIMap's export. Firebase backup optional, as in recipes (only with `GOOGLE_SERVICES_JSON`).
- `ui/`: Map (MapLibre Native Android, PMTiles raster), Collections, item sheet, game picker, Settings, About.
- Cache: tiles and pictures cached on the phone (MapLibre's ambient cache + an OkHttp/Coil disk cache).
