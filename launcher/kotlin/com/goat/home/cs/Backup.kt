package com.goat.home.cs

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One backup file: Goat Home's settings, profiles, My list, history and progress, catalogue layouts, repositories,
 * the list of extensions and their own settings, and Live TV sources and favourites. Extension files aren't in it:
 * after a restore they download again from their repositories. Saved in Downloads/Goat Home.
 */
object Backup {
    private const val FOLDER = "Goat Home"

    /** The preference files that hold the data above (each profile's files included). */
    private fun files(c: Context): List<String> {
        val dir = File(c.applicationInfo.dataDir, "shared_prefs")
        val names = dir.listFiles().orEmpty().map { it.name.removeSuffix(".xml") }
        val keep = listOf("home", "cs_settings", "cs_profiles", "library", "home_catalogs", "livetv_sources", "livetv",
            com.lagradost.cloudstream3.utils.PREFERENCES_NAME, "${c.packageName}_preferences")
        return names.filter { n -> keep.any { n == it || n.startsWith(it + "_") } }
    }

    fun export(c: Context): JSONObject {
        val out = JSONObject().put("app", "goat home").put("version", 1).put("created", System.currentTimeMillis())
        val all = JSONObject()
        files(c).forEach { name ->
            val o = JSONObject()
            c.getSharedPreferences(name, 0).all.forEach { (k, v) ->
                val e = when (v) {
                    is String -> JSONObject().put("t", "s").put("v", v)
                    is Boolean -> JSONObject().put("t", "b").put("v", v)
                    is Int -> JSONObject().put("t", "i").put("v", v)
                    is Long -> JSONObject().put("t", "l").put("v", v)
                    is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                    is Set<*> -> JSONObject().put("t", "ss").put("v", JSONArray(v.map { it.toString() }))
                    else -> null
                }
                if (e != null) o.put(k, e)
            }
            all.put(name, o)
        }
        return out.put("prefs", all)
    }

    /** Writes a backup to Downloads/Goat Home and returns its name. */
    fun save(c: Context): String {
        val name = "goat-home-backup-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date()) + ".json"
        val bytes = export(c).toString(1).toByteArray()
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            }
            val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Couldn't create the file")
            c.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
        } else {
            val dir = File(c.getExternalFilesDir(null), FOLDER).apply { mkdirs() }
            File(dir, name).writeBytes(bytes)
        }
        return "Downloads/$FOLDER/$name"
    }

    /** Backups made here, newest first: (name, address). */
    fun list(c: Context): List<Pair<String, Uri>> {
        if (Build.VERSION.SDK_INT < 29) {
            val dir = File(c.getExternalFilesDir(null), FOLDER)
            return dir.listFiles().orEmpty().filter { it.name.startsWith("goat-home-backup") }.sortedByDescending { it.lastModified() }
                .map { it.name to Uri.fromFile(it) }
        }
        val out = mutableListOf<Pair<String, Uri>>()
        runCatching {
            c.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME),
                "${MediaStore.Downloads.DISPLAY_NAME} LIKE 'goat-home-backup%'", null, "${MediaStore.Downloads.DATE_ADDED} DESC")?.use { cur ->
                while (cur.moveToNext()) out += cur.getString(1) to android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cur.getLong(0))
            }
        }
        return out
    }

    /** Replaces Goat Home's data with the backup at [uri]. Goat Home then restarts to load it. */
    fun restore(c: Context, uri: Uri) {
        val text = c.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        val json = JSONObject(text)
        require(json.optString("app") == "goat home") { "That isn't a Goat Home backup" }
        val all = json.getJSONObject("prefs")
        all.keys().forEach { name ->
            val o = all.getJSONObject(name)
            val e = c.getSharedPreferences(name, 0).edit().clear()
            o.keys().forEach { k ->
                val v = o.getJSONObject(k)
                when (v.getString("t")) {
                    "s" -> e.putString(k, v.getString("v"))
                    "b" -> e.putBoolean(k, v.getBoolean("v"))
                    "i" -> e.putInt(k, v.getInt("v"))
                    "l" -> e.putLong(k, v.getLong("v"))
                    "f" -> e.putFloat(k, v.getDouble("v").toFloat())
                    "ss" -> e.putStringSet(k, v.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() })
                }
            }
            e.commit()
        }
    }
}
