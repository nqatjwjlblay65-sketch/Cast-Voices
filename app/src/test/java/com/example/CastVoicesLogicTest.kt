package com.example

import com.example.cast.DlnaController
import com.example.ui.components.formatDurationMs
import com.example.ui.components.isLikelyAudioUrl
import com.example.ui.components.isLikelyMediaStreamUrl
import com.example.ui.components.isValidHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CastVoicesLogicTest {

    @Test
    fun formatDurationMs_formatsMinutesAndHours() {
        assertEquals("00:00", formatDurationMs(0L))
        assertEquals("00:00", formatDurationMs(-5000L))
        assertEquals("01:05", formatDurationMs(65_000L))
        assertEquals("1:02:03", formatDurationMs((3600L + 120L + 3L) * 1000L))
    }

    @Test
    fun mediaUrlDetection_recognizesStreamsWithQueryParams() {
        assertTrue(isLikelyMediaStreamUrl("https://cdn.example.com/live/master.m3u8?token=abc"))
        assertTrue(isLikelyMediaStreamUrl("https://cdn.example.com/video/clip.MP4#t=10"))
        assertTrue(isLikelyMediaStreamUrl("https://cdn.example.com/stream/manifest.mpd"))
        assertTrue(isLikelyMediaStreamUrl("https://cdn.example.com/podcast/episode.mp3"))
        assertFalse(isLikelyMediaStreamUrl("https://example.com/article/video-news"))
        assertFalse(isLikelyMediaStreamUrl("blob:https://example.com/1234-5678"))
    }

    @Test
    fun audioUrlDetection_distinguishesAudioFromVideo() {
        assertTrue(isLikelyAudioUrl("https://cdn.example.com/audio/talk.mp3?v=1"))
        assertTrue(isLikelyAudioUrl("https://cdn.example.com/audio/talk.m4a"))
        assertFalse(isLikelyAudioUrl("https://cdn.example.com/video/sample.mp4"))
        assertFalse(isLikelyAudioUrl("https://cdn.example.com/live/index.m3u8"))
    }

    @Test
    fun httpUrlValidation_rejectsNonHttpAndWhitespace() {
        assertTrue(isValidHttpUrl("https://example.com/video.mp4"))
        assertTrue(isValidHttpUrl("http://192.168.1.10:8080/stream.m3u8"))
        assertFalse(isValidHttpUrl("ftp://example.com/video.mp4"))
        assertFalse(isValidHttpUrl("blob:https://example.com/abc"))
        assertFalse(isValidHttpUrl("https://example.com/has space.mp4"))
        assertFalse(isValidHttpUrl("http://a"))
    }

    @Test
    fun dlnaHelpers_formatAndParseUpnpTime() {
        assertEquals("00:00:00", DlnaController.formatUpnpTime(0L))
        assertEquals("00:01:30", DlnaController.formatUpnpTime(90_000L))
        assertEquals("02:15:45", DlnaController.formatUpnpTime((2 * 3600L + 15 * 60L + 45L) * 1000L))

        assertEquals(90_000L, DlnaController.parseUpnpTime("00:01:30"))
        assertEquals(90_000L, DlnaController.parseUpnpTime("00:01:30.450"))
        assertEquals(0L, DlnaController.parseUpnpTime("NOT_IMPLEMENTED"))
        assertEquals(0L, DlnaController.parseUpnpTime("invalid"))
    }

    @Test
    fun dlnaHelpers_escapeXmlAndResolveMime() {
        assertEquals(
            "A &amp; B &lt;C&gt; &quot;D&quot; &apos;E&apos;",
            DlnaController.escapeXml("A & B <C> \"D\" 'E'"),
        )
        assertEquals(
            "application/x-mpegURL",
            DlnaController.resolveMimeType("https://cdn.example.com/live.m3u8?k=1", null),
        )
        assertEquals(
            "video/mp4",
            DlnaController.resolveMimeType("https://cdn.example.com/file.unknown", null),
        )
        assertEquals(
            "audio/mpeg",
            DlnaController.resolveMimeType("https://cdn.example.com/file.bin", "audio/mpeg"),
        )
    }

    @Test
    fun dlnaHelpers_mapTransportState() {
        assertEquals(
            com.example.model.PlaybackStatus.PLAYING,
            DlnaController.mapTransportState("PLAYING"),
        )
        assertEquals(
            com.example.model.PlaybackStatus.PAUSED,
            DlnaController.mapTransportState("PAUSED_PLAYBACK"),
        )
        assertEquals(
            com.example.model.PlaybackStatus.BUFFERING,
            DlnaController.mapTransportState("TRANSITIONING"),
        )
        assertEquals(
            com.example.model.PlaybackStatus.STOPPED,
            DlnaController.mapTransportState("STOPPED"),
        )
        assertEquals(
            com.example.model.PlaybackStatus.IDLE,
            DlnaController.mapTransportState("NO_MEDIA_PRESENT"),
        )
    }

    @Test
    fun detectStreamFormatLabel_classifiesUrlsAndMimeTypes() {
        assertEquals("HLS", com.example.ui.components.detectStreamFormatLabel("https://cdn.example.com/live/master.m3u8?t=1"))
        assertEquals("DASH", com.example.ui.components.detectStreamFormatLabel("https://cdn.example.com/stream.mpd"))
        assertEquals("MP4", com.example.ui.components.detectStreamFormatLabel("https://cdn.example.com/video.MP4"))
        assertEquals("WEBM", com.example.ui.components.detectStreamFormatLabel("https://cdn.example.com/video.webm"))
        assertEquals("MP3", com.example.ui.components.detectStreamFormatLabel("https://cdn.example.com/track.mp3"))
        assertEquals("HLS", com.example.ui.components.detectStreamFormatLabel("https://cdn.example.com/play?id=1", "application/vnd.apple.mpegurl"))
        assertEquals("AUDIO", com.example.ui.components.detectStreamFormatLabel("https://cdn.example.com/feed?id=9", "audio/x-custom"))
        assertEquals("STREAM", com.example.ui.components.detectStreamFormatLabel("https://cdn.example.com/media?id=5", null))
    }
}
