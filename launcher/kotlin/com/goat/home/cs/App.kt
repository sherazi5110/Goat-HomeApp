package com.goat.home.cs

import android.content.Context
import android.util.Log
import com.lagradost.cloudstream3.CommonActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The CloudStream side of Goat Home (ported from Stream Goat's App): the context extensions receive, the network
 * set-up and extension loading. Started by the application class (com.lagradost.cloudstream3.CloudStreamApp).
 */
object App {
    lateinit var context: Context
        private set

    /** Work that outlives a screen (loading extensions, installs). */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Goat Home runs on a projector / TV with a remote. */
    const val isTv: Boolean = true

    fun online(): Boolean = runCatching {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    fun init(context: Context) {
        this.context = context
        Network.init()
        // Extensions that add or remove providers fire the official app's event: refresh.
        com.lagradost.cloudstream3.MainActivity.afterPluginsLoadedEvent += { PluginManager.bumpVersion() }
        scope.launch {
            val failures = PluginManager.loadAll()
            if (failures.isNotEmpty()) Log.w("plugins", "Failed: ${failures.keys}")
            runCatching { com.lagradost.cloudstream3.MainActivity.mainPluginsLoadedEvent.invoke(true) }
            runCatching { com.lagradost.cloudstream3.MainActivity.afterPluginsLoadedEvent.invoke(true) }
            kotlinx.coroutines.delay(20_000)
            if (Settings.autoUpdateExtensions) runCatching { PluginManager.updateAll() }.getOrNull()
                ?.takeIf { it.isNotEmpty() }?.let { toast("Updated ${it.joinToString()}") }
            // Goat Home's own update: once a day, it only says so (installing is in Settings → Updates and backup).
            if (Updates.auto && System.currentTimeMillis() - Updates.lastCheck > 20 * 3600_000L)
                runCatching { Updates.check() }.getOrNull()?.let { toast("A Goat Home update is available: Settings → Updates and backup") }
        }
    }

    /** Shows a short message from anywhere, like extensions do. */
    fun toast(message: String) = CommonActivity.showToast(message)
}
