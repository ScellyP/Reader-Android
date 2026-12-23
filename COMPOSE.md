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
data/Bookmarks.kt, SmartScroll.kt, JobText.kt, DeletePreview.kt, UpdatePlan.kt, LegacyImport.kt   see the table below
data/LegacyExporter.kt   reads the old app's localStorage through a hidden WebView (assets/legacy-export.html)
ui/theme/ColorMath.kt    the colour wheel's maths
ui/ReaderViewModel.kt    all state
ui/ReaderScreen.kt       text, top bar, gestures, page flip, bottom nav, bookmarks and smart scroll in the text
ui/ChapterDrawer.kt      the side menu, update bar
ui/Panels.kt             Reading panel, colour wheel, Bookmarks panel
ui/Dialogs.kt            delete-chapters dialog, fetch / delete progress window, message dialog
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
| 1 | Library, reader (tap zones, swipes, page flip, top bar that hides, clock, progress), side menu with search, fetch / delete chapters, font + text size, volume-key paging, settings.txt | done |
| 2 | Reading panel (Dark / Light, page and text colour with the colour wheel and recent colours, line height, letter spacing, page-turn speed, smart scroll, volume keys, adaptive brightness, tap-scroll lines, reset) with peek mode; bookmarks (chapter + press-and-hold on a paragraph, list, jump); smart scroll; the fetch / delete progress window and the live delete preview; the in-app updater bar; one-time import of the WebView app's progress, bookmarks, hidden chapters and recent colours | **done** (needs a device test) |
| 3 | The Moonlit night lock (music is not being ported) | done (needs a device test) |
| 4 | Reading timer (`data/SessionTimer.kt`, `ui/SessionController.kt`, `ui/SessionPanel.kt`) | done (needs a device test) |
| 5 | The faceted glass shading, make `ComposeActivity` the launcher, remove the WebView | to do |

## Stage 3: the Moonlit (night) lock

`ui/lock/` (controller, screen, glass) with its rules in `data/NightLock.kt`, `MoonPhase.kt`, `MoonPuzzles.kt` and
`GlassGeometry.kt`, checked against the page by `tests/compose-lock.test.js`. It uses the same `MoonUnlockStore`, so an
unlock counts in both versions. The hidden test run is the faint moon at the bottom of the Reading panel.
The glass is drawn like the page's layered renderer; the page's newer faceted renderer (`shatter-glass.js`) is not
ported yet, so the cracks match in shape but not in shading. Still to come: making this the launcher and removing
the WebView.

## Known differences

- A reading timer set in the WebView app is not copied across; set it again in this one.
- Page flip: the turn direction and perspective (`FLIP_SIGN`, `cameraDistance` in `ReaderScreen.kt`) were set from the
  CSS numbers without a device; check them on a phone and tune if the page turns the wrong way.
- "Volume keys in audio player" is stored and shown but only does something once the music player exists (stage 3).
- Written without an Android build environment (no Gradle here). The plain-Kotlin parts are compiled and tested against
  `reader.js`; the Compose screens are only checked by reading, so a CI build may still need small compile fixes.

## Where the logic lives (and the test that guards it)

Each of these is a port of a function in `assets/*.js`, and `tests/compose-logic.test.js` runs the real JS and the Kotlin
on the same inputs:

| Kotlin | JS |
|---|---|
| `data/ChapterParsing.kt` | `parseChapterFile`, `compareChapters`, `isNoiseParagraph` in reader.js |
| `data/SettingsFile.kt` | settings-file.js |
| `ui/theme/PaletteMath.kt` | `applyUiTheme` colour maths |
| `ui/theme/ColorMath.kt` | color-wheel.js |
| `data/SmartScroll.kt` | `computeSmartScrollPx` |
| `data/Bookmarks.kt` | `toggleChapterBookmark`, `toggleParagraphBookmark`, `removeBookmark` |
| `data/JobText.kt` | `describeJob`, `elapsedText`, `chaptersWord` |
| `data/DeletePreview.kt` | `updateDeletePreview`, `parseChapterNumberInput` |
| `data/UpdatePlan.kt` | `plan()` in app-update.js |
| `data/LegacyImport.kt` | the `novelReader_*` localStorage keys (read by `assets/legacy-export.html`) |
