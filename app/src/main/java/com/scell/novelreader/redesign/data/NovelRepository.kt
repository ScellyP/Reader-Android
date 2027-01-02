package com.scell.novelreader.redesign.data

import java.io.File

/**
 * Reads the Novel folder: the same rules as MainActivity.listNovels / loadNovelChapters, but returning
 * Kotlin objects instead of sending JSON to a page. Plain java.io, no Android classes.
 */
class NovelRepository(private val novelRoot: File, private val audioFolderName: String = "Audio") {

    val settingsFile: File get() = File(novelRoot, "settings.txt")

    /** Every folder in Novel is a novel, except Audio (the music) and folders starting with a dot. */
    fun listNovels(): List<String> =
        novelRoot.listFiles { f -> f.isDirectory }
            ?.map { it.name }
            ?.filter { !it.equals(audioFolderName, ignoreCase = true) && !it.startsWith(".") }
            ?.sortedWith(String.CASE_INSENSITIVE_ORDER)
            ?: emptyList()

    /**
     * The chapters of one novel in reading order, with their titles but without their text (text = ""): only the
     * start of each file is read, several at a time, so a novel with thousands of chapters opens quickly.
     * [onProgress] is called from background threads with (files read, files in all).
     */
    fun loadChapters(novel: String, deleted: Set<String> = emptySet(), onProgress: (Int, Int) -> Unit = { _, _ -> }): List<Chapter> {
        val dir = File(novelRoot, File(novel).name) // strips any path components
        if (!dir.isDirectory) return emptyList()
        val files = dir.listFiles { f -> f.isFile && isChapterFile(f.name) }?.filter { it.name !in deleted } ?: return emptyList()
        val done = java.util.concurrent.atomic.AtomicInteger()
        val pool = java.util.concurrent.Executors.newFixedThreadPool(6)
        val chapters = try {
            pool.invokeAll(files.map { f ->
                java.util.concurrent.Callable {
                    val chapter = try { ChapterParsing.parseChapterFile(f.name, readHead(f)).copy(text = "") } catch (e: Exception) { null }
                    val count = done.incrementAndGet()
                    if (count % 100 == 0 || count == files.size) onProgress(count, files.size)
                    chapter
                }
            }).mapNotNull { it.get() }
        } finally {
            pool.shutdown()
        }
        return chapters.sortedWith { a, b -> ChapterParsing.compareChapters(a, b) }
    }

    /** The title and the ===== line are in the first lines of a chapter file. */
    private fun readHead(f: File, bytes: Int = 2048): String = f.inputStream().use { input ->
        val buffer = ByteArray(bytes)
        var n = 0
        while (n < bytes) {
            val r = input.read(buffer, n, bytes - n)
            if (r < 0) break
            n += r
        }
        String(buffer, 0, n, Charsets.UTF_8)
    }

    /**
     * Whether "Fetch new chapters" can continue from this file: the downloader takes the link from a
     * "Source:" line in the first lines of the newest chapter (find_resume_point in chapter_downloader.py).
     */
    fun hasSourceLink(novel: String, filename: String): Boolean = try {
        File(novelDir(novel), File(filename).name).bufferedReader().useLines { lines ->
            lines.take(6).drop(1).any { Regex("^\\s*Source:\\s*\\S+").containsMatchIn(it) }
        }
    } catch (e: Exception) { false }

    /** One chapter with its text, or null if the file can no longer be read. */
    fun readChapter(novel: String, filename: String): Chapter? = try {
        ChapterParsing.parseChapterFile(filename, File(novelDir(novel), File(filename).name).readText(Charsets.UTF_8))
    } catch (e: Exception) { null }

    fun novelDir(novel: String): File = File(novelRoot, File(novel).name)

    fun readSettings(): SettingsFile =
        SettingsFile(try { if (settingsFile.isFile) settingsFile.readText(Charsets.UTF_8) else "" } catch (e: Exception) { "" })

    /** Writes already-serialised settings (the caller makes the text on its own thread, then hands it over). */
    fun writeSettingsText(text: String): Boolean =
        try { novelRoot.mkdirs(); settingsFile.writeText(text, Charsets.UTF_8); true } catch (e: Exception) { false }

    companion object {
        /** next_chapter.txt is only the downloader's bookmark, not a chapter (same rule as ChapterTools.isChapterFile). */
        fun isChapterFile(name: String): Boolean {
            val low = name.lowercase()
            return low.endsWith(".txt") && low != "next_chapter.txt"
        }
    }
}
