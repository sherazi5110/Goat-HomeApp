package com.horizon.home.cs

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
}
