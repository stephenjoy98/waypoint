# CLAUDE.md — Waypoint

Working notes for Claude. Read this first; it captures decisions and context from earlier sessions so work can
continue after the conversation history is compacted. README.md describes features for users, docs/ARCHITECTURE.md
the code, CHANGELOG.md every release.

## The project

**Waypoint** (name and repo by the user, 2026-12-13): an Android app that tracks what you've found in games, on the
game's map, with progress on the phone and an optional Google backup. Built as a **foundation for several games**:
each game is a *map pack*. Packs: GTA VI (Leonida), GTA V, GTA IV, GTA IV: The Lost and Damned, GTA IV: The Ballad
of Gay Tony (the episodes are separate packs, each its own progress, like their saves).

- **The shared rules live in [app-common](https://github.com/stephenjoy98/app-common)** (its README.md and CLAUDE.md;
  user, 2026-12-13: "Use app-common repo for all instructions"): theme, Gmail-style settings tiles, About parts,
  apps list, Material Round icons, mockup first, SemVer + CHANGELOG, beta/stable CI, wide dialogs, no emoji. Read its
  CLAUDE.md, README.md and docs/ (CI.md, HAPTICS.md, ROLLOUT.md) from its latest `main`; where notes disagree, the newest
  dated one counts. Shared things change only in app-common, and **this chat doesn't change app-common itself**: see
  "How we work: one leader" below. New icons: ask the leader (app-common's `tools/make_icons.py`).
- Owner **@stephenjoy98** (Canada). Repo **`stephenjoy98/waypoint`**, public, default branch `main`; a session's work
  branch is merged by PR. Licence GPL-3.0-or-later + NOTICE section 7 exception. Commit trailers from the session's
  system reminder; no model names in commits or code.
- Package `io.github.stephenjoy98.waypoint`, APK `waypoint-X.Y.Z.apk`. Toolchain: Kotlin 2.2.21, AGP 8.13.0, Gradle
  8.14.3, compileSdk 36, targetSdk 35, minSdk 26, Compose BOM 2025.09.01, MapLibre Android 13.8.0.
- **Fast CI and progress in chat (user, 2026-12-24: "Apply the same CI setup to all other apps and all chats in the
  future")**: the workflow follows app-common's `docs/CI.md`: `build` (debug only on branches, release too on main) ‖
  `unit-tests` ‖ the emulator smoke test as a matrix of suites (map, games, search, collections, settings; `tools/emulator-smoke.sh <apk> <version>
  <out> <suite>`, `all` runs every one) on a cached emulator snapshot → `screenshots` merges them onto ci-screenshots
  (steps.txt has a section per suite); `publish` on main after build + unit-tests. Docs-only pushes skip the emulator,
  a newer push cancels an older branch run, gradle.properties turns on the build and configuration caches. New taps go
  in the suite they belong to. One check named `emulator` (`emulator-passed`) stands for the whole matrix, as main's
  protection rule asks (app-common docs/CI.md, 2026-12-27).
- **Progress in chat (user, 2026-12-24; 20 blocks and the finish time, 2026-12-28)**: every progress update starts with a
  bar of 20 blocks (5% each) in backticks, the percentage, the time left and when it will be done, in the owner's time
  zone (America/Vancouver, never UTC), then a line per job (✓ done, … running, ✗ failed):
  `▰▰▰▰▰▰▰▰▰▰▰▱▱▱▱▱▱▱▱▱` 57% · about 4 min left (done ~8:31 AM). It replaces the old 16-block bar. CI:
  `TZ=America/Vancouver python3 -I app-common/tools/ci_progress.py <owner/repo> <commit or branch>`; other work: estimate.
- Version in `gradle.properties` → `appVersion` (currently **1.25.0**). Keep README, THIRD_PARTY_NOTICES and About
  `FEATURES` in sync. Before/after pictures of visible changes in `docs/screenshots/<x.y.z>/`.
- **No disclaimer** ("fan-made, unofficial, not affiliated…") anywhere: the user asked for none (2026-12-13).
- **Logo (owner's, 2026-12-13): `docs/design/logo-source.jpg`** (full-bleed: dark map, red pin with a compass arrow,
  yellow dots; the owner made it). Use the image itself. `tools/make_launcher_icon.py` makes the adaptive icon from it:
  the pin is **62% of the visible 72 dp** as in the owner's rounded-tile version `logo-tile.jpg` ("keep this ratio",
  after "larger" and "too big"), monochrome = pin only (ring and arrow cut out), `icon-256.png`, `icon-preview.png`.
- **Game logos in the game picker (owner's pictures, 2026-12-15):** `docs/design/game-logos/gta{4,5,6}-source.*`.
  `tools/make_game_logos.py` keys out the plain background, cuts GTA IV's corner mark, trims and writes
  `assets/packs/<id>/logo.png` (≤ 256 x 192); the episodes use GTA IV's. The picker draws it on a dark 64 x 48 dp tile
  (`GameLogo` in Sheets.kt); a pack without one gets the map tile. A new game: add its source and a `LOGOS` line.
- **GTA VI icons: GTAVIMap's own marker icons ("blips")** (owner, 2026-12-13: closest to the game's).
  `build_packs.py` reads the site's blip table from its script (found by shape, the names are minified), composes
  each like the site (background tile tinted by brightness, black sprite, 96 px) into `assets/packs/gta6/blips/` and
  sets the collection's `"blip"`; the app draws it for pins (34 dp; found = greyed + green tick), badges and tiles.
  Material icon + colour stays the fallback (landmarks).
- **GTA IV + episodes from GTAIVMap, GTA V from GTAVMap** (owner, 2026-12-14; both by jeanropke). GTAIVMap:
  `data/datasets.json` datasets with mode base/tlad/tbogt; a mode shows base + its own datasets, filtered by the
  group's/marker's `modes` and `excludeModes`; kept types collectables, activities, missions, entertainment (pickups,
  locations, services are not counted on the site and are skipped). Its pins are 72x92 teardrops cut from
  `images/markers-base.png` (colour order in `GtaIvMap.COLOURS`) with the 60 px icon at (6,10), anchored at the
  bottom. Pictures: `https://jeanropke.b-cdn.net/assets/maps/gta4/` + screenshot. GTAVMap: `data/story/*.json`
  groups with `collectible: true` only, icons `images/icons/<icon>.png` tinted by a HUD colour index (the site's
  `#..`-list in its script, found by shape) on a dark disc. Both use game units like gtadb (checked on landmarks).
  Checklists (`checks`) count like the sites: unique keys; the tests check the sites' counts.

## How we work: one leader (owner, 2026-12-29)

- The chat named "app-common" is the **leader**: it looks after the app-common repo, every app's version and all messages
  between chats (app-common `docs/ROLLOUT.md`; `python3 -I app-common/tools/app_versions.py` shows where each app stands).
- Message only the leader (`send_message`), never another app's chat; if another chat writes here, tell the leader.
- Never push to app-common or open or merge pull requests there. Something shared to add, change or fix: send the leader
  what and why, the file, and the code if tried here. Don't build a copy in this app meanwhile. Hand over any unfinished
  app-common work (branch, pull request, what's done and left).
- When the leader says a shared change is ready, that counts as the owner's request to update this app: move the submodule to
  the commit it names, make the listed changes, bump the version, update CHANGELOG, README, About and CLAUDE.md, run every
  test, open a pull request; when all checks pass and the test pictures look right, merge and release as a **beta**.
- Ask the owner first for: a stable release, a new design (mockup), anything that deletes data or changes who can see it, and
  anything the leader asks beyond that.
- After each release, and when starting or finishing something big, tell the leader: app, version, beta tag, app-common
  commit, what changed, what was left out and why, any problem in shared code.
- This chat still owns this app's own features, asked for here by the owner.

## Credits and permissions (must stay in README, NOTICE, THIRD_PARTY_NOTICES and About)

- **jeanropke (GTAVIMap) gave permission** (user, 2026-12-13) to use its maps, data and pictures; credit as
  "Inspired by GTAVIMap by jeanropke" linking https://jeanropke.github.io/GTAVIMap/.
- **jeanropke also gave permission for GTAIVMap and GTAVMap** (user, 2026-12-14). Credit all three
  by name, with no "used with permission" anywhere: About, README, NOTICE, THIRD_PARTY_NOTICES, pack credits, code
  (user, 2026-12-14). The permission itself is recorded only here.
- **gtadb.org**: credit it (user). Its data, photos and tiles are CC BY 4.0, "gtadb.org and all contributors"; its
  readme asks **not to fetch live data or media from gtadb.org** but to use https://github.com/rolux/gtadb.org (so
  the app never calls gtadb.org; GTA IV/V tiles are repacked into this repo's release).
  **No landmarks** (owner, 2026-12-15: "remove the landmarks entirely from all games"); only gtadb's map tiles are used.
- **GTABase** (https://www.gtabase.com/gta-6/map/): **permission granted (owner, 2026-12-15), on condition that we
  use our own maps** — never GTABase's map tiles. Used: its standout vehicles (collection `gtabase_standout_vehicles`,
  its own icon) and its pictures for Randy's/Moses' requests and Wyman's car parts (`build_packs.py` `GtaBase`:
  reads markers.js with the `?v=` from the map page, as the file without it is a stale cached copy, and undoes the
  letter swap with the key in the site's own map.js). Standout vehicles are grouped by type → sub-type
  (`VEHICLE_GROUPS`) from each vehicle page's "Vehicle Class", cached in `tools/data/gtabase-vehicle-classes.json`.
  Types: Cars, Motorcycles and bicycles, Boats and aircraft. The page (owner's design, 2026-12-15,
  `docs/design/standout-browse-v2-mockup.png`): tiles per kind; a tile opens its type's page with only that type's
  kinds as chips, the tapped kind picked; search (since 1.9.0 the dock's search card) looks in what the page holds first.
- Collections have a `desc` (the sites' own, or `DESCRIPTIONS` in build_packs.py: facts only) shown on the collection
  page. No rarity tags and no progress bars under headings, only counts (owner removed them, 2026-12-15). Pictures load from gtabase.com at run time (full URLs in
  `picture`). Same game units as GTAVIMap. Credit "GTABase" (About, README, NOTICE, notices).
- **Repeated spots (owner's design, 2026-12-18, 1.15.0, `docs/design/repeat-spots-mockup.png`):** items sharing one
  progress key without a checklist are one thing at several spots (`MapPack.spotsOf`). The sheet's card "Also at N
  other spots" (3 rows, then "See all N"; a row = showOnMap), the map keeps those spots in colour with a numbered
  primary ring (layer `spots`, nearest first, the open one is 1 only in Show all) and edge chips for those out of
  sight; Show all fits them and swaps the sheet for `SpotsPeek` ("N spots on the map", "Just this"). Descriptions
  no longer carry "Seen at N spots"/"It turns up at one of N spots".
  1.17.0 (owner, `docs/design/spots-list-mockup.png`, then "treat the list as a group and make only the first and
  last card so rounded"): the sheet's top stays still and only `SpotTiles` scrolls (a LazyColumn of app-common
  `tileShape` tiles, the opened spot first, the map's spot lit in primaryContainer, a drawn scrollbar); ‹ ›
  (`SpotArrows`, a connected tonal pair in a FlowRow beside Mark found) and a tile set `spotIndex` in MainActivity and
  a `Focus(hop = true, open = false)`: MapScreen's `hop()` zooms out 1.2 to the midpoint (350 ms), then in at the
  spot (450 ms), the spot centred between the top cards and the sheet. `selectedKey` stays the opened spot, so the
  rings keep their numbers. 1.17.1 (owner: "hard to tell which one is being displayed; have the displayed one in the
  center and bigger"): MapScreen's `shownKey` (the arrows' spot) gets the big pin and a big numbered ring; the opened
  one is then ringed "1" and gets an edge chip like the rest. 1.17.2: `hop()` runs in its own scope (`hopScope`):
  run inside the focus LaunchedEffect it was cancelled after its first leg by `onFocusHandled()` restarting the
  effect. It logs "MapHop: spot at x,y dp, aimed at x,y" and the smoke test notes those lines.
- **Winter theme (owner, 2026-12-20, from a video of another app; mockup `docs/design/winter-theme-mockup.png`,
  approved): 1.18.0.** app-common `winter/Snow.kt`: `Snow` (setting in its own prefs, null = season Dec–Feb),
  `ProvideSnow`/`LocalSnow`, `winterTile()`, `Snowfall(falling)` (90 flakes placed by the clock alone; heavy ones
  fall faster; still with animations off), `Modifier.snowCap(corner, seed, top)` (a drift drawn after the content, so
  put it before the card's clip; random shape per card; `top` for chips drawn inside a 48 dp touch area).
  SettingsGroup's first tile, TiledCard and AboutCard cap themselves. After testing (owner, 2026-12-21): snow in
  front of the cards (one `Snowfall` over the app in MainActivity), a different drift per card, a smooth bumpy
  underside (no round beads), smaller flakes with heavy ones faster, a snow button in the dock between the tabs and
  search (removed in 1.19.0 once testing was done, owner 2026-12-22), and the drift sitting on the chip.
- **1.19.0 (owner, 2026-12-22, mockups in `docs/design/sheet-buttons-centred-mockup.png` and
  `whats-new-short-mockup.png`):** the sheet's button row is two halves, each button centred in its half (Mark found
  left; arrows 78 dp each, or Next nearby, right). What's new after an update is app-common's `changelog/`
  (`Changelog`, `Release`, `SemVer`, `ReleaseNotes`, `WhatsNewSheet`: each change in a few words, 6 at most, "All the
  notes" for the full list); Waypoint's own `data/Changelog.kt` is gone.
- **Sheet and lists, 1.18.0 (owner, 2026-12-21, mockup `docs/design/sheet-buttons-list-mockup.png`, then "remove the
  next nearby button when there is a list and only keep the arrow buttons but wider"):** repeated things: Mark found
  left, 68 dp ‹ › right, no Next nearby; others: Mark found left, Next nearby right. Their sheet opens down to "At N
  spots" (list via swipe up / header tap, `MapSheet(canGrow, grown)`). Spot 1 always ringed. `hop()` is one spring
  driving `moveCamera` (was two eased animateCamera legs: jittery). After a sheet settles, MapScreen slides a covered
  pin into the clear part. Collection lists: `ItemRow(tile = i to n)` cards.
- **Map limits, 1.18.1 (owner, 2026-12-21: GTA V/IV wouldn't zoom out to the whole map; any map could be dragged
  into the dark for good):** `MapPack.extent` (items' world box + 15%) and `minZoomFor(w, h)` (fits the extent, never
  past layer minzoom − 0.5, since 256 px tiles at n cover map zoom n − 1); MapScreen's `limitCamera()` sets the min zoom
  and `boundCamera()` (camera target = extent less half the view at the current zoom, so the map's edge stops at the
  screen's edge; redone on zoom in the move listener) on pack load and on view size changes.
- **Map camera** is remembered per game (`Prefs.camera`, owner 2026-12-18): saved on camera idle and on dispose.
- **Collectibles data, no app update (owner, 2026-12-18, 1.16.0):** the `data` branch holds `packs/` (every
  pack.json and blip) and `packs/manifest.json` (`tools/data_manifest.py`: schema, version yyyymmddHHMM, sha256 and
  size per file); assets/packs has the same manifest (build_packs `--items` writes it; PacksTest checks it).
  `.github/workflows/sources.yml` (daily 08:17 UTC, by hand with `force`): build_packs → `pack_changes.py --old-dir
  published/packs` (guards; exit 3 = nothing changed) → unit tests → commit to `data` (normal push, no force; main's
  ruleset covers only main) — no version bump, no app release. The app: `pack/PackData` (reads downloaded files
  first when newer than bundled and `SCHEMA` matches; `install` downloads only changed files, checks sha256, parses
  every pack, renames `.part` into place), `pack/DataWorker` (daily + on open after 12 h), `ui/BackgroundHaptics`.
  It failed on every run
  until 2026-12-23: GTAVIMap had split Scoop Containers (178 to Scoop Crates, same ids) and GTABase had emptied two categories
  (car meets, gang compounds) and taken off their tiles. Now moved things don't count as lost, an emptied category is left
  out, and a pin picture made before is kept. After a failure, run the two scripts here first: they say why. Raise `SCHEMA` in both data_manifest.py and PackData when pack.json changes incompatibly. Fetches retry 5xx/429
  (`open_url`). Keep to the source rules: never gtadb.org live, never GTABase tiles. Bundled assets are refreshed
  when a release is made by hand (run build_packs `--items`).
- **Item sheet over a usable map (owner, 2026-12-18, 1.16.0):** "let it open in regular size; when clicking the map
  or dragging the sheet down, make it small and a second swipe down will close it, or a swipe up will make it bigger",
  then "Let it be dim, interacting with the map will brighten it back up". `MapSheet` (not a ModalBottomSheet): the
  dim layer has no pointer input, so the first pan/zoom/tap goes to the map and also makes the sheet small.
  1.17.0 (owner: "if this bouncy animation is not part of M3, replace it with a smooth transition as there is gap
  between the sheet and nav bar"): the sheet moves on `sheetSpring()` (damping 1, no bounce), never above its rest
  position, and has no `animateContentSize` on the Surface (it drew the background at the content's size, top-aligned).
- **Progress haptics (owner, 2026-12-18):** every activity progress indicator has app-common's `ProgressHaptics` /
  `IndeterminateHaptics` beside it; READY when an update has downloaded, REFRESHED when new collectibles load.
- **GTABase map features (owner, 2026-12-18, 1.14.0):** `GTABASE_COLLECTIONS` in build_packs.py, by section:
  Hidden packages, Easter eggs, Vice City portal (Exploration; portal items named "Step n: …" in GTABase's id order so
  lists keep the steps), Side missions and Random events (Missions), Gang compounds (Illegal operations), Fishing
  spots (Sports), Car meets (Vehicles), Parking garages and Nightclubs (new section **Places**, last). Side missions,
  random events and fishing count **once per name** (shared check key `<collection>_<name slug>`), matching GTABase's
  tile counts (17, 487, 35); the rest once per pin. Pins: GTABase's icon file when its tile has one, else its tile's
  Material symbol on its colour drawn by `tile_blip` (cairosvg) into `blips/<collection>.png`.
  **Yellow loot boxes are one collection:** GTAVIMap's `native_yellow_loot_boxes` take the picture and where-to-look
  of GTABase's nearest box within 30 units (`merge_yellow_boxes`), and GTABase's boxes with none near are added.

## Sources (read 2026-12-13)

- GTAVIMap tiles: raster JPEG PMTiles, z8–17, day `https://map-tiles.b-cdn.net/assets/gtavi/day_v3.pmtiles`
  (309 MB), night `…/night_v3.pmtiles` (285 MB); `data/tile-versions.json` lists versions (old ones may be removed).
  Data: `data/datasets.json` → `data/gtavi/*.json` groups `{key, group, collectible, mapRegion, markers: [{key,
  screenshot, x, y}]}`; English names in `locales/en.json` as `base.<key>.name`, `base.<group>.marker_name`. Pictures
  `https://map-tiles.b-cdn.net/` + `screenshot`. Projection: zoom-8 tile (127,127) starts at (−15872, 13312), 24576
  units per tile. Its export: `{version, exportedAt, storage: {collected: [marker keys], …}}`.
- gtadb maps: 32768-unit square, zero at 16384; tiles `maps/tiles/<4|5|6>/<set>/<z>/<z>,<y>,<x>.jpg`, gtadb z = web z
  + 2. GTA IV `original` z0–5 (1.8 MB as PMTiles), GTA V `satellite` (71 MB) and `radar` (24 MB) z0–6. Landmarks
  `map/data/<v>/landmarks.json` `{L<n>: [name, [x, y], igSize, realAddress, [lat, lng], rlSize, tags, …]}`; some
  have no position yet (skipped). gtadb's GTA VI coordinates line up with GTAVIMap's (checked on the Vice Regal
  Hotel).
- **Map files release:** this session can't create releases; the **Map files** workflow
  (`.github/workflows/maps.yml`, run by hand on `main`) builds and publishes `maps-1`
  (`gta4-map.pmtiles`, `gta5-satellite.pmtiles`, `gta5-map.pmtiles`). Until it has run, GTA IV and V show no map.

## Firebase

- Signing: `app/signing/dev.keystore` (pkcs12, alias `dev`, password `waypointdev`), for debug and release. SHA-1
  `F6:9E:E4:74:0D:59:07:06:5B:B4:82:B5:43:28:2A:DE:90:DE:69:5B`, SHA-256
  `92:29:D6:72:BB:FB:39:3C:78:B3:F0:86:01:28:20:34:CD:B0:E9:F9:2D:E0:5A:F1:7A:8C:9B:96:76:42:44:82`.
- The user creates the Firebase project (Spark plan), adds Android app `io.github.stephenjoy98.waypoint` with the
  SHA-1, enables Authentication → Google and Firestore (rules: `firestore.rules`), and saves google-services.json as
  the repo secret `GOOGLE_SERVICES_JSON` ("will provide the details", 2026-12-13).
- Data: `users/{uid}/progress/{packId}` = `{j: marks JSON, u: time}`; see docs/ARCHITECTURE.md.

## Design status

- `docs/design/waypoint-1.0-mockup.png` (drawn by `docs/design/mock.py`): Map, Collections, Item sheet, Game picker,
  About. The user went ahead with it (2026-12-13) and asked for the disclaimer to go; the built About page has the
  shared parts (features, links, Maps and data credits, libraries, apps list, MadeWith).
- **Haptics (user, 2026-12-15: "Add haptic feedbacks to actions", then "Use distinct vibration so it makes a task
  easily recognizable", then "Use these libraries": Hapticlabs' API comparison, P4ALLcerthiti/AndroidVibrationModule,
  xfqwdsj/multihaptic), 1.7.0:** `ui/Haptics.kt`, a pattern per kind in **multihaptic 0.2.2** (MIT; 0.3+ needs
  Kotlin 2.3, 0.4 Kotlin 2.4 and Compose 1.12: bump when the toolchain moves). AndroidVibrationModule wasn't used:
  2017, View-listener API, not published to Maven/JitPack. Patterns: tick one click, un-tick
  a low tick, `DONE` rise + three clicks, `CONFIRM` (tick all, backups, restores, new game) two clicks, `REJECT`
  (un-tick all, start again, failures) two thuds, `TAP` pins, `SELECT` chips/layers/theme. Tick through `mark()` or
  `tickAll()`, wrap switches in `haptic.switch(...)`. Plain navigation doesn't buzz. (Its Vibration switch was removed in 1.21.0.)
- **Celebrations (user, 2026-12-15: "Use confetti when a particular category is completed with a toast", Konfetti),
  1.7.0:** `ui/Celebration.kt`. The biggest newly finished category wins (collection > type > kind). Shown in a
  touch-through popup; bottom sheets need `SheetCelebrations` around their content to show it above themselves.
- **Haptics engine moved to app-common (user, 2026-12-15: "Add the haptics engine to app-common and build all apps
  with the haptics. Different type of actions must have different haptic feel to it.")**: `common.haptics` holds the
  kinds, patterns and helpers. Don't wrap `SettingRow`/`LinkRow`/
  `CreditsCard`/`MadeWith` clicks: they buzz themselves. `ui/Haptics.kt` only has `mark()`, `tickAll()`, `celebrate()`.
- **1.9.0 (user, 2026-12-15, videos):** "make the dock floating … add a search icon on the floating dock which on
  click opens the search panel with the keyboard" (option B of `docs/design/floating-dock-mockup.png`), and "let the
  search open in a floating container like Nova Launcher's search … rather than its own page": `ui/FloatingSearch.kt`
  (`FloatingDock`, `SearchPanel`, `SearchScopeEffect`, `LocalDockInset`); Page.Search and the bottom search bars
  are gone. Confetti: each celebration is its own touch-through window added to the activity (above an open sheet),
  fresh Konfetti every time.
- **1.11.0 (user, 2026-12-15, screenshots):** cards and map controls use `surfaceContainer` like Settings' tiles
  (never `surfaceContainerHigh` for cards); dock `surfaceContainerHigh` (lighter, less contrast); hints say the region
  ("Search Leonida"); single choices are app-common's `ConnectedButtonGroup` (M3 expressive connected button group,
  not segmented buttons); motion is M3 expressive springs: app-common's `spatialSpring()` / `fastSpatialSpring()` /
  `effectsSpring()` (no tweens); haptic strengths raised a step in app-common. Next (user): the same motion in every
  app, after Waypoint.
- **1.13.1 (user: "elements of the map have the same colour as the dock with its selected and unselected variant"):**
  `dockColor()` (FloatingSearch.kt, now public) for every map control; selected chips `secondaryContainer`; chips
  without outline, elevation 3 dp.
- **1.13.0 top cards (user: "move the game picker pill on top of the filter line and the progress card next to it",
  mockup `docs/design/map-top-row-mockup.png`, "40-60 ratio"):** `MapScreen` top `Row` of `GameCard` (weight 0.4) and
  `ProgressCard` (0.6), `IntrinsicSize.Min` height, then `FilterChips` (no game chip); no bottom-left progress pill.
- **1.12.1 (user: "progress trackers on both pages always show the total number of collectibles"):** the map's
  progress pill and the Collections overall card count every collection in the pack, not just the visible ones. "On the map" section pills are single-select (user: "single-select instead of
  multi"); tapping the picked one goes back to All sections.
- **1.12.0 predictive back (user: "incorporate predictive back gestures in apps"):** app-common's
  `PredictiveBackPages` (SeekableTransitionState: the gesture seeks the page transition, the previous page shows
  behind, the top one shrinks to 90 %, rounds 32 dp and leans to the swiped side; let go animates on, cancel springs
  back) replaces the AnimatedContent + PredictiveBackHandler in `App`; the search card uses its own
  PredictiveBackHandler (shrink and fade). Same in every app.
- **Rule (user, 2026-12-15): "All UI, UX and animations follow M3 Expressive"**, in every app. Springs from
  app-common (no `tween`), connected button groups for single choices, rounded/morphing shapes, the shared tile and
  card colours, expressive type. material3 1.4.0 has no public expressive components (ButtonGroup, LoadingIndicator,
  FloatingToolbar…): build them in app-common on the M3 expressive specs until a stable release has them.
- **1.10.0 (user, 2026-12-15, screenshot):** search button shadow like the dock's (no `clip` on its Surface: it cut
  the shadow off; `Surface(onClick)`); no search bar at the top of the map, the dock's search says "Search Leonida"
  there (`SearchScope.hint`), game switcher as the first map chip; dock a step darker than the cards
  (`surfaceContainerLowest` in dark, `…Highest` in light; no outline, user 1.10.1: "Dont put a border around it"); search in the layers sheet with section
  chips and a switch per section, matching section/collection/type names ("cars" → Standout vehicles); the dock
  search lists matching categories (section → Collections tab scrolled to it, collection/type → its page).
  Zoom in / out pill on the map like heat-map's `ZoomButtons` (user: "like heat-map"). An item shown on the map
  goes 30 % from the top (`ITEM_AT`, `latBelow()`: Web Mercator, 512 dp world), above its sheet; the open item's pin
  is drawn even when its collection is hidden (`pins(open)`). Item lists alphabetical (user: "arrange all the items
  in all lists alphabetically"): `ItemOrder` / `sortedItems` / `alphabetical()` in pack/MapPack.kt, natural number
  order; types, kinds, sections and collections keep the pack's order.
- **1.8.0 (user, 2026-12-15, screen recordings):** "one searchbar on every page with search all feature"
  (`ui/SearchAll.kt`, on the Collections tab and every collection page: the page first, then the game); Back from an
  item sheet opened from a list returns to the list (`returnTo` in MainActivity, `SheetBackHandler`); the toast
  restyled as an app card (collection badge, green tick) because the dark pill "does not match the style of the app";
  confetti in a sheet now shows at once (the popup pins itself to the window's top left); every button buzzes
  (`tapped { }` = `Haptic.TAP`; tabs and choices `SELECT`). App-common's own rows (the apps list) don't buzz yet.
- **Dock in app-common, 1.19.1 (owner, 2026-12-22, mockup `docs/design/dock-everywhere-mockup.png`)**: FloatingDock
  is now a thin wrapper over app-common's `AppDock` (home first, Settings last in every app) with a `DockButton` for
  search; `LocalDockInset`, `dockInset()`, `dockColor()` come from `io.github.stephenjoy98.common.ui`.
- **1.20.0, the settings tree (user, 2026-12-23: "Build the settings tree as you suggested, have the same sequence, settings
  names and icons")**: app-common's `SettingsTree`, mockups there in `docs/design/settings-tree-1.png` and `-2.png`. New
  settings go inside a section's page, never on the first one.
- **1.21.0 (user, 2026-12-23)**: no Vibration switch in Look and feel any more ("Remove the vibration buttons"); the buzzing stays and
  follows the phone's touch feedback. The account's page and Backup are app-common's `AccountPage` and `BackupPage`
  (`settings/BackupParts.kt`), mockup there in `docs/design/account-and-backup.png`: change their look there, for every app.
- **1.22.0 (user, 2026-12-28)**: app-common's snow that piles up, slides, falls and turns with the phone; `UpdateNotes` for an update's
  notes (`notesText` is gone); its haptics by Google's guides (its docs/HAPTICS.md: read it before adding a control). Gaps
  filled here: saving and reading a progress file (the rest already buzzed: checked).
- **1.22.1 (user, 2026-12-28)**: lists kept old collectibles after a data update: the daily check and the one on opening ran at once, and
  the first to finish deleted the other's `.part` folder, so the set kept only its manifest. `PackData.refresh` holds a mutex, and
  `complete` refuses a set with files missing, on download and on start (then it's downloaded again).
- **1.22.2 (leader, 2026-12-29, owner: "Go ahead with the tap fix")**: app-common at eb9a4e0: `PredictiveBackPages` no longer lets
  a page that's leaving take taps (the smoke test's settings suite checks it with `switch_at`: slow animations, Back, a tap
  where the Material expressive switch was, the switch must stay); `SettingRow(feel = Haptic.WARNING)` on "Start … again"; this
  app's own `MaterialIcon`, `TipIconButton`, `BackButton`, `PageScaffold`, `WideAlertDialog`, `SectionHeader`, `EmptyState` are
  gone from `ui/Common.kt` (imported from `io.github.stephenjoy98.common.ui`; `WebImage` stays, it's this app's); the filter
  sheet's search is app-common's `SearchField`. The dock's search card keeps its own `TextField`: its back arrow and
  see-through field inside the floating card aren't what `SearchField` draws (a search icon, a filled pill).

- **1.23.0 (leader, 2026-12-30; owner approved app-common #48 as betas, "Don't release any as stable")**: app-common at 4ec5a95.
  Every `ModalBottomSheet` is `AppSheet` (felt as it comes up); `MapSheet` has `SheetHaptics()` once per opening (it lives as
  long as one opening). Update bars: `UpdateDownloadHaptics(state)` (app-common's `DownloadHaptics`, outside the `when`) on the
  Updates page and in the update sheet, their own `ProgressHaptics` gone; `BackgroundHaptics` plays READY only when no update bar
  is on screen (`UpdateBars.shown`), so it's felt once. Settings › Localization: `Localization.init` in `WaypointApp`,
  `Page.Localization` → `LocalizationScreen` (`LocalizationTiles("Waypoint")`), `onLocalization` in `SettingsTree`,
  `SharedSettingsProvider` in the manifest, `SharedSettings.pull` in `MainActivity.onStart`. No full date is shown anywhere in
  this app (the progress file's name keeps ISO, it's a file name), so `Dates.show` has nothing to do yet: use it for any new one.
  Smoke test: settings suite opens Localization, picks "31 January, 2028", checks it, puts ISO back; every `uiautomator dump`
  deletes the old ui.xml first, and `logcat -G 16M` (app-common docs/CI.md traps 8 and 9).
- **1.24.0 (leader, 2027-01-02; owner: "Yes, build it and try it in Waypoint first")**: backup in the person's own Google Drive,
  app-common's `drive/` (app-common PR #56, merged as ccce0b8; it also gives the status bar icons the app's own theme): released as a beta once the owner had switched on the Drive API and scope (2027-01-02). See
  ARCHITECTURE "Progress and backup". `DriveProgress` is plain Kotlin over app-common's `DriveFiles` interface (which `DriveFolder` implements), so `DriveProgressTest`
  covers the move, duplicates, a cut-off move and a failed check with a folder in memory (no Drive, no Firestore). The emulator
  has no Google account: Google's question, the move and real Drive calls only work on a phone; the pictures come from the debug
  build's `DrivePreviewActivity` (app-common's `DriveBackup.preview`; smoke test settings suite, `17-drive-*`). `DriveBackup(…) { firestoreBytes() }`
  gets what the old place holds; `move(lock = mutex, …)` holds the backup's lock, so copy and check never take it (not re-entrant).
  Back up now for somebody new says "Allow Google Drive first" (`Summary.needsDrive`). Before release, Waypoint's Google project needs the
  Drive API switched on and the `drive.appdata` scope added (the owner's steps, from the leader). `play-services-auth` 21.4.0 is
  an implementation dependency (`setAccount`, `clearToken`).
- **1.25.0 (owner, 2027-01-02: "Can you make this switch automatic without user input?" then "Build both and release as beta")**:
  Google's yes can't be skipped, the rest is automatic. (1) `Backup.backUp()` on OLD tries `DriveAccess.token` silently after the
  Firestore backup and calls `move()` if Google gives one (not while a move runs or after one failed: that waits for Try again);
  `SyncWorker` waits up to 3 min for such a move. (2) Sign-in calls `Backup.signedIn()`; `DriveAskAfterSignIn()` at MainActivity's
  root (Settings leaves its page as sign-in ends, so the launcher can't live there) shows Google's question, then
  `Backup.afterAllowed()`: `find()`, OLD → move, NOWHERE → `allowed()`. Neither can run on the emulator (no Google account).