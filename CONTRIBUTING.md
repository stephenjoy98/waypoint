# Contributing

Thanks for helping. The house rules shared by all the owner's apps live in
[app-common](https://github.com/stephenjoy98/app-common) (its README and CLAUDE.md); these are the ones that matter
most here.

- **Design first.** For a new or changed screen, open an issue with a sketch or mockup before writing code.
- **Shared look lives in app-common.** The theme, settings tiles, About page parts, apps list and every icon come
  from the app-common submodule. Change them there, never by copying them into this app.
- **Material 3, Material icons.** No emoji in the interface. Icons are the Round set of `@material-design-icons/svg`,
  added to app-common with its `tools/make_icons.py`. Settings rows are tiles; a new feature's tile is highlighted
  with a NEW badge until people have tried it. Icon buttons get a tooltip (`TipIconButton`), every dialog is wide
  (`WideAlertDialog`).
- **Map packs.** A game's items and maps are built by `tools/build_packs.py` (see docs/ARCHITECTURE.md). Keep the
  sources' credits in README.md, NOTICE and the About page, and use only data whose owners allow it.
- **Private by default.** Progress stays on the phone unless the user signs in to Backup.
- **Versions.** The version lives only in `gradle.properties` (`appVersion`, SemVer). Every user-visible change
  bumps it and adds a `## [x.y.z]` entry to CHANGELOG.md, written for users; the build fails without one. Major =
  breaks saved progress or backups, minor = features (a new map pack counts), patch = fixes. Keep README.md, the
  About page's `FEATURES` list and THIRD_PARTY_NOTICES.md in step.
- **Comments.** Explain why, and anything Android makes surprising. Public classes and functions get a KDoc line.
- **Checks.** `./gradlew assembleDebug testDebugUnitTest` before a pull request. CI also runs an emulator smoke
  test; update `tools/emulator-smoke.sh` when you rename something it taps.

How the code is laid out: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

By contributing you agree that your work is licensed under GPL-3.0-or-later.
