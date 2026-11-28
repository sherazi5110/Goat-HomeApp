package com.goat.home.cs

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import com.lagradost.cloudstream3.CommonActivity
import kotlinx.coroutines.launch
import com.goat.home.cs.ui.CatalogScreen
import com.goat.home.cs.ui.DetailsScreen
import com.goat.home.cs.ui.EditCatalogScreen
import com.goat.home.cs.ui.ExtensionScreen
import com.goat.home.cs.ui.ExtensionsSettingsScreen
import com.goat.home.cs.ui.GoatTheme
import com.goat.home.cs.ui.LiveSourcesScreen
import com.goat.home.cs.ui.LiveTvScreen
import com.goat.home.cs.ui.Nav
import com.goat.home.cs.ui.Palette
import com.goat.home.cs.ui.Playback
import com.goat.home.cs.ui.PlayerScreen
import com.goat.home.cs.ui.Screen
import com.goat.home.cs.ui.SearchScreen

/**
 * The CloudStream screen: an extension opened from Home like an app (its catalogue, search, title pages with
 * their sources, the ExoPlayer player), Live TV, and the extension settings. It is the official app's
 * MainActivity class to extensions (some show their own dialogs and expect it).
 */
class CsActivity : com.lagradost.cloudstream3.MainActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        android.util.Log.i("GoatHome", "screen opened: ${intent?.getStringExtra(EXTRA_SCREEN) ?: "extension"} ${intent?.getStringExtra(EXTRA_API).orEmpty()}" +
            if (savedInstanceState != null) " (restarted)" else "")
        Palette.load(this)
        CommonActivity.activity = this
        Nav.finish = { finish() }
        PluginManager.loadDeferred()
        // Recreated (a new theme): keep the pages that were open.
        if (savedInstanceState == null || Nav.stack.isEmpty()) start(intent, fresh = true)
        setContent {
            GoatTheme {
                BackHandler { Nav.back() }
                Host()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        start(intent, fresh = true)
    }

    override fun onResume() {
        super.onResume()
        // The theme changed in the launcher's settings: redraw in the new colours.
        if (Palette.load(this)) { android.util.Log.i("GoatHome", "theme changed: restarting the screen"); recreate() }
        CommonActivity.activity = this
        Nav.finish = { finish() }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (CommonActivity.activity === this) CommonActivity.activity = null
        if (isFinishing) { Nav.finish = null; Nav.stack.clear() }
    }

    private fun start(i: Intent?, fresh: Boolean) {
        // A cloudstreamrepo:// link (from a browser or another app): add that repository, then show Extensions.
        i?.data?.takeIf { it.scheme == "cloudstreamrepo" }?.let { link ->
            Nav.stack.clear()
            Nav.stack += Screen.Extensions
            App.scope.launch {
                runCatching { RepositoryManager.addRepository(link.toString()) }
                    .onSuccess { App.toast("Added ${it.name}: install its extensions in Extensions"); PluginManager.bumpVersion() }
                    .onFailure { App.toast(it.message ?: "Not a repository") }
            }
            return
        }
        val first: Screen = Nav.pending?.also { Nav.pending = null } ?: when (i?.getStringExtra(EXTRA_SCREEN)) {
            "live" -> Screen.Live
            "settings" -> Screen.Extensions
            "live_sources" -> Screen.LiveSources
            "details", "resume" -> Screen.Details(i.getStringExtra(EXTRA_API).orEmpty(), i.getStringExtra(EXTRA_URL).orEmpty(),
                i.getStringExtra(EXTRA_NAME).orEmpty(), i.getStringExtra(EXTRA_POSTER))
            else -> Screen.Extension(i?.getStringExtra(EXTRA_API).orEmpty())
        }
        if (fresh) Nav.stack.clear()
        Nav.stack += first
        // From Goat Home's settings: an extension's own settings (they need this screen to show).
        i?.getStringExtra(EXTRA_PLUGIN)?.let { name ->
            val plugin = PluginManager.loaded.values.firstOrNull { it.data.internalName == name }?.instance as? com.lagradost.cloudstream3.plugins.Plugin
            window.decorView.post {
                runCatching { plugin?.openSettings?.invoke(this) ?: App.toast("$name has no settings") }
                    .onFailure { App.toast("Couldn't open its settings: ${it.message ?: it}") }
            }
        }
        if (i?.getStringExtra(EXTRA_SCREEN) == "resume") {
            Playback.resume(App.scope, i.getStringExtra(EXTRA_API).orEmpty(), i.getStringExtra(EXTRA_URL).orEmpty())
        }
    }

    @Composable
    private fun Host() {
        val holder = rememberSaveableStateHolder()
        val s = Nav.current ?: return
        val player = s is Screen.Player
        if (player) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Box(Modifier.fillMaxSize().background(Palette.background)) {
            holder.SaveableStateProvider("${Nav.stack.size}|$s") {
                when (s) {
                    is Screen.Extension -> ExtensionScreen(s)
                    is Screen.Search -> SearchScreen(s)
                    is Screen.Catalog -> CatalogScreen(s)
                    is Screen.EditCatalog -> EditCatalogScreen(s)
                    is Screen.Details -> DetailsScreen(s)
                    is Screen.Player -> PlayerScreen(s)
                    Screen.Live -> LiveTvScreen()
                    Screen.Extensions -> ExtensionsSettingsScreen()
                    Screen.LiveSources -> LiveSourcesScreen()
                }
            }
        }
    }

    companion object {
        const val EXTRA_SCREEN = "screen"
        const val EXTRA_API = "api"
        const val EXTRA_URL = "url"
        const val EXTRA_NAME = "name"
        const val EXTRA_POSTER = "poster"
        const val EXTRA_PLUGIN = "plugin"

        @JvmStatic fun openPluginSettings(c: Context, internalName: String) =
            c.startActivity(Intent(c, CsActivity::class.java).putExtra(EXTRA_SCREEN, "settings").putExtra(EXTRA_PLUGIN, internalName))

        @JvmStatic fun openExtension(c: Context, apiName: String) =
            c.startActivity(Intent(c, CsActivity::class.java).putExtra(EXTRA_API, apiName))

        @JvmStatic fun openLive(c: Context) = c.startActivity(Intent(c, CsActivity::class.java).putExtra(EXTRA_SCREEN, "live"))

        @JvmStatic fun openSettings(c: Context) = c.startActivity(Intent(c, CsActivity::class.java).putExtra(EXTRA_SCREEN, "settings"))

        @JvmStatic fun openLiveSources(c: Context) = c.startActivity(Intent(c, CsActivity::class.java).putExtra(EXTRA_SCREEN, "live_sources"))

        /** Continue watching: the title page with the player started over it. */
        @JvmStatic fun resume(c: Context, apiName: String, url: String, name: String, poster: String?) =
            c.startActivity(Intent(c, CsActivity::class.java).putExtra(EXTRA_SCREEN, "resume").putExtra(EXTRA_API, apiName)
                .putExtra(EXTRA_URL, url).putExtra(EXTRA_NAME, name).putExtra(EXTRA_POSTER, poster))
    }
}
