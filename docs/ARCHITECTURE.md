# How Waypoint fits together

A single Android module (`app`), package `io.github.stephenjoy98.waypoint`, in Kotlin with Jetpack Compose and
Material 3, and MapLibre Native for the map. No dependency injection, no navigation library, no database: three tabs
and a small page stack, singletons (`object`s) holding state as `StateFlow`s, and one JSON file of progress.

```
app/src/main/java/io/github/stephenjoy98/waypoint/
├── WaypointApp.kt       Application: starts prefs, progress, sign-in and background jobs
├── pack/                MapPack (games: maps, projection, sections, collections, items), Packs, Pictures
├── progress/            Progress: what's been found, merge, export/import
├── cloud/               Optional backup: FirebaseGate, Account, Backup, DriveProgress, DriveAccess, SyncWorker
├── data/                Prefs (settings, current game, filters, map layer)
├── update/              Self-update from GitHub releases
└── ui/                  MainActivity (tabs + pages), MapScreen, CollectionsScreen, Sheets (item, game picker,
                         filters, search), SettingsScreen, BackupScreen, AboutScreen, UpdatesScreen;
                         Haptics.kt (a vibration pattern for each action; mark()/tickAll() tick with one),
                         Celebration.kt (confetti and toast when a category is finished),
                         SearchAll.kt (search: the page, then the game), FloatingSearch.kt (floating dock, search card)
                         Theme.kt feeds the prefs to app-common's AppTheme
app/src/main/assets/packs/<id>/pack.json   one per game, written by tools/build_packs.py
app/src/main/assets/packs/<id>/logo.png    the game's logo for the game picker, made by tools/make_game_logos.py
                                           from docs/design/game-logos/ (optional: without it, a map tile)

app-common/              Git submodule (https://github.com/stephenjoy98/app-common), Gradle module :common:
                         theme, settings tiles, About parts, apps list, every ic_* icon, shared by all the apps
```

## Map packs

A pack is `assets/packs/<id>/pack.json`:

- `layers`: raster maps as `pmtiles://<https URL>` (MapLibre reads PMTiles archives with HTTP range requests), with
  zoom range and a background colour.
- `projection`: how game coordinates (x east, y north) fall on the web-map world square. `tiles` (GTAVIMap): game
  units placed in zoom-8 tiles from an origin tile; `square` (gtadb.org): a 32768-unit square centred on (0, 0) that
  is the whole world, gtadb zoom z = web zoom z + 2. `Projection.toLngLat` gives MapLibre longitude/latitude.
- `sections` → `collections` (id, name, icon = an app-common `ic_*` name, colour, shown by default, optional `blip` =
  its own marker picture in the pack folder, e.g. GTAVIMap's for GTA VI, drawn instead of icon and colour; optional
  `desc`, shown on its page) → `items`
  `[key, x, y, title, description, picture, checks?, group?]` (`checks` may be null when there is a `group`:
  `["Cars", "Muscle cars"]`, its type and sub-type; `Collection.groups` holds them, and a collection that has them is
  shown by `GroupedCollectionScreen`: tiles per kind, a page per type with its kinds as chips) (picture: a path under the pack's `pictureBase`, or a full `https://` URL, as GTABase's); `anchor: "bottom"` when the blip is a pin whose point is its
  tip (GTAIVMap's). Item keys are unique in a pack. Progress remembers an item's own key, or, when it has `checks`
  (`[[heading or null, [[key, label], …]], …]`: a contact's missions, a friend's activities), the keys of its
  checklist; those can be shared between items (one friend at several diners) and every count takes each key once
  (`Item.keys`, `Collection.keys`, `MapPack.keys`), which gives the sites' own numbers. Keys must never change
  (GTAVIMap's and GTAIVMap's marker keys, GTAVMap's mission keys and gtadb's `L<n>` ids are stable).
- `credits` shown on item sheets; `pictureBase` + an item's picture is its picture URL.

`tools/build_packs.py --items --gtadb <checkout>` rebuilds the five bundled packs (GTA VI, V, IV, The Lost and
Damned, The Ballad of Gay Tony) from the public data of GTAVIMap, GTAVMap and GTAIVMap
(GTAIVMap's game modes become one pack each) and a checkout of gtadb.org's repository (CC BY 4.0; gtadb asks not to fetch from its
live site). `--tiles` repacks gtadb's GTA IV and GTA V tiles into PMTiles; the **Map files** workflow does that in CI
and publishes them as the `maps-1` release that the packs point to. A new game: add a `yield` in `packs()`, an id in
`Packs.IDS`, its icons in app-common, rebuild, and bump the minor version. Collection descriptions are the sites'
own (`base.<id>.desc`) or `DESCRIPTIONS` in the script; standout vehicles' types come from their GTABase pages'
"Vehicle Class", kept in `tools/data/gtabase-vehicle-classes.json` so a rebuild only reads the pages of new ones.

## Progress and backup

`Progress.marks` is `packId → itemKey → time`: positive when ticked off, negative when un-ticked. Keeping un-ticks
lets two copies merge item by item (newer wins), which the backup does both ways: `Backup.backUp()` reads the backup,
merges into the phone, then writes back any game that differs. Where the backup is, is app-common's `DriveBackup`
(`Backup.drive`, told who's signed in by `Account`): `find` before each backup says DRIVE (the person's own Google Drive:
`DriveProgress` over app-common's `DriveFiles`, a file `<packId>.json` per game in the app's hidden folder, duplicates merged into one, `moved` and unknown
names left alone), OLD (Firestore, `users/{uid}/progress/{packId}`, `j` = the marks as JSON, `u` = written at; asked with
`Source.SERVER` so an offline cache never looks like an empty backup) or NOWHERE (somebody new who hasn't allowed Drive: nothing
happens). `Backup.move()` merges Firestore, Drive and the phone, writes every game, reads it all back and compares, with the
backup's lock held all through (`DriveBackup.move(lock = …)`); Firestore is left as it is until "Delete the old backup…" (`deleteOld`, `users/{uid}/progress`
only). `DriveAccess` gets the token from Google Play services' `AuthorizationClient`, for `drive.appdata` and the signed-in
account only (`setAccount`), and shows Google's question from the Backup page, and right after sign-in (`DriveAskAfterSignIn` at the activity's
root, then `Backup.afterAllowed`). A backup still in Firestore moves by itself when Google gives a token without asking. `SyncWorker` runs backups on the chosen
schedule, on opening the app, and soon after a change; a `DriveProblem` (storage full, not allowed, not set up) isn't retried:
the Backup page's card says why. Debug builds have `debug/DrivePreviewActivity` to show the page's Drive states.
Export/import use the same JSON (`{"app":"waypoint","packs":{…}}`); GTAVIMap's export (`storage.collected`, its marker
keys) imports into GTA VI.

## The map

`ui/MapScreen.kt` hosts a MapLibre `MapView` in Compose. The style is built from the pack (every layer as a raster
source, only the chosen one visible); pins are one GeoJSON source and one symbol layer whose `img` property picks a
bitmap per collection (or `done`). Changing filters or progress replaces the GeoJSON. Taps and long-presses query the
pin layer. Tiles go through MapLibre's ambient cache (512 MB), item pictures through `pack/Pictures` (300 MB).
The camera is saved per game (`Prefs.camera`) when it comes to rest and when the map leaves the screen, and restored
when the map is made again (switching tabs disposes it), so it opens where it was left.

Things found at several spots are items sharing one progress key (no checklist); `MapPack.spotsOf(item)` returns them
as `Spot`s, the open one first, then nearest first with distance (game units, about metres) and compass direction.
While such an item is selected, `pinLook` keeps its other spots in colour, a second symbol layer (`spots`) draws a
numbered ring round each (bitmaps `s:<n>`), and `OffScreenSpots` puts a chip at the edge for those outside the clear
part of the map (between the top cards and the sheet, whose top `ItemSheet` reports). "Show all" fits the camera to
every spot and swaps the item sheet for `SpotsPeek`.

## Pages

`ui/MainActivity.kt` shows the Map, Collections and Settings tabs, and keeps a stack of `Page` keys above them
(Collection, Backup, About, Changelog, Features, Updates) in `rememberSaveable`. `open(page)` pushes, back
pops (predictive back). `showOnMap(item)` clears the stack, switches to Map and sets a `Focus` that flies there and
opens the item's sheet. It also remembers where it came from (`returnTo`: the tab and its pages, whose saved state
is kept): Back on the item sheet or on the map goes back there. Changing tab forgets it.

The item sheet is not a dialog (1.16.0): `MapSheet` in `ui/Sheets.kt` is a Surface drawn over the tabs, so the map
under it keeps its touches. MainActivity holds `sheetSmall` (reset when another item opens) and draws a dim layer
with no pointer input under the sheet while it's regular; `MapScreen`'s `onMapTouch` (a camera move started by a
gesture, or a tap on no pin) sets it small. The sheet follows the finger (`draggable` on the sheet, and a
`NestedScrollConnection` on its scrolling column for what the column can't use) and settles on springs: regular →
down = small, small → down = closed, small → up = regular. Its `BackHandler` closes it (or runs `onBack`).

The camera stays over the game's map (1.18.1): `MapPack.extent` is the box round its things plus 15%,
`MapScreen.limitCamera()` keeps the camera's middle inside it, less half the view at the current zoom so the map's edge stops at the
screen's edge (`boundCamera`, `setLatLngBoundsForCameraTarget`, redone as the zoom changes), and lets it zoom
out until all of it fits the view (`MapPack.minZoomFor`), but not past where the pack's tiles stop. It runs when a
pack loads and when the view's size changes.

For a thing at several spots (1.17.0) the sheet's column doesn't scroll: only `SpotTiles`, a LazyColumn of
app-common `tileShape` tiles with a drawn scrollbar, takes the room left under the fixed top. The arrows beside Mark
found and the tiles set MainActivity's `spotIndex` and a `Focus(hop = true, open = false)`; `MapScreen.hop()` zooms
out a little to the midpoint and back in on the spot, between the top cards and the sheet: since 1.18.0 one spring
(`animate`, damping 1) driving `moveCamera` every frame, the zoom dipping by `sin(πt)`, with `hopping` keeping the
camera listeners from saving or counting it as stopped meanwhile. Its sheet opens without the list (`MapSheet`'s
`canGrow`/`grown`: a swipe up from the regular size, or a tap on `SpotsHeader`, shows `SpotTiles`). Once a sheet has
settled, `MapScreen` moves the open pin into the clear part if the sheet or the cards cover it. A collection's list
draws each `ItemRow` as a tile (`tile = index to count`).

`ui/SearchAll.kt`: `MapPack.search(q, here)` matches names, descriptions, checklists, types, kinds and collection
names; `searchResults()` lists the page's matches first, then up to 200 from the rest of the game.
`searchCategories(q)` finds sections, collections, types and kinds by name (two letters or more, best first, at most
6) and `categoryResults()` lists them above the items; `App` opens a section by switching to the Collections tab and
scrolling to it (`CollectionsScreen(jumpTo)`), a collection or type with `Page.Collection(pack, id, type, kind)`
(`GroupedCollectionScreen` starts on that type and kind). `FilterSheet` (Sheets.kt) has its own search over
collection, section and type names, section chips and a switch per section.

`ui/FloatingSearch.kt`: `FloatingDock` (app-common's `AppDock` since 1.19.1, its tabs narrower when they don't fit: the tabs in a floating pill and a round search button, drawn by `App` over
the tabs and collection pages; pages leave `LocalDockInset` free at the bottom so their last rows scroll clear of
it) and `SearchPanel` (search in a floating card at the top over the current screen, keyboard up, results under the
field, the card only as tall as its results). Each page says what it holds with `SearchScopeEffect(name, items, hint)`
(a list in `LocalSearchScopes`, newest last); the card searches the last one first, then the whole game.

The vibrations come from app-common's haptics engine (`io.github.stephenjoy98.common.haptics`): a `Haptic` kind per
kind of action (which one when: app-common's `docs/HAPTICS.md`), each with its own pattern played by multihaptic: the
phone's tuned effects where it has them, short clicks elsewhere, never a buzz. There's no switch: it follows the phone's touch feedback setting. `SettingRow` and the About
parts buzz by themselves; the app wraps its own clicks with `tapped { }` and its switches with `haptic.switch(…)`.
`ui/Haptics.kt` keeps only the progress helpers. Ticking goes through `mark()` (one item) and `tickAll()` (a list), which ask `Celebrations.finished()` whether the
change finished the collection, a type or a kind, and if so buzz `DONE` and show `ui/Celebration.kt`: Konfetti
confetti and a toast in a popup window that ignores touches. Bottom sheets are windows above the app's, so the item
and stack sheets wrap their content in `SheetCelebrations`, which shows it above the sheet while it's open; the
app's own `CelebrationOverlay` (in `MainActivity`) shows it otherwise.

The winter theme is app-common's `winter` package: `WaypointTheme` wraps the app in `ProvideSnow`, which provides
`LocalSnow` from the Winter setting (`Snow`, on by itself December to February; `winterTile()` in Settings → Look and feel).
`MainActivity` draws `Snowfall()` once, over the whole app, so the snow falls in front of everything; it fades while
`MapMotion.moving` (set by the map's camera listeners). `Modifier.snowCap(corner, top = …)` draws a drift on a
card's top edge, a new random shape for each card; app-common's settings tiles, tiled cards and About cards have it
already, and the app adds it to the map's cards, chips (`top = 8.dp`: a chip is drawn in the middle of its 48 dp
touch area) and buttons, the dock and its buttons, the first tile of each list and the Collections and Backup
cards. Lists with a capped card at the top get 6 dp more room above it. The dock had a snow button for testing in 1.18;
1.19.0 removed it, so the Settings row is the only switch.

## Shared code (app-common)

The theme, settings tiles, About parts, the apps list, the dock, the changelog and What's new, the basics (`MaterialIcon`,
`TipIconButton`, `BackButton`, `PageScaffold`, `WideAlertDialog`, `SectionHeader`, `EmptyState`, `SearchField`) and every
icon come from app-common. Its README and CLAUDE.md hold the shared rules. Shared things change only there, through the
"app-common" chat (app-common `docs/ROLLOUT.md`); this app then moves its submodule to the commit it names.

## Versions, CI and updates

`gradle.properties` → `appVersion` (SemVer); versionCode = MAJOR*10000 + MINOR*100 + PATCH; the build fails without a
matching CHANGELOG entry. `.github/workflows/android.yml` builds every push, publishes a beta from `main` (stable on
request), and on work branches (every pull request) runs `tools/emulator-smoke.sh` on an emulator, pushing its
screenshots to the `ci-screenshots` branch; `main` skips it, since its pull request already passed. The script finds
what it taps by text in a UI dump and brings the app back to the front if a step leaves it, so a renamed label costs
one `MISSING` note, not the rest of the run.

`.github/workflows/sources.yml` runs every day (and by hand, with "force" to publish anyway):
`tools/build_packs.py --items` re-reads the source sites, `tools/pack_changes.py --old-dir published/packs` compares
the packs with what's on the `data` branch and refuses a change that looks like a broken source (a collection gone
with more than 5 of its things, a game losing over 5% or a collection over 25% at once; a thing that only moved to another
collection keeps its id and tick, so it isn't lost); after the unit tests it commits the packs and a fresh
`packs/manifest.json` (`tools/data_manifest.py`: schema, data version yyyymmddHHMM, SHA-256 and size of every
pack.json and marker picture) to the `data` branch. main's ruleset doesn't cover that branch, and no app release is
made.

## Collectibles data

`pack/PackData` reads every pack file (`Packs`, `Blips`) from the newest downloaded set under `filesDir/packdata/
<version>/` when it's newer than the bundled `assets/packs/manifest.json` and of the schema this app reads
(`PackData.SCHEMA`), else from the APK. `pack/DataWorker` (WorkManager, daily, and on opening after 12 hours) calls
`PackData.refresh`: it reads the data branch's manifest from raw.githubusercontent.com and `install` downloads the
files whose checksum differs from both the APK's and the set in use, checks each checksum, parses every pack, then
checks that no file is missing (`complete`, also on every start) and renames `<version>.part` into place. Only one
refresh runs at a time (a mutex), since each tidies away every other folder when it's done. `PackData.version` changes, and pages keyed on the pack reload it. Progress
keys are stable across data versions, so ticks carry over. `ui/BackgroundHaptics` plays the download ticks and
REFRESHED (and the update's READY, unless an update bar is on screen: those play app-common's `DownloadHaptics`) while
the app is on screen. Every sheet is app-common's `AppSheet`; the map's own `MapSheet` has `SheetHaptics()`.

## Settings as a tree

The first page is app-common's `SettingsTree`, which decides the order in every app. All of it is in `ui/SettingsScreen.kt`:
`SettingsScreen`: the account (app-common's `SignInRow` or `SignedInRow`; `AccountScreen` and `BackupScreen` are its `AccountPage` and `BackupPage`), Look and
feel (`LookScreen`), Map (`MapSettingsScreen`), Your progress (`ProgressScreen`), Localization (`LocalizationScreen`: app-common's `LocalizationTiles`;
`Localization.init` in `WaypointApp`, `SharedSettingsProvider` in the manifest, `SharedSettings.pull` in `MainActivity.onStart`),
Updates, About. A new setting goes on the
page it belongs to, or a new `section(…)` with its own `Page` in `MainActivity`; never as a tile on the first page.
