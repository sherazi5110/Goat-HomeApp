package com.goat.home.cs

import android.content.SharedPreferences

/** The player and extension settings (Settings → Extensions & player). */
object Settings {
    val prefs: SharedPreferences get() = App.context.getSharedPreferences("cs_settings", 0)

    private fun bool(key: String, def: Boolean) = prefs.getBoolean(key, def)
    private fun int(key: String, def: Int) = prefs.getInt(key, def)

    /** Start the best source as soon as it's found (off: always show the sources first). */
    var autoPlay: Boolean
        get() = bool("auto_play", true)
        set(v) { prefs.edit().putBoolean("auto_play", v).apply() }

    /** Start looking for a title's sources when its page opens, so Play starts sooner. */
    var prepareSources: Boolean
        get() = bool("prepare_sources", true)
        set(v) { prefs.edit().putBoolean("prepare_sources", v).apply() }

    /** How long an extension may look for sources. */
    var sourcesTimeoutSeconds: Int
        get() = int("sources_timeout", 40)
        set(v) { prefs.edit().putInt("sources_timeout", v).apply() }

    /** Preferred quality (0 = best available). */
    var preferredQuality: Int
        get() = int("preferred_quality", 0)
        set(v) { prefs.edit().putInt("preferred_quality", v).apply() }

    /** Sources whose names mention these languages come first ("Hindi", "English"; comma separated). */
    var audioLanguage: String
        get() = prefs.getString("audio_language", "") ?: ""
        set(v) { prefs.edit().putString("audio_language", v).apply() }

    var autoUpdateExtensions: Boolean
        get() = bool("auto_update_extensions", true)
        set(v) { prefs.edit().putBoolean("auto_update_extensions", v).apply() }

    /** Live TV: the country picked last ("ALL" for every country). */
    var liveCountry: String?
        get() = prefs.getString("live_country", null)
        set(v) { prefs.edit().putString("live_country", v).apply() }

    // ---- player (Stream Goat's player settings)

    private fun str(key: String, def: String) = prefs.getString(key, def) ?: def

    /** Play the next episode by itself at the end (with a 10-second countdown). */
    var autoPlayNext: Boolean
        get() = bool("auto_play_next", true)
        set(v) { prefs.edit().putBoolean("auto_play_next", v).apply() }

    /** Subtitles in these languages are turned on by themselves ("en", "English, Hindi"; empty = off). */
    var subtitleLanguage: String
        get() = str("subtitle_language", "")
        set(v) { prefs.edit().putString("subtitle_language", v).apply() }

    /** FIT, FILL or STRETCH. */
    var playerZoom: String
        get() = str("player_zoom", "FIT")
        set(v) { prefs.edit().putString("player_zoom", v).apply() }

    /** Volume in percent; above 100 makes quiet streams louder. */
    var volumeBoost: Int
        get() = int("volume_boost", 100)
        set(v) { prefs.edit().putInt("volume_boost", v).apply() }

    /** How far ahead the player loads (seconds). */
    var bufferAheadSec: Int
        get() = int("buffer_ahead", 60)
        set(v) { prefs.edit().putInt("buffer_ahead", v).apply() }

    /** Memory for the buffer (MB; 0 = automatic). */
    var bufferMemoryMb: Int
        get() = int("buffer_memory", 0)
        set(v) { prefs.edit().putInt("buffer_memory", v).apply() }

    /** How much must be loaded before the picture starts (ms). */
    var startBufferMs: Int
        get() = int("start_buffer", 1500)
        set(v) { prefs.edit().putInt("start_buffer", v).apply() }

    // ---- subtitle style
    var subtitleSize: String
        get() = str("sub_size", "NORMAL")
        set(v) { prefs.edit().putString("sub_size", v).apply() }
    var subtitleColor: String
        get() = str("sub_color", "#ffffff")
        set(v) { prefs.edit().putString("sub_color", v).apply() }
    var subtitleEdge: String
        get() = str("sub_edge", "OUTLINE")
        set(v) { prefs.edit().putString("sub_edge", v).apply() }
    var subtitleBackground: Boolean
        get() = bool("sub_background", false)
        set(v) { prefs.edit().putBoolean("sub_background", v).apply() }
    var subtitleBackgroundOpacity: Int
        get() = int("sub_background_opacity", 60)
        set(v) { prefs.edit().putInt("sub_background_opacity", v).apply() }
    var subtitleHeight: Int
        get() = int("sub_height", 0)
        set(v) { prefs.edit().putInt("sub_height", v).apply() }
    var subtitleBold: Boolean
        get() = bool("sub_bold", false)
        set(v) { prefs.edit().putBoolean("sub_bold", v).apply() }
    var subtitleFont: String
        get() = str("sub_font", "DEFAULT")
        set(v) { prefs.edit().putString("sub_font", v).apply() }

    // ---- skip intro (anime, AniSkip) and subtitle clean-up
    var skipButtons: Boolean
        get() = bool("skip_buttons", true)
        set(v) { prefs.edit().putBoolean("skip_buttons", v).apply() }
    var autoSkip: Boolean
        get() = bool("auto_skip", false)
        set(v) { prefs.edit().putBoolean("auto_skip", v).apply() }
    var subtitleNoCaptions: Boolean
        get() = bool("sub_no_captions", false)
        set(v) { prefs.edit().putBoolean("sub_no_captions", v).apply() }
    var subtitleNoAds: Boolean
        get() = bool("sub_no_ads", true)
        set(v) { prefs.edit().putBoolean("sub_no_ads", v).apply() }
    var subtitleUppercase: Boolean
        get() = bool("sub_uppercase", false)
        set(v) { prefs.edit().putBoolean("sub_uppercase", v).apply() }
    var subtitleItalic: Boolean
        get() = bool("sub_italic", false)
        set(v) { prefs.edit().putBoolean("sub_italic", v).apply() }
}
