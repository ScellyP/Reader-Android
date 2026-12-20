package com.scell.novelreader.redesign.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.scell.novelreader.redesign.data.Appearance
import com.scell.novelreader.redesign.data.Chapter
import com.scell.novelreader.redesign.data.CoverLoader
import com.scell.novelreader.redesign.data.NovelRepository
import com.scell.novelreader.redesign.data.ReadingStore
import com.scell.novelreader.redesign.data.SettingsFile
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

/** The state of a "Fetch new chapters" / "Delete chapters" job (JSON from ChapterTools). */
data class ChapterJob(val kind: String, val status: String, val novel: String, val count: Int, val message: String) {
    val running: Boolean get() = status == "waiting" || status == "running" || status == "starting"
}

/**
 * Everything the reader screens show and change: the novel and its chapters, where you are, the look of the
 * page. It reads the same Novel folder and settings.txt as the WebView app (see data/).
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
    var loading by mutableStateOf(false); private set
    var flip by mutableStateOf<FlipRequest?>(null); private set
    var job by mutableStateOf<ChapterJob?>(null); private set

    /** Volume-key page scrolls from the activity: true = down, false = up. */
    private val _scrollRequests = MutableSharedFlow<Boolean>(extraBufferCapacity = 8)
    val scrollRequests: SharedFlow<Boolean> = _scrollRequests
    fun requestScroll(down: Boolean) { _scrollRequests.tryEmit(down) }

    private var settings = SettingsFile()
    private var settingsLoaded = false
    private var saveJob: Job? = null
    private var flipSerial = 0

    val chapter: Chapter? get() = chapters.getOrNull(index)

    // ---- start-up ----

    /** Called when the app starts and whenever storage access may have changed. */
    fun onPermission(granted: Boolean) {
        hasPermission = granted
        if (!granted) return
        viewModelScope.launch {
            if (!settingsLoaded) {
                val loaded = withContext(Dispatchers.IO) { novelRoot.mkdirs(); File(novelRoot, "Audio").mkdirs(); repo.readSettings() }
                settings = loaded
                appearance = loaded.appearance()
                settingsLoaded = true
            }
            refreshNovels()
            if (novel == null) {
                val saved = settings.currentNovel()
                if (saved != null && saved in novels) openNovel(saved) else libraryOpen = true
            }
        }
    }

    suspend fun refreshNovels() {
        novels = withContext(Dispatchers.IO) { repo.listNovels() }
        novelsLoaded = true
    }

    // ---- novels and chapters ----

    fun openNovel(name: String) {
        viewModelScope.launch {
            loading = true
            val deleted = store.deleted(name)
            val loaded = withContext(Dispatchers.IO) { repo.loadChapters(name, deleted) }
            val last = settings.lastChapter(name)
            novel = name
            chapters = loaded
            index = if (loaded.isEmpty()) -1 else (loaded.indexOfFirst { it.filename == last }.takeIf { it >= 0 } ?: 0)
            loading = false
            libraryOpen = false
            settings.setCurrentNovel(name)
            scheduleSave()
        }
    }

    /** Reloads the chapter files (after a fetch or delete) and stays on the chapter you were reading. */
    fun reloadChapters() {
        val name = novel ?: return
        val current = chapter?.filename
        viewModelScope.launch {
            val deleted = store.deleted(name)
            val loaded = withContext(Dispatchers.IO) { repo.loadChapters(name, deleted) }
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

    // ---- look of the page ----

    fun updateAppearance(change: (Appearance) -> Appearance) {
        appearance = change(appearance)
        settings.setAppearance(appearance)
        scheduleSave()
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

    fun onJobState(json: String) {
        val j = try {
            val o = JSONObject(json)
            ChapterJob(o.optString("kind"), o.optString("status"), o.optString("novel"), o.optInt("count"), o.optString("message"))
        } catch (e: Exception) { return }
        job = j
        if (!j.running && j.novel == novel && j.count > 0) reloadChapters()
    }

    fun dismissJob() { if (job?.running != true) job = null }
}
