package com.horizon.home.cs

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.lagradost.cloudstream3.app
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * App updates from this launcher's GitHub releases (the "latest" release that GitHub Actions publishes on every
 * change): the APK is downloaded here and handed to Android's installer.
 */
object Updates {
    const val REPO = "sherazi5110/New-launcher"
    private val prefs get() = App.context.getSharedPreferences("cs_settings", 0)

    /** Check once a day, shortly after the projector starts. */
    var auto: Boolean
        get() = prefs.getBoolean("update_check", true)
        set(v) { prefs.edit().putBoolean("update_check", v).apply() }

    var lastCheck: Long
        get() = prefs.getLong("update_last_check", 0)
        set(v) { prefs.edit().putLong("update_last_check", v).apply() }

    data class Release(val apkUrl: String, val builtAt: Long, val notes: String)

    fun versionName(c: Context): String =
        runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "?"

    /** The newest release when it was built after this copy was installed, else null. */
    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        lastCheck = System.currentTimeMillis()
        val json = JSONObject(app.get("https://api.github.com/repos/$REPO/releases/tags/latest",
            headers = mapOf("Accept" to "application/vnd.github+json")).text)
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") }
            ?: return@withContext null
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val builtAt = runCatching { fmt.parse(apk.getString("updated_at"))!!.time }.getOrDefault(0L)
        val installed = App.context.packageManager.getPackageInfo(App.context.packageName, 0).lastUpdateTime
        // Ten minutes of slack: an install right after the build counts as having it.
        if (builtAt > installed + 10 * 60_000L) Release(apk.getString("browser_download_url"), builtAt, json.optString("body")) else null
    }

    /** Downloads [r] and opens Android's installer (it asks once to allow Horizon to install apps). */
    suspend fun install(c: Context, r: Release) {
        val file = withContext(Dispatchers.IO) {
            val dir = File(c.cacheDir, "updates").apply { mkdirs() }
            val f = File(dir, "HorizonHome.apk")
            val response = app.get(r.apkUrl).okhttpResponse
            check(response.isSuccessful) { "Download failed (HTTP ${response.code})" }
            response.body.byteStream().use { input -> f.outputStream().use { input.copyTo(it) } }
            f
        }
        if (Build.VERSION.SDK_INT >= 26 && !c.packageManager.canRequestPackageInstalls()) {
            App.toast("Allow Horizon to install apps, then choose Check now again")
            c.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(c, "${c.packageName}.files", file)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
