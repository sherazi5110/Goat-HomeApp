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
}
