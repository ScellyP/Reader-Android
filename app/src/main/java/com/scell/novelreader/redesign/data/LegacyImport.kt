package com.scell.novelreader.redesign.data

/**
 * Turns what the WebView app saved in localStorage (`novelReader_*` keys, see assets/legacy-export.html) into
 * the Compose app's own storage. Pure: no Android classes, so it is tested on the JVM.
 *
 * Keys, for a novel folder named N and a chapter file F:
 *   novelReader_scrollProgress_N_F   "0.4271"
 *   novelReader_bookmarks_N          [{...}, ...]
 *   novelReader_deleted_N            ["F", ...]
 *   novelReader_appearance           {"recentBg": [...], "recentText": [...], ...}
 * Novel and file names may contain "_", so the known novel names are matched as prefixes instead of splitting the key.
 */
object LegacyImport {

    class Result(
        val progress: List<Triple<String, String, Float>>,           // novel, file, fraction
        val bookmarks: Map<String, List<Bookmark>>,
        val deleted: Map<String, Set<String>>,
        val recentBg: List<String>,
        val recentText: List<String>,
    ) {
        val isEmpty: Boolean get() = progress.isEmpty() && bookmarks.isEmpty() && deleted.isEmpty() && recentBg.isEmpty() && recentText.isEmpty()
    }

    fun parse(dumpJson: String, novels: List<String>): Result {
        val dump = MiniJson.parse(dumpJson) as? Map<*, *> ?: return Result(emptyList(), emptyMap(), emptyMap(), emptyList(), emptyList())
        val progress = ArrayList<Triple<String, String, Float>>()
        val bookmarks = LinkedHashMap<String, List<Bookmark>>()
        val deleted = LinkedHashMap<String, Set<String>>()
        // Longest names first, so "Shadow Slave 2" is not taken for "Shadow Slave" + "_2...".
        val byLength = novels.sortedByDescending { it.length }

        for ((rawKey, rawValue) in dump) {
            val key = rawKey as? String ?: continue
            val value = rawValue as? String ?: continue
            when {
                key.startsWith("novelReader_scrollProgress_") -> {
                    val rest = key.removePrefix("novelReader_scrollProgress_")
                    val novel = byLength.firstOrNull { rest.startsWith(it + "_") } ?: continue
                    val file = rest.substring(novel.length + 1)
                    val f = value.toFloatOrNull() ?: continue
                    if (file.isNotEmpty() && f.isFinite() && f > 0f) progress.add(Triple(novel, file, f.coerceIn(0f, 1f)))
                }
                key.startsWith("novelReader_bookmarks_") -> {
                    val novel = key.removePrefix("novelReader_bookmarks_")
                    if (novel in novels) Bookmarks.fromJson(value).takeIf { it.isNotEmpty() }?.let { bookmarks[novel] = it }
                }
                key.startsWith("novelReader_deleted_") -> {
                    val novel = key.removePrefix("novelReader_deleted_")
                    val list = (MiniJson.parse(value) as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty()
                    if (novel in novels && list.isNotEmpty()) deleted[novel] = list
                }
            }
        }

        val appearance = (dump["novelReader_appearance"] as? String)?.let { MiniJson.parse(it) } as? Map<*, *>
        fun colours(name: String): List<String> =
            (appearance?.get(name) as? List<*>)?.filterIsInstance<String>()
                ?.filter { Regex("^#[0-9a-fA-F]{6}$").matches(it) }?.take(ReadingStoreLimits.RECENT_MAX) ?: emptyList()
        return Result(progress, bookmarks, deleted, colours("recentBg"), colours("recentText"))
    }
}

/** Kept apart so the pure code above does not need the Android-only ReadingStore class. */
internal object ReadingStoreLimits { const val RECENT_MAX = 6 }
