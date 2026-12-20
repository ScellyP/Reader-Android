package com.scell.novelreader.redesign.data

import java.math.BigInteger
import java.text.Normalizer

/**
 * One chapter file, parsed. This is a line-for-line port of parseChapterFile / compareChapters /
 * isNoiseParagraph in assets/reader.js, so the Compose reader shows the same titles, the same order
 * and the same paragraphs as the WebView reader. No Android classes here: it runs on the plain JVM
 * (see tests/jvm/ChapterParsingTest.kt).
 */
data class Chapter(val title: String, val text: String, val filename: String)

object ChapterParsing {

    /** JavaScript's String.prototype.trim: like Kotlin's trim() but a BOM counts as whitespace too. */
    fun jsTrim(s: String): String = s.trim { it.isWhitespace() || it == '\uFEFF' }

    private val SEPARATOR_LINE = Regex("^=+$")
    private val PARAGRAPH_BREAK = Regex("\n[\\s\uFEFF]*\n")
    private val LINE_BREAK = Regex("\r?\n")
    private val TXT_SUFFIX = Regex("\\.txt$", RegexOption.IGNORE_CASE)

    fun parseChapterFile(filename: String, raw: String): Chapter {
        val lines = raw.split(LINE_BREAK)
        var title = filename.replace(TXT_SUFFIX, "")
        var bodyStart: Int

        if (lines.isNotEmpty() && jsTrim(lines[0]).isNotEmpty()) {
            title = jsTrim(lines[0])
        }
        val sepIndex = lines.indexOfFirst { SEPARATOR_LINE.matches(jsTrim(it)) }
        if (sepIndex != -1) {
            bodyStart = sepIndex + 1
            while (bodyStart < lines.size && jsTrim(lines[bodyStart]).isEmpty()) bodyStart++
        } else {
            bodyStart = 0
            title = filename.replace(TXT_SUFFIX, "")
        }
        val body = jsTrim(lines.drop(bodyStart).joinToString("\n"))
        return Chapter(title, body.ifEmpty { jsTrim(raw) }, filename)
    }

    private val CHAPTER_NUMBER = Regex("chapter\\s*#?\\s*(\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE)
    private val ANY_NUMBER = Regex("(\\d+(?:\\.\\d+)?)")

    /** "Chapter 2009 : A Wolf" -> 2009.0. A number right after the word "chapter" wins; null when there is none. */
    fun extractChapterNumber(title: String?): Double? {
        if (title.isNullOrEmpty()) return null
        CHAPTER_NUMBER.find(title)?.let { return it.groupValues[1].toDouble() }
        return ANY_NUMBER.find(title)?.groupValues?.get(1)?.toDouble()
    }

    private fun foldForCompare(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

    /**
     * "chapter2.txt" before "chapter10.txt", ignoring case and accents: what
     * a.localeCompare(b, undefined, { numeric: true, sensitivity: 'base' }) does in the page.
     */
    fun naturalCompare(a: String, b: String): Int {
        val x = foldForCompare(a)
        val y = foldForCompare(b)
        var i = 0
        var j = 0
        while (i < x.length && j < y.length) {
            if (x[i].isDigit() && y[j].isDigit()) {
                var ie = i
                while (ie < x.length && x[ie].isDigit()) ie++
                var je = j
                while (je < y.length && y[je].isDigit()) je++
                val c = BigInteger(x.substring(i, ie)).compareTo(BigInteger(y.substring(j, je)))
                if (c != 0) return c
                i = ie
                j = je
            } else {
                if (x[i] != y[j]) return x[i].compareTo(y[j])
                i++
                j++
            }
        }
        return (x.length - i).compareTo(y.length - j)
    }

    /** The real chapter order: by the number in each title, then by file name. */
    fun compareChapters(a: Chapter, b: Chapter): Int {
        val numA = extractChapterNumber(a.title)
        val numB = extractChapterNumber(b.title)
        if (numA != null && numB != null && numA != numB) return numA.compareTo(numB)
        if (numA != null && numB == null) return -1
        if (numA == null && numB != null) return 1
        return naturalCompare(a.filename, b.filename)
    }

    private val NON_ALNUM = Regex("[^a-z0-9]")
    private val NAV_ONLY = setOf(
        "prevchapter", "nextchapter", "previouschapter",
        "prevchapternextchapter", "previouschapternextchapter",
        "nextchapterprevchapter", "nextchapterpreviouschapter",
        "prev", "next", "previous",
        "tableofcontents", "backtocontents", "chapterlist",
    )

    /** Scraper leftovers: an empty line, the title repeated, a bare "Next Chapter" link. */
    fun isNoiseParagraph(text: String, title: String): Boolean {
        fun norm(s: String) = s.lowercase().replace(NON_ALNUM, "")
        val n = norm(text)
        if (n.isEmpty()) return true
        if (n == norm(title)) return true
        return n in NAV_ONLY
    }

    /** The paragraphs the reader shows, in order. */
    fun paragraphsOf(chapter: Chapter): List<String> =
        chapter.text.split(PARAGRAPH_BREAK)
            .map { jsTrim(it) }
            .filter { it.isNotEmpty() && !isNoiseParagraph(it, chapter.title) }
}
