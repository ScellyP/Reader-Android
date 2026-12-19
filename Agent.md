# Agent.md — Developer / AI Notes

This file is for AI agents and developers working on Novel Reader.
User/install/usage docs are in [README.md](README.md).

## Project map

Key files:

- `app/src/main/assets/index.html` — main app UI.
- `app/src/main/assets/reader.js` — reading UI, gestures.
- `app/src/main/assets/audio-player.js` — audio UI, queue, engines, audio feature framework.
- `app/src/main/assets/spotify-ui.js` — Spotify-kit music panel glue: switches the library (shown as **Home**) / songs / now-playing / download views (`setView(name)`, and `stepView(±1)` for swiping — nothing happens past either end; both on `window.SpotifyUI`), mirrors player state into the mini player and "..." sheet, and builds the Home screen (greeting, quick tiles, shelves) from the player's own playlist rows, which stay in the page, hidden — every tap on a tile/card is forwarded to its row (`row.click()`), so `audio-player.js` still owns all selection logic. The big Play button of a playlist (`#sp-album-play`) calls `NovelAudio.playSelectionFromTop()` first: if the loaded song is not in the shown playlist it starts that playlist from its top song (the old song is dropped from the queue, also when shuffle is on); otherwise it is the normal play/pause. While another playlist's song plays, the button gets class `sp-outside` and shows Play instead of Pause. The panel opens on Home. The pure helpers (`greetingForHour`, `planHome`, `captionFor`) are exported for the tests. Playlist covers are remembered per playlist name (`coverUrlByName`) and put straight back on rebuilt rows (`restoreRowCovers`): a rescan rebuilds every row without a cover, and the cover pass used to skip the work when the library looked unchanged, so the thumbnails vanished. **Only successes are cached** (`artworkCache`, `mosaicCache`): a failed art look-up used to be remembered for good, so one failure at launch (storage not ready, a file busy) left plain icons until the app was restarted, even after "Scan the sky". Now: a pass asks about each song at most once (`passMisses`); rows a rescan rebuilt and no pass has seen (`hasUnseenRows`, attribute `data-sp-pass`) trigger a new pass; rows replaced *during* a pass set `mosaicPassRequested` so the pass runs again; and a pass that leaves rows with songs but no cover plans up to two retries, 4 s and 15 s later (`planRetry`, reset when the library changes). The native side matches: `loadArtworkBytes` in `MainActivity.kt` only writes its `.none` marker when the tags were read fine and had no picture, not when `MediaMetadataRetriever` threw. Styles are the `spotify-kit` block in `index.html`; `audio-player.js` is untouched apart from two-line queue rows.
- **Music panel swipe and text selection** — `reader.js` (the IIFE after `closeAllPanels`): a sideways swipe on `#audio-panel` (≥70 px, mostly horizontal, ≤800 ms) calls `SpotifyUI.stepView(dx < 0 ? 1 : -1)`; it no longer closes the panel. Touches that start on an `input/textarea/select`, `#sp-sheet`, `#audio-playlist-btn` (it has its own swipe to change playlist) or any horizontally scrollable row (the Home shelves, wherever they are scrolled) are left alone. In `index.html` `#audio-panel` has `user-select: none` (and `-webkit-touch-callout: none`) so nothing in the player can be selected; `input`/`textarea` inside it re-enable selection so the song links and names stay editable. The bottom bar (`#sp-nav`) is shown on every tab including Now playing; only the mini player (`#sp-mini`) is hidden there. `tests/spotify-tabs.test.js` covers the order, stepping and these rules; the touch handling itself was checked by hand in a headless browser with real touch events.
- `app/src/main/assets/song-download.js` — the "Download" tab of the music panel (`#sp-view-download` in `index.html`, bottom-bar button `data-sp-view="download"`, the last tab; `VIEWS` in `spotify-ui.js` is `['library', 'album', 'track', 'download']`). A **step-by-step wizard** (progressive disclosure: `#dl-stage` is emptied and rebuilt for every step, `data-step` says which): `paste` ("Click to paste" reads the clipboard, `parseLinks`, up to 50 songs) → `download` (spinner + indeterminate bar; Retry/Skip when it failed) → `name` (thumbnail from `getArtwork(stagedPath)`, editable name, Save) → `playlist` (2-column tiles: New playlist first, then `NovelAudio.getPlaylists()` with covers from `SpotifyUI.getCover(name)`, then No playlist) → `newplaylist` (name field) → `placing` → next song's `name`/`download` step, or `done` ("Paste more"); `placefail` (Try again / Change name, e.g. the name is taken) hangs off `placing`. The pure state machine is `createWizard({stage, place, cancel, discard, play, onChange})`: job ids `s<n>` (stage) / `p<n>` (place) never repeat in a session, so a late answer after leaving is ignored; **one download at a time, and while the current song is `ready` the next one downloads in the background** (`pump`); a failed song holds everything behind it back until Retry/Skip; `leave()` (data-view changes away from download, panel gets class `hidden`, found by a `MutationObserver`) calls `cancel()` + `discard()` and resets to `paste` — only when a run is in progress. After each placement `play(path, folder)` → `NovelAudio.playAfterRescan`, so every song starts playing as soon as it is placed (the next replaces it). `render()` restores focus/selection of a field with `data-keep` because background events redraw the step. The contract with native: `AndroidBridge.stageSong(jobId, url)`, `placeSong(jobId, path, name, folder)` (name `""` = keep, folder `""` = no playlist), `cancelSongDownload()` (stops every job), `discardStagedSongs()` (deletes `Audio/.staging`), `readClipboard()`, `getArtwork(path)`; answers arrive as `window.onSongDownloadStatus(jobId, "running"|"done"|"failed", message)`, exactly one done/failed per job, and the message of a `done` is a file path (the staged file / the song's new path). Names are cleaned (`cleanFolderName`: letters, digits, space and `_ - ( ) . & ' ,` only; `cleanSongName`: control characters become spaces, `\ / : * ? " < > |` dropped, any language, ≤120 characters, no leading/trailing dots) here, again natively and in the script, and always travel as separate arguments, never inside a shell string. Exported for tests: `parseLinks`, `cleanFolderName`, `cleanSongName`, `createWizard`, `shortLink`, `stemOf`. No Home button and no link textbox/queue list any more. `audio-player.js` has `getPlaylists()`, `rescan()`, `currentSongInSelection()`, `playSelectionFromTop()` and `playAfterRescan(path, playlist)` (rescans, up to 3 times, until the song is in the library, then `selectPlaylist(track.playlist || 'all')` + `AudioEngine.play`; uses `MediaLibrary._waiters`, flushed at the end of every scan).
- `app/src/full/java/.../SongDownloader.kt` — the native half (full flavor only; `MainActivity.kt` forwards to it through `AudioBackend`), wired up in `MainActivity.kt` (`songDownloader`, the `@JavascriptInterface` methods `stageSong` / `placeSong` / `cancelSongDownload` / `discardStagedSongs` / `readClipboard`, `warmUp()` in `onCreate`, `release()` in `onDestroy`, and `closeRunnable` does not close the app while `isBusy()`). **yt-dlp runs inside the app** (youtubedl-android 0.17.4: `io.github.junkfood02.youtubedl-android:library` + `:ffmpeg`, same version, in `app/build.gradle`; `useLegacyPackaging = true` and `abiFilters` arm64-v8a/armeabi-v7a there; `INTERNET` permission in the manifest; `-keep class com.yausername.**` in `proguard-rules.pro`). Jobs run on a thread pool, so **several may run at once** (the background download and a placement). `stage`: `YoutubeDL.execute(request, jobId)` with the old script's options (best audio -> mp3 quality 0, embed metadata + cover art as jpg, `-P home:`/`-P temp:`) into `Audio/.staging/s_<random>/`; the `done` message is the mp3's path. The first failure of a session (`updateTried`) runs `updateYoutubeDL` and retries once. `cancel()` -> `destroyProcessById` per stage job (ids in `cancelled` turn whatever happens next into `Stopped`). `place`: `isStagedPath` (only files inside `Audio/.staging` may be placed), the name is cleaned, the title tag is rewritten by `Id3Title` into a `.part` copy first (so a failure leaves the staged song untouched), then renamed to `Audio/[PLAYLIST/]NAME.mp3`; refuses to overwrite ("A song called … is already in …"). `MainActivity`'s audio scan **skips any folder whose name starts with a dot**, which is how `Audio/.staging` stays out of the library. The first call unpacks Python/ffmpeg (`ensureEngine`, also started by `warmUp()`). **Written without being run on a device — test it there** (the pure parts are tested on a JVM, see `tests/kotlin-jvm.test.js`).
- **Fetch new chapters / Delete chapters** — the page: `reader.js` (the block after `updateNavButtons`): the **Fetch new chapters** row (`li.fetch-item`, built by `appendFetchItem()` as the last entry of `#chapter-list` in the side menu; since v1.15.01 — it used to be `#fetch-chapters-btn` under the last chapter, which could end up behind the system navigation bar; the old Open-Termux button and `openTermux()` are long gone) and the progress window `#job-layer` (`describeJob()` says what it shows: starting / waiting for permission / N chapters downloaded so far + newest chapter name / done / failed; **Hide** lets the job carry on, tapping the row brings the window back, Back/Escape hide it, it is not closed by a tap outside; a job that ends while the window is hidden is announced in the themed dialog instead), `#delete-chapters-btn` (small trash icon button in `#sidebar-icon-buttons`, shown with the library button) and the popup `#delete-layer` (number input, live preview of how many listed chapters it reaches, warning when that is all of them; closed by Back through `handleBack`, Escape, backdrop, Cancel). Bridge: `AndroidBridge.fetchNewChapters(novel)`, `deleteChapters(novel, upToChapter)` (both return false when nothing started: bad novel name or a job already running) and `chapterJobState()`; answers arrive as `window.onChapterJob(json)` `{id, kind, status: waiting|running|done|failed, novel, count, message, latest}` (page-only extra status `starting` = optimistic, rolled back if the app says no). One job at a time; a finished job (by `id`) is acted on once: if `count > 0` the novel is re-read (`requestNovelLoad`), and `message` is shown in the themed dialog. `syncChapterJob()` (on `visibilitychange`) only picks up a job that is still going.
- `app/src/main/java/.../ChapterTools.kt` — the native half. Copies `assets/scripts/*.py` into the `Novel/` folder itself (`deployScripts()`, at start from `listNovels` and before each run, only when they changed; `listNovels` only lists folders, and skips ones starting with a dot), then sends Termux a `com.termux.RUN_COMMAND` intent (`RunCommandService`, `/data/data/com.termux/files/usr/bin/python`, background, each value its own argument, never a shell string) with a mutable `PendingIntent` broadcast (explicit: package set) that Termux fills with `result` (`stdout`, `stderr`, `exitCode`, `errmsg`); a dynamically registered receiver (`RESULT_ACTION`, not exported) handles it. Needs the manifest permission `com.termux.permission.RUN_COMMAND` (runtime permission, asked on first use through `termuxPermissionLauncher` in `MainActivity`) and `allow-external-apps = true` in Termux. Progress = chapter-file count in the novel folder, polled every 3 s (Termux only answers at the end); no new file and no answer for 10 min (fetch) / 2 min (delete) = failed with the setup hint. Exit codes of `chapter_downloader.py`: 0 done/up to date, 2 nothing to continue from, 3 stopped on a failed page. `ChapterTools.isChapterFile` ignores `next_chapter.txt` (the downloader's bookmark; `loadNovelChapters` used to list it as a chapter). The closeRunnable does not close the app while `isBusy()`. **Written without being run on a device — test it there.**
- `app/src/main/assets/scripts/chapter_downloader.py` (v5.3: adds `--resume`, `find_resume_point()`: the highest chapter number by first line / file name, its `Source:` link; `run(skip_first=True)` opens it only to find the next link) and `delete_chapters.py` (unchanged, always run with `--yes`). `tests/chapter-tools.test.js` runs both for real against a local fake site / temp folder, and checks page, Kotlin, manifest and scripts agree.
- `app/src/full/java/.../SongNames.kt` — the text rules (`cleanFolder`, `cleanSongName`, `isWebLink`, `failureReason`), pure Kotlin; must give the same answers as `cleanFolderName` / `cleanSongName` in `song-download.js` (compared by `tests/kotlin-jvm.test.js`).
- `app/src/full/java/.../Id3Title.kt` — rewrites an MP3's title tag (ID3v2.3/2.4 TIT2, plus a trailing ID3v1 title) without ffmpeg, copying every other frame and the audio byte for byte; used when a staged song is named, because the app lists songs by their title tag (`readAudioTags`). Pure `java.io`.
- `app/src/main/java/.../AppUpdater.kt` + `app/src/main/assets/app-update.js` — the in-app updater: native half (GitHub Releases check, download, PackageInstaller) and the side-menu bar. Full description, contract and reasons: see **Auto-updater** below; every structural change goes in **Structure change log**.
- `app/src/main/assets/settings-file.js` — mirrors settings to `/storage/emulated/0/Novel/settings.txt`.
- `app/src/main/assets/version.js` — `APP_VERSION`.
- `app/src/main/assets/color-wheel.js` — Page/Text colour wheel.
- `app/src/main/assets/moon-theme.js` — fills the `[data-moon]` phase badges. The rest of the moon/space theme is CSS in `<style id="moon-theme">` in `index.html` (`.sky` starfield, ornaments, splash moon). Since v1.16.02 the `.sky` starfield is the pure-CSS parallax stars: each `.sky` holds `<i class="sk sk1|sk2|sk3">` layers (box-shadow stars from `--st1/2/3`, drifting up at different speeds); `reader.js` `setWelcome()` adds them when it rebuilds the loading screen's sky. Only `#night-lock-stage .sky` keeps the old still, twinkling stars, because the lock's secret puzzle star sits on those exact spots (`STAR_SPOTS`).
- **Two builds (`full` / `noaudio`)** — `app/build.gradle` has two product flavors (dimension `audio`). `full` is the app as it always was. `noaudio` has the **same application id and signing key** as `full` (only one can be installed; installing either over the other is an update that keeps chapters and settings), name "Novel Reader (No Audio)", and is made only by **overlays in `app/src/noaudio/`** — never by copying main files: `AndroidManifest.xml` (`tools:node="remove"` for `PlaybackService`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`), `res/values/strings.xml` (`app_name`), and `assets/audio-player.js` / `spotify-ui.js` / `song-download.js`, which replace the main files of the same name (a flavor's assets win over `main`). The `audio-player.js` there sets `window.NO_AUDIO = true`, never defines `window.NovelAudio` (so every `window.NovelAudio && …` in `reader.js` stays false) and hides `#audio-toggle`, `#audio-toggle-top`, `#audio-panel`, `#novel-picker-player-hint` and the "Volume keys in audio player" row; the other two are empty. Shared code only knows `BuildConfig.HAS_AUDIO` (`MainActivity.kt`: `connectNativePlayer()`, `runAudioScan()`, `songDownloader.warmUp()` and the notification prompt are skipped; `AppUpdater.kt`: picks the Release asset whose name has `noaudio` iff this is the no-audio build) and `window.NO_AUDIO` (`reader.js`: `toggleAudioPanel()` / `openAudioFromSwipe()` do nothing). **Anything new that belongs to the music player must keep working in both builds:** put new page code in `audio-player.js` / `spotify-ui.js` / `song-download.js` (or guard it with `window.NO_AUDIO`), new native code behind `BuildConfig.HAS_AUDIO`, and a new audio-only manifest entry in `src/noaudio/AndroidManifest.xml` as another `remove`. Since v1.16.01 the music Kotlin lives in `app/src/full/` (with the real `AudioBackend.kt`; `app/src/noaudio/` has an empty one with the same members) and media3 / youtubedl-android are `fullImplementation`, so the no-audio APK does not contain them. New native music code goes into `AudioBackend` (both versions of it) or another file under `app/src/full/`, never into `MainActivity.kt` directly. `tests/build-flavors.test.js` checks all of this.
- `MainActivity.kt` — Android host, hardcoded `novelRoot` (one subfolder per novel), `connectNativePlayer()`, `runAudioScan()`.
- `PlaybackService.kt` — Media3 foreground service, `QueueAwarePlayer`, notification controls.
- `NativeAudioEffects.kt` — native loudness boost (positive replay gain).
- `AdaptiveBrightness.kt` — the "Adaptive brightness" setting: light sensor → this window's brightness (log curve, smoothed). The Kotlin was written without being compiled or run; test it on a device.
- `NativeCrossfade.kt` — native crossfade: two ExoPlayers, equal-power ramp, session hand-over.
- `ReplayGainReader.kt` — reads ReplayGain tags from the file bytes (pure `java.io`, testable on a plain JVM).
- `tests/build-flavors.test.js` — the two builds: Gradle flavors, overlay manifest / assets, the `NO_AUDIO` / `HAS_AUDIO` guards, the updater's asset choice, the workflow's four artifacts and two Release files (9 checks)
- `tests/index-html.test.js` — structure of `index.html`: no id used twice (a `<style id>` clashing with an icon id once left the Home tab icon blank), every `<use href>` and every `svgIcon()`/`makeIcon()` name has a `<symbol>`, every script file is loaded
- `tests/app-update.test.js` — the updater: `plan()` for every state, the version rules run with the regexes taken out of `AppUpdater.kt`, page/Kotlin/manifest/workflow agreement, and the workflow's tag extraction run against the real `version.js` (12 checks). `AppUpdater.kt` itself needs a device.
- `tests/chapter-swipe.test.js` — the swipe-up gesture (9 checks)
- `tests/song-download.test.js` — link parsing, playlist/song-name cleaning, the wizard's state machine (steps, background download of the next song, Retry/Skip, name collisions, leaving deletes, late answers ignored; 26 checks in all), that the bridge names, script options, staging folder and scan filter agree between page, Kotlin and script, and that every element id the page looks up exists in `index.html`. The tab's own DOM code was only driven by hand in a headless browser with a fake phone, and `SongDownloader.kt` needs a device.
- `tests/kotlin-jvm.test.js` — the pure-Kotlin parts on a plain JVM (needs `kotlinc` on PATH or in `$KOTLINC`, else skipped): `Id3Title.kt` (`tests/jvm/Id3TitleTest.kt`: v2.3/v2.4, UTF-16 titles, ID3v1, no tag, damaged tags, and a real ffmpeg-made file when ffmpeg is installed) and `SongNames.kt` against the JS rules.
- `tests/audio-place-play.test.js` — `NovelAudio.playAfterRescan`: found and played inside its playlist, replaces what was playing, retries when a running scan missed the song, gives up after three scans (5 checks)
- `tests/spotify-tabs.test.js` — tab order, `stepView`, the bottom bar on Now playing, no Home download button, swipe switches tabs, text selection off (8 checks, on `tests/spotify-harness.js`)
- `tests/audio-playlist-play.test.js` — the playlist Play button: starts the playlist from its top song when the loaded song is not in it (8 checks, on `tests/audio-harness.js`)
- `tests/spotify-home.test.js` — the Home screen (greeting, tile/shelf plan, tap forwarding, delete confirm, covers; 11 checks) and `tests/spotify-covers.test.js` (covers survive a rescan, are drawn at 384 px so they stay sharp, come back after a failed art look-up with or without a rescan, and rows rebuilt mid-pass get covers; 7 checks), both on `tests/spotify-harness.js`, a small fake page for `spotify-ui.js`
- `tests/audio-gestures.test.js` — shuffle-starts-playing and `likeCurrent()` (8 checks; run with `node tests/audio-gestures.test.js`)
- `tests/audio-harness.js` — shared by the audio tests: boots `audio-player.js` with stubbed globals and a fake Android bridge
- `tests/audio-startup.test.js` — last-song restore and Bluetooth start-up (11 checks, with a fake Android bridge; run with `node tests/audio-startup.test.js`)
- `tests/audio-player.smoke.test.js` — `audio-player.js` loads under Node with stubbed globals; no playback-speed code remains (run with `node tests/audio-player.smoke.test.js`)

These are the only tests in the repo. Earlier notes mentioned tests for the audio
feature framework, crossfade and ReplayGain (JS and the Kotlin tag reader); those
files are not present, so that code
is currently unchecked by anything automated.

## v1.16.08 - chapter text bouncing up and down on its own

- `#topbar` now OVERLAYS the reader (`position:absolute`, hidden with a transform; `--topbar-h` is measured in JS by `syncTopbarHeight()` and added to `#reader`'s top padding). It used to collapse its `max-height` in the layout on scroll, which resized the scroll area; near the end of a chapter that clamped `scrollTop`, fired a scroll event and toggled the bar again, so the text bounced up and down.
- Opening the drawer with an empty chapter list (or one out of step with the search box) rebuilds it.

## v1.16.07 - menu / chapter stutter and visual glitch fixes

- Phone drawer: `#sidebar.collapsed { margin-left:-308px }` (desktop rule) also applied to the fixed phone drawer, so closing it snapped 308px left before the slide; now reset in the mobile block, and the closed drawer is `visibility:hidden` (its shadow used to bleed onto the left edge).
- `MainActivity.kt`: the nav bar is no longer hidden while the drawer is open (`HIDE_NAV_BAR_WHILE_MENU_OPEN`), because that resized the WebView mid-animation; focus changes no longer re-run `setupImmersiveMode()`; insets are only reported when they change.
- `reader.js`: `syncScrim()` only calls `setMenuOpen` on a real change (it ran on every `resize`); `openChapter()` no longer rebuilds the chapter list (`markActiveChapter()`); drawer centring uses `offsetTop` and runs after the slide starts; swiping to a next chapter that does not exist does nothing.
- Page flip: no `preserve-3d`/`backface-visibility`, `animation-fill-mode: backwards`, ends at `transform: none` (no leftover giant 3D layer).

## Version number

> **For any AI assistant / future chat working on this project:** bumping
> the version is part of every bug fix or feature. Do it automatically in
> the same change, without being asked, and state the new version in your
> reply.

The current version is shown at the bottom of the side menu (e.g. `v1.00.00`).
It lives in one place only: `APP_VERSION` in `app/src/main/assets/version.js`,
and you change it by hand — nothing bumps it automatically.

Format: `v MAJOR . MID . MINOR`

| Part | When it changes |
| --- | --- |
| **MAJOR** (the `1`) | Stays the same until *you* decide to change it |
| **MID** (middle) | +1 for a major update (e.g. a new feature), **or** when minor bug fixes pass 99. MINOR resets to `00` |
| **MINOR** (last) | +1 for every minor bug fix |

Examples: `v1.00.00` first tracked version → `v1.00.01` one small fix →
`v1.01.00` a new feature → `v1.01.99` then one more fix rolls over to
`v1.02.00`.

**Broken builds never change the version.** If a build fails or has to be
redone, the number stays as it is; only a real shipped fix or feature bumps
it. This is separate from Android's `versionCode`/`versionName` in
`app/build.gradle`, which follows the GitHub Actions run number so each APK
installs over the last one.

## Build trigger (GitHub Actions)

`.github/workflows/build-apk.yml` has two jobs. `check` runs on every push to
`main`/`master` and decides; `build` only runs when `check` outputs
`should_build=true`. A push builds when **either** holds:

1. it is a manual run (`workflow_dispatch`), or
2. a version number matching `v<digits>.<digits>.<digits>` appears in any pushed
   commit message (e.g. `v1.04.02: fix volume keys`).

Nothing else builds: there is no `[build]` / `[skip build]` switch and tags do not
trigger it (GitHub's own `[skip ci]` still skips the whole workflow). Commit
messages are passed to the script through environment variables, never
interpolated into the shell, so keep it that way. `versionCode` is
`GITHUB_RUN_NUMBER`; skipped pushes use up numbers, which only leaves gaps.

When you give the owner a change, suggest a commit message that starts with the
new `APP_VERSION` number (e.g. `v1.04.02`) so the push builds; for docs-only or
CI-only changes, suggest a message without a version number.

## Auto-updater (in-app updates from GitHub Releases)

**Status: written in v1.15.00, not yet run on a device.** Keep the checklist at the bottom of this section current.

**Goal:** the app finds out by itself that a newer build exists on GitHub, downloads it, and installs it over
the running copy, without the owner going to the Actions tab and hunting for an artifact.

**Why GitHub Releases and not Actions artifacts:** an Actions artifact needs a logged-in GitHub session to
download, so an app cannot fetch it. A Release asset has a public URL, and `api.github.com/repos/<owner>/<repo>/releases/latest`
answers without a token (the repo is public). So the workflow has to *publish a Release* for every real build.

### How it fits together

```
push with vX.Y.Z in the commit message
  -> build-apk.yml (check -> build) builds the signed release APK
  -> new last step "Publish GitHub Release": tag = APP_VERSION from version.js, asset = novel-reader-vX.Y.Z.apk
       (only when the real signing key was used, see "Decisions" below)

app (AppUpdater.kt, on a worker thread)
  check     GET releases/latest -> tag_name + the .apk asset (url, size, sha256 digest if given)
            newer than the installed APP_VERSION?  (numeric compare of MAJOR.MID.MINOR, never string compare)
  download  asset -> cacheDir/updates/<name>.part -> checked (size, and sha256 when GitHub gives one) -> .apk
  install   PackageInstaller session (no FileProvider needed) -> Android's own confirm screen
page (app-update.js)  shows a bar in the side menu: available / downloading % / ready / failed, plus the
                      "Update automatically" switch
```

### Contract between page and native

- Bridge (all in `MainActivity.kt`'s `AndroidBridge`, each a one-line forward to `appUpdater`):
  `checkForUpdate()` (a manual check: always answers, even "up to date"), `downloadUpdate()`, `installUpdate()`,
  `updateState(): String` (latest state JSON, `""` before the first), `getAutoUpdate(): Boolean`, `setAutoUpdate(on)`.
- Native -> page: `window.onUpdateState(json)`, `json = {"status","current","version","percent","message","manual"}`;
  `status` is one of `checking | uptodate | available | downloading | ready | needpermission | installing | failed`.
  `current` = installed version, `version` = the newer one (empty unless one exists), `percent` 0-100 while downloading.
- Auto behaviour (when `getAutoUpdate()` is on, default on): a check at app start at most every 6 h; if a newer
  build exists it is downloaded in the background **only on an unmetered network** (the APK is large because of the
  bundled yt-dlp/ffmpeg); the install itself always needs one tap, because Android requires the user to confirm
  an install made by a normal app (Android 12+ may skip the confirm screen for later updates, we ask for that with
  `USER_ACTION_NOT_REQUIRED` but cannot rely on it).
- Never installs while music plays or a song/chapter job is running: the page only offers "Install" and the
  owner decides; `isBusy()` (checking/downloading/installing) also keeps `closeRunnable` from closing the app.
- "Install unknown apps" must be allowed for this app once (`canRequestPackageInstalls()`); if not, status
  `needpermission` and `installUpdate()` opens the system settings page for it; coming back continues the install.

### Decisions and reasons

- **Compare by `APP_VERSION` (`vMAJOR.MID.MINOR`), not by `versionCode`.** That number is the one the owner sees and
  it already lives in one place (`version.js`); native code reads it from the asset, so there is no second copy to forget.
  Consequence: a *redone* build with the same number is not offered as an update (the version rules already say a
  redone build keeps its number). To force one, bump the minor number.
- **Release tag = `APP_VERSION`.** A redone build of the same version updates the existing release's asset
  (`gh release upload --clobber`) instead of failing on a duplicate tag.
- **Only publish a Release when the build was signed with the real key.** Android refuses an update signed with a
  different key; a debug-signed Release would be offered to every phone and then fail to install.
- **PackageInstaller instead of an `ACTION_VIEW` intent + FileProvider.** No extra manifest provider or xml file,
  works with the same permission, and reports success/failure back to us.
- **Plain `HttpURLConnection`, no new library.** Two GET requests do not justify a dependency (and every new
  library has cost a build in this project before: see the media3 note in `app/build.gradle`).
- **Release APK only** (not the debug one): it is what the owner installs, and `minifyEnabled` keeps it smaller.

### Checklist

- [x] Workflow publishes a Release (`build-apk.yml`, `permissions: contents: write`)
- [x] `AppUpdater.kt` (check, download, install, state)
- [x] Manifest: `REQUEST_INSTALL_PACKAGES`, `ACCESS_NETWORK_STATE`
- [x] `MainActivity.kt`: `appUpdater`, bridge methods, start-up check, `closeRunnable`, `onDestroy`
- [x] Page: `app-update.js` + `#update-bar` in `index.html`, tap on the version = manual check
- [x] `tests/app-update.test.js`
- [x] Version bump + README
- [ ] **Tested on a device** (nothing here has been run on a phone yet; the first update can only be tested
      by installing this build and then pushing a newer one)

## Structure change log

**Rule for every AI assistant / chat working here:** whenever you change the *structure* of the project (a new or
removed file, a renamed class, a new bridge method, a moved responsibility, a new workflow step, a changed contract
between page and native), add a line here in the same change: **date, what changed, and why**. Newest first.
Behaviour-only fixes do not need a line (the version number covers those).

- **v1.16.03 — New app icon (IconKitchen export).** The launcher icon is now PNG-based: `res/mipmap-*/ic_launcher_background.png`, `_foreground.png`, `_monochrome.png` (themed icon, Android 13+) plus the legacy `ic_launcher.png` and a round copy `ic_launcher_round.png` (circle-cropped from it); `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml` point at those. Removed the old vector `drawable/ic_launcher_foreground.xml` and the `ic_launcher_background` colour in `values/`, which nothing uses any more. Reason: replace the old moon-and-book icon with the new design.
- **v1.16.02 — Parallax stars replace the twinkling starfield.** `.sky` now holds three `.sk` layers (pure CSS, box-shadow stars, `mtStarMove`) instead of two gradient pseudo-elements; `setWelcome()` in `reader.js` creates them for the loading screen's sky. The Moonlit Lock's sky is excluded (its puzzle star needs fixed positions), so `tests/moon-puzzle.test.js` now reads the stars from `#night-lock-stage .sky::before/::after`. Reason: asked for the parallax look.
- **v1.16.01 — The no-audio APK no longer contains the music code or libraries.**
  - MOVED `PlaybackService`, `NativeCrossfade`, `NativeAudioEffects`, `ReplayGainReader`, `SongDownloader`, `SongNames`,
    `Id3Title` and `ic_stat_music.xml` from `app/src/main` to NEW `app/src/full/`. NEW `AudioBackend.kt` exists twice:
    the real one in `app/src/full/` (native player connection, library scan, cover art, serving `/audio/`, volume and
    Bluetooth helpers, song downloads - all code taken out of `MainActivity.kt`) and an empty one with the same members in
    `app/src/noaudio/`. `MainActivity.kt` only calls `audio.xxx`; the `@JavascriptInterface` bridge methods stay (they
    forward). `callPage`, `notifyError`, `hasStoragePermission`, `plainResponse`, `scaleToJpeg`, `audioRoot`, `appHost`,
    `appInForeground` became `internal` and `postToPage()` was added for it.
  - CHANGED `app/build.gradle`: media3 and youtubedl-android are `fullImplementation`. *Why:* those libraries (yt-dlp,
    Python, ffmpeg native libs) were almost all of the APK; the no-audio build is now the plain reader size.
  - The no-audio build also skips the volume-mute receiver, the 15 s night-lock pause check and creating `Novel/Audio`.
  - `tests/build-flavors.test.js` now checks the split; `song-download.test.js` / `kotlin-jvm.test.js` use the new paths.
  - NOT DONE (on purpose): the music CSS / `#audio-panel` markup in the shared `index.html` stays in both builds (hidden in
    no-audio); `reader.js` looks those elements up, so removing them needs `reader.js` changes. Not compiled where this
    was written: build it on GitHub Actions and watch for errors.
- **v1.16.00 — Two versions of the app: with and without the audio player.**
  - NEW product flavors `full` / `noaudio` in `app/build.gradle` (`BuildConfig.HAS_AUDIO`, `buildFeatures.buildConfig true`;
    `noaudio` has `versionNameSuffix '-noaudio'`, same application id as `full`). NEW folder `app/src/noaudio/`
    (manifest, `strings.xml`, three stub scripts) — see the project map. *Why:* a build of the reader that has no music
    player at all, from the same source, so a fix is made once and both builds get it.
  - CHANGED `.github/workflows/build-apk.yml`: builds all four APKs; artifacts `novel-reader-release-apk` / `-debug-apk`
    (full, names unchanged) and `novel-reader-noaudio-release-apk` / `-debug-apk`; each Release carries
    `novel-reader-<tag>.apk` (attached first, on its own) and `novel-reader-noaudio-<tag>.apk` (attached second). *Why the
    order:* installed copies older than this change take the *first* `.apk` of the newest Release.
  - CHANGED `AppUpdater.kt` asset choice (see above) and APK paths in the workflow / `tests/app-update.test.js` (now
    `apk/<flavor>/<type>/app-<flavor>-<type>.apk`).
  - (The Kotlin audio classes and libraries were still in the no-audio APK at this version; removed in v1.16.01.)
  - **Written without being built** (no Android SDK / Maven access where it was made): the first CI run is the real test.
- **v1.15.01 — Fetch moved into the menu, progress window.**
  - MOVED "Fetch new chapters" from a button under the last chapter (`#fetch-chapters-btn` in `#reader`, removed together
    with its CSS) to the last row of the chapter list in the side menu (`li.fetch-item`, `reader.js` `appendFetchItem()`).
    *Why:* at the end of a chapter the button sat at the very bottom of the page and could be covered by the system
    navigation bar; the menu is where the list of chapters is, and its bottom now also keeps clear of the bar.
  - NEW `#job-layer` progress window in `index.html` + `describeJob()` / `openJobWindow()` in `reader.js`. *Why:* the old
    button was the only progress display; a window can show count, newest chapter, elapsed time and the final result.
  - CHANGED `ChapterTools.kt` state JSON gets `latest` (newest chapter file name, `latestChapterName()`). *Why:* so the
    window can show which chapter just arrived without the page scanning the folder.
  - CHANGED `#reader` and `#chapter-list` bottom padding add `var(--nav-bar-height)` (already reported by `onNavBarInset`).
  - `chapterJob` / `fetchItemEl` / `jobOpen` in `reader.js` are `var`, not `let`: `renderChapterList()` can run before that
    block of the file has run, and a `let` would throw a TDZ error there.
- **v1.15.00 — Auto-updater.**
  - NEW `app/src/main/java/.../AppUpdater.kt` — all update logic native-side. *Why:* same split as `ChapterTools.kt` /
    `SongDownloader.kt` (one native class per feature, `MainActivity` only forwards), so it stays testable and removable.
  - NEW `app/src/main/assets/app-update.js` + `#update-bar` in `index.html` — the side-menu bar. *Why:* own file instead of
    more code in `reader.js` (already very large); loaded after `reader.js` so it can use the themed dialog.
  - NEW `tests/app-update.test.js`. *Why:* every feature here has a test file that checks page, Kotlin, manifest and workflow agree.
  - CHANGED `.github/workflows/build-apk.yml` — last step publishes a GitHub Release with the APK. *Why:* an app cannot
    download Actions artifacts (login needed); a Release asset has a public URL.
  - CHANGED `AndroidManifest.xml` — `REQUEST_INSTALL_PACKAGES` (install the downloaded APK), `ACCESS_NETWORK_STATE`
    (don't auto-download on mobile data).
  - `AppUpdater` is built in a property initializer but only touches the activity in `start()` (called from `onCreate`), and its fields are `by lazy`: `ComponentActivity` has no Context yet while its properties are initialised. `appUpdater` has an explicit type (the untyped `chapterTools` / `termuxPermissionLauncher` pair caused a "recursive problem" build error in v1.14.00).
  - CHANGED `MainActivity.kt` — new `appUpdater` (same pattern as `chapterTools`), 6 bridge methods, `isBusy()` in `closeRunnable`.

## Packaging rule for generated packages

Every zip package generated for this app must contain **one top-level folder
named `novelreader`**, with the whole project inside it (`app/`, `.github/`,
`README.md`, ...). Do not use other folder names such as `Novel-Reader-2-master`.
When uploading to GitHub, copy the *contents* of `novelreader/` into the repo
root so that `app/src/main/assets/index.html` and `.github/workflows/` sit at the
top level of the repo.

## Chapter format and ordering

Chapter files are read either in the original `chapter_downloader.py`
format (title / `Source:` line / `====` separator / body; the `Source:`
line is skipped and never shown) or as plain
text files — either works.

**Chapter order** comes from the chapter number in each file's actual
title (the first line of its content — e.g. "Chapter 2004: Seeds of
Rebellion"), not from the filename or whatever order the filesystem/Files
app happens to list them in. Renaming files, an inconsistently-named
download batch, or the OS returning them in a different order won't
change reading order as long as the real title still has a number in it.
Chapters with no number in their title (a Prologue/Epilogue, say) sort
after every numbered chapter, in filename order.

## Settings file

Saved settings (appearance, music player, reading-session limits, last novel)
are mirrored to `/storage/emulated/0/Novel/settings.txt` and read back on
startup (see `app/src/main/assets/settings-file.js`). One `key = value` per
line, values as JSON; lines starting with `#` are comments. Edit it while the
app is closed; delete a line to reset that setting.

## Audio player architecture

> **NOTE:** the feature list below was **proposed, not specified.** This
> README originally said only "music player removed entirely" and
> contained no feature list, so this is a starting point to be edited
> rather than a requirement that came from anywhere. Change it freely.

The goal is a hybrid: **VLC's playback reliability with Spotify's user
experience.** Two playback engines share one UI/queue: a WebView `<audio>`
element (works everywhere, including outside the Android app) and a real
ExoPlayer instance running in a Media3 foreground service (true background
playback, lock-screen/notification controls). The app starts on the
former and switches to the latter automatically the moment it's ready —
mid-playback, at the same position, inaudibly. See `audio-player.js`'s
top-of-file comment for the architecture, and `PlaybackService.kt` /
`MainActivity.kt`'s `connectNativePlayer()` for the native half.

### Audio player feature status

**From VLC — playback that just works**

| Feature | Status |
| --- | --- |
| Broad format support (mp3, m4a/aac, flac, ogg, opus, wav) | **Working** |
| Near-gapless playback (next track pre-buffered) | **Working**¹ |
| Playback speed with pitch preservation | Removed — the speed control is gone; playback is always 1× |
| Volume normalisation (replay gain) | **Working**⁴ — off / track / album, from the ReplayGain tags in your files |
| Resume-at-position per track | Removed — every track starts at 0 (only a live engine hand-off keeps its position) |
| Remember the last song | **Working**⁶ — saved as `lastTrackId` in the audio prefs (so in `settings.txt`) every time a track starts; the next launch's first scan (`MediaLibrary.onScanned`) makes it the current song, not started, from 0. Dropped back to "All songs" if it is outside the saved playlist; ignored if the file is gone |
| Start by itself over Bluetooth | **Working**⁶ — `StartupPlayback` in `audio-player.js` waits for the first library scan *and* the native player, then, if `AndroidBridge.isBluetoothAudioConnected()` is true, plays the current song (or the first in the queue). Once per page load; skipped for an empty library or if something is already playing |
| A-B repeat | **Working** — A / B buttons under the seek bar |
| Graceful handling of unplayable files (skip, don't stall) | **Working** |

**From Spotify — how it feels to use**

| Feature | Status |
| --- | --- |
| Library scan (native folder scan + tags) | **Working** |
| Playlists via folders (a subfolder in Audio/ = a playlist) | **Working** |
| Curated playlists (hand-picked, not tied to a folder) | **Working** — "New playlist" in the Library, plus add-to-playlist |
| Visible "up next" queue | **Working** |
| Shuffle (real Fisher-Yates) + repeat (off / all / one) | **Working** — tapping shuffle (either shuffle button) while nothing plays turns it on *and* starts a random song (`setShuffle(true, false)` so a paused/remembered song is not pinned first); while playing it only reshuffles; turning it off never starts anything |
| Double-tap to like | **Working** — `reader.js` (touchend handler): two taps within 280 ms and 48 px in the middle 40% × 40% of the reading pane call `NovelAudio.likeCurrent()` (add-only) and show the `#like-pop` heart. The first tap there is held back 280 ms so the double tap doesn't also scroll the page; this delay applies only while a song is current (`hasCurrentTrack()`). **The gesture wiring in `reader.js` is not covered by a test** (only the player half is); try it on a device |
| Swipe up on the chapter switcher | **Working** — `chapter-swipe.js` (attached by `reader.js`, loaded before it): listens on the whole document; a touch that starts on `#bottom-nav` (the Previous / Next bar), or within 16 px of it, and travels up at least 30 px steeper than 50° from horizontal opens the music panel, but only while no menu is open. Judged from the last position seen, so it still works when the browser takes over the drag and cancels the touch. Covered by `tests/chapter-swipe.test.js`; the wiring in `reader.js` is not, so try it on a device |
| Swipe up on the library ("Switch novel" screen) | **Working** — the same `chapter-swipe.js`, attached a second time by `reader.js` to `#novel-picker-player-hint`, a transparent handle fixed to the bottom of the library (it only shows while the library is open). A swipe up that starts on it, or within 16 px, opens the music panel *on top of* the library: while the library is open `body.picker-open` lifts `#audio-panel` above it (z 160 vs 150). Back, the ✕ or the ✕ or Back closes the player and returns to the library (`handleBack` closes the panel before the library; a sideways swipe no longer closes it, it switches tabs). Both swipe-up openings (this one and the chapter bar) make the panel rise from the bottom: `reader.js` `setAudioEntrance(true)` adds `.from-bottom` (translateY instead of the usual translateX from the right) while the panel is still hidden; the 🎧 buttons remove it so they still slide in from the right. The chapter-bar swipe is switched off while the library is open so the two never both fire. **The wiring in `reader.js` is not covered by a test**; try it on a device |
| Now-playing bar with artwork, seek scrubber | **Working** |
| Crossfade between tracks | **Working**⁵ — 🎧 panel → Crossfade slider, 1–12 s (native engine: built, see footnote) |
| Recently played / liked tracks | **Working** — heart button on the now-playing card; "Recently played" and "Liked" in the Library |

**Reader-specific / background playback**

| Feature | Status |
| --- | --- |
| Sleep timer (fixed minutes, or end-of-track), with a fade-out | **Working** |
| Auto-pause when a reading-break reminder appears, and resume on dismiss | **Working** |
| True background playback (screen off, app switched away) | **Working** |
| System media notification (artwork, title/artist, play/pause) | **Working** |
| Notification Next/Previous buttons | **Working**³ |
| Lock-screen transport controls, Bluetooth/headset buttons | **Working** |
| Audio-focus handling (ducks/pauses for calls, other apps) | **Working** |
| Pauses automatically when headphones/Bluetooth disconnect | **Working** |

Audio files are expected in `/storage/emulated/0/Novel/Audio` (created
automatically on first scan if it doesn't exist). Tap 🎧 → "Scan the sky" to load it.

**Playlists** are just subfolders of `Audio/` — no separate playlist
file or in-app "create playlist" step. A folder's name becomes the
playlist name shown in the picker, and every audio file inside it
(nested subfolders included) belongs to that playlist:

```text
Novel/Audio/
  Lo-fi Focus/2AM.mp3        -> playlist "Lo-fi Focus"
  Lo-fi Focus/Rain.mp3       -> playlist "Lo-fi Focus"
  Podcasts/Ep1/part1.mp3     -> playlist "Podcasts" (still one level of
                                 grouping — a folder inside a playlist
                                 folder doesn't create a nested playlist)
  standalone-track.mp3       -> not in a playlist
```

The 🎧 panel's "Playlist" dropdown (hidden entirely when your library
has no subfolders, so it isn't clutter for a flat collection) switches
between "All songs" and each folder found — picking one rebuilds the
queue from just those tracks, so shuffle, repeat, and next/previous all
stay within it. A file sitting directly in `Audio/` (not in any
subfolder) still plays fine under "All songs", it just has no playlist
of its own to filter down to. While viewing "All songs" with more than
one playlist present, each row in the queue shows a small tag (shown in
capitals) naming which playlist it came from.

¹ "Near"-gapless: the next track's file is pre-buffered while the
current one plays, which removes the network/disk delay that causes
most audible gaps, but the transition is still a normal src-swap rather
than a sample-accurate crossfade-capable handoff.

² The native engine turns quiet tracks up with Android's `LoudnessEnhancer` on
ExoPlayer's audio session (`NativeAudioEffects.kt`); the WebView engine can
only turn a track down. **That native half was written without being compiled
or run** — test it on a device before relying on it.

³ ExoPlayer only ever holds one track at a time (JS owns the queue —
see `audio-player.js`'s architecture note), so it normally has no
"next item" to report and the standard notification omits those
buttons entirely. `PlaybackService.kt`'s `QueueAwarePlayer` — a
`ForwardingPlayer` that always reports Next/Previous as available and
routes taps back into the JS queue — is what makes them show up and
work despite that.

⁴ **Volume normalisation.** 🎧 panel → **Normalise**: Off / Track / Album. It
reads the ReplayGain tags already in your files (it does not analyse audio):
MP3/AAC with ID3v2 (`TXXX`) or APEv2 tags, FLAC and Ogg Vorbis/Opus comments
(Opus `R128_*_GAIN` too), and iTunes-style M4A atoms. The number next to the
selector is what is being applied to the current track; "no tag" means the file
has none and plays unchanged. Louder-than-normal tracks are turned down; a
quieter track is turned *up* only by the background (native) player, and never
past the point where its tagged peak would clip. Tag your files with a tool such
as foobar2000, MP3Gain, rsgain or beets. Tags are read when you tap **Rescan**.
`tests/replaygain.test.js` checks the gain maths; `tests/replaygain-reader/run.sh`
checks the tag reader against real files made with ffmpeg.

⁵ **Crossfade.** 🎧 panel → **Crossfade** slider: Off, or 1–12 s. The end of a
track overlaps the start of the next on an equal-power curve (loudness stays
steady through the overlap), and each track keeps its own replay-gain level. It
is skipped for repeat-one, the "stop at end of track" sleep mode, an A-B loop,
or a timed sleep that ends inside the overlap; a track shorter than twice the
setting crossfades over half its length. Pausing, seeking or choosing another
track ends the overlap at once. WebView engine: a second `<audio>` element and
two timed volume ramps. Native engine: a second ExoPlayer in `PlaybackService`
(`NativeCrossfade.kt`) that takes over the media session the moment the overlap
starts, sharing the audio session so the loudness boost covers both players. **The
Kotlin half was written without being compiled or run** — test it on a device
before relying on it.
`tests/crossfade.test.js` checks the JS side.

⁶ `isBluetoothAudioConnected()` (MainActivity.kt) looks for a Bluetooth music output in
`AudioManager.getDevices()` (A2DP, hearing aid, BLE headset/speaker; not the phone-call SCO link),
which needs no permission. **That Kotlin half was written without being compiled or run** — test
it on a device with a real Bluetooth device before relying on it.

## Audio feature framework

The optional audio features all hang off one small framework in
`audio-player.js` (section **7b. AUDIO FEATURES FRAMEWORK**), so adding or
finishing one doesn't mean threading changes through both engines.

**How it works.** The engines and queue stay feature-agnostic; they only
announce what happened, and feature *modules* react. Each module is a plain
object passed to `AudioFeatures.register()`:

```js
{
  id: 'abRepeat', label: 'A-B repeat', status: 'logic-ready',
  defaults: { a: null, b: null },   // per-feature state -> state.features[id]
  persistKeys: [],                  // optional; omit = save all, [] = save none
  trackStart(track) {}  trackEnd(track) {}  progress({positionSec, durationSec}) {}
  engineChanged(engine) {}  libraryChanged() {}
  outputGain(track) {}              // linear multiplier <= 1, folded into gain()
}
```

Every hook is optional and wrapped in try/catch, so a broken feature can
never stall playback. Per-feature state is saved inside the existing audio
prefs blob (so it is mirrored to `settings.txt` for free) and restored by
`Prefs.load()`; restore only accepts keys the module declares, with the same
type as the default. Modules are reachable as `NovelAudio.features.<id>`, and
`NovelAudio.features.describe()` lists them with their status.

**Where the hooks fire** (all one-liners in the core): `trackStart` — in each
engine's `play()` when a new track loads; `progress` — the WebView
`timeupdate` event (~4 Hz) and the native progress callback (~2 Hz, every 500 ms);
`trackEnd` — `handleTrackEnded()`; `engineChanged` — `_switchToNative()`;
`libraryChanged` — after a scan.

**Status vocabulary** — `working` (behaviour + UI), `logic-ready` (works
through the JS API, no control yet), `framework` (plumbing in place, needs
data or native support), `stub` (stores a value, nothing consumes it),
`planned` (hook exists, behaviour not written).

| Module (`NovelAudio.features.…`) | Status | What exists | Next step |
| --- | --- | --- | --- |
| `abRepeat` | working | `setA()`, `setB()`, `clear()`, `get()`; loops via `AudioEngine.seek()`; cleared on every new track; never persisted. Loop can overshoot B by up to ~0.5 s (progress rate) | A/B buttons are in place under the seek bar. Possible later: a marker on the seek bar. Frame-accurate looping would need a native `ClippingMediaSource` |
| `replayGain` | working | `setMode('off'/'track'/'album')`, `describe(track)` for the UI. Cuts go through `gain()`; boosts go to the native `LoudnessEnhancer`; honours the track/album peak so it never clips. Tags are read natively by `ReplayGainReader.kt` and added to each scanned track as `replayGainTrackDb` / `replayGainAlbumDb` / `replayGainPeak` / `replayGainAlbumPeak` | Test on a device (see footnote ⁴). Possible later: pre-amp for untagged tracks, an in-app scanner that computes gain for files with no tags |
| `crossfade` | working | `setSeconds()` (0–12, whole seconds), persisted; `curve(t)` = equal-power fade. When the track is within `seconds + 0.5 s` of its end it calls `AudioEngine.beginCrossfade(nextId, seconds)`; the engine returns `false` to be asked again next tick. On success the queue/state move to the next track immediately and the engine fades the old one out underneath. WebView: second `<audio>` + timed ramps. Native: second ExoPlayer (`NativeCrossfade.kt`) | Test the native half on a device (see footnote ⁵). Possible later: per-track fade-out points, a gapless (no-fade) mode |
| `history` | working | Newest-first, deduped, capped at 100, persisted; virtual playlist `@recent` | Done: "Recently played" appears in the Library |
| `likes` | working | `toggle(id?)`, `isLiked()`, `getIds()`; virtual playlist `@liked` | Done: heart button on the now-playing card |
| `customPlaylists` | working | `create/remove/addTracks/removeTrack/list`; virtual playlist `@list:<id>` | Done: "New playlist" editor and picker entries. Possible later: drag to reorder |
| `nativeEffects` | framework | Pushes the replay-gain boost to the native side on engine switch and track start | Verify on a device (see footnote ²) |

**Virtual playlists.** `state.activePlaylist` may be `'all'`, a folder name,
or `'@recent'`, `'@liked'`, `'@list:<id>'`. `MediaLibrary.currentSelectionIds()`
resolves the virtual ones through `AudioFeatures.selectionFor()`, dropping any
track no longer in the library, so shuffle/repeat/next/previous work on them
unchanged.

**Native bridge added for this** (Kotlin side in `NativeAudioEffects.kt`,
created and released by `PlaybackService`): `nativeAudioSetBoostDb(db)`.
`NativeAudioEffects` keeps the last boost and re-applies it if the audio
session changes or the service restarts.

**Native bridge for crossfade:** `nativeAudioCrossfade(path, title, artist, album,
seconds, outGain, inGain)` always ends with the new track playing (it just switches
if it cannot overlap) and starts playback itself. `PlaybackService.crossfade`
(`NativeCrossfade`) owns two ExoPlayers that share one audio session; only the
active one handles audio focus and sits in the `MediaSession`. During an overlap
`nativeAudioSetVolume` only updates the incoming track's target level. The progress
poll in `MainActivity` runs every 500 ms (it was 1000 ms) so the trigger is timely.

**Adding a feature:** register a module (copy `likes` for plain data, or
`abRepeat` for something that reacts to playback), list it in the table above
with an honest status, and add checks to `tests/audio-features.test.js`.

**Crossfade checks.** `tests/crossfade.test.js` covers the trigger rules, the equal-power curve, the WebView engine's two-element ramp (with a fake clock), the native bridge call, and the guards against stale progress/ended reports from the old track. Run it from the project root: `node tests/crossfade.test.js`.

**Tests.** `tests/audio-features.test.js` loads `audio-player.js` under Node
with stubbed browser globals and checks the framework (registry, persistence,
A-B loop, replay-gain maths, virtual playlists, crossfade trigger). Run it from the project root: `node tests/audio-features.test.js`.
It cannot exercise the Kotlin side or real audio.

**Colour wheel.** The Page and Text colour swatches in the Reading panel open a
colour wheel (`color-wheel.js`: hue/saturation wheel, brightness slider, hex field)
instead of the system colour dialog. The native colour inputs stay in the page as
the source of truth, so saving, recent colours and presets work as before.

## To be done (requested, NOT started)

Added 2026-10-27 at the owner's request. **Nothing below has been started; do not begin one unless the owner asks.**
When one is started: give it its own section here, and log every structure change with its reason in
**Structure change log**. The notes under each item are ideas and open questions, not decisions.

1. **Spotify-style music part as a separate app.** Split the music player (the 🎧 panel: `audio-player.js`,
   `spotify-*.js`, `PlaybackService.kt`, `SongDownloader.kt` and friends) out of this reader into its own app.
   Open: new Gradle module or new repo; its own `applicationId` and its own Release for the in-app updater
   (`AppUpdater.kt` reads one repo's "latest" Release, so two apps need two tags/repos); how both apps share the
   `Novel/Audio` folder and the settings file; what the reader keeps (nothing of the music UI).
2. **Markdown file reading.** Open `.md` files and render them (headings, lists, code blocks, links, tables).
   Open: where files come from (a folder next to `Novel/`, or a file picker); whether it reuses the chapter reader's
   themes and font settings.
3. **Text file reader.** Open any `.txt` file, not only chapter folders. Open: how it differs from a novel
   (no chapter list; remember the scroll position per file).
4. **PDF launcher with a dark-mode converter.** List/open PDFs and show them with dark colours. Open: render with
   Android's `PdfRenderer` and invert/tint the pages (fast, images get inverted too) versus producing a converted
   dark copy; keeping photos un-inverted; remembering the page.
5. **Coder: a code editor for C++, Java, HTML, JS, CSS and Python.** Knows each language's keywords (highlighting,
   completion) and has extra keys for what a phone keyboard makes awkward: Tab and the symbols `{ } ( ) [ ] ; : < > = " ' / \ | & _`
   as a custom keyboard row or Termux-style extra-keys bar. Either inside this app, or a separate app that also runs the
   code in Termux and shows the output.
   Open: separate app or part of the reader; the Termux run could reuse `ChapterTools.kt` (RUN_COMMAND intent, result
   PendingIntent, the progress/result window) with a compiler or interpreter per language (`g++`, `javac`/`java`,
   `python`, `node`; HTML/CSS shown in a WebView instead); an editor view that stays fast on large files.

## AI assistant instructions

- **Bump the version automatically** in the same change for every real bug fix or feature. State the new version in your reply. Follow `Agent.md#version-number`.
- **Broken builds never change the version.** If a build fails or is redone, leave the number alone.
- **Update `README.md`** for user-facing changes: setup, build steps, gestures, settings, visible features.
- **Update `Agent.md`** for internal changes: architecture, feature framework, native bridge, tests, versioning, packaging.
- **Keep tests updated.** Add or adjust checks in `tests/` when behaviour changes.
- **Follow the packaging rule.** Generated zips must contain one top-level folder named `novelreader`; GitHub uploads must put `app/src/main/assets/index.html` and `.github/workflows/` at repo root.
- **Log structure changes.** Any new/removed/renamed file, class, bridge method, workflow step or page<->native contract gets a dated line with the *reason* in `Agent.md#structure-change-log`, in the same change.
- **Suggest a commit message.** Start it with the new version (e.g. `v1.04.02: fix volume keys`) so the push builds. Docs/CI-only changes get a message with no version number, See `Agent.md#build-trigger-github-actions`.
- **Do not commit keystores.** Update signing is handled through GitHub secrets; see the "Signing and updates" section of `README.md`.