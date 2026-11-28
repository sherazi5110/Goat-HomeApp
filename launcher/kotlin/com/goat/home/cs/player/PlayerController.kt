package com.goat.home.cs.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.goat.home.cs.App
import com.goat.home.cs.Engine
import com.goat.home.cs.ExpiredCertTrust
import com.goat.home.cs.LastSource
import com.goat.home.cs.Library
import com.goat.home.cs.LinkEvent
import com.goat.home.cs.LiveApi
import com.goat.home.cs.LiveTv
import com.goat.home.cs.Playable
import com.goat.home.cs.Settings
import com.goat.home.cs.WatchEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** An audio or subtitle track of the playing source (id -1 = off). */
data class TrackInfo(val id: Int, val name: String)

/**
 * One playback, on ExoPlayer (Media3, the official CloudStream app's player), after Stream Goat's PlayerController:
 * finds sources as the extension reports them, starts the source this title last played with (or the best one when
 * the search ends), falls back to the next source when one fails, and records progress for Continue watching.
 * State is Compose state, so the screen simply reads it.
 */
@OptIn(UnstableApi::class)
class PlayerController(
    context: Context,
    val api: MainAPI,
    val response: LoadResponse,
    val playable: Playable,
    chooseSource: Boolean,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val main = Handler(Looper.getMainLooper())
    private val appContext = context.applicationContext

    val links = mutableStateListOf<ExtractorLink>()
    val subtitles = mutableStateListOf<SubtitleFile>()
    var searching by mutableStateOf(true)
    var searchError by mutableStateOf<String?>(null)
    var current by mutableStateOf<ExtractorLink?>(null)
    var started by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var buffering by mutableStateOf(true)
    var time by mutableLongStateOf(0L)
    var length by mutableLongStateOf(0L)
    var error by mutableStateOf<String?>(null)
    var ended by mutableStateOf(false)
    /** The playing video's real size, e.g. "1920×1080". */
    var measured by mutableStateOf<String?>(null)
    /** The subtitle file picked from the extension's list (its address). */
    var selectedSubtitle by mutableStateOf<String?>(null)

    /** Start by itself (off with "Choose source", or Settings → Start the best source by itself). */
    var autoPlay = Settings.autoPlay && !chooseSource
        private set
    private val tried = mutableSetOf<String>()
    private var startAt = 0L
    private var lastGoodTime = 0L
    private var released = false
    val isLive = api is LiveApi || response is LiveStreamLoadResponse
    private val channelKey: String? = if (api is LiveApi) runCatching { org.json.JSONObject(response.url).optString("key").ifBlank { null } }.getOrNull() else null

    val playables = Engine.playables(response)
    val next: Playable? = playables.indexOfFirst { it.data == playable.data && it.dub == playable.dub }
        .takeIf { it >= 0 }?.let { playables.getOrNull(it + 1) }

    val player: ExoPlayer = run {
        val ahead = (Settings.bufferAheadSec * 1000).coerceAtLeast(15_000)
        val startMs = Settings.startBufferMs.coerceIn(500, 20_000)
        val memMb = Settings.bufferMemoryMb.takeIf { it > 0 } ?: if (lowMemory()) 48 else 128
        val load = DefaultLoadControl.Builder().setBufferDurationsMs(minOf(15_000, ahead), ahead, startMs, maxOf(startMs, 2_000))
            .setTargetBufferBytes(memMb * 1024 * 1024).setPrioritizeTimeOverSizeThresholds(false).build()
        ExoPlayer.Builder(appContext, WithFfmpegAudio(appContext).setEnableDecoderFallback(true)).setLoadControl(load).build().apply {
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    when (state) {
                        Player.STATE_BUFFERING -> buffering = true
                        Player.STATE_READY -> { buffering = false; duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { length = it } }
                        Player.STATE_ENDED -> onEnded()
                    }
                }
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    this@PlayerController.playing = isPlaying
                    if (isPlaying) onPlaying()
                }
                override fun onPlayerError(e: PlaybackException) {
                    android.util.Log.w("player", "ExoPlayer: ${e.errorCodeName}: ${e.message}", e)
                    failover("${e.errorCodeName}: ${e.message}")
                }
                override fun onTracksChanged(tracks: Tracks) { pickSubtitleLanguage() }
                override fun onAudioSessionIdChanged(audioSessionId: Int) { applyVolume() }
                override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                    measured = if (videoSize.width > 0) "${videoSize.width}×${videoSize.height}" else null
                }
            })
        }
    }

    private fun lowMemory() = runCatching { (appContext.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice }.getOrDefault(false)

    private val ticker = object : Runnable {
        override fun run() {
            if (released) return
            time = player.currentPosition
            if (time > 0) lastGoodTime = time
            main.postDelayed(this, 500)
        }
    }

    init {
        if (!isLive) Library.progress(api.name, playable.data)?.let { p ->
            if (p.duration > 0 && p.position / p.duration in 0.02..0.92) startAt = (p.position * 1000).toLong()
        }
        scope.launch { findSources() }
        scope.launch { while (true) { delay(10_000); if (playing) save() } }
        main.post(ticker)
    }

    private fun onPlaying() {
        current?.takeIf { !isLive }?.let { LastSource.remember(api.name, response.url, it) }
        started = true; error = null
        channelKey?.let { LiveTv.markWorking(it) }
        pickSubtitleLanguage()
    }

    private suspend fun findSources() {
        Engine.links(api, playable.data).collect { event ->
            when (event) {
                is LinkEvent.Link -> {
                    val link = event.link
                    if (links.none { it.url == link.url }) links.add(link)
                    // The source that last played this title starts as soon as it's found (Continue watching, Resume).
                    if (autoPlay && current == null && LastSource.find(api.name, response.url, listOf(link)) != null) {
                        App.toast("Continuing with ${link.name}")
                        play(link)
                    }
                    // Live TV: the channel's own address comes first and plays at once.
                    if (isLive && autoPlay && current == null) play(link)
                }
                is LinkEvent.Subtitle -> if (subtitles.none { it.url == event.subtitle.url }) subtitles.add(event.subtitle)
                is LinkEvent.Done -> {
                    searching = false
                    event.error?.let { searchError = it.message ?: it.toString() }
                    if (autoPlay && current == null) ranked().firstOrNull()?.let { play(it) }
                    if (links.isEmpty()) searchError = searchError ?: "No sources found"
                }
            }
        }
    }

    /** Best first: the preferred languages and quality (Settings), then higher quality. */
    fun ranked(): List<ExtractorLink> = Engine.rank(links.toList())

    fun stopAutoPlay() { autoPlay = false }

    private fun headersOf(link: ExtractorLink): Map<String, String> = buildMap {
        putAll(link.headers)
        if (link.referer.isNotBlank() && keys.none { it.equals("Referer", true) }) put("Referer", link.referer)
    }

    private fun subtitleMime(url: String): String {
        val path = url.lowercase().substringBefore('?')
        return when {
            path.endsWith(".vtt") || path.endsWith(".webvtt") -> MimeTypes.TEXT_VTT
            path.endsWith(".ass") || path.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            path.endsWith(".ttml") || path.endsWith(".xml") || path.endsWith(".dfxp") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }

    /** Starts [link], keeping the position when switching sources mid-playback. */
    fun play(link: ExtractorLink) {
        if (released) return
        current = link
        tried += link.url
        error = null; ended = false; buffering = true
        val expiredOk = link.url.endsWith(LiveApi.EXPIRED_MARK)
        val url = link.url.removeSuffix(LiveApi.EXPIRED_MARK)
        val headers = headersOf(link)
        val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: USER_AGENT
        val client = if (expiredOk) ExpiredCertTrust.client(app.baseClient) else app.baseClient
        val http = OkHttpDataSource.Factory(client).setUserAgent(ua)
            .setDefaultRequestProperties(headers.filterKeys { !it.equals("User-Agent", true) })
        val factory = DefaultDataSource.Factory(appContext, http)
        val subs = subtitles.filter { it.url == selectedSubtitle }.map { s ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(s.url)).setMimeType(subtitleMime(s.url)).setLabel(s.lang)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
        }
        val hls = link.isM3u8 || link.type == ExtractorLinkType.M3U8 || url.substringBefore('?').endsWith(".m3u8") ||
            url.startsWith("data:", true) && "mpegurl" in url.substringBefore(',').lowercase()
        val item = MediaItem.Builder().setUri(url).apply {
            when {
                hls -> setMimeType(MimeTypes.APPLICATION_M3U8)
                link.isDash || link.type == ExtractorLinkType.DASH -> setMimeType(MimeTypes.APPLICATION_MPD)
            }
            if (subs.isNotEmpty()) setSubtitleConfigurations(subs)
        }.build()
        val position = if (isLive) 0 else (if (lastGoodTime > 0) lastGoodTime else startAt)
        player.setMediaSource(DefaultMediaSourceFactory(factory).createMediaSource(item), position)
        player.prepare()
        player.playWhenReady = true
        player.setPlaybackSpeed(speed)
        applyVolume()
    }

    /** A source failed: the next one not tried yet, else say so. */
    private fun failover(message: String?) {
        if (released) return
        val nextLink = ranked().firstOrNull { it.url !in tried }
        if (nextLink != null && (autoPlay || isLive)) {
            App.toast("${current?.name ?: "Source"} didn't play: trying ${nextLink.name}")
            play(nextLink)
            return
        }
        if (searching) { current = null; buffering = true; return }   // more sources may still come
        playing = false
        error = if (isLive && channelKey != null) "This channel isn't playing right now." else "This source didn't play (${message ?: "error"}). Choose another source."
        channelKey?.let { LiveTv.markNotWorking(it, message) }
    }

    private fun onEnded() {
        ended = true
        save(finished = true)
    }

    fun togglePause() { if (player.isPlaying) player.pause() else player.play() }
    fun pause() = player.pause()
    fun resume() = player.play()

    /** Fit, Fill or Stretch (Settings → Player keeps the last one). */
    var zoom by mutableStateOf(Settings.playerZoom)
        private set
    fun cycleZoom() {
        zoom = when (zoom) { "FIT" -> "FILL"; "FILL" -> "STRETCH"; else -> "FIT" }
        Settings.playerZoom = zoom
    }
    val zoomLabel: String get() = when (zoom) { "FILL" -> "Fill"; "STRETCH" -> "Stretch"; else -> "Fit" }

    var speed by mutableStateOf(1f)
        private set
    fun setRate(r: Float) { speed = r; player.setPlaybackSpeed(r) }

    /** Volume in percent: above 100 boosts quiet streams (Android's loudness enhancer). */
    var boost by mutableStateOf(Settings.volumeBoost)
        private set
    private var loudness: android.media.audiofx.LoudnessEnhancer? = null
    private var loudnessSession = C.AUDIO_SESSION_ID_UNSET
    fun changeBoost(v: Int) { boost = v; Settings.volumeBoost = v; applyVolume() }
    private fun applyVolume() {
        player.volume = (boost / 100f).coerceAtMost(1f)
        val gainMb = (boost - 100).coerceAtLeast(0) * 12
        runCatching {
            if (gainMb == 0) { loudness?.enabled = false; return }
            val session = player.audioSessionId.takeIf { it != C.AUDIO_SESSION_ID_UNSET } ?: return
            if (loudness != null && loudnessSession != session) { loudness?.release(); loudness = null }
            val l = loudness ?: android.media.audiofx.LoudnessEnhancer(session).also { loudness = it; loudnessSession = session }
            l.setTargetGain(gainMb); l.enabled = true
        }
    }

    /** The source after the current one (the loading screen's "Next source"). */
    fun nextSource() {
        val list = ranked()
        val i = list.indexOfFirst { it.url == current?.url }
        (list.drop(i + 1).firstOrNull { it.url !in tried } ?: list.getOrNull(i + 1))?.let { play(it) }
    }

    /** Where the next-episode countdown starts: 20 s before the end. */
    fun countdownStart(): Long? = if (isLive || next == null || length <= 0) null else (length - 20_000).coerceAtLeast(0)

    /** The video qualities in this source (an HLS/DASH stream with several), and the one pinned (-1 = automatic). */
    fun qualities(): List<TrackInfo> = tracksOf(C.TRACK_TYPE_VIDEO).map { (g, i) ->
        val f = g.getTrackFormat(i)
        TrackInfo(idOf(g, i), listOfNotNull(f.height.takeIf { it > 0 }?.let { if (it >= 2160) "4K" else "${it}p" },
            f.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbps" }).joinToString(" · ").ifBlank { "Track ${i + 1}" })
    }.sortedByDescending { it.name.substringBefore('p').toIntOrNull() ?: 0 }
    var quality by mutableStateOf(-1)
        private set
    fun pickQuality(id: Int) {
        quality = id
        if (id < 0) player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
        else select(C.TRACK_TYPE_VIDEO, id)
    }
    val qualityLabel: String get() = qualities().firstOrNull { it.id == quality }?.name?.substringBefore(" ·") ?: "Auto"

    /** Settings → Player → Subtitle languages: the first matching subtitle is turned on by itself, once. */
    private var subtitlePicked = false
    private fun pickSubtitleLanguage() {
        if (subtitlePicked || selectedSubtitle != null) return
        val wanted = Settings.subtitleLanguage.split(',').map { it.trim().lowercase() }.filter { it.isNotBlank() }
        if (wanted.isEmpty()) { subtitlePicked = true; return }
        fun matches(text: String?) = text != null && wanted.any { w ->
            val t = text.lowercase()
            t == w || t.startsWith(w) || java.util.Locale.forLanguageTag(t).getDisplayLanguage(java.util.Locale.ENGLISH).lowercase().startsWith(w)
        }
        tracksOf(C.TRACK_TYPE_TEXT).firstOrNull { (g, i) -> g.getTrackFormat(i).let { matches(it.language) || matches(it.label) } }?.let { (g, i) ->
            subtitlePicked = true; setSubtitle(idOf(g, i)); return
        }
        if (started) subtitles.firstOrNull { matches(it.lang) }?.let { subtitlePicked = true; addSubtitle(it) }
    }
    fun seekBy(ms: Long) {
        if (isLive) return
        val to = (player.currentPosition + ms).coerceIn(0, if (length > 0) length else Long.MAX_VALUE)
        player.seekTo(to); time = to
    }
    fun seekTo(ms: Long) { if (!isLive) { player.seekTo(ms); time = ms } }

    // ---- tracks

    private fun tracksOf(type: Int): List<Pair<Tracks.Group, Int>> = player.currentTracks.groups
        .filter { it.type == type }.flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g to it } }

    private fun idOf(group: Tracks.Group, index: Int) = player.currentTracks.groups.indexOf(group) * 1000 + index

    private fun nameOf(g: Tracks.Group, i: Int, n: Int): String {
        val f = g.getTrackFormat(i)
        val lang = f.language?.takeIf { it != "und" }?.let { java.util.Locale.forLanguageTag(it).displayLanguage }
        return listOfNotNull(f.label, lang.takeIf { l -> l != null && f.label?.contains(l) != true },
            f.channelCount.takeIf { it > 2 }?.let { if (it == 6) "5.1" else if (it == 8) "7.1" else "$it ch" })
            .joinToString(" · ").ifBlank { "Track $n" }
    }

    /** Numbered like the official app: "1. English", "2. Hindi · 5.1". */
    fun audioTracks() = tracksOf(C.TRACK_TYPE_AUDIO).mapIndexed { n, (g, i) -> TrackInfo(idOf(g, i), "${n + 1}. " + nameOf(g, i, n + 1)) }
    fun audioTrack() = tracksOf(C.TRACK_TYPE_AUDIO).firstOrNull { (g, i) -> g.isTrackSelected(i) }?.let { (g, i) -> idOf(g, i) } ?: -1
    fun setAudio(id: Int) = select(C.TRACK_TYPE_AUDIO, id)
    fun subtitleTracks() = listOf(TrackInfo(-1, "Off")) +
        tracksOf(C.TRACK_TYPE_TEXT).mapIndexed { n, (g, i) -> TrackInfo(idOf(g, i), nameOf(g, i, n + 1)) }
    fun subtitleTrack() = if (player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)) -1
        else tracksOf(C.TRACK_TYPE_TEXT).firstOrNull { (g, i) -> g.isTrackSelected(i) }?.let { (g, i) -> idOf(g, i) } ?: -1
    fun setSubtitle(id: Int) = select(C.TRACK_TYPE_TEXT, id)

    private fun select(type: Int, id: Int) {
        val params = player.trackSelectionParameters.buildUpon()
        if (id < 0) { player.trackSelectionParameters = params.setTrackTypeDisabled(type, true).build(); return }
        val group = player.currentTracks.groups.getOrNull(id / 1000) ?: return
        player.trackSelectionParameters = params.setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, id % 1000)).build()
    }

    /** Shows one of the extension's subtitle files: the source reopens where it was, with the file added. */
    fun addSubtitle(s: SubtitleFile) {
        selectedSubtitle = s.url
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        lastGoodTime = player.currentPosition
        current?.let { play(it) }
    }

    // ---- progress

    fun save(finished: Boolean = false) {
        if (isLive || !started) return
        val dur = (if (length > 0) length else player.duration).takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        val pos = if (finished) dur else player.currentPosition
        Library.record(WatchEntry(api.name, response.url, response.name, response.posterUrl ?: response.backgroundPosterUrl,
            playable.data, playable.label.takeIf { playables.size > 1 }, pos / 1000.0, dur / 1000.0, System.currentTimeMillis(),
            response.backgroundPosterUrl))
    }

    fun release() {
        if (released) return
        save()
        runCatching { loudness?.release() }
        released = true
        main.removeCallbacksAndMessages(null)
        scope.cancel()
        player.release()
    }
}

/**
 * ExoPlayer's renderers plus FFmpeg's audio decoders after the device's own (NextLib): a sound the projector can't
 * decode (Dolby Digital Plus, DTS, TrueHD) is decoded by FFmpeg instead of playing silently.
 */
@OptIn(UnstableApi::class)
private class WithFfmpegAudio(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioRenderers(
        context: Context, extensionRendererMode: Int, mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
        enableDecoderFallback: Boolean, audioSink: androidx.media3.exoplayer.audio.AudioSink, eventHandler: Handler,
        eventListener: androidx.media3.exoplayer.audio.AudioRendererEventListener, out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>,
    ) {
        super.buildAudioRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, audioSink, eventHandler, eventListener, out)
        runCatching {
            if (io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary.isAvailable())
                out += io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegAudioRenderer(eventHandler, eventListener, audioSink)
        }.onFailure { android.util.Log.w("Goat Home", "FFmpeg audio decoders unavailable", it) }
    }
}
