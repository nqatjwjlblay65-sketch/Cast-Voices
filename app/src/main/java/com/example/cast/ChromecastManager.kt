package com.example.cast

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.example.model.CastDevice
import com.example.model.CastProtocol
import com.example.model.MediaTrackKind
import com.example.model.MediaTrackOption
import com.example.model.PlaybackStatus
import com.example.model.StreamSource
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.MediaTrack
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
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

data class ChromecastState(
    val isAvailable: Boolean = false,
    val isInitialized: Boolean = false,
    val devices: List<CastDevice> = emptyList(),
    val connectedDeviceId: String? = null,
    val connectedDeviceName: String? = null,
    val isConnecting: Boolean = false,
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val subtitleTracks: List<MediaTrackOption> = emptyList(),
    val audioTracks: List<MediaTrackOption> = emptyList(),
    val activeMedia: StreamSource? = null,
    val errorMessage: String? = null,
)

class ChromecastManager(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private var castContext: CastContext? = null
    private var mediaRouter: MediaRouter? = null
    private var routeSelector: MediaRouteSelector? = null
    private var currentSession: CastSession? = null
    private var remoteMediaClient: RemoteMediaClient? = null
    private var pollingJob: Job? = null
    private var isCallbackRegistered = false
    private var pendingMediaToLoad: StreamSource? = null

    private val _state = MutableStateFlow(ChromecastState())
    val state: StateFlow<ChromecastState> = _state.asStateFlow()

    private val routeCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) {
            refreshRoutes()
        }

        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
            refreshRoutes()
        }

        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) {
            refreshRoutes()
        }

        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            refreshRoutes()
        }

        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            refreshRoutes()
        }
    }

    private val remoteClientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            syncRemotePlaybackState()
        }

        override fun onMetadataUpdated() {
            syncRemotePlaybackState()
        }
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {
            _state.update { it.copy(isConnecting = true, errorMessage = null) }
        }

        override fun onSessionStarted(session: CastSession, sessionId: String) {
            attachSession(session)
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            _state.update {
                it.copy(
                    isConnecting = false,
                    errorMessage = "Chromecast session start failed (code $error)",
                )
            }
        }

        override fun onSessionEnding(session: CastSession) {
            // Do not stop receiver when passively ending
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            detachSession()
            if (error != 0) {
                _state.update { it.copy(errorMessage = "Chromecast session ended (code $error)") }
            }
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) {
            _state.update { it.copy(isConnecting = true) }
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            attachSession(session)
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            detachSession()
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) {
            _state.update { it.copy(isConnecting = true) }
        }
    }

    fun initialize() {
        if (_state.value.isInitialized) {
            // Re-sync in case a Cast session resumed externally while app was in background.
            castContext?.sessionManager?.currentCastSession?.let { active ->
                if (active.isConnected && currentSession !== active) {
                    attachSession(active)
                }
            }
            return
        }
        val availability = try {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext)
        } catch (e: Exception) {
            Log.w(TAG, "Google Play services check failed", e)
            ConnectionResult.SERVICE_MISSING
        }

        if (availability != ConnectionResult.SUCCESS) {
            _state.update {
                it.copy(
                    isAvailable = false,
                    isInitialized = false,
                )
            }
            return
        }

        try {
            val ctx = CastContext.getSharedInstance(appContext)
            castContext = ctx
            ctx.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
            mediaRouter = MediaRouter.getInstance(appContext)
            routeSelector = ctx.mergedSelector ?: MediaRouteSelector.Builder()
                .addControlCategory(
                    CastMediaControlIntent.categoryForCast(
                        CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
                    )
                )
                .build()

            _state.update {
                it.copy(
                    isAvailable = true,
                    isInitialized = true,
                )
            }

            ctx.sessionManager.currentCastSession?.let { active ->
                if (active.isConnected) {
                    attachSession(active)
                }
            }
            refreshRoutes()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to initialize CastContext", e)
            _state.update {
                it.copy(
                    isAvailable = false,
                    isInitialized = false,
                    errorMessage = e.localizedMessage,
                )
            }
        }
    }

    fun startDiscovery() {
        initialize()
        val router = mediaRouter ?: return
        val selector = routeSelector ?: return
        if (!isCallbackRegistered) {
            try {
                router.addCallback(
                    selector,
                    routeCallback,
                    MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN,
                )
                isCallbackRegistered = true
            } catch (e: Exception) {
                Log.w(TAG, "MediaRouter discovery failed", e)
                _state.update { it.copy(errorMessage = e.localizedMessage) }
            }
        }
        refreshRoutes()
    }

    fun stopDiscovery() {
        if (isCallbackRegistered) {
            try {
                mediaRouter?.removeCallback(routeCallback)
            } catch (_: Exception) {
            }
            isCallbackRegistered = false
        }
    }

    fun getMediaRouteSelector(): MediaRouteSelector? = routeSelector

    fun connect(device: CastDevice, mediaToLoad: StreamSource?) {
        val router = mediaRouter ?: run {
            _state.update { it.copy(errorMessage = "Google Cast SDK is not initialized") }
            return
        }
        val route = router.routes.firstOrNull { it.id == device.routeId || it.id == device.id }
        if (route == null) {
            _state.update { it.copy(errorMessage = "Selected Cast device is no longer reachable") }
            refreshRoutes()
            return
        }
        pendingMediaToLoad = mediaToLoad
        _state.update { it.copy(isConnecting = true, errorMessage = null) }
        try {
            router.selectRoute(route)
        } catch (e: Exception) {
            pendingMediaToLoad = null
            _state.update {
                it.copy(
                    isConnecting = false,
                    errorMessage = e.localizedMessage ?: "Failed to select Cast route",
                )
            }
        }
    }

    fun disconnect() {
        pendingMediaToLoad = null
        try {
            castContext?.sessionManager?.endCurrentSession(/* stopCasting = */ true)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to end cast session", e)
        }
        detachSession()
    }

    fun loadMedia(source: StreamSource, startPositionMs: Long = 0L) {
        val client = remoteMediaClient
        if (client == null || currentSession?.isConnected != true) {
            _state.update { it.copy(errorMessage = "No active Chromecast session") }
            return
        }

        val metadata = MediaMetadata(
            if (source.isAudioOnly) MediaMetadata.MEDIA_TYPE_MUSIC_TRACK else MediaMetadata.MEDIA_TYPE_MOVIE
        ).apply {
            putString(MediaMetadata.KEY_TITLE, source.title)
            Uri.parse(source.url).host?.let { host ->
                putString(MediaMetadata.KEY_SUBTITLE, host)
            }
        }

        val contentType = resolveContentType(source.url, source.mimeType)
        val mediaInfo = MediaInfo.Builder(source.url)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(contentType)
            .setMetadata(metadata)
            .build()

        val requestData = MediaLoadRequestData.Builder()
            .setMediaInfo(mediaInfo)
            .setAutoplay(true)
            .setCurrentTime(startPositionMs.coerceAtLeast(0L))
            .build()

        _state.update {
            it.copy(
                activeMedia = source,
                status = PlaybackStatus.LOADING,
                isBuffering = true,
                errorMessage = null,
                subtitleTracks = emptyList(),
                audioTracks = emptyList(),
            )
        }
        client.load(requestData).setResultCallback { result ->
            if (!result.status.isSuccess) {
                _state.update {
                    it.copy(
                        isBuffering = false,
                        status = PlaybackStatus.IDLE,
                        errorMessage = result.status.statusMessage
                            ?: "Chromecast failed to load media (code ${result.status.statusCode})",
                    )
                }
            }
            syncRemotePlaybackState()
        }
    }

    fun togglePlayPause() {
        val client = remoteMediaClient ?: return
        if (client.isPlaying) client.pause() else client.play()
        syncRemotePlaybackState()
    }

    fun seekForward(deltaMs: Long = 10_000L) {
        val client = remoteMediaClient ?: return
        val maxDuration = client.streamDuration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = (client.approximateStreamPosition + deltaMs).coerceAtMost(maxDuration)
        seekTo(target)
    }

    fun seekBackward(deltaMs: Long = 10_000L) {
        val client = remoteMediaClient ?: return
        val target = (client.approximateStreamPosition - deltaMs).coerceAtLeast(0L)
        seekTo(target)
    }

    fun seekTo(positionMs: Long) {
        val client = remoteMediaClient ?: return
        val options = MediaSeekOptions.Builder()
            .setPosition(positionMs.coerceAtLeast(0L))
            .build()
        client.seek(options)
    }

    fun stopMedia() {
        remoteMediaClient?.stop()
        _state.update {
            it.copy(
                status = PlaybackStatus.STOPPED,
                isPlaying = false,
                isBuffering = false,
                positionMs = 0L,
            )
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        try {
            currentSession?.volume = clamped.toDouble()
            _state.update { it.copy(volume = clamped) }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to adjust Chromecast volume", e)
            _state.update { it.copy(errorMessage = e.localizedMessage) }
        }
    }

    fun setMute(muted: Boolean) {
        try {
            currentSession?.isMute = muted
            _state.update { it.copy(isMuted = muted) }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to toggle Chromecast mute", e)
            _state.update { it.copy(errorMessage = e.localizedMessage) }
        }
    }

    fun selectSubtitleTrack(trackId: Long?) {
        val client = remoteMediaClient ?: return
        val mediaTracks = client.mediaInfo?.mediaTracks.orEmpty()
        val textIds = mediaTracks.filter { it.type == MediaTrack.TYPE_TEXT }.map { it.id }.toSet()
        val keptIds = (client.mediaStatus?.activeTrackIds ?: longArrayOf()).filterNot { it in textIds }
        val updatedIds = if (trackId != null) (keptIds + trackId).toLongArray() else keptIds.toLongArray()

        client.setActiveMediaTracks(updatedIds).setResultCallback { result ->
            if (!result.status.isSuccess) {
                _state.update {
                    it.copy(errorMessage = result.status.statusMessage ?: "Failed to update subtitle track")
                }
            }
            syncRemotePlaybackState()
        }
    }

    fun selectAudioTrack(trackId: Long) {
        val client = remoteMediaClient ?: return
        val mediaTracks = client.mediaInfo?.mediaTracks.orEmpty()
        val audioIds = mediaTracks.filter { it.type == MediaTrack.TYPE_AUDIO }.map { it.id }.toSet()
        val keptIds = (client.mediaStatus?.activeTrackIds ?: longArrayOf()).filterNot { it in audioIds }
        val updatedIds = (keptIds + trackId).toLongArray()

        client.setActiveMediaTracks(updatedIds).setResultCallback { result ->
            if (!result.status.isSuccess) {
                _state.update {
                    it.copy(errorMessage = result.status.statusMessage ?: "Failed to update audio track")
                }
            }
            syncRemotePlaybackState()
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun release() {
        stopDiscovery()
        stopPolling()
        remoteMediaClient?.unregisterCallback(remoteClientCallback)
        remoteMediaClient = null
        try {
            castContext?.sessionManager?.removeSessionManagerListener(sessionListener, CastSession::class.java)
        } catch (_: Exception) {
        }
    }

    private fun attachSession(session: CastSession) {
        currentSession = session
        remoteMediaClient?.unregisterCallback(remoteClientCallback)
        remoteMediaClient = session.remoteMediaClient?.also {
            it.registerCallback(remoteClientCallback)
        }
        val device = session.castDevice
        val deviceName = device?.friendlyName ?: "Chromecast"
        val deviceId = mediaRouter?.selectedRoute?.id ?: device?.deviceId ?: deviceName
        val currentVolume = try {
            session.volume.toFloat().coerceIn(0f, 1f)
        } catch (_: Exception) {
            1f
        }
        val currentMuted = try {
            session.isMute
        } catch (_: Exception) {
            false
        }

        _state.update {
            it.copy(
                isConnecting = false,
                connectedDeviceId = deviceId,
                connectedDeviceName = deviceName,
                volume = currentVolume,
                isMuted = currentMuted,
                errorMessage = null,
            )
        }

        startPolling()
        pendingMediaToLoad?.let { source ->
            pendingMediaToLoad = null
            loadMedia(source)
        } ?: syncRemotePlaybackState()
    }

    private fun detachSession() {
        stopPolling()
        remoteMediaClient?.unregisterCallback(remoteClientCallback)
        remoteMediaClient = null
        currentSession = null
        _state.update {
            it.copy(
                isConnecting = false,
                connectedDeviceId = null,
                connectedDeviceName = null,
                status = PlaybackStatus.IDLE,
                isPlaying = false,
                isBuffering = false,
                positionMs = 0L,
                durationMs = 0L,
                isMuted = false,
                subtitleTracks = emptyList(),
                audioTracks = emptyList(),
                activeMedia = null,
            )
        }
        refreshRoutes()
    }

    private fun refreshRoutes() {
        val router = mediaRouter ?: return
        val selector = routeSelector ?: return
        val castDevices = router.routes
            .filter { route ->
                !route.isDefault &&
                    route.matchesSelector(selector) &&
                    route.isEnabled
            }
            .map { route ->
                CastDevice(
                    id = route.id,
                    name = route.name.ifBlank { "Google Cast Device" },
                    protocol = CastProtocol.CHROMECAST,
                    subtitle = route.description?.takeIf { it.isNotBlank() } ?: "Google Cast Receiver",
                    routeId = route.id,
                )
            }
        _state.update { it.copy(devices = castDevices) }
    }

    private fun startPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                syncRemotePlaybackState()
                delay(1000L)
            }
        }
    }

    private fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    private fun syncRemotePlaybackState() {
        val client = remoteMediaClient ?: return
        val mediaStatus = client.mediaStatus
        val playerState = mediaStatus?.playerState ?: MediaStatus.PLAYER_STATE_UNKNOWN
        val status = when (playerState) {
            MediaStatus.PLAYER_STATE_PLAYING -> PlaybackStatus.PLAYING
            MediaStatus.PLAYER_STATE_PAUSED -> PlaybackStatus.PAUSED
            MediaStatus.PLAYER_STATE_BUFFERING -> PlaybackStatus.BUFFERING
            MediaStatus.PLAYER_STATE_LOADING -> PlaybackStatus.LOADING
            MediaStatus.PLAYER_STATE_IDLE -> when (mediaStatus?.idleReason) {
                MediaStatus.IDLE_REASON_FINISHED -> PlaybackStatus.ENDED
                MediaStatus.IDLE_REASON_CANCELED -> PlaybackStatus.STOPPED
                else -> PlaybackStatus.IDLE
            }
            else -> PlaybackStatus.IDLE
        }
        val pos = client.approximateStreamPosition.coerceAtLeast(0L)
        val dur = client.streamDuration.coerceAtLeast(0L)
        val mediaInfo = client.mediaInfo
        val currentUrl = mediaInfo?.contentId
        val currentTitle = mediaInfo?.metadata?.getString(MediaMetadata.KEY_TITLE)

        val activeIds = (mediaStatus?.activeTrackIds ?: longArrayOf()).toSet()
        val allTracks = mediaInfo?.mediaTracks.orEmpty()
        val subs = allTracks
            .filter { it.type == MediaTrack.TYPE_TEXT }
            .map { track ->
                MediaTrackOption(
                    id = "cast_sub_${track.id}",
                    kind = MediaTrackKind.SUBTITLE,
                    label = formatTrackLabel(track, "Subtitle"),
                    language = track.language,
                    mimeType = track.contentType,
                    isSelected = track.id in activeIds,
                    castTrackId = track.id,
                )
            }
        val audio = allTracks
            .filter { it.type == MediaTrack.TYPE_AUDIO }
            .map { track ->
                MediaTrackOption(
                    id = "cast_aud_${track.id}",
                    kind = MediaTrackKind.AUDIO,
                    label = formatTrackLabel(track, "Audio"),
                    language = track.language,
                    mimeType = track.contentType,
                    isSelected = track.id in activeIds,
                    castTrackId = track.id,
                )
            }

        val sessionVol = try {
            currentSession?.volume?.toFloat()?.coerceIn(0f, 1f)
        } catch (_: Exception) {
            null
        }
        val sessionMuted = try {
            currentSession?.isMute
        } catch (_: Exception) {
            null
        }

        _state.update { prev ->
            prev.copy(
                status = status,
                isPlaying = status == PlaybackStatus.PLAYING,
                isBuffering = status == PlaybackStatus.BUFFERING || status == PlaybackStatus.LOADING,
                positionMs = pos,
                durationMs = dur,
                volume = sessionVol ?: prev.volume,
                isMuted = sessionMuted ?: prev.isMuted,
                subtitleTracks = subs,
                audioTracks = audio,
                activeMedia = prev.activeMedia ?: currentUrl?.let { url ->
                    StreamSource(url = url, title = currentTitle ?: url)
                },
            )
        }
    }

    private fun formatTrackLabel(track: MediaTrack, fallbackPrefix: String): String {
        val explicitName = track.name?.takeIf { it.isNotBlank() }
        if (explicitName != null) return explicitName
        val lang = track.language?.takeIf { it.isNotBlank() }
        if (lang != null) {
            val display = Locale.forLanguageTag(lang).displayLanguage
            if (display.isNotBlank() && !display.equals(lang, ignoreCase = true)) {
                return display.replaceFirstChar { it.uppercase(Locale.getDefault()) }
            }
            return lang.uppercase(Locale.US)
        }
        return "$fallbackPrefix #${track.id}"
    }

    private fun resolveContentType(url: String, explicitMime: String?): String {
        if (!explicitMime.isNullOrBlank()) return explicitMime
        val lower = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            lower.endsWith(".m3u8") -> "application/x-mpegURL"
            lower.endsWith(".mpd") -> "application/dash+xml"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".aac") -> "audio/aac"
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".ogg") || lower.endsWith(".oga") -> "audio/ogg"
            else -> "video/mp4"
        }
    }

    companion object {
        private const val TAG = "ChromecastManager"
    }
}
