package com.example.ui.components

import java.util.Locale

fun formatDurationMs(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private val MEDIA_EXTENSIONS = listOf(
    ".m3u8", ".mpd", ".mp4", ".m4v", ".webm", ".mkv", ".mov",
    ".mp3", ".aac", ".m4a", ".ogg", ".oga", ".wav", ".flac",
)

private val AUDIO_EXTENSIONS = listOf(
    ".mp3", ".aac", ".m4a", ".ogg", ".oga", ".wav", ".flac",
)

fun isLikelyMediaStreamUrl(url: String): Boolean {
    val clean = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
    return MEDIA_EXTENSIONS.any { clean.endsWith(it) }
}

fun isLikelyAudioUrl(url: String): Boolean {
    val clean = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
    return AUDIO_EXTENSIONS.any { clean.endsWith(it) }
}

fun isValidHttpUrl(input: String): Boolean {
    val trimmed = input.trim()
    return (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)) &&
        trimmed.length > 10 &&
        !trimmed.contains(' ')
}

fun extractHostLabel(url: String?): String {
    if (url.isNullOrBlank()) return ""
    return try {
        val host = android.net.Uri.parse(url).host.orEmpty()
        host.removePrefix("www.")
    } catch (_: Exception) {
        url
    }
}

fun detectStreamFormatLabel(url: String, mimeType: String? = null): String {
    val cleanUrl = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
    val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
    return when {
        cleanUrl.endsWith(".m3u8") || cleanMime == "application/x-mpegurl" || cleanMime == "application/vnd.apple.mpegurl" -> "HLS"
        cleanUrl.endsWith(".mpd") || cleanMime == "application/dash+xml" -> "DASH"
        cleanUrl.endsWith(".mp4") || cleanUrl.endsWith(".m4v") || cleanMime == "video/mp4" -> "MP4"
        cleanUrl.endsWith(".webm") || cleanMime == "video/webm" -> "WEBM"
        cleanUrl.endsWith(".mkv") || cleanMime == "video/x-matroska" -> "MKV"
        cleanUrl.endsWith(".mov") || cleanMime == "video/quicktime" -> "MOV"
        cleanUrl.endsWith(".mp3") || cleanMime == "audio/mpeg" -> "MP3"
        cleanUrl.endsWith(".aac") || cleanMime == "audio/aac" -> "AAC"
        cleanUrl.endsWith(".m4a") || cleanMime == "audio/mp4" -> "M4A"
        cleanUrl.endsWith(".ogg") || cleanUrl.endsWith(".oga") || cleanMime == "audio/ogg" -> "OGG"
        cleanUrl.endsWith(".wav") || cleanMime == "audio/wav" -> "WAV"
        cleanUrl.endsWith(".flac") || cleanMime == "audio/flac" -> "FLAC"
        cleanMime.startsWith("audio/") || isLikelyAudioUrl(url) -> "AUDIO"
        else -> "STREAM"
    }
}

