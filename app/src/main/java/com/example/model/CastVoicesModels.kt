package com.example.model

import androidx.compose.runtime.Immutable

enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    ENGLISH("en"),
    ARABIC("ar"),
}

enum class AppThemeMode(val code: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system"),
}

enum class SearchEngine(
    val id: String,
    val displayName: String,
    val searchUrlPrefix: String,
) {
    DUCKDUCKGO("ddg", "DuckDuckGo", "https://duckduckgo.com/?q="),
    GOOGLE("google", "Google", "https://www.google.com/search?q="),
    BING("bing", "Bing", "https://www.bing.com/search?q="),
}

enum class CastProtocol {
    CHROMECAST,
    DLNA,
}

enum class CastFilter {
    ALL,
    CHROMECAST,
    DLNA,
}

enum class PlaybackStatus {
    IDLE,
    LOADING,
    BUFFERING,
    PLAYING,
    PAUSED,
    STOPPED,
    ENDED,
}

enum class MediaTrackKind {
    SUBTITLE,
    AUDIO,
}

@Immutable
data class MediaTrackOption(
    val id: String,
    val kind: MediaTrackKind,
    val label: String,
    val language: String? = null,
    val mimeType: String? = null,
    val isSelected: Boolean = false,
    // For Chromecast (numeric track ID)
    val castTrackId: Long? = null,
    // For Media3 local playback (group & track index)
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
)

@Immutable
data class StreamSource(
    val url: String,
    val title: String,
    val mimeType: String? = null,
    val pageUrl: String? = null,
    val isAudioOnly: Boolean = false,
)

@Immutable
data class DlnaServiceEndpoints(
    val avTransportControlUrl: String,
    val renderingControlUrl: String? = null,
    val avTransportServiceType: String = "urn:schemas-upnp-org:service:AVTransport:1",
    val renderingServiceType: String = "urn:schemas-upnp-org:service:RenderingControl:1",
)

@Immutable
data class CastDevice(
    val id: String,
    val name: String,
    val protocol: CastProtocol,
    val subtitle: String,
    val hostAddress: String? = null,
    val routeId: String? = null,
    val dlnaEndpoints: DlnaServiceEndpoints? = null,
)

@Immutable
data class PlaybackSnapshot(
    val currentMedia: StreamSource? = null,
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isServiceActive: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isLive: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val subtitleTracks: List<MediaTrackOption> = emptyList(),
    val audioTracks: List<MediaTrackOption> = emptyList(),
    val errorMessage: String? = null,
)

@Immutable
data class BrowserHistoryEntry(
    val url: String,
    val title: String,
    val visitedAtMillis: Long,
)

enum class AppDestination {
    BROWSER,
    MEDIA,
    PLAYER,
    CAST,
}
