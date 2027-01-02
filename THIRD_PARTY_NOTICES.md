# Third-party notices

Waypoint is licensed under GPL-3.0-or-later (see LICENSE and NOTICE). It includes, links or reads the following.

## Code

| Component | Licence | Use |
| --- | --- | --- |
| [app-common](https://github.com/stephenjoy98/app-common) (the owner's shared theme, settings tiles, About parts, apps list and icons; a git submodule) | GPL-3.0-or-later | Shared look of every app by @stephenjoy98 |
| [MapLibre Native for Android](https://github.com/maplibre/maplibre-native) | BSD-2-Clause | Drawing the maps and pins; reading PMTiles map files |
| [multihaptic](https://github.com/xfqwdsj/multihaptic) (LTFan), with its `dsl-utilities` | MIT | Vibration patterns, with fallbacks for every phone |
| [Konfetti](https://github.com/DanielMartinus/Konfetti) (Dion Segijn) | ISC | Confetti when a category is complete |
| AndroidX: Core, Activity, Lifecycle, WorkManager, Credential Manager, Compose (UI, Foundation, Material 3) | Apache-2.0 | App framework, interface, sign-in |
| Kotlin standard library, kotlinx.coroutines | Apache-2.0 | Language runtime |
| [Firebase](https://firebase.google.com) Authentication and Cloud Firestore | Apache-2.0 (SDK), [Firebase Terms](https://firebase.google.com/terms) | Optional backup to your Google account |
| Google Identity Services (`googleid`) | [Google APIs Terms](https://developers.google.com/terms) | Sign in with Google |
| Google Play services Auth (`play-services-auth`) | [Android SDK License](https://developer.android.com/studio/terms) | Permission for the app's own folder in your Google Drive (backup) |
| [JoyPixels](https://www.joypixels.com) emoji artwork (Canadian flag, from the `emoji-assets` package) | [JoyPixels Free License](https://www.joypixels.com/licenses/free) | Flag on the About page |
| [Material Symbols / Material Icons](https://github.com/google/material-design-icons) via `@material-design-icons/svg` | Apache-2.0 | Icons (converted to vector drawables) and the placeholder app icon |

## Maps and data

| Source | Terms | Use |
| --- | --- | --- |
| [GTAVIMap](https://jeanropke.github.io/GTAVIMap/) by jeanropke | By jeanropke | GTA VI day and night maps (loaded from its server), collectibles and their marker icons (bundled in `assets/packs/gta6`), item pictures (loaded from its server); Waypoint was inspired by it |
| [GTAIVMap](https://jeanropke.github.io/GTAIVMap/) by jeanropke | By jeanropke | GTA IV, The Lost and Damned and The Ballad of Gay Tony: collectables, activities, missions, entertainment and their checklists, and its marker pins (bundled in `assets/packs/gta4*`), item pictures (loaded from its server) |
| [GTAVMap](https://jeanropke.github.io/GTAVMap/) by jeanropke | By jeanropke | GTA V story mode: collectibles, missions, strangers and freaks, random events, activities, secrets and properties with their checklists, and its marker icons in their HUD colours (bundled in `assets/packs/gta5`) |
| [GTABase](https://www.gtabase.com/gta-6/map/) | GTABase's terms; Waypoint uses its own maps, never GTABase's | GTA VI standout vehicles and their vehicle classes, hidden packages, easter eggs, Vice City portal, side missions, random events, gang compounds, fishing spots, car meets, parking garages and nightclubs (bundled in `assets/packs/gta6`), its icons for them, their pictures, yellow loot box pictures and Randy's, Moses' and Wyman's cars' pictures (loaded from its server) |
| [gtadb.org](https://gtadb.org/) ([github.com/rolux/gtadb.org](https://github.com/rolux/gtadb.org)) | CC BY 4.0, "gtadb.org and all contributors" | The GTA IV and GTA V map tiles (repacked as PMTiles in this repo's `maps-1` release) |

## Game logos

| Source | Terms | Use |
| --- | --- | --- |
| Grand Theft Auto VI, V and IV logos (pictures supplied by the owner, in `docs/design/game-logos`) | Trademarks of their owners | Telling the games apart in the game picker (`assets/packs/*/logo.png`) |

The Apache License 2.0 is available at <https://www.apache.org/licenses/LICENSE-2.0>.
