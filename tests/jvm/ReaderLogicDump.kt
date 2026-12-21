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
import com.scell.novelreader.redesign.data.Bookmark
import com.scell.novelreader.redesign.data.Bookmarks
import com.scell.novelreader.redesign.data.DeletePreview
import com.scell.novelreader.redesign.data.JobInfo
import com.scell.novelreader.redesign.data.LegacyImport
import com.scell.novelreader.redesign.data.JobTextBuilder
import com.scell.novelreader.redesign.data.NovelRepository
import com.scell.novelreader.redesign.data.SmartScroll
import com.scell.novelreader.redesign.data.Span
import com.scell.novelreader.redesign.data.UpdatePlan
import com.scell.novelreader.redesign.data.UpdateState
import com.scell.novelreader.redesign.ui.theme.ColorMath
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
            // smart <down 0|1> <paneTop> <paneBottom> <top:bottom> ...  ->  pixels or "null"
            "smart" -> {
                val spans = p.drop(4).map { it.split(":") }.map { Span(it[0].toFloat(), it[1].toFloat()) }
                val d = SmartScroll.delta(spans, p[2].toFloat(), p[3].toFloat(), p[1] == "1")
                out.append(if (d == null) "null" else "%.3f".format(d)).append('\n')
            }
            // hsv <hex6>  ->  h,s,v (6 decimals), then the colour back from h,s,v
            "hsv" -> {
                val rgb = ColorMath.parseHex6(unhex(p[1]))!!
                val c = ColorMath.rgbToHsv(rgb)
                out.append("%.6f,%.6f,%.6f".format(c.h, c.s, c.v)).append(',').append(ColorMath.toHex(ColorMath.hsvToRgb(c.h, c.s, c.v))).append('\n')
            }
            // wheel <h> <s> <v>  ->  hex
            "wheel" -> out.append(ColorMath.toHex(ColorMath.hsvToRgb(p[1].toDouble(), p[2].toDouble(), p[3].toDouble()))).append('\n')
            // bm <op> ...  one line per sequence, ops separated by ";" and fields by ","
            "bm" -> {
                var list = emptyList<Bookmark>()
                unhex(p[1]).split(";").filter { it.isNotEmpty() }.forEach { op ->
                    val f = op.split(",").map { unhex(it) }
                    list = when (f[0]) {
                        "chapter" -> Bookmarks.toggleChapter(list, f[1], f[2])
                        "para" -> Bookmarks.toggleParagraph(list, f[1], f[2], f[3].toInt(), f[4])
                        "remove" -> Bookmarks.remove(list, Bookmark(f[1], f[2], f[3], f[4].takeIf { it.isNotEmpty() }?.toInt(), null))
                        else -> list
                    }
                }
                val json = Bookmarks.toJson(list)
                val back = Bookmarks.toJson(Bookmarks.fromJson(json))
                out.append(hex(json)).append(' ').append(hex(back)).append(' ')
                    .append(hex(list.joinToString("\u0001") { Bookmarks.label(it) })).append(' ')
                    .append(hex(Bookmarks.snippetOf(unhex(p[2])))).append('\n')
            }
            // job <kind> <status> <count> <elapsedMs> <message> <latest>
            "job" -> {
                val t = JobTextBuilder.describe(JobInfo("1", unhex(p[1]), unhex(p[2]), "n", p[3].toInt(), unhex(p[5]), unhex(p[6])), p[4].toLong())
                out.append(listOf(t.title, t.phase, t.status, t.latest, t.message, t.button).joinToString("\u0001") { hex(it) }.let { hex(it) }).append('\n')
            }
            // update <status> <step> <current> <version> <percent> <message> <manual>
            "update" -> {
                val b = UpdatePlan.plan(UpdateState(unhex(p[1]), unhex(p[2]), unhex(p[3]), unhex(p[4]), p[5].toDouble(), unhex(p[6]), p[7] == "1"))
                out.append(hex("${b.show}|${b.text}|${b.progress}|${b.actionLabel}|${b.actionCall}|${b.dot}|${b.autoHide}")).append('\n')
            }
            // del <input> <title> <title> ...
            "del" -> {
                val d = DeletePreview.describe(unhex(p[1]), p.drop(2).map { unhex(it) })
                out.append(hex("${d.canDelete}|${d.buttonLabel}|${d.preview}|${d.warn}")).append('\n')
            }
            // legacy <dump json> <novel> <novel> ...
            "legacy" -> {
                val r = LegacyImport.parse(unhex(p[1]), p.drop(2).map { unhex(it) })
                val lines = r.progress.map { "p:${it.first}|${it.second}|${it.third}" } +
                    r.bookmarks.map { (n, l) -> "b:$n|" + l.joinToString("/") { com.scell.novelreader.redesign.data.Bookmarks.label(it) } } +
                    r.deleted.map { (n, d) -> "d:$n|" + d.sorted().joinToString("/") } +
                    listOf("rb:" + r.recentBg.joinToString(","), "rt:" + r.recentText.joinToString(","))
                out.append(hex(lines.joinToString("\u0001"))).append('\n')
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
