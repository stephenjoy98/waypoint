# Waypoint

An Android app for tracking collectibles on game maps. Tick items off as you find them. Your progress stays on your
phone, works offline and can be backed up to your Google account. Each game is a **map pack**: its maps (for
example day and night), the rule that places game coordinates on them, and its item lists. More games can be added
as packs.

**Status:** design. The mockup is in [`docs/design/waypoint-1.0-mockup.png`](docs/design/waypoint-1.0-mockup.png)
and is waiting for approval. No app code yet.

![Mockup](docs/design/waypoint-1.0-mockup.png)

## Planned features (1.0)

- **Map:** zoom and pan the game's map, switch between day and night, show or hide item types, search places and items.
- **Pins:** each type has its own colour and icon. A collected pin turns grey with a tick.
- **Item sheet:** the item's picture, **Mark collected**, **Next nearby**. A long-press on a pin ticks it off
  straight away.
- **Collections:** overall progress and a progress bar for each set.
- **Games:** pick a game, or add a map pack as you play more games.
- **Progress:** kept on the phone, with export and import to a file. Progress exported from GTAVIMap can be imported.
  Optional backup to your Google account.
- **Offline:** the parts of the map and the pictures you have viewed are kept on the phone.

## First map pack: Grand Theft Auto VI (Leonida)

2,527 collectibles in 20 sets (cards, flamingos, doubloons, stunt jumps, watches and more), with day and night maps.

## Credits

- **Inspired by [GTAVIMap](https://jeanropke.github.io/GTAVIMap/) by jeanropke.** Its maps, item data and
  pictures are used with permission.
- **[gtadb.org](https://gtadb.org/):** geographic information about Grand Theft Auto.

Waypoint is fan-made and unofficial. It is not affiliated with or endorsed by Rockstar Games or Take-Two
Interactive. Game names, maps and images belong to their owners.

## Licence

GPL-3.0-or-later, with an additional permission for linking Google Play services, Firebase and the Google Identity
libraries. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
