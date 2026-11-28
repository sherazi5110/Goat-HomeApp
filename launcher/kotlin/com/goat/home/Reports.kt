package com.goat.home

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.goat.home.cs.Engine
import com.goat.home.cs.LiveTv
import com.goat.home.cs.Network
import com.goat.home.cs.PluginManager
import com.goat.home.cs.RepositoryManager
import com.goat.home.cs.Updates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Settings → Logs and reports: what Goat Home is doing, for finding out what went wrong. A report is the app's
 * state (version, device, helper, extensions and their errors, Live TV), the last crashes and the app's recent
 * log. Passwords, logins, keys and cookies are taken out before it is shown, saved or sent.
 */
object Reports {
    /** The whole report, ready to read or send. Slow (reads the log): call it off the main thread. */
    fun build(c: Context): String = redact(c, buildString {
        val time = SimpleDateFormat("d MMM yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        appendLine("Goat Home report · $time")
        appendLine("App ${Updates.versionName(c)} · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        val rt = Runtime.getRuntime()
        appendLine("Memory: app uses ${(rt.totalMemory() - rt.freeMemory()) / 1_048_576} MB of ${rt.maxMemory() / 1_048_576} MB")
        appendLine()

        appendLine("== Home screen and helper")
        line { "Goat Home is the home screen: ${DefaultHome.isDefault(c)}" }
        line { "Home button helper on: ${DefaultHome.homeButtonOn(c)}" }
        line { "Can switch the helper on by itself (WRITE_SECURE_SETTINGS): ${DefaultHome.canWriteSecure(c)}" }
        line { "Keep helper on: ${U.prefs(c).getBoolean("keep_home_button", true)}" }
        line {
            val s = android.provider.Settings.Secure.getString(c.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            "Accessibility services switched on: ${s?.ifBlank { null } ?: "none"}"
        }
        line { "Remote buttons: " + RemoteButtons.mapped(c).joinToString { RemoteButtons.keyName(it) + " → " + RemoteButtons.describe(c, RemoteButtons.get(c, it)) }.ifEmpty { "none" } }
        appendLine()

        appendLine("== Extensions")
        line { "Loaded: ${PluginManager.ready.value} · providers: " + Engine.providers().joinToString { it.name }.ifEmpty { "none" } }
        line {
            PluginManager.installed().joinToString("\n") { p ->
                val error = PluginManager.failures[p.internalName]?.let { " · FAILED: ${it.message ?: it}" } ?: ""
                "  ${p.name ?: p.internalName} v${p.version}$error"
            }.ifEmpty { "  none installed" }
        }
        line { "Repositories: " + RepositoryManager.getRepositories().joinToString { "${it.name} (${it.url})" }.ifEmpty { "none" } }
        Engine.homeErrors.takeIf { it.isNotEmpty() }?.forEach { (api, e) -> appendLine("  Home of $api: $e") }
        appendLine()

        appendLine("== Live TV")
        line {
            LiveTv.sources().joinToString("\n") { s ->
                val host = runCatching { java.net.URI(s.url).host }.getOrNull() ?: "?"
                "  ${s.name} · ${s.kind} · $host · ${if (s.enabled) "on" else "off"}"
            }.ifEmpty { "  no sources" }
        }
        appendLine()

        for (process in listOf("app", "helper")) {
            appendLine("== Last crash of the $process")
            appendLine(Crashes.last(c, process)?.trim() ?: "none")
            appendLine()
        }

        appendLine("== Recent log")
        appendLine(log())
    })

    private inline fun StringBuilder.line(block: () -> String) {
        appendLine(runCatching(block).getOrElse { "(couldn't read: ${it.message ?: it})" })
    }

    /** The app's own recent log lines (both of its processes). Android lets an app read only its own. */
    private fun log(): String = runCatching {
        val p = ProcessBuilder("logcat", "-d", "-v", "time", "-t", "1500").redirectErrorStream(true).start()
        val text = p.inputStream.bufferedReader().readText()
        p.waitFor(5, TimeUnit.SECONDS)
        // Drop the noisiest lines that never explain a problem.
        text.lineSequence().filterNot { l -> NOISE.any { l.contains(it) } }.joinToString("\n")
    }.getOrElse { "(couldn't read the log: ${it.message ?: it})" }

    private val NOISE = listOf("/Choreographer", "/OpenGLRenderer", "/EGL_emulation", "/HostConnection", "/chatty", "/ViewRootImpl", "/InputMethodManager")

    /** Takes out what must not leave the device: passwords, logins, keys, cookies, e-mail addresses. */
    fun redact(c: Context, text: String): String {
        var t = text
        // Live TV logins and the keys saved in Settings, wherever they show up.
        val secrets = runCatching { LiveTv.sources().flatMap { listOfNotNull(it.user, it.pass) } }.getOrDefault(emptyList()) +
            listOf("nextdns_key", "tmdb_key", "nextdns_id").mapNotNull { U.prefs(c).getString(it, null) }
        secrets.filter { it.length >= 3 }.sortedByDescending { it.length }.forEach { t = t.replace(it, "***") }
        t = t.replace(Regex("(?i)\\b(password|passwd|pass|pwd|username|user|token|access_token|api_key|apikey|key|auth|sig|signature)=([^&\\s\"']+)"), "$1=***")
        t = t.replace(Regex("(/(?:live|movie|series|timeshift)/)[^/\\s]+/[^/\\s]+/"), "$1***/***/")
        t = t.replace(Regex("(?i)\\b(authorization|cookie|set-cookie|x-api-key)\\s*[:=]\\s*[^\\n]+"), "$1: ***")
        t = t.replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "***@***")
        return t
    }

    /**
     * Sends [report] to a public paste service and returns its link: paste.rs, or dpaste.com if that fails.
     * Anyone with the link can read it, so it is only sent when you choose Send.
     */
    suspend fun upload(report: String): String = withContext(Dispatchers.IO) {
        val client = Network.client.newBuilder().callTimeout(60, TimeUnit.SECONDS).build()
        val errors = mutableListOf<String>()
        runCatching {
            client.newCall(Request.Builder().url("https://paste.rs/").post(report.toRequestBody("text/plain; charset=utf-8".toMediaType())).build())
                .execute().use { r ->
                    val body = r.body.string().trim()
                    if ((r.code == 201 || r.code == 206) && body.startsWith("https://")) return@withContext body
                    errors += "paste.rs: HTTP ${r.code}"
                }
        }.onFailure { errors += "paste.rs: ${it.message ?: it}" }
        runCatching {
            val form = FormBody.Builder().add("content", report).add("syntax", "text").add("expiry_days", "30").build()
            client.newCall(Request.Builder().url("https://dpaste.com/api/v2/").post(form).build()).execute().use { r ->
                val body = r.body.string().trim()
                if (r.isSuccessful && body.startsWith("https://")) return@withContext body
                errors += "dpaste.com: HTTP ${r.code}"
            }
        }.onFailure { errors += "dpaste.com: ${it.message ?: it}" }
        throw IllegalStateException("Couldn't send it (${errors.joinToString("; ")}). Save it to a file instead.")
    }

    /** Saves [report] to the Download folder (or the app's own folder on old Android). Returns where. */
    fun save(c: Context, report: String): String {
        val name = "goat-home-report-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".txt"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            }
            val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Couldn't create the file")
            c.contentResolver.openOutputStream(uri)!!.use { it.write(report.toByteArray()) }
            return "Download/$name"
        }
        val dir = c.getExternalFilesDir(null) ?: c.filesDir
        File(dir, name).writeText(report)
        return File(dir, name).absolutePath
    }
}
