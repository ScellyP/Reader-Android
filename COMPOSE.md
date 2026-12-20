# Jetpack Compose version of Novel Reader

The app is being rebuilt in Jetpack Compose **in stages, next to the WebView app**. Nothing in the WebView app
(`MainActivity.kt`, `assets/*`) is changed or removed until the Compose UI does everything it does. Until then:

- The Compose app has its own launcher icon, **"Novel Reader (Compose)"** (`ComposeActivity.kt`). Same app id, same
  `/storage/emulated/0/Novel` folder, same `settings.txt`, so both versions show the same novels, the same last chapter
  and the same text settings. Only reading progress is separate (see below).
- The WebView app stays the default. When the Compose app has parity, swap the launcher intent filter in
  `AndroidManifest.xml` and delete `MainActivity` and the page.

## Layout

```
data/ChapterParsing.kt   chapter files -> titles, order, paragraphs      (port of reader.js, plain Kotlin)
data/SettingsFile.kt     settings.txt read/write, keeps lines it doesn't own (the music settings)
data/NovelRepository.kt  the Novel folder: novels, chapters             (plain java.io)
data/ReadingStore.kt     per-chapter scroll progress (SharedPreferences)
data/CoverLoader.kt      library cover pictures
ui/theme/PaletteMath.kt  page colour + text colour -> every UI colour    (port of applyUiTheme, plain Kotlin)
ui/theme/ReaderTheme.kt  Compose colours, the fonts (res/font/*.ttf, converted from assets/fonts/*.woff2)
ui/components/Icons.kt   the page's line icons and the crescent ornament, drawn with Canvas
ui/ReaderViewModel.kt    all state
ui/ReaderScreen.kt       text, top bar, gestures, page flip, bottom nav
ui/ChapterDrawer.kt      the side menu
ui/LibraryScreen.kt      "Your lunar library"
ui/NovelReaderApp.kt     root + storage-permission screen
ComposeActivity.kt       window set-up, storage access, ChapterTools (Termux), volume keys
```

`tests/compose-logic.test.js` runs the plain-Kotlin parts (`data/*`, `PaletteMath.kt`) and `reader.js` on the same
inputs and compares the answers (needs `kotlinc` + a JDK; skipped without them). Change a rule in `reader.js`
and this test says the Kotlin copy needs the same change.

## Stages

| Stage | What | State |
|---|---|---|
| 1 | Library, reader (tap zones, swipes, page flip, top bar that hides, clock, progress), side menu with search, fetch / delete chapters, font + text size, volume-key paging, settings.txt | **done** (needs a device test) |
| 2 | Theme panel (colour presets, wheel, line height, letter spacing, flip speed), bookmarks and long-press, reading-session timer, smart scroll, peek mode, adaptive brightness, the fetch progress window, in-app updater, import of progress / bookmarks from the WebView app | to do |
| 3 | Music (full flavor): player UI, playlists, queue, downloads, double-tap like, Media3 service stays as is | to do |
| 4 | Moon lock and shatter glass, remaining effects, make `ComposeActivity` the launcher, remove the WebView | to do |

## Known differences in stage 1

- **Reading progress and bookmarks start empty.** The WebView app keeps them in the page's `localStorage`, which native
  code can't read. Stage 2 adds a one-time export from the old app.
- The theme, bookmark and session buttons in the menu are drawn but disabled (stage 2).
- Smart scroll is read from settings.txt and kept, but not applied yet (stage 2); taps scroll by the fixed line count.
- Page flip: the turn direction and perspective (`FLIP_SIGN`, `cameraDistance` in `ReaderScreen.kt`) were set from the
  CSS numbers without a device; check them on a phone and tune if the page turns the wrong way.
- Written without an Android build environment (no Gradle here): the first CI build may need small compile fixes.
  The plain-Kotlin parts are compiled and tested.
