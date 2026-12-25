package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.model.MediaTrackKind
import com.example.model.MediaTrackOption
import com.example.model.PlaybackSnapshot
import com.example.model.PlaybackStatus
import com.example.model.StreamSource
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class MediaPlaybackController(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionPollingJob: Job? = null
    private var pendingSource: StreamSource? = null
    private var pendingAutoPlay: Boolean = true
    private var lastLoadedSource: StreamSource? = null
    private var volumeBeforeMute: Float = 1.0f

    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

    private val _playerRef = MutableStateFlow<Player?>(null)
    val playerRef: StateFlow<Player?> = _playerRef.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncState()
            if (isPlaying) startPolling() else stopPolling()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncState()
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING) {
                startPolling()
            } else {
                stopPolling()
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            syncState()
        }

        override fun onTracksChanged(tracks: Tracks) {
            syncState()
        }

        override fun onPlayerError(error: PlaybackException) {
            _snapshot.update {
                it.copy(
                    status = PlaybackStatus.IDLE,
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = error.localizedMessage ?: error.errorCodeName,
                )
            }
            stopPolling()
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java),
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    mediaController = controller
                    _playerRef.value = controller
                    controller.addListener(playerListener)
                    syncState()
                    val pending = pendingSource
                    val shouldAutoPlay = pendingAutoPlay
                    if (pending != null) {
                        pendingSource = null
                        pendingAutoPlay = true
                        loadAndPlay(pending, autoPlay = shouldAutoPlay)
                    } else if (controller.isPlaying || controller.playbackState == Player.STATE_READY) {
                        startPolling()
                    }
                } catch (e: Exception) {
                    _snapshot.update {
                        it.copy(errorMessage = e.localizedMessage ?: "Failed to connect playback service")
                    }
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    fun loadAndPlay(source: StreamSource, autoPlay: Boolean = true) {
        lastLoadedSource = source
        val controller = mediaController
        if (controller == null) {
            pendingSource = source
            pendingAutoPlay = autoPlay
            connect()
            _snapshot.update {
                it.copy(
                    currentMedia = source,
                    status = if (autoPlay) PlaybackStatus.LOADING else PlaybackStatus.IDLE,
                    isBuffering = autoPlay,
                    errorMessage = null,
                    subtitleTracks = emptyList(),
                    audioTracks = emptyList(),
                )
            }
            return
        }

        val extras = Bundle().apply {
            putString(EXTRA_STREAM_URL, source.url)
            source.pageUrl?.let { putString(EXTRA_PAGE_URL, it) }
            putBoolean(EXTRA_AUDIO_ONLY, source.isAudioOnly)
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(source.title)
            .setSubtitle(Uri.parse(source.url).host ?: source.url)
            .setExtras(extras)
            .build()

        val inferredMime = inferMimeType(source.url, source.mimeType)
        val mediaItemBuilder = MediaItem.Builder()
            .setUri(source.url)
            .setMediaId(source.url)
            .setMediaMetadata(metadata)
        if (inferredMime != null) {
            mediaItemBuilder.setMimeType(inferredMime)
        }

        controller.setMediaItem(mediaItemBuilder.build())
        controller.prepare()
        controller.playWhenReady = autoPlay
        _snapshot.update {
            it.copy(
                currentMedia = source,
                status = if (autoPlay) PlaybackStatus.LOADING else PlaybackStatus.IDLE,
                isServiceActive = true,
                isBuffering = autoPlay,
                errorMessage = null,
                subtitleTracks = emptyList(),
                audioTracks = emptyList(),
            )
        }
        startPolling()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.playbackState == Player.STATE_IDLE && lastLoadedSource != null) {
            loadAndPlay(lastLoadedSource!!, autoPlay = true)
            return
        }
        if (controller.isPlaying || controller.playWhenReady && controller.playbackState == Player.STATE_BUFFERING) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
            }
            controller.play()
        }
        syncState()
    }

    fun pause() {
        mediaController?.pause()
        syncState()
    }

    fun play() {
        mediaController?.play()
        syncState()
    }

    fun seekForward(deltaMs: Long = PlaybackService.SEEK_INCREMENT_MS) {
        val controller = mediaController ?: return
        val duration = controller.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: Long.MAX_VALUE
        val target = (controller.currentPosition + deltaMs).coerceAtMost(duration)
        controller.seekTo(target)
        syncState()
    }

    fun seekBackward(deltaMs: Long = PlaybackService.SEEK_INCREMENT_MS) {
        val controller = mediaController ?: return
        val target = (controller.currentPosition - deltaMs).coerceAtLeast(0L)
        controller.seekTo(target)
        syncState()
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val duration = controller.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        controller.seekTo(positionMs.coerceIn(0L, duration))
        syncState()
    }

    fun setPlaybackSpeed(speed: Float) {
        val controller = mediaController ?: return
        controller.setPlaybackSpeed(speed)
        syncState()
    }

    fun setVolume(volume01: Float) {
        val controller = mediaController ?: return
        val clamped = volume01.coerceIn(0f, 1f)
        if (clamped > 0f) volumeBeforeMute = clamped
        controller.volume = clamped
        syncState()
    }

    fun toggleMute() {
        val controller = mediaController ?: return
        val currentlyMuted = controller.volume == 0f
        if (currentlyMuted) {
            controller.volume = volumeBeforeMute.coerceIn(0.1f, 1f)
        } else {
            volumeBeforeMute = controller.volume.coerceIn(0.1f, 1f)
            controller.volume = 0f
        }
        syncState()
    }

    fun selectSubtitleTrack(track: MediaTrackOption?) {
        val controller = mediaController ?: return
        val builder = controller.trackSelectionParameters.buildUpon()
        if (track == null) {
            builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val group = controller.currentTracks.groups.getOrNull(track.groupIndex) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, track.trackIndex))
        }
        controller.trackSelectionParameters = builder.build()
        syncState()
    }

    fun selectAudioTrack(track: MediaTrackOption) {
        val controller = mediaController ?: return
        val group = controller.currentTracks.groups.getOrNull(track.groupIndex) ?: return
        val params = controller.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, track.trackIndex))
            .build()
        controller.trackSelectionParameters = params
        syncState()
    }

    fun stopPlayback() {
        val controller = mediaController ?: return
        controller.stop()
        controller.clearMediaItems()
        stopPolling()
        lastLoadedSource = null
        _snapshot.value = PlaybackSnapshot(isServiceActive = false, status = PlaybackStatus.STOPPED)
    }

    fun clearError() {
        _snapshot.update { it.copy(errorMessage = null) }
    }

    fun release() {
        stopPolling()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        _playerRef.value = null
    }

    private fun startPolling() {
        if (positionPollingJob?.isActive == true) return
        positionPollingJob = scope.launch {
            while (isActive) {
                syncState()
                delay(500L)
            }
        }
    }

    private fun stopPolling() {
        positionPollingJob?.cancel()
        positionPollingJob = null
    }

    private fun syncState() {
        val controller = mediaController ?: return
        val currentItem = controller.currentMediaItem
        val meta = currentItem?.mediaMetadata
        val extras = meta?.extras
        val sourceUrl = extras?.getString(EXTRA_STREAM_URL) ?: currentItem?.localConfiguration?.uri?.toString()
        val resolvedSource = when {
            sourceUrl != null -> StreamSource(
                url = sourceUrl,
                title = meta?.title?.toString()?.takeIf { it.isNotBlank() } ?: lastLoadedSource?.title ?: sourceUrl,
                mimeType = currentItem?.localConfiguration?.mimeType ?: lastLoadedSource?.mimeType,
                pageUrl = extras?.getString(EXTRA_PAGE_URL) ?: lastLoadedSource?.pageUrl,
                isAudioOnly = extras?.getBoolean(EXTRA_AUDIO_ONLY, false) ?: lastLoadedSource?.isAudioOnly ?: false,
            )
            else -> null
        }

        val durationRaw = controller.duration
        val validDuration = if (durationRaw != C.TIME_UNSET && durationRaw > 0) durationRaw else 0L
        val isServiceActive = currentItem != null && controller.playbackState != Player.STATE_IDLE
        val status = when {
            controller.isPlaying -> PlaybackStatus.PLAYING
            controller.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.BUFFERING
            controller.playbackState == Player.STATE_ENDED -> PlaybackStatus.ENDED
            controller.playbackState == Player.STATE_READY -> PlaybackStatus.PAUSED
            else -> PlaybackStatus.IDLE
        }

        val (subTracks, audTracks) = extractTrackOptions(controller.currentTracks)

        _snapshot.update { prev ->
            prev.copy(
                currentMedia = resolvedSource ?: prev.currentMedia?.takeIf { isServiceActive },
                status = status,
                isPlaying = controller.isPlaying,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                isServiceActive = isServiceActive,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = validDuration,
                isLive = controller.isCurrentMediaItemLive,
                playbackSpeed = controller.playbackParameters.speed,
                volume = controller.volume.coerceIn(0f, 1f),
                isMuted = controller.volume == 0f,
                subtitleTracks = subTracks,
                audioTracks = audTracks,
            )
        }
    }

    private fun extractTrackOptions(tracks: Tracks): Pair<List<MediaTrackOption>, List<MediaTrackOption>> {
        val subs = mutableListOf<MediaTrackOption>()
        val audio = mutableListOf<MediaTrackOption>()
        tracks.groups.forEachIndexed { groupIdx, group ->
            val type = group.type
            if (type != C.TRACK_TYPE_TEXT && type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
            for (trackIdx in 0 until group.length) {
                if (!group.isTrackSupported(trackIdx)) continue
                val format = group.getTrackFormat(trackIdx)
                val lang = format.language?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                val langName = lang?.let {
                    val disp = Locale.forLanguageTag(it).displayLanguage
                    if (disp.isNotBlank() && !disp.equals(it, ignoreCase = true)) {
                        disp.replaceFirstChar { ch -> ch.uppercase(Locale.getDefault()) }
                    } else {
                        it.uppercase(Locale.US)
                    }
                }
                val baseLabel = format.label?.takeIf { it.isNotBlank() }
                    ?: langName
                    ?: if (type == C.TRACK_TYPE_TEXT) "Subtitle ${subs.size + 1}" else "Audio ${audio.size + 1}"
                val option = MediaTrackOption(
                    id = "local_${type}_${groupIdx}_${trackIdx}",
                    kind = if (type == C.TRACK_TYPE_TEXT) MediaTrackKind.SUBTITLE else MediaTrackKind.AUDIO,
                    label = baseLabel,
                    language = lang,
                    mimeType = format.sampleMimeType,
                    isSelected = group.isTrackSelected(trackIdx),
                    groupIndex = groupIdx,
                    trackIndex = trackIdx,
                )
                if (type == C.TRACK_TYPE_TEXT) subs.add(option) else audio.add(option)
            }
        }
        return subs to audio
    }

    private fun inferMimeType(url: String, explicitMime: String?): String? {
        if (!explicitMime.isNullOrBlank()) return explicitMime
        val lower = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            lower.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            lower.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            lower.endsWith(".mp4") -> MimeTypes.VIDEO_MP4
            lower.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
            lower.endsWith(".mp3") -> MimeTypes.AUDIO_MPEG
            lower.endsWith(".aac") -> MimeTypes.AUDIO_AAC
            lower.endsWith(".m4a") -> MimeTypes.AUDIO_MP4
            lower.endsWith(".ogg") || lower.endsWith(".oga") -> MimeTypes.AUDIO_OGG
            else -> null
        }
    }

    companion object {
        private const val EXTRA_STREAM_URL = "extra_stream_url"
        private const val EXTRA_PAGE_URL = "extra_page_url"
        private const val EXTRA_AUDIO_ONLY = "extra_audio_only"
    }
}
