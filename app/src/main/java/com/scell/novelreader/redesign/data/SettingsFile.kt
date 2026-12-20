package com.scell.novelreader.redesign.data

/**
 * Novel/settings.txt, the same file the WebView app writes (assets/settings-file.js).
 *
 * Format: one `key = value` per line, value written as JSON, `#` lines are comments. Only the settings
 * the Compose reader knows are read or written here; every other line (the music settings, anything the
 * WebView app added) is kept exactly as it was, so the two apps can share one file.
 */
data class Appearance(
    val fontSize: Int = 19,
    val fontFamily: String = DEFAULT_FONT_FAMILY,
    val readBg: String = "#0b0d12",
    val readText: String = "#cfc9bb",
    val lineHeight: Double = 1.7,
    val letterSpacing: Double = 2.3,
    val flipDuration: Int = 1250,
    val tapScrollLines: Int = 27,
    val smartScroll: Boolean = false,
    val volumeScroll: Boolean = true,
    val audioVolumeKeys: Boolean = true,
    val adaptiveBrightness: Boolean = false,
    val themePreset: String? = null,
) {
    companion object {
        const val DEFAULT_FONT_FAMILY = "'Newsreader', Georgia, serif"
    }
}

class SettingsFile(text: String = "") {

    /** key -> raw JSON text, in file order. */
    private val entries = LinkedHashMap<String, String>()

    init {
        text.split(Regex("\r?\n")).take(MAX_LINES).forEach { raw ->
            val line = ChapterParsing.jsTrim(raw)
            if (line.isEmpty() || line[0] == '#') return@forEach
            val eq = line.indexOf('=')
            if (eq < 1) return@forEach
            entries[line.substring(0, eq).trim()] = line.substring(eq + 1).trim()
        }
    }

    // ---- appearance.* ----

    fun appearance(): Appearance {
        val d = Appearance()
        fun num(field: String, min: Double, max: Double): Double? =
            Json.number(entries["appearance.$field"])?.takeIf { it in min..max }
        fun bool(field: String): Boolean? = Json.bool(entries["appearance.$field"])
        fun str(field: String, re: Regex): String? =
            Json.string(entries["appearance.$field"])?.takeIf { re.matches(it) }
        return Appearance(
            fontSize = num("fontSize", 13.0, 32.0)?.toInt() ?: d.fontSize,
            fontFamily = str("fontFamily", FONT_FAMILY)?.takeIf { it.isNotEmpty() } ?: d.fontFamily,
            readBg = str("readBg", HEX_COLOR) ?: d.readBg,
            readText = str("readText", HEX_COLOR) ?: d.readText,
            lineHeight = num("lineHeight", 1.2, 2.6) ?: d.lineHeight,
            letterSpacing = num("letterSpacing", -0.5, 3.0) ?: d.letterSpacing,
            flipDuration = num("flipDuration", 200.0, 3000.0)?.toInt() ?: d.flipDuration,
            tapScrollLines = num("tapScrollLines", 3.0, 30.0)?.toInt() ?: d.tapScrollLines,
            smartScroll = bool("smartScroll") ?: d.smartScroll,
            volumeScroll = bool("volumeScroll") ?: d.volumeScroll,
            audioVolumeKeys = bool("audioVolumeKeys") ?: d.audioVolumeKeys,
            adaptiveBrightness = bool("adaptiveBrightness") ?: d.adaptiveBrightness,
            themePreset = str("themePreset", PRESET),
        )
    }

    /** Writes every appearance field (the WebView app does the same when a setting changes). */
    fun setAppearance(a: Appearance) {
        entries["appearance.fontSize"] = a.fontSize.toString()
        entries["appearance.fontFamily"] = Json.quote(a.fontFamily)
        entries["appearance.readBg"] = Json.quote(a.readBg)
        entries["appearance.readText"] = Json.quote(a.readText)
        entries["appearance.lineHeight"] = Json.numberText(a.lineHeight)
        entries["appearance.letterSpacing"] = Json.numberText(a.letterSpacing)
        entries["appearance.flipDuration"] = a.flipDuration.toString()
        entries["appearance.tapScrollLines"] = a.tapScrollLines.toString()
        entries["appearance.smartScroll"] = a.smartScroll.toString()
        entries["appearance.volumeScroll"] = a.volumeScroll.toString()
        entries["appearance.audioVolumeKeys"] = a.audioVolumeKeys.toString()
        entries["appearance.adaptiveBrightness"] = a.adaptiveBrightness.toString()
        if (a.themePreset != null) entries["appearance.themePreset"] = Json.quote(a.themePreset)
        else entries.remove("appearance.themePreset")
    }

    // ---- currentNovel and lastChapter.<novel> ----

    fun currentNovel(): String? =
        Json.string(entries["currentNovel"])?.takeIf { isName(it) }

    fun setCurrentNovel(name: String?) {
        if (name == null) entries.remove("currentNovel") else entries["currentNovel"] = Json.quote(name)
    }

    fun lastChapter(novel: String): String? =
        Json.string(entries[LAST_PREFIX + escName(novel)])?.takeIf { isName(it) }

    fun setLastChapter(novel: String, chapterFile: String) {
        entries[LAST_PREFIX + escName(novel)] = Json.quote(chapterFile)
    }

    // ---- text ----

    fun toText(): String {
        val sb = StringBuilder(HEADER)
        entries.forEach { (k, v) -> sb.append(k).append(" = ").append(v).append('\n') }
        return sb.toString()
    }

    companion object {
        private const val MAX_LINES = 5000
        private const val LAST_PREFIX = "lastChapter."
        private val HEX_COLOR = Regex("^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")
        private val FONT_FAMILY = Regex("^[A-Za-z0-9 ,'\"._-]{1,200}$")
        private val PRESET = Regex("^[a-z0-9_-]{1,32}$")
        private const val HEADER =
            "# Novel Reader settings\n" +
                "# One \"key = value\" per line (values are JSON). Edit while the app is closed.\n" +
                "# Delete a line to go back to that setting's default.\n\n"

        /** A novel folder name or chapter file name: 1-255 chars, no control characters, no path separators. */
        fun isName(v: String): Boolean =
            v.length in 1..255 && v.none { it.code < 0x20 || it.code == 0x7f } && v.none { it == '/' || it == '\\' }

        fun escName(n: String): String = n.replace("%", "%25").replace("=", "%3D").replace("\r", "%0D").replace("\n", "%0A")
    }
}

/** Just enough JSON for the scalar values settings.txt holds. */
internal object Json {
    fun quote(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c == '\n' -> sb.append("\\n")
            c == '\r' -> sb.append("\\r")
            c == '\t' -> sb.append("\\t")
            c.code < 0x20 -> sb.append("\\u%04x".format(c.code))
            else -> sb.append(c)
        }
        return sb.append('"').toString()
    }

    /** 1.7 -> "1.7", 20.0 -> "20" (what JSON.stringify gives). */
    fun numberText(d: Double): String =
        if (d == Math.rint(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()

    fun number(raw: String?): Double? = raw?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }

    fun bool(raw: String?): Boolean? = when (raw?.trim()) {
        "true" -> true
        "false" -> false
        else -> null
    }

    fun string(raw: String?): String? {
        val t = raw?.trim() ?: return null
        if (t.length < 2 || t.first() != '"' || t.last() != '"') return t.takeIf { it.isNotEmpty() && !t.startsWith("\"") } // hand-typed bare word
        val sb = StringBuilder()
        var i = 1
        while (i < t.length - 1) {
            val c = t[i]
            if (c != '\\') { sb.append(c); i++; continue }
            if (i + 1 >= t.length - 1) return null
            when (val e = t[i + 1]) {
                '"', '\\', '/' -> sb.append(e)
                'n' -> sb.append('\n')
                'r' -> sb.append('\r')
                't' -> sb.append('\t')
                'b' -> sb.append('\b')
                'f' -> sb.append('\u000c')
                'u' -> {
                    if (i + 5 >= t.length) return null
                    sb.append(t.substring(i + 2, i + 6).toIntOrNull(16)?.toChar() ?: return null)
                    i += 4
                }
                else -> return null
            }
            i += 2
        }
        return sb.toString()
    }
}
