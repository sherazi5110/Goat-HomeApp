package com.goat.home.cs.player

import com.goat.home.cs.Settings

/** How subtitles look (Stream Goat's subtitle style, for ExoPlayer's subtitle view). */
object SubtitleStyle {
    val sizes = listOf("TINY" to "Tiny", "SMALL" to "Small", "NORMAL" to "Normal", "LARGE" to "Large", "HUGE" to "Huge")
    val colors = listOf("#ffffff" to "White", "#ffeb3b" to "Yellow", "#7fdbff" to "Cyan", "#8bc34a" to "Green", "#ff9800" to "Orange", "#ff80ab" to "Pink")
    val fonts = listOf("DEFAULT" to "Default", "SERIF" to "Serif", "MONO" to "Monospace", "CONDENSED" to "Condensed")
    val edges = listOf("OUTLINE" to "Outline", "SHADOW" to "Shadow", "NONE" to "None")
    val heights = listOf(0 to "Bottom", 1 to "Raised", 2 to "Higher", 3 to "High")
    val opacities = listOf(30 to "Light", 60 to "Medium", 85 to "Dark")

    fun label(list: List<Pair<String, String>>, v: String) = list.firstOrNull { it.first == v }?.second ?: list.first().second

    /** The text's height as a share of the picture's. */
    fun exoTextSize(size: String) = when (size) { "TINY" -> 0.038f; "SMALL" -> 0.045f; "LARGE" -> 0.066f; "HUGE" -> 0.085f; else -> 0.0533f }

    /** The space under the subtitles as a share of the picture's height. */
    fun exoBottom(height: Int) = when (height) { 1 -> 0.14f; 2 -> 0.22f; 3 -> 0.30f; else -> 0.08f }

    fun rgb(hex: String): Int = hex.removePrefix("#").toIntOrNull(16)?.and(0xffffff) ?: 0xffffff

    /** Applies the chosen style to [v]. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun apply(v: androidx.media3.ui.SubtitleView) {
        val s = Settings
        val edge = when (s.subtitleEdge) {
            "NONE" -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_NONE
            "SHADOW" -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
            else -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE
        }
        val family = when (s.subtitleFont) { "SERIF" -> "serif"; "MONO" -> "monospace"; "CONDENSED" -> "sans-serif-condensed"; else -> "sans-serif" }
        val alpha = (s.subtitleBackgroundOpacity.coerceIn(0, 100) * 255 / 100) shl 24
        v.setStyle(androidx.media3.ui.CaptionStyleCompat(
            0xff000000.toInt() or rgb(s.subtitleColor),
            if (s.subtitleBackground) alpha else android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT,
            edge, 0xff000000.toInt(),
            android.graphics.Typeface.create(family, if (s.subtitleBold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL),
        ))
        v.setApplyEmbeddedStyles(false)
        v.setApplyEmbeddedFontSizes(false)
        v.setFractionalTextSize(exoTextSize(s.subtitleSize))
        v.setBottomPaddingFraction(exoBottom(s.subtitleHeight))
    }

    // ---- clean-up of subtitle files (Stream Goat's): closed captions, ads, capitals, italic

    data class Clean(val noCaptions: Boolean = false, val noAds: Boolean = true, val uppercase: Boolean = false, val italic: Boolean = false) {
        val active get() = noCaptions || noAds || uppercase || italic
        val key get() = (if (noCaptions) "c" else "") + (if (noAds) "a" else "") + (if (uppercase) "u" else "") + (if (italic) "i" else "")
    }

    fun currentClean() = Clean(Settings.subtitleNoCaptions, Settings.subtitleNoAds, Settings.subtitleUppercase, Settings.subtitleItalic)

    private val timing = Regex("""-->""")
    private val bracketed = Regex("""\[[^\]\n]*]|\([^)\n]*\)""")
    private val music = Regex("""^[\s\-–]*[♪♫#*]+.*$|^.*[♪♫]+[\s\-–]*$""")
    private val speaker = Regex("""^(\s*(?:<[^>]+>\s*)*[-–]?\s*)[A-Z][A-Z0-9 .'&#-]{0,30}:\s+""")
    private val tags = Regex("""<[^>]*>""")
    private val ad = Regex(
        """(?i)(\b(subtitles?|subs|synced?|sync|resync(ed)?|corrected|ripped|captions?|captioned|translated|translation|timing|encoded|transcript)\s*(and\s*\w+\s*)?(by|:)\s*\S)""" +
            """|opensubtitles|addic7ed|subscene|podnapisi|yts\.|yify|\bwww\.|https?://|\.(com|org|net|io|tv|me)\b""" +
            """|downloaded from|support us|become (a )?vip|advertise your|rate this subtitle|osdb|subdl""",
    )

    private fun plain(line: String) = line.replace(tags, "").replace(Regex("""^[\s\-–]+|[\s\-–]+$"""), "")

    /** One cue's text lines after the clean-up; empty = drop the cue. */
    internal fun cleanLines(lines: List<String>, c: Clean): List<String> {
        var out = lines
        if (c.noAds && out.any { ad.containsMatchIn(it.replace(tags, "")) }) return emptyList()
        if (c.noCaptions) out = out.map { l ->
            if (music.matches(plain(l))) "" else l.replace(bracketed, "").replace(speaker, "$1").replace(Regex("""\s{2,}"""), " ")
                .replace(Regex("""^((?:<[^>]+>)*)\s+"""), "$1").replace(Regex("""\s+(</[^>]+>)"""), "$1").trimEnd()
        }
        out = out.filter { plain(it).isNotEmpty() }
        if (c.uppercase) out = out.map { l ->
            buildString {
                var i = 0
                tags.findAll(l).forEach { m -> append(l.substring(i, m.range.first).uppercase()); append(m.value); i = m.range.last + 1 }
                append(l.substring(i).uppercase())
            }
        }
        if (c.italic && out.isNotEmpty()) out = out.map { if (it.contains("<i>", true)) it else "<i>$it</i>" }
        return out
    }

    /** Cleans an SRT or WebVTT file's text; other formats (ASS/SSA) are returned unchanged. */
    fun clean(text: String, c: Clean): String {
        if (!c.active) return text
        val t = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        if (t.trimStart().startsWith("[Script Info]", true) || t.contains("\n[Events]")) return text
        val vtt = t.trimStart().startsWith("WEBVTT")
        val blocks = t.split(Regex("""\n[ \t]*\n+"""))
        val out = StringBuilder()
        var n = 0
        for (b in blocks) {
            val lines = b.trim('\n').split('\n')
            val at = lines.indexOfFirst { timing.containsMatchIn(it) }
            if (at < 0) { if (b.isNotBlank()) out.append(b.trim('\n')).append("\n\n"); continue }
            val text2 = cleanLines(lines.drop(at + 1), c)
            if (text2.isEmpty()) continue
            n++
            val head = lines.take(at)
            if (!vtt) out.append(n).append('\n') else head.forEach { out.append(it).append('\n') }
            out.append(lines[at]).append('\n')
            text2.forEach { out.append(it).append('\n') }
            out.append('\n')
        }
        return out.toString()
    }

    /** Subtitle file bytes → text: UTF-8 (with or without BOM), UTF-16, else the detected or a Western charset. */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 2 && (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() || bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()))
            return String(bytes, Charsets.UTF_16)
        val utf8 = Charsets.UTF_8.newDecoder()
        runCatching { return utf8.decode(java.nio.ByteBuffer.wrap(bytes)).toString() }
        val detected = runCatching {
            val d = org.mozilla.universalchardet.UniversalDetector()
            d.handleData(bytes, 0, bytes.size); d.dataEnd()
            d.detectedCharset?.let { java.nio.charset.Charset.forName(it) }
        }.getOrNull()
        return String(bytes, detected ?: java.nio.charset.Charset.forName("windows-1252"))
    }
}
