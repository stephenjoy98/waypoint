# Changelog

Everything that changes in Waypoint, newest first. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow
[Semantic Versioning](https://semver.org/).

## [1.25.0] - 2027-01-02

### Changed

- The move to your own Google Drive happens by itself once Google allows it, for example after you said yes on another phone:
  no card, no tap.
- Google's question for Drive comes straight after you sign in, not later on the Backup page. If you say yes, an older backup
  moves there by itself; if you say no, the Backup page asks again when you want.

## [1.24.0] - 2027-01-02

### Added

- **Backup in your own Google Drive.** Backups go to a folder in your own Google storage that only Waypoint can open; it can't see
  your other files. If you already back up, a card on the Backup page offers the move: Google asks you once, then your backup is
  copied, checked, and only then used. The old backup stays until you delete it (**Delete the old backup…**). Somebody new allows
  Google Drive once before the first backup.
- The Backup page says when your Google storage is full or Google Drive isn't allowed any more, and how much room the backup and
  everything else take in your Google storage.

### Fixed

- The clock and status icons follow Waypoint's theme: with Dark chosen in the app on a phone in light mode they were black on black.

## [1.23.0] - 2026-12-30

### Added

- **Settings → Localization**, just above Updates: choose how dates are written (2028-01-31 by default, or 31 January, 2028
  and others), and **Same in all my apps** to use the same choice in my other apps on this phone.

### Changed

- Vibrations are stronger, and you feel every sheet as it comes up, the map's sheet included (once, not each time it changes size).
- An update's download is felt all the way through: every step of a quick download, a buzz when it's ready and another if it fails or
  Android refuses it, on the Updates page and in the update sheet.
- Swiping back: the page stays solid under your finger, a little smaller, with the page behind darkened; a page with the map goes
  at once when you let go.

## [1.22.2] - 2026-12-29

### Fixed

- A tap right after going back no longer presses something on the page you just left.
- **Start again** in Settings → Your progress gives one warning buzz, not two.

### Changed

- The dock's tabs get narrower on a narrow screen, so they always fit.

## [1.22.1] - 2026-12-28

### Fixed

- **Lists show the newest collectibles**: after new collectibles were downloaded, some pages could keep showing the old names and
  counts. If that happened on your phone, the app downloads them again by itself.

## [1.22.0] - 2026-12-28

### Added

- **More to feel**: progress saved to a file, and a file that can't be saved or read.

### Changed

- **The winter snow behaves like snow**: it falls where the phone tilts and piles up slowly on the cards. Tilt the phone far and
  part of it slides along the card while part crumbles and falls; tilt the other way and it all turns round.
- **What's new in an update is easier to read**: the notes have a box of their own with a scrollbar.
- **Vibrations feel clearer**: good news rises, bad news is heavy, and phones without fine vibration get short clicks instead of a
  buzz.

## [1.21.1] - 2026-12-27

### Fixed

- **App icons in About are up to date**: when one of my apps gets a new icon, the list shows it the next time you open About. It
  could take a week.

### Removed

- Cookbook Recipes from the list of my apps, while it's still work in progress.

## [1.21.0] - 2026-12-23

### Changed

- **The account page is the same in all my apps**: your picture, name and email at the top, then Backup, and Sign out on its own.
- **So is the Backup page.** Storage now has a bar for the whole phone, and counts all of Waypoint: your progress, the map and
  picture cache, and its other files.
- The last backup says when in the same way everywhere: the time today, the day this week, the date before that.

### Removed

- The Vibration switch in Look and feel. Buttons and switches always give their buzz now, unless touch feedback is off in your
  phone's own settings.

## [1.20.0] - 2026-12-23

### Changed

- **Settings is one short page** of sections instead of a long list, in the same order in all my apps: your account first, then
  Look and feel, Map and Your progress, and Updates and About last.
- Tap Sign in with Google at the top of Settings to turn on the backup. Signed in, your picture and name are there, with
  Backup and Sign out behind them.
- Your progress has saving to a file, importing and starting a game again.

## [1.19.1] - 2026-12-22

### Changed

- The dock now comes from app-common and is the same in all my apps: Map on the left, Settings on the right,
  Collections between and search beside it. Its tabs are all the same width, so it's a little narrower.

## [1.19.0] - 2026-12-22

### Changed

- Mark found and the buttons beside it each sit in the middle of their half of the sheet, without the odd gap
  between them; the ‹ › arrows are a little wider.
- What's new after an update is short: each change in a few words, newest first; All the notes shows them in full.

### Removed

- The snow button in the dock, now testing is done: Settings → Look → Winter turns the snow on or off.

## [1.18.1] - 2026-12-21

### Fixed

- Every map zooms out far enough to see all of it at once (GTA V and IV stopped short before).
- The map can't be dragged off into the empty dark any more: it stays over the game's map, so it can always be
  found again.

## [1.18.0] - 2026-12-20

### Added

- A winter theme: snow falls slowly in front of the map and the pages, and settles in a drift of its own on top of
  every card, chip and button. Big flakes fall faster, small ones drift slowly. It's on by itself from December to
  February; the snow button in the dock, beside search, or Settings → Look → Winter turns it off or on. The snow
  fades while the map moves, so panning stays smooth, and stays still when Android's animations are off.

### Changed

- A thing found at several spots opens its sheet lower, down to "At N spots", so the spot stays in sight on the
  map; pull the sheet up, or tap "At N spots", for the list of spots.
- Its sheet has wider ‹ › arrows on the right instead of Next nearby; anything else has Mark found on the left and
  Next nearby on the right.
- The spot you opened is ringed with its number, 1, on the map like the others.
- Hopping between spots is one smooth move, out and back in, instead of two steps.
- When the sheet would cover the pin you opened, the map moves it into the clear part above.
- A collection's list shows each item on a card, the list one group of cards as on the other pages.

## [1.17.2] - 2026-12-19

### Fixed

- The arrows between a thing's spots now finish the move: the map zooms back in with the spot in the middle. It
  used to stop half-way, zoomed out and off to one side, and zoomed out a little further with every press.
- The arrows at the edge of the map that point to a thing's other spots keep off the spot on show.

## [1.17.1] - 2026-12-19

### Fixed

- Stepping through a thing's spots with the arrows, the spot on show is now the big pin in the middle of the map,
  with its number, so it's clear which one you're looking at. The one you opened becomes spot 1 among the others.

## [1.17.0] - 2026-12-18

### Added

- Arrows beside Mark found on a thing found at several spots: they step through its spots in the list's order
  (round from the last to the first), and the map hops there, zooming out a little on the way and back in.

### Changed

- A thing found at several spots keeps the top of its sheet still: only the list of spots scrolls, with a
  scrollbar that shows where you are in it. The spots are one group of tiles, like the cards on every other page,
  starting with the one you opened, and the spot the map is at is lit. Tapping a tile goes there the same way.

### Fixed

- The item sheet grows and shrinks smoothly with its edge on the bottom of the screen. It used to shrink at the top
  first and then drop, showing the map and the dock under it for a moment, and it bounced as it settled. The map
  buttons now move with it instead of catching up.

## [1.16.0] - 2026-12-18

### Added

- New collectibles arrive without updating the app: once a day (and when you open it, if it hasn't looked for half
  a day) the app checks this repository's data for newer collectibles, downloads only what changed, checks it, and
  switches to it. If anything goes wrong it keeps what it had.
- Haptics for progress: the update download ticks as its bar fills, from faint to firm; the backup's spinner ticks
  steadily while it works; the update has a vibration of its own when it's downloaded and ready; newer
  collectibles tick as they download and have their own vibration when they're loaded. Installing one of my other
  apps from About ticks too.

### Changed

- The item sheet leaves the map usable. It opens at its regular size with the map dimmed behind it; touch the map
  (pan, zoom or tap an empty spot) and the map brightens while the sheet goes small, just the title and the
  buttons. Swipe the small sheet up to make it bigger again, or down to close it. Back still closes it. The zoom
  and map buttons move up above the sheet when there's room.
- The daily check of the source sites publishes new collectibles as data for the app to download, rather than as
  a new version of the app.
- Un-ticking (Found, a long-press on a found pin, a checklist, a collection's list) now vibrates clearly: two
  ticks, the second softer. It was a single low tick that many phones barely play. Switching a setting off feels
  the same.

## [1.15.0] - 2026-12-18

### Added

- Things found at several spots (random events, side missions, fish, standout vehicles that turn up in more than one
  place): the sheet has a card, **Also at N other spots**, listing the others nearest first with how far and which
  way ("290 m · north-east"). Tap one to go there. While the sheet is open, the map keeps those spots in colour with
  a ring and their number, and a chip at the edge points to the ones out of sight.
- **Show all** on that card fits every spot on the map, all numbered, with a small sheet to move around them; **Just
  this** goes back to the one you opened.
- The collectibles are checked against the source sites every day; when they change, a new version with them is
  published as a beta by itself.

### Changed

- The map opens where you left it: after Collections or Settings, after a restart, and for each game.
- Descriptions no longer end with "Seen at N spots; it counts once": the new card says it.

## [1.14.0] - 2026-12-18

### Added

- GTA VI: eleven more things to find, from GTABase. In Exploration: Hidden packages, Easter eggs and the Vice City
  portal (its 14 steps in order). In Missions: Side missions and Random events. Also Gang compounds (Illegal
  operations), Fishing spots (Sports and activities), Car meets (Vehicles), and a new Places section with Parking
  garages and Nightclubs. Each has GTABase's own icon, and pictures and descriptions where GTABase has them.
- Random events, side missions and fish count once however many spots they turn up at, as GTABase counts them:
  tick one at any spot and its other spots are ticked too.
- Yellow loot boxes: GTAVIMap's boxes and GTABase's are one collection, with GTABase's pictures and where to look,
  plus the boxes only GTABase has.
- GTA VI also picks up what GTAVIMap added since the last update: Unique weapons, Messages in bottles, Yellow
  payphones, and Challenges (helipad flyovers and skyscrapers).

## [1.13.1] - 2026-12-15

### Changed

- Everything floating on the map takes the dock's colours: the game and progress cards, the zoom buttons, the map and
  layers buttons and the chips, with a chip that's on in the dock's selected colour. Chips lose their outline and
  float with a shadow like the dock.

## [1.13.0] - 2026-12-15

### Changed

- The map's top row holds two cards the same height: the game, to change it, and your progress (found of every
  collectible in the game, with a bar), 40 / 60 across. The filter chips sit below them, and the bottom-left corner
  of the map is clear.

## [1.12.1] - 2026-12-15

### Changed

- The progress on the map and at the top of Collections always counts every collectible in the game, whatever
  you've chosen to show on the map.
- The section pills in "On the map" pick one section at a time; tap it again for all sections.

### Fixed

- "On the map" stays at full height when a section or a search shows only a few collections, instead of dropping
  halfway down the screen.

## [1.12.0] - 2026-12-15

### Changed

- **Predictive back, Material 3 expressive style**: swiping back from a page shrinks it, rounds its corners and leans
  it with your finger, with the page you're going back to already showing behind it. Let go and it finishes from
  there; change your mind and it springs back. The search card shrinks and fades with the gesture too.
- "On the map" lists each section's collections as cards, like the Collections tab, with "Show found items" on a
  card of its own.
- **Stronger vibration**: every kind of haptic now plays at full strength; taps are a light click rather than a
  faint tick.

### Fixed

- Searching a category name letter by letter ("vehicles") could leave the results scrolled past the Categories,
  as if there were none. The results go back to the top as you type.

## [1.11.0] - 2026-12-15

### Changed

- **One set of colours everywhere**: the Collections cards, the map's chips, buttons and progress pill now use the
  same colour as the Settings tiles. The dock and its search button are a step lighter than the cards, for less
  contrast.
- The search says "Search Leonida" (the game's region) everywhere, not "Search all of GTA VI".
- **Connected button groups**: Theme (Light · Dark · System) and the backup frequency are Material 3 expressive
  button groups: separate buttons, the chosen one filled and fully round.
- **Material 3 expressive motion**: pages, tabs, the search card, the dock and the button groups move on springs
  (with a little bounce when Material expressive is on), and colours fade without one.
- **Firmer vibration**: every kind of haptic is a step stronger.

## [1.10.1] - 2026-12-15

### Changed

- The dock and its search button have no outline any more: the darker colour and the shadow set them apart.

## [1.10.0] - 2026-12-15

### Added

- **Search finds categories**: type a section, a collection or a kind of item ("cars", "landmarks", "vehicles") and
  it's listed under Categories above the items, with its count. Tap a section to go to it on the Collections tab, or
  a collection or kind to open its page (Cars opens Standout vehicles on its Cars page).
- **Search in "On the map"**: a search field finds a collection by its name, its section's or its kinds' (searching
  "cars" lists Standout vehicles, and says it has Cars), and chips show only the sections you pick. Each section has
  a switch to show or hide all of it; All and None act on what's listed.
- **Zoom buttons on the map**: zoom in and zoom out in one pill above the map buttons, as in Location Ticker.

### Changed

- The map's search bar at the top is gone: the dock's search button says "Search Leonida" there (or the game's
  region). The game switcher is now the first chip above the map.
- Every list of items is in alphabetical order: a collection's items, each kind's list, the search results and
  the list for pins on one spot. Numbers go in number order ("#2" before "#10"); a leading "The" is ignored.
- The dock is a step darker, with a thin edge, so it stands out from the cards under it, and the search button now
  has the same shadow as the rest of the dock.

### Fixed

- An item opened from a list, the search or Next nearby was centred on the screen, under its sheet. It now sits in
  the free part of the map above the sheet.
- An item whose collection is hidden on the map (or that's found while found items are hidden) had no pin when its
  sheet opened, so the map showed another one. Its pin now shows, big, while the sheet is open.

## [1.9.0] - 2026-12-15

### Added

- **A floating dock**: the Map, Collections and Settings tabs sit in a floating pill at the bottom, with a round
  search button beside it. Lists and the map carry on behind it.
- **Search in a floating card**: the search button (and the map's search bar) opens search in a card at the top,
  over what you're looking at, with the keyboard up. Results appear as you type: what's on the page first, then the
  rest of the game. Tap one to see it on the map; tap outside the card or press Back to close it.

### Changed

- The search bar at the bottom of the Collections pages and the separate search page are gone: the dock's search
  button does both.

### Fixed

- The confetti fell only the first time: finishing a second category soon after showed the toast without it. Each
  one now gets fresh confetti.
- Finishing a category from an item's sheet showed nothing until the sheet closed. The confetti and the toast now
  show over the sheet straight away.

## [1.8.0] - 2026-12-15

### Added

- **Search on every page**: the Collections tab and every collection's page now have the search bar at the bottom,
  not only the standout vehicles. It finds what's on the page first ("2 in Supercars"), then everything else in the
  game, each with its collection and kind under its name.
- **A buzz for every button**: tabs, back, the toolbar buttons, rows, tiles, dialogs, the map's buttons and links all
  give a light tap; tabs and other choices a fainter tick; asking before Start again a slow swell.
- The vibrations now come from the haptics engine shared by all my apps (app-common), so every app feels the same:
  your Vibration setting carries over.

### Changed

- **Back goes back**: an item opened from a list (a collection, a search) shows on the map; Back now closes its
  sheet and returns to that list, where you were. Swiping the sheet down still leaves you on the map, and Back from
  the map then returns too.
- **The "complete" toast looks like the rest of the app**: a card with the collection's badge, what you finished and
  a green tick, in place of the dark pill. Its words are clearer too: "Supercars complete · All 21 found · Cars".

### Fixed

- Finishing a category in an item's sheet showed the confetti only once the sheet closed; it now falls over the
  sheet straight away.

## [1.7.0] - 2026-12-15

### Added

- **Confetti when you finish something**: tick off the last of a collection, a type (Cars) or a kind (Supercars)
  and confetti falls in the collection's colours, with a toast saying what you finished. The biggest one wins:
  finishing the last supercar that also finishes the cars says "Cars complete!". It shows over the item sheet too,
  doesn't get in the way of your taps, and only the toast shows when the phone's animations are off. Made with
  Konfetti.
- **Vibration you can tell apart**: each kind of action has its own pattern, so you can feel what happened without
  looking.
  - Tick: one crisp click. Un-tick: a soft, low tick.
  - Finished a category: a rising buzz and three quick clicks.
  - Tick all, a new game, a backup, restore or import that went through: two clicks, the second stronger.
  - Un-tick all, start again, or something failed: two long, heavy thuds.
  - Opening a pin: a light tick. Picking a chip, map layer or theme: a faint tick. Switches: click on, tick off.
  Made with multihaptic: phones with richer vibration motors (Android 11 and later) play the phone's own tuned
  clicks and thuds, and others get the closest version their motor can do.
  Settings → Feel → Vibration turns it off, and it follows your phone's touch feedback setting.

## [1.6.0] - 2026-12-15

### Added

- **Standout vehicles by tiles**: the page opens on a tile for every kind (Supercars, Muscle cars, Pickup trucks,
  Motorcycles, Boats, Helicopters…) with how many you've found, under Cars, Motorcycles and bicycles, and Boats and
  aircraft. A tile opens its type's page with that kind picked; chips at the top switch kinds, and All shows the
  whole type under kind headings. No more scrolling past 189 cars to reach the helicopters.
- **Search at the bottom**: a search bar in the same place on every standout vehicles page, above the keyboard while
  you type. It searches what the page holds: every vehicle on the tiles, the type on its page.

### Changed

- Boats, planes and helicopters are one type, Boats and aircraft; Utility and work is now Utility.
- Tick / un-tick all on a type's page act on what it shows: the kind picked, the type, or the search results.

## [1.5.1] - 2026-12-15

### Fixed

- **Pins wouldn't open after changing game**: tapping a pin in GTA V or GTA IV did nothing until you opened something
  from Collections. The map kept looking for the pins of the game it started with.
- **Tapping between two close pins opened the wrong one**: a tap now opens the pin nearest your finger, measured
  from the middle of its picture, and reaches less far around it.
- **Pins on the same spot**: only the top one could be opened. Now a tap there lists them all to pick from.

### Removed

- The rarity tags on collection pages, and the bars under section and type headings (the counts stay).

## [1.5.0] - 2026-12-15

### Added

- **Standout vehicles by type**: Cars, Motorcycles and bicycles, Boats and Aircraft, then by kind (Supercars, Sports
  cars, Muscle cars, Coupes, Sedans, SUVs, Pickup trucks, Off-road, Vans, Utility and work; Motorcycles, Bicycles;
  Planes, Helicopters), from each vehicle's class on GTABase. Each type and kind has its own count and progress bar.
- **What a collection is, and how rare**: a collection's page opens with a short description (Doubloons, Standout
  vehicles, Meteorites…), a rarity tag (Very rare: 10 or fewer to find; Rare: up to 30; Uncommon: up to 100;
  Common: more) and its progress.
- **Progress for each section** of the Collections tab (Exploration, Vehicles, Missions…): found / total and a bar
  under its heading.

## [1.4.0] - 2026-12-15

### Added

- **GTA VI standout vehicles, from GTABase**: 275 one-of-a-kind vehicles in a collection of their own, each with a
  picture and where it turns up. A vehicle that appears at one of several spots has a pin at each, and ticking it
  off at one ticks it off at all of them.
- **Pictures of the cars** in GTA VI's sheets: every vehicle Randy and Moses ask for, and Wyman's car parts, from
  GTABase.

### Changed

- A pin with a single thing to find shows Mark found, not a one-line checklist.

## [1.3.0] - 2026-12-15

### Added

- **Game logos in the game picker**: GTA VI, GTA V and GTA IV show their own logo instead of a plain map tile. The
  Lost and Damned and The Ballad of Gay Tony use GTA IV's.
- **The open pin stands out**: while an item's sheet is open, its pin is bigger and on top, and every other pin turns
  grey, so it's clear which one the sheet is about.

### Removed

- **Landmarks**, from every game: the map and the counts are collectibles only. GTA VI's WAINK landmarks, a
  collection in the game, stay.

## [1.2.1] - 2026-12-14

### Changed

- GTAVIMap, GTAIVMap and GTAVMap are credited by name only, on the About page and in the docs.

## [1.2.0] - 2026-12-14

### Added

- **GTA IV's collectibles, from GTAIVMap by jeanropke**: 517 things to tick off in 42 collections (pigeons, stunt
  jumps, friends' activities, missions, entertainment and more), with the site's pins and pictures of where they
  are.
- **The Lost and Damned and The Ballad of Gay Tony** as games of their own, each with its own progress: 192 and 213
  things to tick off (seagulls, gang wars, bike races, base jumps, drug wars, club management, missions…).
- **GTA V's collectibles, from GTAVMap by jeanropke**: 681 things to tick off in 103 collections (letter scraps,
  spaceship parts, nuclear waste, monkey mosaics, under the bridges, story missions, strangers and freaks, random
  events, activities and more), with the site's icons in their game colours.
- **Checklists**: a pin with several things to do (a contact's missions, a friend's activities, a mission's parts)
  shows a tick box for each, and counts as found once they're all ticked. Search finds mission names too.

### Changed

- Counts take each thing to tick off once, as GTAIVMap and GTAVMap count them, so the numbers match the sites.
- GTA V's landmarks are hidden at first, as in the other games; turn them on in the map's filters.
- The game picker scrolls, and its counts follow what the map shows, as the Collections page does.

## [1.1.0] - 2026-12-13

### Changed

- **GTA VI pins use GTAVIMap's own icons**, the closest to the game's: each collection has its marker from
  GTAVIMap, on the map, in Collections and on item sheets. Found ones turn grey with a small green tick.
- **New app icon**: a red pin on a dark map with collectibles.
- Waypoint is in the list of my other apps on the About page.

## [1.0.0] - 2026-12-13

### Added

- **Game maps you can zoom and pan**: GTA VI's Leonida by day or night (from GTAVIMap by
  jeanropke), GTA V's satellite and road maps, and GTA IV's Liberty City (from gtadb.org).
- **Every collectible and place as a pin**, coloured by kind: 2,527 GTA VI collectibles in 68 collections (cards,
  flamingos, doubloons, stunt jumps, watches and more), and gtadb.org's landmarks in GTA IV, V and VI.
- **Tick things off as you find them**: from a pin's sheet, with a long-press on the pin, or from a collection's
  list. Found pins turn grey with a tick, or hide if you'd rather.
- **Item sheets** with a picture of where a GTA VI collectible is, what it is, and **Next nearby**: the closest one
  in the same collection you haven't found.
- **Collections**: how much you've found in each game and each collection, and which collections are complete.
- **Filters**: choose what the map shows, collection by collection or a whole section at once.
- **Search** a game's items and places by name.
- **Games**: switch between GTA VI, GTA V and GTA IV, each with its own progress. More games come as map packs.
- **Backup** to your Google account, automatic or by hand, merging both ways so phones signed in to the same account
  stay in step; **Restore…** shows what it will bring back first.
- **Save progress to a file** and import it again, or import GTAVIMap's "Export storage" file.
- **Works offline** for maps and pictures you've already looked at.
- Light and dark themes, colours from your wallpaper and Material expressive; About page, the list of my other
  apps, and updates from GitHub releases, as in all my apps.
