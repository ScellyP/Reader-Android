# Novel Reader — Android App

A native Android app for reading novels stored as `.txt` chapter files, with a
built-in music player, reading colours, bookmarks and a reading-session timer.
Your novels, bookmarks and settings stay on your phone, and reading needs no account and no
internet. The internet is only used for app updates and song downloads (and by Termux for
**Fetch new chapters**).

**Contents**

- [Quick start](#quick-start)
- [Download the APK](#download-the-apk)
- [Updating the app](#updating-the-app)
- [Setting up your chapters folder](#setting-up-your-chapters-folder)
- [Using the app](#using-the-app)
- [Audio player](#audio-player)
- [Download songs](#download-songs)
- [Library (novel selector)](#library-novel-selector)
- [Settings, screen timeout and auto-close](#settings-file)
- [Version number](#version-number)
- [Security](#security)
- [For developers](#for-developers)

## Quick start

1. [Download the APK](#download-the-apk) from the repo's **Releases** page.
2. Install it.
3. Make one folder per novel inside `Novel` on your phone's internal storage (for example
   `Novel/My Novel`) and put that novel's `.txt` chapters in it.
4. Open the app, tap **Allow access to your novels**, pick the novel, and start reading.

## Download the APK

The easy way is the **Releases** page. You get the APK directly: no zip to unpack, no
computer, and no GitHub account needed.

1. On your phone, open
   [github.com/Chirag-S-Reddy/Reader-Android/releases/latest](https://github.com/Chirag-S-Reddy/Reader-Android/releases/latest).
2. Under **Assets**, tap the file you want. There are two versions of the app (see
   [Two versions](#two-versions)):
   **`novel-reader-vX.XX.XX.apk`** (with the audio player) or
   **`novel-reader-noaudio-vX.XX.XX.apk`** (without it, the small one).
3. When the download finishes, tap it to install. The first time, Android asks you to allow
   **"install unknown apps"** for your browser or file manager. Allow it, then finish the install.

You only have to do this once: after that the app [updates itself](#updating-the-app).

**No Release, or not the build you wanted?** A Release is only published for builds signed with
the real key (see *Signing and updates*), so a test build or a branch build has none. Those
are on the repo's **Actions** tab instead: open the **Build APK** workflow, pick the newest run with a
green check, and tap an artifact under **Artifacts** at the bottom (`novel-reader-debug-apk`
or `novel-reader-noaudio-debug-apk`). That downloads a `.zip`, so unzip it in your file manager
and install the `.apk` inside. GitHub only lets signed-in users download Actions artifacts.
If there is no **Artifacts** section, that run skipped the build or its files have expired: pick another run.

## Two versions

Every build now makes two versions of the app from the same source:

| | With audio player | Without audio player |
| --- | --- | --- |
| Name on the phone | Novel Reader (New) | Novel Reader (No Audio) |
| Release file | `novel-reader-vX.XX.XX.apk` | `novel-reader-noaudio-vX.XX.XX.apk` |
| Actions artifact | `novel-reader-release-apk` / `-debug-apk` | `novel-reader-noaudio-release-apk` / `-debug-apk` |
| Music button, music panel, Download songs, double-tap like, swipe-up to the player | yes | no |
| Music permissions (notifications, background playback) | yes | no |
| Music code and libraries inside the APK (media3, yt-dlp, Python, ffmpeg) | yes | no - this one is the small APK |

Both versions are the same app on the phone (same app id, same signing key), so only one can be installed at a
time. To switch, just install the other APK over the one you have: your chapters, bookmarks and settings stay. Each
one updates itself from the same GitHub Release, using its own file, so it stays the version you chose. The version
number is the same for both.

## Updating the app

**In the app (from v1.15.00):** the app checks GitHub for a newer version when it starts (at most every 6 hours).
When there is one, a bar appears at the bottom of the side menu:

1. **Update available** — on Wi-Fi the app downloads it by itself in the background (on mobile data it waits
   for you to tap **Download**, because the file is large).
2. **Install** — tap it. Android asks you to confirm the install (and, the first time, to allow *Install unknown
   apps* for Novel Reader; the app takes you to that settings page and continues when you come back).
3. The app restarts on the new version. Your chapters, bookmarks and settings stay.

Tap the **version number** at the very bottom of the side menu to check right now. The bar also has an
**Update automatically** switch; turn it off if you only want to check by hand.

The first update this way only works from a build that already contains the updater, so install v1.15.00 by hand
once (steps above). Updates only appear for builds that were signed with the real key (see *Signing and updates*).

**By hand (always possible):** download the newest APK from the [Releases page](#download-the-apk) and install it
over the old one. Your chapters, bookmarks and settings stay.

If Android refuses to install it as an update, uninstall the app once and
install again. Your settings come back from `Novel/settings.txt`.

## Setting up your chapters folder

1. On your phone, open any file manager app and go to **Internal storage** (the root of your
   phone's storage, not an SD card).
2. Open the app once and tap **Allow access to your novels**. Android takes you to a permission
   screen; enable **"Allow access to manage all files"** (or similarly worded) for Novel Reader,
   then go back. The app creates `/storage/emulated/0/Novel` (and `Novel/Audio` for music) for you.
3. Inside `Novel`, make **one folder per novel**, named after the novel, for example
   `/storage/emulated/0/Novel/Shadow Slave`. Every folder in `Novel` is a novel in the library,
   except `Audio` (the music) and folders whose name starts with a dot.
4. Put the novel's `.txt` chapter files directly inside its folder. A picture named `cover.jpg`
   in the same folder becomes its cover (see [Library](#library-novel-selector)).
5. Open the app: the library shows one card per novel. The app reads a novel's `.txt` files each
   time you open it, so there is nothing to pick again.

**Note:** the folder is hardcoded. To point the app somewhere else, change the
path in `MainActivity.kt` (search for `novelRoot`) and rebuild.

## Using the app

1. Put each novel's `.txt` chapter files in its own folder inside `/storage/emulated/0/Novel`
   (see "Setting up your chapters folder" above).
2. Open the app, tap **"Allow access to your novels"** the first time to
   allow it to read those folders.
3. Pick a novel in the library. Its chapters load into the sidebar automatically, sorted naturally.
   Tap one to read. Whenever the menu opens, the list scrolls so the
   chapter you're on sits near the top (for the last chapters of a
   novel it sits wherever the end of the list allows, still in view).
4. Use Prev/Next (top bar or bottom of chapter) to navigate, adjust
   font size/family in the top bar, and search chapters via the filter
   box in the sidebar.
5. Reading colours (🎨), bookmarks (🔖) and the session timer (⏱) live
   together in the sidebar header, next to the "Novels" title.

### Chapter files and order

Chapter files can be plain `.txt`, or the `chapter_downloader.py` format (a
title line, an optional `Source:` line, a `====` separator, then the text).
Reading order comes from the chapter number in each file's **title** (the first
line, e.g. `Chapter 2004: Seeds of Rebellion`), not from the file name, so
renaming files or a differently sorted Files app won't shuffle your novel.
Chapters with no number (a Prologue or Epilogue) go after all numbered ones, in
file-name order.

### First launch

The app asks for **notification access** on Android 13+ (so the music
notification can show) and for **all-files access** via the *Allow access to
your novels* button. A short splash plays, then a "Your library is loading" screen
shows until your chapters are ready.

### Gestures

| Gesture | What it does |
| --- | --- |
| Tap the **top-right** quarter of the page | Scroll up |
| Tap the **bottom-right** quarter of the page | Scroll down |
| Tap anywhere on the **left half** | Nothing — left free for reading and selecting text |
| **Swipe left → right** (starting in the left half) | Open the chapter menu |
| **Swipe right → left** | Close the menu if open, otherwise next chapter |
| **Long-press** a paragraph | Bookmark that exact spot |
| **Double-tap** the middle of the page | Add the current song to **Liked** (a heart pops up). It only adds, never removes, so a stray double tap can't undo a like; the heart button in the player still toggles. Works for a paused song too, and does nothing when no song is loaded |

When a song is loaded, a tap in the middle of the page waits about a quarter of a
second before it scrolls, so that a double tap doesn't scroll as well. Taps
elsewhere scroll straight away.

While any menu is open (the chapter drawer or any popup panel), page
gestures are suspended. A tap outside an open menu only closes it — it
never paginates, scrolls, or changes chapter.

### Volume buttons

While reading, **Volume Up / Down scroll the page** (same distance as a tap).
They turn themselves off — and change the normal media volume instead — whenever
a menu is open (the chapter drawer or any popup panel, including the audio
player; the audio panel's volume bar follows along). You can also switch the
scrolling off for good with **Volume button scroll** in the 🎨 panel; then the
buttons always change the volume.

**Volume keys in audio player** (🎨 panel, right under Smart scroll) is on by
default: with the audio player open, the buttons change the media volume. Switch
it off, and they keep scrolling the page even while the audio player is open (any
other open menu still gives them to the volume). The setting is saved in
`settings.txt` as `audioVolumeKeys`.

How far a tap-to-scroll moves the page is adjustable: 🎨 → **Tap scroll** (in the same panel as the reading colours), measured in lines of
the current text rather than a fixed screen fraction, so it stays
consistent across font sizes and devices.

### Reading panel (🎨)

Open it with the 🎨 button in the sidebar header. The font family is chosen
separately from the dropdown in the top bar.

| Control | What it does |
| --- | --- |
| **Preset** (Dark / Light) | One-tap colour schemes for the page and text |
| **Page** / **Text** | Open a colour wheel (hue and saturation, brightness slider, hex field). The six most recent colours for each are kept as swatches under it |
| **Line height** | Space between lines (1.2 to 2.6) |
| **Letter spacing** | Space between letters (-0.5 to 3) |
| **Page turn** | How long the page-flip animation takes when you change chapter (0.2 s to 3 s); jumping several chapters flips a little longer |
| **Smart scroll** | Off by default. A tap scrolls just far enough to bring the paragraph cut off at the screen edge fully into view, so you never stop mid-sentence. While it is on, **Tap scroll** is greyed out |
| **Volume keys in audio player** | See [Volume buttons](#volume-buttons) |
| **Volume button scroll** | See [Volume buttons](#volume-buttons) |
| **Adaptive brightness** | Off by default. The screen follows the phone's light sensor: full brightness in strong light, dimmest in a dark room, with smooth changes in between. It only changes this app's brightness, not the phone's setting, and switching it off hands brightness back to the phone. Saved in `settings.txt` as `adaptiveBrightness`. If the phone has no light sensor the switch stays off. |
| **Tap scroll** | How many lines a tap moves the page (3 to 30) |
| **Reset to default** | Puts the reading settings back to their defaults |

The menu and button colours follow your page and text colours. While you drag
any slider in this panel (or the reading-timer panel), everything else fades
out so you can see the text change underneath; letting go brings it back.

### Bookmarks (🔖)

Bookmarks are kept per novel. Open the panel with the 🔖 button in the sidebar
header, then tap **Bookmark this chapter** to save the chapter you're on, or
**press and hold any paragraph** while reading to save that exact spot. Saved
bookmarks are listed in the panel.

### Fetch new chapters

Open the side menu: the last entry after the final chapter is **Fetch new chapters**.
Tap it and the app runs the chapter downloader in **Termux**, in the background (no
Termux window opens). It takes the link the newest chapter was downloaded from (the
`Source:` line inside that chapter's file), opens that page only to find the link to
the next chapter, and downloads everything after it, up to the latest. That first page
is not saved again.

A **progress window** opens and shows how many chapters have arrived, the newest one,
and how long it has been running. **Hide** closes the window while the download carries
on (the menu entry keeps counting; tap it to bring the window back). When it is done the
novel is read again and the window (or, if you hid it, a message) tells you how many new
chapters there are, or that you are up to date. While it runs, the app does not close itself.

The same thing from Termux: `python chapter_downloader.py --resume -o /storage/emulated/0/Novel/<novel>`
(the app puts `chapter_downloader.py` and `delete_chapters.py` straight into your `Novel`
folder when it starts, and refreshes them before each run, so edit the copies in the repo
under `app/src/main/assets/scripts/`, not the ones in `Novel`).

**One-time setup in Termux** (install Termux from F-Droid or GitHub):

```text
pkg install python
pip install requests beautifulsoup4
termux-setup-storage
mkdir -p ~/.termux && echo "allow-external-apps = true" >> ~/.termux/termux.properties
```

Then close Termux completely and open it once more. The first time you tap the button,
Android asks to let Novel Reader **run commands in Termux**; allow it.

If a chapter has no `Source:` line (a hand-made file), the newest chapter can't be
continued from: download that one with its link once, and it works from then on.

### Delete chapters

The side menu has a small **Delete chapters** (trash) button in the icon row, next to the colours, music, bookmarks and timer buttons. It opens a small popup that asks for a
chapter number; the chapter files **1 up to that number** are removed from the novel
that is open (it runs `delete_chapters.py`, also through Termux, same setup as above).
The popup shows how many chapters of the list that reaches, and warns when it would be
all of them: with none left, **Fetch new chapters** has nothing to continue from. It
cannot be undone. Only `.txt` files whose name has "chapter" and a number are touched.

### Reading session limit

Open it with the ⏱ button in the sidebar header. Two modes:

- **Timer** — dial in `HH:MM:SS` and press Start. Tap a card to choose
  which unit the dial edits, then drag around the ring, the same as a
  phone Clock app. The countdown only runs while the app is in the
  foreground, so time in other apps is never counted against you. It
  survives a restart, coming back paused rather than running.
- **Daily time** — a break reminder at a fixed clock time every day. It
  uses the same dial as the countdown: pick Hours and Minutes (24-hour dial,
  the centre also shows the 12-hour reading, so `00:00` reads `12:00 AM`),
  then press **Set reminder**. It only fires when the clock actually reaches
  that time while the app is open (or the first moment you return to the app
  after it passed), once per day. Picking a time that already passed today,
  re-setting it, or just opening the app never triggers it — it waits for the
  next occurrence. Switching between the two tabs never arms or disarms
  anything; only **Start** / **Set reminder** do.

### Moon and space theme

The whole app is dressed for the night sky: a moonrise splash, drifting
parallax stars (with an occasional shooting star) behind the library, loading screen,
break reminder, a crescent-and-star rule under each chapter
title and above Previous / Next, an orbiting mark while the library loads, a
planet for novels without a cover, and a small live moon-phase badge in the
library heading and the status strip. Stars and ornaments follow your reading
colours and switch off when Android's "reduce motion" is on.

The music player is themed too: songs without cover art get a moonlit-sky
cover, today's real moon and its phase sit at the top of the music player's
Home screen, playlists are "Constellations" and the rescan button is "Scan the
sky". The
current chapter is marked with a crescent, slider thumbs glow like a little
moon, and the music notification icon is a crescent moon. The app icon itself is an
open book on a dark gradient (with a single-colour version for Android 13+ themed icons).

### Moonlit Lock (night lock)

Every night from **12:00 AM to 6:00 AM** (local time) a full-screen lock covers the
app and pauses the music. If music is started another way during that time (headset
button, notification), it is stopped again. The lock lifts by itself at 6:00 AM, or
earlier if you earn an unlock:

- **Holidays, Sundays and every odd Saturday (1st, 3rd and 5th of the month):** tap
  the moon. A hidden number of taps between 50 and 100 changes its phase, shakes the
  screen and cracks the glass more each time, until it shatters. The app then opens
  for **1 hour**.
- **Every other day:** find the one secret star in the sky and tap it. It is picked at
  random each time the lock appears, and a logic puzzle opens. Solving it shatters
  the glass and opens the app for **30 minutes**. The tap area around the star is
  generous, and if you are still on the lock after 20 seconds the secret star starts
  to breathe, very faintly.

When an unlock runs out during the night the lock comes back, with a new secret star
or a new tap count. The unlock is kept inside the app (signed with a key in the
Android Keystore and timed on the phone's own running clock), so changing the date
or time does not stretch it, and a reboot ends it. If the unlock cannot be saved the
lock simply starts over. The lock screen keeps still, twinkling stars (the secret
star sits on one of them); the rest of the app has the drifting parallax stars.

The holiday list lives in `moon-lock.js` and currently ends on 2027-01-26; after that
only the Sunday and Saturday rules apply until more dates are added. There is also a
hidden test run (the faint dot at the bottom of the Reading panel): it shows the lock
on any day, needs only 20 taps, and never saves an unlock.

## Audio player

The audio player is a hybrid: **VLC's playback reliability with Spotify's
user experience.** Two playback engines share one UI/queue: a WebView
`<audio>` element (works everywhere, including outside the Android app)
and a real ExoPlayer instance running in a Media3 foreground service
(true background playback, lock-screen/notification controls). The app
starts on the former and switches to the latter automatically the moment
it's ready — mid-playback, at the same position, inaudibly.

Audio files are expected in `/storage/emulated/0/Novel/Audio` (created
automatically on first scan if it doesn't exist). Tap 🎧 → **Scan the sky** to load
it. Once a track is loaded, a 🎧 shortcut also appears in the top bar, between
the next-chapter button and the font dropdown. The panel has the playlist
list, shuffle, previous/play/next, repeat, a seek bar and a volume slider.

**Mute pauses the music.** If the media volume goes to 0 (volume keys, the
system volume panel or the slider) the music pauses, and it carries on when
you turn the volume back up. Only a pause caused by muting is undone: if you
paused it yourself, raising the volume won't start it again.

**Swipe between tabs.** Swipe the music panel sideways to move between its tabs
(Home, Songs, Now playing, Download): swipe right-to-left for the tab on the right,
left-to-right for the one on the left. Nothing happens past the first or last tab.
Dragging the sliders, scrolling the lists, the shelves on Home (they scroll sideways
themselves), the playlist button (its own swipe changes playlist) and the track options
sheet are not affected. The panel closes with its ✕ button, Back, or a tap outside it.

**No text selection.** Text in the music player can't be selected or copied (a long
press does nothing); only the boxes you type in, such as the song links, can.

> **Note:** the **Sleep timer** row is hidden in the music panel itself; the
> timer is set from the "..." sheet instead.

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

### Feature status

**Working today**

| Feature | Status |
| --- | --- |
| Library scan (native folder scan + tags) | ✅ Working |
| Playlists via folders (a subfolder in `Audio/` = a playlist) | ✅ Working |
| Visible "up next" queue | ✅ Working |
| Shuffle (real Fisher-Yates) + repeat (off / all / one). Tapping shuffle while nothing is playing also starts the music: a random song, then the rest in shuffled order. While a song plays it only reshuffles what comes next, and switching shuffle off never starts anything | ✅ Working |
| Now-playing bar with artwork, seek scrubber | ✅ Working |
| Broad format support (mp3, m4a/aac, flac, ogg, opus, wav) | ✅ Working |
| Near-gapless playback (next track pre-buffered) | ✅ Working |
| Sleep timer (fixed minutes, or end-of-track), with a fade-out | ✅ Built (set from the "..." sheet) |
| Auto-pause when a reading-break reminder appears, and resume on dismiss | ✅ Working |
| True background playback (screen off, app switched away) | ✅ Working |
| System media notification (artwork, title/artist, play/pause) | ✅ Working |
| Notification Next/Previous buttons | ✅ Working |
| Lock-screen transport controls, Bluetooth/headset buttons | ✅ Working |
| Audio-focus handling (ducks/pauses for calls, other apps) | ✅ Working |
| Pauses automatically when headphones/Bluetooth disconnect | ✅ Working |
| Pauses when the volume is muted and resumes when it is raised | ✅ Implemented |
| Swipe the music panel sideways to switch tabs (it no longer closes it) | ✅ Implemented |
| Graceful handling of unplayable files (skip, don't stall) | ✅ Working |
| A-B repeat (A / B buttons under the seek bar) | ✅ Implemented |
| Likes (heart button on the now-playing card, plus a "Liked" playlist) | ✅ Implemented |
| Recently played (entry in the playlist picker) | ✅ Implemented |
| Remembers the last song: the song that was playing when the app was closed comes back as the current song on the next launch (press Play to start it, from the beginning, not from where it stopped) | ✅ Implemented |
| Starts playing by itself when the app is opened with a Bluetooth audio device connected (headphones, speaker, car): the remembered song, or the first one in the library. Once per launch | ✅ Implemented |
| Custom playlist editor ("New playlist" in the Library) | ✅ Implemented |
| Crossfade between tracks (1-12 s slider in the music panel) | ✅ Implemented |
| Volume normalisation (ReplayGain: off / track / album) | ✅ Implemented |

**Removed**

| Feature | Status |
| --- | --- |
| Playback speed with pitch preservation | ❌ Removed — always 1× |
| Resume-at-position per track | ❌ Removed — every track starts at 0 (only a live engine hand-off keeps its position) |

**Planned / in progress**

| Feature | Status | What's missing |
| --- | --- | --- |
| Search box for the music library | ⚪ Not added | Only the chapter list has a search box today. |

### Planned

Requested (details and open questions in `Agent.md`, "To be done"). Only the first one has been started:

1. The Spotify-style music part as a separate app. **Started** as *Moonlight*, carved out of this
   app, in its own repo ([ScellyP/Moon-light](https://github.com/ScellyP/Moon-light))
2. Markdown file reading
3. A plain text file reader
4. A PDF launcher with a dark-mode converter
5. A code editor ("Coder") for C++, Java, HTML, JS, CSS and Python, with keyword support, extra keys (Tab, symbols) and
   running the code in Termux with the output shown

### The music player's Home screen

The 🎧 panel opens on **Home**, laid out like a streaming app's home tab:

- A greeting that follows the time of day (Good morning / afternoon / evening / night),
  with today's moon, the Constellations and Stars counts, and **Scan the sky** in a slim
  strip under it.
- **Quick-access tiles**: the first six playlists as small cover-and-name tiles, two
  per row.
- **Made for you**: a shelf of big covers for All songs, Recently played and Liked.
- **Constellations**: a shelf for your folders and your own playlists, ending in a
  **New playlist** card. Your own playlists have a small bin button (tap twice to delete).

Shelves scroll sideways. Tapping any tile or card opens that playlist's song list. The
bottom bar is **Home / Songs / Now playing / Download**, on every screen of the panel,
including Now playing.

**Play inside a playlist:** the big Play button of a playlist starts that playlist from its
top song when the song that is loaded belongs to a different playlist (it used to carry on
with the other song). If the loaded song is in the playlist, Play and Pause work as before.
In that situation the button shows Play even while the other song is playing. With shuffle
on, the "top" song is the first of the shuffled order.

**Swipe up on Previous / Next** (the chapter switcher under the chapter text, or just
above or below it) to open the music player.

## Download songs

The music player has a **Download** tab, the last one in the bottom bar (Home / Songs / Now
playing / Download), also reached by swiping. It is a step-by-step wizard: one step on
screen at a time, and each new step replaces the one before it.

1. **Click to paste.** Copy a song link (or several; a share text such as "Song name
   https://…" works too), then tap the button. Every link on the clipboard is one song, up
   to 50; they go through steps 2 to 4 one after another.
2. **Downloading.** The song downloads as an mp3 with its tags and cover art. It is kept aside
   (`Novel/Audio/.staging`, which the library ignores), so it does not show up anywhere yet.
   While you name and place a song, the **next one is already downloading** in the background.
   If a download fails you get **Retry** and **Skip**.
3. **Name.** The song's thumbnail and its name, ready to edit. Leave it as it is or change it,
   then **Save**. The name becomes the file name *and* the song's title tag (the library lists
   songs by that tag). Characters a file name cannot hold (`/ \ : * ? " < > |`) are dropped and any
   language is fine; the line under the field shows what will really be used, and an emptied
   field keeps the song's own name.
4. **Choose playlist.** Tiles with the playlists' covers: **New playlist** first, then your
   playlists (the folders in `Novel/Audio`), then **No playlist** (the song stays in All songs).
   The song is then moved there, the library refreshes, and **the song starts playing** in that
   playlist, replacing whatever was playing. If a song with that name is already in the
   playlist nothing is overwritten: you are asked to change the name.

When the last song is placed it says **All done** (**Paste more** starts over). Leaving the tab
before a song is placed (the ✕, another tab, a swipe, closing the player) stops the running
downloads and **deletes every song that was downloaded but not placed yet**.

The download itself is done **inside the app**: yt-dlp, Python and ffmpeg are bundled with it (the
[youtubedl-android](https://github.com/yausername/youtubedl-android) library), so there is nothing
to install or allow anywhere else. The app only needs internet access.

Notes:

- The first download after installing or updating the app takes a few seconds longer: the
  bundled tools are unpacked once.
- Keep Novel Reader open while it downloads. The downloads show a spinner and a moving bar, not
  a percentage.
- yt-dlp breaks now and then when a site changes. The first time a download fails in a session,
  the app updates its own yt-dlp (one request to GitHub) and tries that song once more, so a
  broken link is usually fixed without you doing anything. If a link still fails, the message
  says why.
- The APK is larger than it was (tens of MB: it carries Python and ffmpeg). Only the 64-bit and
  32-bit ARM versions are included; to run on an x86 emulator add `x86_64` to `abiFilters` in
  `app/build.gradle`.
- Playlist names may use letters, numbers, spaces and `_ - ( ) . & ' ,`; anything else
  is removed, and the tab shows the name it will really use.
- Termux is still used by **Fetch new chapters** and **Delete chapters** (the chapter
  scripts), but not for songs.

## Library (novel selector)

The app opens on a library screen: one card per novel, cover on top and the
novel's name underneath (plus the chapter you're on, if any). The cover is an
image inside that novel's own folder, e.g.
`/storage/emulated/0/Novel/Shadow Slave/cover.jpg`. Looked-for names (jpg, jpeg,
png or webp): `cover`, `folder`, `front`, `poster`, `thumbnail`, `thumb`, `art`,
`image`; if none match, the first image file in the folder is used. Novels with
no image get a placeholder with the first letter. Use **Switch novel** in the
chapter list to come back to the library.

## Settings file

Saved settings (appearance, music player, reading-session limits, last novel)
are mirrored to `/storage/emulated/0/Novel/settings.txt` and read back on
startup (see `app/src/main/assets/settings-file.js`). One `key = value` per
line, values as JSON; lines starting with `#` are comments. Edit it while the
app is closed; delete a line to reset that setting.

## Screen timeout

The screen stays on while you're using the app and is released to the normal
system timeout after 15 minutes with no touch input.

## Background / auto-close

The player runs as a normal Media3 service: its notification shows while a
track is loaded. With nothing playing for 10 minutes the service stops and its
notification is removed. The app itself also closes after 10 minutes with no
touch or key input — but never while music is active, whether it is
playing on the native player or the WebView fallback player; it simply
re-checks 10 minutes later. Swiping the app away stops it
unless music is playing.

## Version number

The current version is shown at the bottom of the side menu (e.g. `v1.04.01`).
It lives in one place, `APP_VERSION` in `app/src/main/assets/version.js`, and is
changed by hand: MAJOR stays until you decide to change it, MID goes up for a
new feature, MINOR goes up for each bug fix. A failed or redone build never
changes it.

Use the same number in your commit message (e.g. `v1.04.02: fix volume keys`)
when you want that commit built; see [When does a build run?](#when-does-a-build-run).
This number is separate from Android's `versionCode`, which follows the
Actions run number. The full rules are in [Agent.md](Agent.md#version-number).

## Security

How the app limits what the page, other apps and files on the phone can do:

- **The page is served from an https origin**
  (`https://appassets.androidplatform.net/`) through `WebViewAssetLoader`, not
  `file://`. The WebView has file and content access switched off, blocks mixed
  content, and the page carries a strict Content-Security-Policy (no network
  access at all). Links the user taps open in the external browser; any other
  navigation is dropped.
- **The page has no network access; the app does the networking.** The only internet use is native
  code: the update check and download (`AppUpdater.kt`, which checks the APK's size and SHA-256
  against GitHub's, and Android shows its own install confirmation) and the song downloads
  (`SongDownloader.kt`, full version only). That is why the app has the `INTERNET` and
  `REQUEST_INSTALL_PACKAGES` permissions.
- **The JavaScript bridge only touches the music folder for audio.** A path
  from the page is accepted only if it resolves to a real audio file inside
  `Novel/Audio` (`resolveAudioFile()` in `AudioBackend.kt`).
- **The playback service checks who connects.** `PlaybackService.onGetSession`
  only hands the media session to this app, the system, and known notification,
  car and Wear OS controllers.
- **`settings.txt` is untrusted input.** Only known keys are read, every value
  is checked for type and range, and a file over 256 KB is ignored.
- **The crash log is private.** It is written to the app's own folder under
  `Android/data/`, not to the shared `Novel/` folder.
- **Backups leave app data out.** `allowBackup` is on, but the backup and
  device-transfer rules exclude the app's private data.
- **Release builds use R8** (`minifyEnabled true`), without renaming, so crash
  logs stay readable.
- **Signing keys are not in the repo.** They come from GitHub secrets, and
  `*.keystore` / `*.jks` are git-ignored.

Known gaps:

1. **`settings.txt` sits in shared storage.** Any app with all-files access can
   read it or edit it (edits are validated when the app reads it back).
2. **Check your git history for keystores.** Older keystore files may still be in
   your local copy or in history; if one was ever committed, rotate the key.

## For developers

Architecture, the audio feature framework, the native bridge, versioning rules,
packaging rules and notes for AI assistants are in [Agent.md](Agent.md).

### When does a build run?

Pushing to GitHub does **not** build the app every time. The workflow first
runs a quick check and only starts the real build when the push is opted in:

| What you do | Builds? |
| --- | --- |
| Commit message contains a version number, e.g. `v1.04.02: fix volume keys` | ✅ Yes |
| **Actions → Build APK → Run workflow** (manual) | ✅ Yes |
| Any other commit (e.g. `fix typo in readme`) | ❌ No |

Notes:

- A version number means the form `v1.04.02` (a `v`, then three numbers
  separated by dots). `1.04.02` without the `v` does not count.
- If you push several commits at once, any one of their messages can opt the
  push in.
- A push that doesn't build still shows a short **Build APK** run with a green
  check; the build step is marked *skipped* and no APK is produced. Open the
  run's summary to see why.
- Putting `[skip ci]` in a message skips the whole workflow, which is GitHub's
  own switch.
- Only pushes to `main`/`master` build; other branches never do.

### Releases (for the in-app updater)

Every build that was signed with the real key also publishes a **GitHub Release** named after `APP_VERSION`
(e.g. `v1.15.00`) with both APKs attached (`novel-reader-v1.15.00.apk` with the audio player and
`novel-reader-noaudio-v1.15.00.apk` without it). That is what the app looks at. If you redo a
build with the same version number, its Release gets the new APK; the app only offers an update when the number
is higher than the installed one, so bump the minor number if you want phones to pick up a redo. Builds without the
signing secrets publish no Release (the APK could not update anything anyway).

### Signing and updates

Android only installs a new APK as an *update* (keeping your data) when it is
signed with the same key as the installed one and its version code is higher.
Both are handled for you:

- **Same key:** the workflow signs with a key stored in GitHub secrets. No
  keystore is kept in the repo.
- **Higher version code:** the version code is the GitHub Actions run number, so
  every build is higher than the last. Skipped pushes still use up a run
  number, so version codes may have gaps; that is harmless.

**One-time setup** (repo → **Settings → Secrets and variables → Actions →
New repository secret**). Create four secrets:

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | your keystore file, base64-encoded (`base64 -w0 my.keystore` on Linux; `base64 -i my.keystore` on macOS) |
| `ANDROID_KEYSTORE_PASSWORD` | the keystore password |
| `ANDROID_KEY_ALIAS` | the key alias |
| `ANDROID_KEY_PASSWORD` | the key password |

If any of the four is missing, the build falls back to Android's debug key and
shows a warning. That APK installs fine, but it can't update an app installed
from a build signed with the real key.

The first build with a new key can't update an app installed from an older
build signed with a different key: uninstall once, and every later build
updates in place. Your settings come back from `Novel/settings.txt` after that
reinstall.


### Building the APK yourself

If you'd rather build on a computer with Android Studio:

1. Unzip the project and open it in Android Studio (**Open** → select the
   project folder).
2. Let Android Studio sync Gradle (needs internet the first time).
3. Click **Run ▶**, or go to **Build → Build Bundle(s)/APK(s) → Build APK(s)**.
4. The APK will be at `app/build/outputs/apk/full/debug/app-full-debug.apk` (with the audio player) or, for the
   version without it, `app/build/outputs/apk/noaudio/debug/app-noaudio-debug.apk` (pick the build variant
   `fullDebug` or `noaudioDebug` in Android Studio).

This APK is signed with Android's default debug key, so it can't update an app
installed from a GitHub build. You would have to uninstall and reinstall each
time.
