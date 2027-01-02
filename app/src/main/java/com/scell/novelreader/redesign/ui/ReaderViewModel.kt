package com.scell.novelreader.redesign.ui

import android.app.Application
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.scell.novelreader.redesign.data.Appearance
import com.scell.novelreader.redesign.data.Bookmark
import com.scell.novelreader.redesign.data.Bookmarks
import com.scell.novelreader.redesign.data.Chapter
import com.scell.novelreader.redesign.data.CoverLoader
import com.scell.novelreader.redesign.data.JobInfo
import com.scell.novelreader.redesign.data.LegacyExporter
import com.scell.novelreader.redesign.data.LegacyImport
import com.scell.novelreader.redesign.data.NovelRepository
import com.scell.novelreader.redesign.data.ReadingStore
import com.scell.novelreader.redesign.data.SettingsFile
import com.scell.novelreader.redesign.data.UpdateBar
import com.scell.novelreader.redesign.data.UpdatePlan
import com.scell.novelreader.redesign.data.UpdateState
import com.scell.novelreader.redesign.ui.lock.LockController
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** Which way the page-flip animation turns: Next = forward, Prev = back. */
enum class FlipDirection { Next, Prev }

/** A request to play the flip animation; [serial] makes two identical requests in a row different. */
data class FlipRequest(val direction: FlipDirection, val serial: Int)

/** The floating panels opened from the side menu. Only one at a time. */
enum class Panel { None, Theme, Bookmarks, Session }

/** The reading colours the "Dark" and "Light" preset buttons set (THEME_PRESETS in reader.js). */
object ThemePresets {
    const val DARK_BG = "#0b0d12"
    const val DARK_TEXT = "#cfc9bb"
    const val LIGHT_BG = "#f6f1e7"
    const val LIGHT_TEXT = "#2b2723"
    fun matches(a: Appearance, preset: String): Boolean = when (preset) {
        "dark" -> a.readBg.equals(DARK_BG, true) && a.readText.equals(DARK_TEXT, true)
        "light" -> a.readBg.equals(LIGHT_BG, true) && a.readText.equals(LIGHT_TEXT, true)
        else -> false
    }
}

/**
 * Everything the reader screens show and change: the novel and its chapters, where you are, the look of the
 * page, bookmarks, the chapter job. It reads the same Novel folder and settings.txt as the WebView app (see data/).
 */
class ReaderViewModel(app: Application) : AndroidViewModel(app) {

    val novelRoot = File("/storage/emulated/0/Novel")
    private val repo = NovelRepository(novelRoot)
    private val store = ReadingStore(app)
    val covers = CoverLoader(novelRoot)

    var hasPermission by mutableStateOf(false); private set
    var novels by mutableStateOf<List<String>>(emptyList()); private set
    var novelsLoaded by mutableStateOf(false); private set
    var novel by mutableStateOf<String?>(null); private set
    var chapters by mutableStateOf<List<Chapter>>(emptyList()); private set
    var index by mutableIntStateOf(-1); private set
    var appearance by mutableStateOf(Appearance()); private set
    var libraryOpen by mutableStateOf(false)
    /** The side menu is open (the activity uses this to decide what the volume keys do). */
    var menuOpen by mutableStateOf(false)
    var panel by mutableStateOf(Panel.None)
    /** A slider in the Reading panel is being dragged: the rest of the screen fades away (peek mode). */
    var peeking by mutableStateOf(false)
    var loading by mutableStateOf(false); private set
    var flip by mutableStateOf<FlipRequest?>(null); private set

    // bookmarks of the open novel, and a paragraph the reader should scroll to once its chapter is showing
    var bookmarks by mutableStateOf<List<Bookmark>>(emptyList()); private set
    var scrollToParagraph by mutableStateOf<Int?>(null)

    // recently used colours for the theme panel
    var recentBg by mutableStateOf<List<String>>(emptyList()); private set
    var recentText by mutableStateOf<List<String>>(emptyList()); private set

    // "Fetch new chapters" / "Delete chapters"
    var job by mutableStateOf<JobInfo?>(null); private set
    var jobWindowOpen by mutableStateOf(false)

    // a short message in a dialog (the page's showMessage)
    var notice by mutableStateOf<String?>(null)

    // updates (AppUpdater)
    var updateBar by mutableStateOf<UpdateBar?>(null); private set
    var autoUpdate by mutableStateOf(true)

    /** Volume-key page scrolls from the activity: true = down, false = up. */
    private val _scrollRequests = MutableSharedFlow<Boolean>(extraBufferCapacity = 8)
    val scrollRequests: SharedFlow<Boolean> = _scrollRequests
    fun requestScroll(down: Boolean) { _scrollRequests.tryEmit(down) }

    private var settings = SettingsFile()
    private var settingsLoaded = false
    private var saveJob: Job? = null
    private var flipSerial = 0
    private var handledJobId = ""

    /** The open chapter with its text (the list only holds titles). One small file, so it is read right here. */
    val chapter: Chapter?
        get() {
            val entry = chapters.getOrNull(index) ?: return null
            val name = novel ?: return entry
            openText?.let { (key, value) -> if (key == name + "/" + entry.filename) return value }
            val full = repo.readChapter(name, entry.filename) ?: return entry
            openText = (name + "/" + entry.filename) to full
            return full
        }
    private var openText: Pair<String, Chapter>? = null

    /** The novel being opened right now (null when none), and how many of its chapter files have been read. */
    var openingNovel by mutableStateOf<String?>(null); private set
    var openingProgress by mutableStateOf(""); private set

    // ---- start-up ----

    /** Called when the app starts and whenever storage access may have changed. */
    fun onPermission(granted: Boolean) {
        hasPermission = granted
        if (!granted) return
        viewModelScope.launch {
            if (!settingsLoaded) {
                val loaded = withContext(Dispatchers.IO) { novelRoot.mkdirs(); repo.readSettings() }
                settings = loaded
                appearance = loaded.appearance()
                recentBg = store.recentColors("bg")
                recentText = store.recentColors("text")
                settingsLoaded = true
            }
            refreshNovels()
            if (novel == null) {
                val saved = settings.currentNovel()
                if (saved != null && saved in novels) openNovel(saved) else libraryOpen = true
            }
            importFromWebViewApp()
        }
    }

    suspend fun refreshNovels() {
        novels = withContext(Dispatchers.IO) { repo.listNovels() }
        novelsLoaded = true
    }

    // ---- one-time import of the WebView app's progress, bookmarks and colours ----

    private var importing = false

    private fun importFromWebViewApp() {
        if (store.legacyImported || importing || novels.isEmpty()) return
        importing = true
        LegacyExporter(getApplication<Application>()).export { dump ->
            viewModelScope.launch {
                val result = withContext(Dispatchers.Default) { LegacyImport.parse(dump, novels) }
                withContext(Dispatchers.IO) {
                    result.progress.forEach { (n, f, v) -> store.saveProgress(n, f, v) }
                    result.bookmarks.forEach { (n, l) -> if (store.bookmarks(n).isEmpty()) store.saveBookmarks(n, l) }
                    result.deleted.forEach { (n, d) -> store.setDeleted(n, store.deleted(n) + d) }
                    if (store.recentColors("bg").isEmpty() && result.recentBg.isNotEmpty()) store.setRecentColors("bg", result.recentBg)
                    if (store.recentColors("text").isEmpty() && result.recentText.isNotEmpty()) store.setRecentColors("text", result.recentText)
                }
                store.legacyImported = true
                importing = false
                recentBg = store.recentColors("bg")
                recentText = store.recentColors("text")
                novel?.let { bookmarks = store.bookmarks(it) }
                if (!result.isEmpty) {
                    notice = "Your reading progress and bookmarks from the old app were copied over."
                    novel?.let { reloadChapters() } // hidden chapters may have been brought across
                }
            }
        }
    }

    // ---- novels and chapters ----

    fun openNovel(name: String) {
        if (openingNovel != null) return // already opening one: more taps must not start more loads
        openingNovel = name
        openingProgress = ""
        viewModelScope.launch {
            loading = true
            val deleted = store.deleted(name)
            val loaded = withContext(Dispatchers.IO) { repo.loadChapters(name, deleted) { done, total -> openingProgress = "$done / $total" } }
            openText = null
            val last = settings.lastChapter(name)
            novel = name
            chapters = loaded
            index = if (loaded.isEmpty()) -1 else (loaded.indexOfFirst { it.filename == last }.takeIf { it >= 0 } ?: 0)
            bookmarks = store.bookmarks(name)
            loading = false
            libraryOpen = false
            settings.setCurrentNovel(name)
            scheduleSave()
            openingNovel = null
        }
    }

    /** Reloads the chapter files (after a fetch or delete) and stays on the chapter you were reading. */
    fun reloadChapters() {
        val name = novel ?: return
        val current = chapter?.filename
        viewModelScope.launch {
            val deleted = store.deleted(name)
            val loaded = withContext(Dispatchers.IO) { repo.loadChapters(name, deleted) }
            openText = null
            chapters = loaded
            index = if (loaded.isEmpty()) -1 else (loaded.indexOfFirst { it.filename == current }.takeIf { it >= 0 } ?: index.coerceIn(0, loaded.size - 1))
        }
    }

    fun openChapter(i: Int) {
        if (i !in chapters.indices || i == index) return
        val dir = if (i > index) FlipDirection.Next else FlipDirection.Prev
        index = i
        flip = FlipRequest(dir, ++flipSerial)
        novel?.let { settings.setLastChapter(it, chapters[i].filename); scheduleSave() }
    }

    fun nextChapter() = openChapter(index + 1)
    fun previousChapter() = openChapter(index - 1)

    val hasNext: Boolean get() = index in 0 until chapters.size - 1
    val hasPrevious: Boolean get() = index > 0

    /** The caption under a library card: the chapter you stopped at, without ".txt". */
    fun lastChapterLabel(novel: String): String? = settings.lastChapter(novel)?.replace(Regex("\\.txt$", RegexOption.IGNORE_CASE), "")

    // ---- reading progress ----

    fun progressOf(chapter: Chapter): Float = novel?.let { store.progress(it, chapter.filename) } ?: 0f

    fun saveProgress(chapter: Chapter, fraction: Float) {
        val n = novel ?: return
        store.saveProgress(n, chapter.filename, fraction)
    }

    // ---- bookmarks ----

    private fun storeBookmarks(list: List<Bookmark>) {
        val n = novel ?: return
        bookmarks = list
        store.saveBookmarks(n, list)
    }

    val chapterBookmarked: Boolean get() = chapter?.let { Bookmarks.isChapterBookmarked(bookmarks, it.filename) } ?: false

    fun toggleChapterBookmark() {
        val ch = chapter ?: return
        storeBookmarks(Bookmarks.toggleChapter(bookmarks, ch.filename, ch.title))
    }

    fun isParagraphBookmarked(index: Int): Boolean =
        chapter?.let { Bookmarks.isParagraphBookmarked(bookmarks, it.filename, index) } ?: false

    /** Press and hold on a paragraph: bookmark it, or take the bookmark off again. */
    fun toggleParagraphBookmark(index: Int, paragraphText: String) {
        val ch = chapter ?: return
        storeBookmarks(Bookmarks.toggleParagraph(bookmarks, ch.filename, ch.title, index, Bookmarks.snippetOf(paragraphText)))
    }

    fun removeBookmark(b: Bookmark) = storeBookmarks(Bookmarks.remove(bookmarks, b))

    /** Closing a panel outright also closes the side menu it was opened from, like closeAllPanels() on the page. */
    fun closePanels() { panel = Panel.None; menuOpen = false }

    fun jumpToBookmark(b: Bookmark) {
        val target = chapters.indexOfFirst { it.filename == b.filename }
        if (target == -1) { notice = "That chapter is no longer available in this novel."; return }
        closePanels()
        if (target != index) openChapter(target)
        if (!b.isChapter && b.paragraphIndex != null) scrollToParagraph = b.paragraphIndex
    }

    // ---- look of the page ----

    fun updateAppearance(change: (Appearance) -> Appearance) {
        appearance = change(appearance)
        settings.setAppearance(appearance)
        scheduleSave()
    }

    /** Page and text colour from a preset button, a recent swatch or the wheel. [preset] is "dark", "light" or "custom". */
    fun setReadingColors(bg: String, text: String, preset: String) {
        updateAppearance { it.copy(readBg = bg, readText = text, themePreset = preset) }
    }

    fun remember(kind: String, hex: String) {
        val list = store.rememberColor(kind, hex)
        if (kind == "bg") recentBg = list else recentText = list
    }

    /** "Reset to default" in the Reading panel: the same list of settings as the page resets (font and size stay). */
    fun resetReadingSettings() {
        val d = Appearance()
        updateAppearance {
            it.copy(
                readBg = d.readBg, readText = d.readText, lineHeight = d.lineHeight, letterSpacing = d.letterSpacing,
                flipDuration = d.flipDuration, tapScrollLines = d.tapScrollLines, smartScroll = d.smartScroll,
                volumeScroll = d.volumeScroll, audioVolumeKeys = d.audioVolumeKeys, adaptiveBrightness = d.adaptiveBrightness,
                themePreset = "dark",
            )
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(600) // like the page: one write after a burst of changes
            val text = settings.toText() // made here, on the main thread, where settings is changed
            withContext(Dispatchers.IO) { repo.writeSettingsText(text) }
        }
    }

    // ---- fetch / delete jobs (ChapterTools) ----

    /** Shows the job as starting at once and opens its window; [previous] is what to go back to if the app says no. */
    fun jobStarting(kind: String): JobInfo? {
        val previous = job
        job = JobInfo(id = "pending", kind = kind, status = "starting", novel = novel ?: "")
        jobWindowOpen = true
        return previous
    }

    fun jobCouldNotStart(previous: JobInfo?) {
        job = previous
        jobWindowOpen = false
        notice = "Couldn't start. Another chapter job may still be running, or this novel's folder is gone."
    }

    // ---- the quiet check for new chapters at launch ----

    private var autoStarted = false
    private var autoFetch: ((String) -> Boolean)? = null
    private val autoQueue = ArrayDeque<String>()
    private var autoNovel: String? = null      // the novel being checked now
    private var autoShown = false              // its progress window was asked for, so it behaves like a normal fetch
    private var autoState: JobInfo? = null
    private val autoFound = ArrayList<String>()

    /**
     * Once per launch: for every novel you have read to the newest chapter, ask for newer ones, one novel at a
     * time and without any window. [fetch] starts a job (ChapterTools) and says whether it started.
     */
    fun autoCheckNewChapters(fetch: (String) -> Boolean) {
        if (autoStarted) return
        autoStarted = true
        autoFetch = fetch
        val lastRead = novels.associateWith { settings.lastChapter(it) }
        viewModelScope.launch {
            val due = withContext(Dispatchers.IO) {
                lastRead.filter { (name, last) ->
                    if (last == null) return@filter false
                    val newest = repo.loadChapters(name, store.deleted(name)).lastOrNull()?.filename
                    newest == last && repo.hasSourceLink(name, last)
                }.keys.toList()
            }
            autoQueue.addAll(due)
            checkNext()
        }
    }

    private fun checkNext() {
        autoShown = false
        autoState = null
        val fetch = autoFetch ?: return
        while (autoQueue.isNotEmpty()) {
            val name = autoQueue.removeFirst()
            autoNovel = name
            if (fetch(name)) return
        }
        autoNovel = null
        if (autoFound.isNotEmpty()) {
            Toast.makeText(getApplication<Application>(), "New chapters: " + autoFound.joinToString(", "), Toast.LENGTH_LONG).show()
            autoFound.clear()
        }
    }

    /**
     * "Fetch new chapters" or "Delete chapters" was tapped while the quiet check is running. Returns true when
     * that has been dealt with here: the same novel's fetch just gets its window, anything else has to wait.
     */
    fun joinAutoCheck(kind: String): Boolean {
        val checking = autoNovel ?: return false
        if (kind == "fetch" && checking == novel) {
            autoShown = true
            job = autoState ?: JobInfo(id = "auto", kind = "fetch", status = "starting", novel = checking)
            jobWindowOpen = true
        } else {
            notice = "Still checking \u201c$checking\u201d for new chapters. Try again in a moment."
        }
        return true
    }

    /** A report from the quiet check: kept to itself unless its window was asked for. */
    private fun onAutoState(j: JobInfo) {
        autoState = j
        if (autoShown) job = j
        if (j.running) return
        if (j.count > 0) {
            autoFound.add("${j.novel} (${j.count})")
            if (j.novel == novel) reloadChapters()
        }
        handledJobId = j.id
        // Termux itself is not answering: the other novels would only fail the same way.
        if (j.status == "failed" && j.message.contains("Termux")) autoQueue.clear()
        checkNext()
    }

    fun onJobState(json: String) {
        val j = try {
            val o = JSONObject(json)
            JobInfo(o.optString("id"), o.optString("kind"), o.optString("status"), o.optString("novel"), o.optInt("count"), o.optString("message"), o.optString("latest"))
        } catch (e: Exception) { return }
        if (j.id.isEmpty()) return
        if (autoNovel != null && j.novel == autoNovel && j.kind == "fetch") { onAutoState(j); return }
        job = j
        if (j.running) return
        if (handledJobId == j.id) return
        handledJobId = j.id
        // Chapter files appeared or went away: read the novel again (the chapter being read stays open).
        if (j.count > 0 && j.novel == novel) reloadChapters()
        // The result shows in the progress window when it is open, otherwise in a dialog.
        if (!jobWindowOpen && j.message.isNotEmpty()) notice = j.message
    }

    // ---- updates (AppUpdater) ----

    fun onUpdateState(json: String) {
        val s = try {
            val o = JSONObject(json)
            UpdateState(o.optString("status"), o.optString("step"), o.optString("current"), o.optString("version"), o.optDouble("percent", 0.0), o.optString("message"), o.optBoolean("manual"))
        } catch (e: Exception) { return }
        val bar = UpdatePlan.plan(s)
        updateBar = if (bar.show) bar else null
        updateDot = bar.dot
    }

    /** The small dot on the menu button while there is an update to act on. */
    var updateDot by mutableStateOf(false); private set

    fun hideUpdateBar() { updateBar = null }

    // ---- the Moonlit (night) lock ----

    val lock = LockController(app)
    val session = SessionController(app)

    init {
        viewModelScope.launch {
            while (isActive) { lock.tick(); session.tick(nightLocked = lock.visible); delay(1000) }
        }
    }
}
