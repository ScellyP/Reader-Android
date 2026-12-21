package com.scell.novelreader.redesign.data

/** What the "Delete chapters" dialog shows for what has been typed (parseChapterNumberInput / updateDeletePreview in reader.js). */
data class DeleteState(val number: Int?, val buttonLabel: String, val preview: String, val warn: Boolean) {
    val canDelete: Boolean get() = number != null
}

object DeletePreview {
    private val DIGITS = Regex("^\\d{1,6}$")

    /** A whole number from 1 to 999999, or null. */
    fun parseNumber(text: String): Int? {
        val t = ChapterParsing.jsTrim(text)
        if (!DIGITS.matches(t)) return null
        return t.toInt().takeIf { it >= 1 }
    }

    fun describe(input: String, chapterTitles: List<String>): DeleteState {
        val n = parseNumber(input)
        if (n == null) {
            return DeleteState(null, "Delete", if (ChapterParsing.jsTrim(input).isNotEmpty()) "Enter a whole number, 1 or higher." else "", false)
        }
        val hit = chapterTitles.count { t -> ChapterParsing.extractChapterNumber(t)?.let { it <= n } == true }
        val label = "Delete 1\u2013$n"
        return if (chapterTitles.isNotEmpty() && hit >= chapterTitles.size) {
            DeleteState(n, label, "This is every chapter in the list. With none left, \"Fetch new chapters\" has nothing to continue from.", true)
        } else {
            DeleteState(n, label, if (hit > 0) "Removes ${JobTextBuilder.chaptersWord(hit)} of the ${chapterTitles.size} in the list." else "No chapter in the list has a number that low.", false)
        }
    }
}
