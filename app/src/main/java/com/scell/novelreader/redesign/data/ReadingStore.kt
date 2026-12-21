package com.scell.novelreader.redesign.data

import android.content.Context

/**
 * Per-novel reading state the WebView app keeps in the page's localStorage: how far you scrolled in each
 * chapter, the bookmarks, which chapters are hidden, and the recently used colours. The Compose app keeps them
 * in its own SharedPreferences; LegacyImport copies the old ones across once.
 * Same meaning as saveScrollProgress / getBookmarks / deletedStorageKey / rememberColor in assets/reader.js.
 */
class ReadingStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("novel_reader_compose", Context.MODE_PRIVATE)

    // ---- scroll progress ----

    private fun progressKey(novel: String, file: String) = "scrollProgress.$novel.$file"

    /** 0.0 (top) .. 1.0 (bottom) of the chapter's scrollable height. */
    fun progress(novel: String, file: String): Float = prefs.getFloat(progressKey(novel, file), 0f)

    fun saveProgress(novel: String, file: String, fraction: Float) {
        prefs.edit().putFloat(progressKey(novel, file), fraction.coerceIn(0f, 1f)).apply()
    }

    // ---- hidden chapters ----

    fun deleted(novel: String): Set<String> = prefs.getStringSet("deleted.$novel", emptySet()) ?: emptySet()

    fun setDeleted(novel: String, files: Set<String>) {
        prefs.edit().putStringSet("deleted.$novel", files).apply()
    }

    // ---- bookmarks ----

    fun bookmarks(novel: String): List<Bookmark> = Bookmarks.fromJson(prefs.getString("bookmarks.$novel", null))

    fun saveBookmarks(novel: String, list: List<Bookmark>) {
        prefs.edit().putString("bookmarks.$novel", Bookmarks.toJson(list)).apply()
    }

    // ---- recent colours (the last six, newest first) ----

    fun recentColors(kind: String): List<String> =
        (prefs.getString("recent.$kind", "") ?: "").split(",").filter { it.isNotEmpty() }

    /** [kind] is "bg" or "text". The colour moves to the front; the list keeps six. */
    fun rememberColor(kind: String, hex: String): List<String> {
        val c = hex.lowercase()
        val next = (listOf(c) + recentColors(kind).filter { it.lowercase() != c }).take(RECENT_MAX)
        prefs.edit().putString("recent.$kind", next.joinToString(",")).apply()
        return next
    }

    fun setRecentColors(kind: String, list: List<String>) {
        prefs.edit().putString("recent.$kind", list.take(RECENT_MAX).joinToString(",")).apply()
    }

    // ---- one-time import from the WebView app ----

    var legacyImported: Boolean
        get() = prefs.getBoolean("legacyImported", false)
        set(v) { prefs.edit().putBoolean("legacyImported", v).apply() }

    companion object {
        const val RECENT_MAX = 6
    }
}
