// Plain-JVM dump for tests/compose-logic.test.js: runs the Compose reader's logic (ChapterParsing.kt,
// PaletteMath.kt, SettingsFile.kt) on the inputs in a file and prints one hex-encoded answer per line, so the
// test can compare them with what assets/reader.js answers for the same inputs.
//   kotlinc app/src/main/java/com/scell/novelreader/redesign/data/ChapterParsing.kt \
//           app/src/main/java/com/scell/novelreader/redesign/data/SettingsFile.kt \
//           app/src/main/java/com/scell/novelreader/redesign/ui/theme/PaletteMath.kt \
//           app/src/main/java/com/scell/novelreader/redesign/data/NovelRepository.kt \
//           tests/jvm/ReaderLogicDump.kt -include-runtime -d /tmp/logic.jar
package com.scell.novelreader.redesign

import com.scell.novelreader.redesign.data.Chapter
import com.scell.novelreader.redesign.data.ChapterParsing
import com.scell.novelreader.redesign.data.NovelRepository
import com.scell.novelreader.redesign.data.SettingsFile
import com.scell.novelreader.redesign.ui.theme.PaletteMath
import java.io.File

private fun unhex(s: String) = if (s.isEmpty()) "" else String(s.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), Charsets.UTF_8)
private fun hex(s: String) = s.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) }

fun main(args: Array<String>) {
    val out = StringBuilder()
    File(args[0]).readLines().filter { it.isNotBlank() }.forEach { line ->
        val p = line.split(" ")
        when (p[0]) {
            // parse <filename> <raw>  ->  <title> <text> <paragraphs joined by \u0001>
            "parse" -> {
                val ch = ChapterParsing.parseChapterFile(unhex(p[1]), unhex(p[2]))
                out.append(hex(ch.title)).append(' ').append(hex(ch.text)).append(' ')
                    .append(hex(ChapterParsing.paragraphsOf(ch).joinToString("\u0001"))).append('\n')
            }
            // order <title|filename> ...  ->  indexes in reading order
            "order" -> {
                val chapters = p.drop(1).map { it.split("|") }.map { Chapter(unhex(it[0]), "", unhex(it[1])) }
                val sorted = chapters.withIndex().sortedWith { a, b -> ChapterParsing.compareChapters(a.value, b.value) }
                out.append(sorted.joinToString(",") { it.index.toString() }).append('\n')
            }
            // palette <bg> <text>
            "palette" -> {
                val pal = PaletteMath.palette(unhex(p[1]), unhex(p[2]))
                out.append(listOf(pal.panel2, pal.raised, pal.border, pal.borderStrong, pal.muted, pal.faint, pal.accentStrong)
                    .joinToString(",") { PaletteMath.toHex(it) }).append(',').append(pal.isLight).append('\n')
            }
            // settings <text>  ->  appearance + currentNovel + a rewrite round trip
            "settings" -> {
                val s = SettingsFile(unhex(p[1]))
                val a = s.appearance()
                out.append("${a.fontSize},${a.lineHeight},${a.letterSpacing},${a.flipDuration},${a.tapScrollLines},${a.readBg},${a.readText},${a.smartScroll},${a.volumeScroll}")
                    .append('|').append(s.currentNovel() ?: "-").append('|').append(s.lastChapter("Shadow Slave") ?: "-").append('\n')
            }
            // repo <dir>  ->  the novels found, then each novel's chapter titles in reading order
            "repo" -> {
                val repo = NovelRepository(File(unhex(p[1])))
                val novels = repo.listNovels()
                out.append(hex(novels.joinToString("\u0001"))).append('\n')
                novels.forEach { n -> out.append(hex(repo.loadChapters(n, setOf("c5.txt")).joinToString("\u0001") { it.title })).append('\n') }
            }
            "roundtrip" -> {
                val s = SettingsFile(unhex(p[1]))
                s.setAppearance(s.appearance())
                s.setLastChapter("A=B", "Chapter 1.txt")
                out.append(hex(s.toText())).append('\n')
            }
        }
    }
    print(out)
}
