# Waypoint

An Android app for keeping track of what you've found in your games. Every collectible sits on the game's
map, and you tick them off as you go. Your progress stays on your phone, works offline and can be backed up to your
Google account. Each game is a **map pack**: its maps (for example day and night), where game coordinates fall on
them, and its lists of things to find. More games come as packs.

![Design](docs/design/waypoint-1.0-mockup.png)

## Games

| Game | Maps | To find |
| --- | --- | --- |
| Grand Theft Auto VI (Leonida) | Day, Night | 5,705 collectibles in 85 collections (cards, flamingos, doubloons, hidden packages, yellow loot boxes, easter eggs, random events, side missions, stunt jumps, races, standout vehicles…), with pictures |
| Grand Theft Auto V (Los Santos and Blaine County) | Satellite, Map | 681 to tick off in 103 collections (letter scraps, spaceship parts, monkey mosaics, under the bridges, story missions, strangers and freaks, random events, activities…), with GTAVMap's icons |
| Grand Theft Auto IV (Liberty City) | Map | 517 to tick off in 42 collections (pigeons, stunt jumps, friends' activities, missions, entertainment…), with pictures |
| GTA IV: The Lost and Damned | Map | 192 to tick off in 27 collections (seagulls, gang wars, bike races, missions…) |
| GTA IV: The Ballad of Gay Tony | Map | 213 to tick off in 29 collections (seagulls, base jumps, drug wars, club management, missions…) |

The episodes are games of their own here, each with its own progress, as each has its own save. The collectibles
are checked against the source sites every day; when they change, the app downloads them by itself (no app update).

## Features

- **Map:** opens where you left it (for each game); zoom and pan (or the zoom buttons), switch between the game's maps, filter by collection or section, search by name, collection, section or kind (Cars) from the dock's search button ("Search Leonida" on the map), and
  search the "On the map" list by collection, section or kind, with chips to show only some sections.
- **Pins:** each collection has its own icon (GTAVIMap's or GTABase's for GTA VI, GTAVMap's for GTA V, GTAIVMap's pins for GTA IV
  and its episodes). Found pins turn grey with a tick, or hide. A tap opens the pin nearest your finger; pins on
  the same spot open a short list to pick from.
- **Checklists:** a pin with several things to do (a contact's missions, a friend's activities, a mission's parts)
  has a tick box for each; the pin counts as found once they're all ticked. Ticks shared between pins (the same
  friend at another diner) follow everywhere, and counts take each one once, as the sites count them.
- **Item sheet:** it leaves the map usable: the map dims behind it, and touching the map brightens it and makes the sheet small (swipe up for bigger, down to close). The open pin grows and the others turn grey; the item's picture, what it is, **Mark found**, and **Next nearby** (the closest one in the same
  collection you haven't found). Long-press a pin to tick it off without opening it. A thing found at several spots
  (a random event, a side mission, a fish) lists its spots as tiles (only that list scrolls, with a scrollbar), nearest first with distance and direction,
  and wide arrows across from **Mark found** hop the map from one spot to the next (its sheet opens down to "At N
  spots"; pull it up for the list); on the
  map they keep their colour with a ring and a number, chips at the edge point to those out of sight, and **Show
  all** fits them all on screen.
- **Games:** pick a game from a list with its logo, map count and how much you've found.
- **Collections:** overall progress per game, a count for every section and a progress bar for every collection, complete ones marked;
  tick or un-tick a whole collection. A collection's page says what it is, and
  GTA VI's standout vehicles open on a tile for every kind (Supercars, Muscle cars, Pickup trucks, Helicopters…) under
  Cars, Motorcycles and bicycles, and Boats and aircraft; a tile opens its type's page with chips to switch kinds,
  and the search button on the floating dock finds things on the page first, then in the whole game; a
  section, collection or kind in the results opens it.
  Items are listed alphabetically. An item opened from a list shows on the map, and Back returns to the list.
- **Settings:** one short page of sections, each with a page of its own, in the same order in all my apps: your account
  (backup, sign out), Look and feel, Map, Your progress, Localization, Updates, About.
- **Localization:** how dates are written (2028-01-31 by default), the same in all my apps on the phone if you like
  (**Same in all my apps**; only harmless choices like this are shared, and no account is needed).
- **Backup:** sign in with Google to back up automatically or by hand, to a folder in your own Google Drive that only
  Waypoint can open (it can't see your other files); a backup from before 1.24.0 moves there by itself once Google allows it (Google asks you once, right after
  you sign in). A backup merges both ways, item by item, so
  phones signed in to the same account stay in step. **Restore…** shows what it will bring back first.
- **Files:** save your progress to a file and import it again, or import GTAVIMap's "Export storage" file.
- **Offline:** maps and pictures you've looked at stay on the phone (up to 512 MB of map, 300 MB of pictures).
- **Celebrations:** confetti and a toast when you finish a collection, a type or a kind.
- **Collectibles updates:** new collectibles from the source sites arrive by themselves once a day, without an app
  update; only what changed is downloaded, and checked before it's used.
- **Vibration:** firm, felt when a sheet comes up and all through an update's download; progress bars tick as they fill and spinners tick while they work; a different pattern for each kind of action (tick, un-tick, finished, tick all, failed, pin, chip),
  so you can feel what happened; it follows your phone's touch feedback setting.
- Light and dark themes, colours from your wallpaper, Material expressive; updates itself from this repo's releases.
- A winter theme, on by itself from December to February: snow falls over the map and the pages and piles up
  on the cards, chips and buttons; it follows the phone's tilt, and slides and tumbles off past 60° (Settings → Look and feel → Winter turns it off or on).

## Privacy

Your progress is kept on your phone. Nothing is sent anywhere unless you sign in to Backup, which keeps a copy in
your own Google Drive, in a folder only Waypoint can open: it asks Google for that folder alone and can't see your other
files, and the copy counts towards your own Google storage. A backup made before 1.24.0 is in your own Firestore space
that only you can read; it stays there until you delete it on the Backup page. The app loads map tiles and pictures from GTAVIMap's server
(GTA VI), pictures from GTABase's server (GTA VI), pictures from GTAIVMap's server (GTA IV) and maps from this repository's releases (GTA IV and V), checks GitHub for updates, for newer collectibles (this repository's `data` branch) and for the list of my other
apps, and sends nothing else.

## Install

Download `waypoint-X.Y.Z.apk` from [Releases](https://github.com/stephenjoy98/waypoint/releases) and open it. Every
push to `main` makes a beta (pre-release); stable releases are made on purpose. The app updates itself from there.

## Build

```sh
git clone --recurse-submodules https://github.com/stephenjoy98/waypoint
cd waypoint
./gradlew assembleDebug testDebugUnitTest
```

Needs JDK 17+ and the Android SDK (compileSdk 36). Backup works only in builds with `app/google-services.json`
(CI writes it from the `GOOGLE_SERVICES_JSON` secret); without it the app builds and Backup says it isn't set up.

**Map packs** are made by `tools/build_packs.py` (see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)): `--items`
writes the bundled `app/src/main/assets/packs/*/pack.json`; the **Map files** workflow (Actions, run by hand) builds
the GTA IV and GTA V map files from gtadb.org's tiles and publishes them as the `maps-1` release.

## Credits

- **Inspired by [GTAVIMap](https://jeanropke.github.io/GTAVIMap/) by jeanropke.** Its GTA VI maps, collectibles, marker
  icons and pictures come from it.
- **[GTAIVMap](https://jeanropke.github.io/GTAIVMap/) and [GTAVMap](https://jeanropke.github.io/GTAVMap/) by
  jeanropke:** the GTA IV, The Lost and Damned, The Ballad of Gay Tony and GTA V collectibles, activities, missions,
  checklists, marker icons and pictures.
- **[GTABase](https://www.gtabase.com/gta-6/map/):** GTA VI's standout vehicles and their vehicle classes, hidden packages, easter
  eggs, the Vice City portal, side missions, random events, gang compounds, fishing spots, car meets, parking garages,
  nightclubs, yellow loot box pictures, their icons and pictures (Waypoint keeps its own maps).
- **[gtadb.org](https://gtadb.org/):** the GTA IV and GTA V map tiles, CC BY 4.0,
  gtadb.org and all contributors.
- Built with [MapLibre Native](https://github.com/maplibre/maplibre-native) and the libraries in
  [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Licence

GPL-3.0-or-later, with an additional permission for linking Google Play services, Firebase and the Google Identity
libraries. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
