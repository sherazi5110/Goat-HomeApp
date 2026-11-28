package com.horizon.home.cs.ui

import android.content.Intent
import androidx.compose.runtime.mutableStateListOf
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.horizon.home.cs.App
import com.horizon.home.cs.Engine
import com.horizon.home.cs.Library
import com.horizon.home.cs.LiveTv
import com.horizon.home.cs.Playable
import com.horizon.home.cs.Titles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The pages of the extension screen ([com.horizon.home.cs.CsActivity]). */
sealed interface Screen {
    /** An extension opened like an app: its catalogue. */
    data class Extension(val apiName: String) : Screen
    /** Search inside one extension only. */
    data class Search(val apiName: String, val query: String = "") : Screen
    /** Every title of one catalogue row ("See all"). */
    data class Catalog(val apiName: String, val section: String) : Screen
    /** Show, hide and reorder an extension's catalogue rows. */
    data class EditCatalog(val apiName: String) : Screen
    /** The title page (more information, episodes, sources). */
    data class Details(val apiName: String, val url: String, val name: String, val posterUrl: String?) : Screen
    data class Player(
        val api: MainAPI, val response: LoadResponse, val playable: Playable, val chooseSource: Boolean = false,
        val channels: List<LiveTv.Channel> = emptyList(), val channel: LiveTv.Channel? = null,
    ) : Screen
    data object Live : Screen
    /** Settings → Extensions: repositories, install by code or link. */
    data object Extensions : Screen
    /** Settings → Live TV sources. */
    data object LiveSources : Screen
}

object Nav {
    val stack = mutableStateListOf<Screen>()
    val current: Screen? get() = stack.lastOrNull()

    /** Set while the extension screen is open. */
    var finish: (() -> Unit)? = null

    fun open(s: Screen) {
        if (finish == null) {
            // Opened from outside an extension page (an extension calling loadResult): start the screen.
            pending = s
            App.context.startActivity(Intent(App.context, com.horizon.home.cs.CsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        stack += s
    }

    fun replace(s: Screen) {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        stack += s
    }

    fun back() {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        if (stack.isEmpty()) finish?.invoke()
    }

    /** A screen asked for before the extension screen was open. */
    var pending: Screen? = null
}

fun openTitle(item: SearchResponse) = Nav.open(Screen.Details(item.apiName, item.url, item.name, item.posterUrl))

object Playback {
    /** Where "Play"/"Resume" starts: the episode last watched (or the next one if it was finished), else the first. */
    fun resumeTarget(api: MainAPI, response: LoadResponse): Playable? {
        val playables = Engine.playables(response)
        val last = Library.lastWatched(api.name, response.url) ?: return playables.firstOrNull()
        val i = playables.indexOfFirst { it.data == last.episodeData }
        if (i == -1) return playables.firstOrNull()
        return if (last.finished) playables.getOrNull(i + 1) ?: playables[i] else playables[i]
    }

    /** "Resume S1 E2 · 11:08", "Play S1 E3" or "Play". */
    fun resumeLabel(api: MainAPI, response: LoadResponse, target: Playable?): String {
        target ?: return "Play"
        val code = listOfNotNull(target.season?.let { "S$it" }, target.episode?.let { "E$it" }).joinToString(" ")
        val progress = Library.progress(api.name, target.data)?.takeIf { it.duration > 0 && it.position / it.duration in 0.02..0.92 }
        val many = Engine.playables(response).size > 1
        return when {
            progress != null -> listOfNotNull("Resume", code.takeIf { many && it.isNotBlank() }).joinToString(" ") + " · " + clock(progress.position)
            many && code.isNotBlank() -> "Play $code"
            else -> "Play"
        }
    }

    fun play(api: MainAPI, response: LoadResponse, playable: Playable, chooseSource: Boolean = false) =
        Nav.open(Screen.Player(api, response, playable, chooseSource))

    /** Continue watching from Home: the title page, with the player started over it where you stopped. */
    fun resume(scope: CoroutineScope, apiName: String, url: String) {
        scope.launch {
            // Right after the projector starts, extensions are still loading: wait for this one.
            var api = Engine.provider(apiName)
            var waited = 0
            while (api == null && waited < 30_000) { kotlinx.coroutines.delay(250); waited += 250; api = Engine.provider(apiName) }
            if (api == null) { App.toast("The extension $apiName isn't installed"); return@launch }
            val response = runCatching { Titles.load(api, url) }.getOrNull()
            withContext(Dispatchers.Main) {
                val target = response?.let { resumeTarget(api, it) }
                if (response == null || target == null) App.toast("Couldn't load this title")
                else play(api, response, target)
            }
        }
    }
}
