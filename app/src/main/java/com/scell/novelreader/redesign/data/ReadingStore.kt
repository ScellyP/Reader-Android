package com.scell.novelreader.redesign.data

import android.content.Context

/**
 * Per-novel reading state the WebView app keeps in the page's localStorage: how far you scrolled in each
 * chapter, and which chapters are hidden. The Compose app keeps them in its own SharedPreferences (the
 * WebView's localStorage can't be read from native code), so they start empty here.
 * Same meaning as saveScrollProgress / deletedStorageKey in assets/reader.js.
 */
class ReadingStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("novel_reader_compose", Context.MODE_PRIVATE)

    private fun progressKey(novel: String, file: String) = "scrollProgress.$novel.$file"

    /** 0.0 (top) .. 1.0 (bottom) of the chapter's scrollable height. */
    fun progress(novel: String, file: String): Float = prefs.getFloat(progressKey(novel, file), 0f)

    fun saveProgress(novel: String, file: String, fraction: Float) {
        prefs.edit().putFloat(progressKey(novel, file), fraction.coerceIn(0f, 1f)).apply()
    }

    fun deleted(novel: String): Set<String> = prefs.getStringSet("deleted.$novel", emptySet()) ?: emptySet()
}
