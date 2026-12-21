package com.scell.novelreader.redesign.data

/**
 * A bookmark is either a whole chapter or one paragraph (made by pressing and holding it). The same shape and
 * rules as getBookmarks / toggleChapterBookmark / toggleParagraphBookmark in assets/reader.js:
 * { filename, chapterTitle, type: "chapter" | "paragraph", paragraphIndex?, snippet? }
 */
data class Bookmark(
    val filename: String,
    val chapterTitle: String,
    val type: String,           // "chapter" or "paragraph"
    val paragraphIndex: Int? = null,
    val snippet: String? = null,
) {
    val isChapter: Boolean get() = type == "chapter"
}

object Bookmarks {
    fun isChapterBookmarked(list: List<Bookmark>, filename: String) = list.any { it.type == "chapter" && it.filename == filename }

    fun isParagraphBookmarked(list: List<Bookmark>, filename: String, index: Int) =
        list.any { it.type == "paragraph" && it.filename == filename && it.paragraphIndex == index }

    fun toggleChapter(list: List<Bookmark>, filename: String, title: String): List<Bookmark> {
        val i = list.indexOfFirst { it.type == "chapter" && it.filename == filename }
        return if (i != -1) list.filterIndexed { n, _ -> n != i } else list + Bookmark(filename, title, "chapter")
    }

    fun toggleParagraph(list: List<Bookmark>, filename: String, title: String, index: Int, snippet: String): List<Bookmark> {
        val i = list.indexOfFirst { it.type == "paragraph" && it.filename == filename && it.paragraphIndex == index }
        return if (i != -1) list.filterIndexed { n, _ -> n != i } else list + Bookmark(filename, title, "paragraph", index, snippet)
    }

    /** Matched by type / file / paragraph, not by position (the list may have been redrawn). */
    fun remove(list: List<Bookmark>, b: Bookmark): List<Bookmark> {
        val i = list.indexOfFirst { it.type == b.type && it.filename == b.filename && it.paragraphIndex == b.paragraphIndex }
        return if (i != -1) list.filterIndexed { n, _ -> n != i } else list
    }

    /** The preview kept with a paragraph bookmark: the first 60 characters, then an ellipsis. */
    fun snippetOf(paragraph: String): String = paragraph.take(60) + if (paragraph.length > 60) "\u2026" else ""

    /** What the bookmarks list shows for one entry. */
    fun label(b: Bookmark): String = if (b.type == "chapter") b.chapterTitle else b.chapterTitle + " \u00b7 " + (b.snippet ?: "")

    // ---- JSON, exactly as the page writes it (so a list can be moved between the two apps) ----

    fun toJson(list: List<Bookmark>): String = list.joinToString(",", "[", "]") { b ->
        val parts = mutableListOf("\"filename\":" + Json.quote(b.filename), "\"chapterTitle\":" + Json.quote(b.chapterTitle), "\"type\":" + Json.quote(b.type))
        if (b.paragraphIndex != null) parts.add("\"paragraphIndex\":" + b.paragraphIndex)
        if (b.snippet != null) parts.add("\"snippet\":" + Json.quote(b.snippet))
        parts.joinToString(",", "{", "}")
    }

    fun fromJson(text: String?): List<Bookmark> {
        val arr = MiniJson.parse(text ?: return emptyList()) as? List<*> ?: return emptyList()
        return arr.mapNotNull { o ->
            val m = o as? Map<*, *> ?: return@mapNotNull null
            val filename = m["filename"] as? String ?: return@mapNotNull null
            val type = m["type"] as? String ?: return@mapNotNull null
            if (type != "chapter" && type != "paragraph") return@mapNotNull null
            Bookmark(
                filename = filename,
                chapterTitle = m["chapterTitle"] as? String ?: filename,
                type = type,
                paragraphIndex = (m["paragraphIndex"] as? Double)?.toInt(),
                snippet = m["snippet"] as? String,
            )
        }
    }
}

/** A small JSON reader (objects, arrays, strings, numbers, true / false / null): enough for the bookmark lists and the settings the page stored. */
object MiniJson {
    /** Null when the text is not valid JSON. Numbers come back as Double. */
    fun parse(text: String): Any? = try {
        val p = Parser(text)
        p.ws()
        val v = p.value()
        p.ws()
        if (p.i != text.length) null else v
    } catch (e: IllegalArgumentException) { null } catch (e: IndexOutOfBoundsException) { null }

    private class Parser(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun fail(): Nothing = throw IllegalArgumentException("bad json")
        fun value(): Any? {
            ws()
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) num() else fail()
            }
        }
        fun lit(word: String, v: Any?): Any? { if (!s.startsWith(word, i)) fail(); i += word.length; return v }
        fun num(): Double {
            val st = i
            if (s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            return s.substring(st, i).toDoubleOrNull() ?: fail()
        }
        fun str(): String {
            val sb = StringBuilder(); i++
            while (true) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> when (val e = s[i++]) {
                        '"', '\\', '/' -> sb.append(e)
                        'n' -> sb.append('\n'); 'r' -> sb.append('\r'); 't' -> sb.append('\t')
                        'b' -> sb.append('\b'); 'f' -> sb.append('\u000c')
                        'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                        else -> fail()
                    }
                    else -> sb.append(c)
                }
            }
        }
        fun arr(): List<Any?> {
            val out = ArrayList<Any?>(); i++; ws()
            if (s[i] == ']') { i++; return out }
            while (true) {
                out.add(value()); ws()
                when (s[i++]) { ',' -> continue; ']' -> return out; else -> fail() }
            }
        }
        fun obj(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>(); i++; ws()
            if (s[i] == '}') { i++; return out }
            while (true) {
                ws(); if (s[i] != '"') fail()
                val k = str(); ws(); if (s[i++] != ':') fail()
                out[k] = value(); ws()
                when (s[i++]) { ',' -> continue; '}' -> return out; else -> fail() }
            }
        }
    }
}
