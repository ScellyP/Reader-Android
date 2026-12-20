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

    /** The chapters of one novel in reading order. Unreadable files are skipped, like the page loader does. */
    fun loadChapters(novel: String, deleted: Set<String> = emptySet()): List<Chapter> {
        val dir = File(novelRoot, File(novel).name) // strips any path components
        if (!dir.isDirectory) return emptyList()
        val files = dir.listFiles { f -> f.isFile && isChapterFile(f.name) } ?: return emptyList()
        return files.asSequence()
            .filter { it.name !in deleted }
            .mapNotNull { f ->
                try { ChapterParsing.parseChapterFile(f.name, f.readText(Charsets.UTF_8)) } catch (e: Exception) { null }
            }
            .sortedWith { a, b -> ChapterParsing.compareChapters(a, b) }
            .toList()
    }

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
