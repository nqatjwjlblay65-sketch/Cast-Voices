package com.example.cast

import android.util.Xml
import com.example.model.CastDevice
import com.example.model.PlaybackStatus
import com.example.model.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DlnaPositionInfo(
    val positionMs: Long,
    val durationMs: Long,
)

data class DlnaTransportState(
    val status: PlaybackStatus,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val rawState: String,
)

class DlnaController(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build(),
) {
    private val xmlMediaType = "text/xml; charset=\"utf-8\"".toMediaType()

    suspend fun loadAndPlay(device: CastDevice, source: StreamSource): Result<Unit> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP AVTransport endpoint for ${device.name}")

        val mime = resolveMimeType(source.url, source.mimeType)
        val upnpClass = if (source.isAudioOnly || mime.startsWith("audio/")) {
            "object.item.audioItem.musicTrack"
        } else {
            "object.item.videoItem.movie"
        }

        val escapedTitle = escapeXml(source.title)
        val escapedUrl = escapeXml(source.url)
        val didl = """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>$escapedTitle</dc:title><upnp:class>$upnpClass</upnp:class><res protocolInfo="http-get:*:$mime:*">$escapedUrl</res></item></DIDL-Lite>"""

        val setUriBody = """
            <u:SetAVTransportURI xmlns:u="${endpoints.avTransportServiceType}">
              <InstanceID>0</InstanceID>
              <CurrentURI>$escapedUrl</CurrentURI>
              <CurrentURIMetaData>${escapeXml(didl)}</CurrentURIMetaData>
            </u:SetAVTransportURI>
        """.trimIndent()

        try {
            sendSoapAction(
                controlUrl = endpoints.avTransportControlUrl,
                serviceType = endpoints.avTransportServiceType,
                action = "SetAVTransportURI",
                bodyXml = setUriBody,
            )
        } catch (_: Exception) {
            // Some TV renderers (older Samsung/LG UPnP implementations) reject DIDL-Lite metadata.
            val fallbackBody = """
                <u:SetAVTransportURI xmlns:u="${endpoints.avTransportServiceType}">
                  <InstanceID>0</InstanceID>
                  <CurrentURI>$escapedUrl</CurrentURI>
                  <CurrentURIMetaData></CurrentURIMetaData>
                </u:SetAVTransportURI>
            """.trimIndent()
            sendSoapAction(
                controlUrl = endpoints.avTransportControlUrl,
                serviceType = endpoints.avTransportServiceType,
                action = "SetAVTransportURI",
                bodyXml = fallbackBody,
            )
        }

        play(device).getOrThrow()
    }

    suspend fun play(device: CastDevice): Result<Unit> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP AVTransport endpoint")
        val body = """
            <u:Play xmlns:u="${endpoints.avTransportServiceType}">
              <InstanceID>0</InstanceID>
              <Speed>1</Speed>
            </u:Play>
        """.trimIndent()
        sendSoapAction(endpoints.avTransportControlUrl, endpoints.avTransportServiceType, "Play", body)
    }

    suspend fun pause(device: CastDevice): Result<Unit> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP AVTransport endpoint")
        val body = """
            <u:Pause xmlns:u="${endpoints.avTransportServiceType}">
              <InstanceID>0</InstanceID>
            </u:Pause>
        """.trimIndent()
        sendSoapAction(endpoints.avTransportControlUrl, endpoints.avTransportServiceType, "Pause", body)
    }

    suspend fun stop(device: CastDevice): Result<Unit> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP AVTransport endpoint")
        val body = """
            <u:Stop xmlns:u="${endpoints.avTransportServiceType}">
              <InstanceID>0</InstanceID>
            </u:Stop>
        """.trimIndent()
        sendSoapAction(endpoints.avTransportControlUrl, endpoints.avTransportServiceType, "Stop", body)
    }

    suspend fun seek(device: CastDevice, positionMs: Long): Result<Unit> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP AVTransport endpoint")
        val formatted = formatUpnpTime(positionMs.coerceAtLeast(0L))
        val body = """
            <u:Seek xmlns:u="${endpoints.avTransportServiceType}">
              <InstanceID>0</InstanceID>
              <Unit>REL_TIME</Unit>
              <Target>$formatted</Target>
            </u:Seek>
        """.trimIndent()
        sendSoapAction(endpoints.avTransportControlUrl, endpoints.avTransportServiceType, "Seek", body)
    }

    suspend fun setVolume(device: CastDevice, volume01: Float): Result<Unit> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP endpoints")
        val renderingUrl = endpoints.renderingControlUrl
            ?: error("${device.name} does not expose RenderingControl volume service")
        val percent = (volume01.coerceIn(0f, 1f) * 100f).toInt()
        val body = """
            <u:SetVolume xmlns:u="${endpoints.renderingServiceType}">
              <InstanceID>0</InstanceID>
              <Channel>Master</Channel>
              <DesiredVolume>$percent</DesiredVolume>
            </u:SetVolume>
        """.trimIndent()
        sendSoapAction(renderingUrl, endpoints.renderingServiceType, "SetVolume", body)
    }

    suspend fun getVolume(device: CastDevice): Result<Float> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP endpoints")
        val renderingUrl = endpoints.renderingControlUrl
            ?: error("${device.name} does not expose RenderingControl volume service")
        val body = """
            <u:GetVolume xmlns:u="${endpoints.renderingServiceType}">
              <InstanceID>0</InstanceID>
              <Channel>Master</Channel>
            </u:GetVolume>
        """.trimIndent()
        val xml = sendSoapAction(renderingUrl, endpoints.renderingServiceType, "GetVolume", body)
        val raw = extractXmlTag(xml, "CurrentVolume")?.toIntOrNull()
            ?: error("Invalid volume response from ${device.name}")
        (raw / 100f).coerceIn(0f, 1f)
    }

    suspend fun setMute(device: CastDevice, muted: Boolean): Result<Unit> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP endpoints")
        val renderingUrl = endpoints.renderingControlUrl
            ?: error("${device.name} does not expose RenderingControl mute service")
        val desiredMute = if (muted) "1" else "0"
        val body = """
            <u:SetMute xmlns:u="${endpoints.renderingServiceType}">
              <InstanceID>0</InstanceID>
              <Channel>Master</Channel>
              <DesiredMute>$desiredMute</DesiredMute>
            </u:SetMute>
        """.trimIndent()
        sendSoapAction(renderingUrl, endpoints.renderingServiceType, "SetMute", body)
    }

    suspend fun getMute(device: CastDevice): Result<Boolean> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP endpoints")
        val renderingUrl = endpoints.renderingControlUrl
            ?: error("${device.name} does not expose RenderingControl mute service")
        val body = """
            <u:GetMute xmlns:u="${endpoints.renderingServiceType}">
              <InstanceID>0</InstanceID>
              <Channel>Master</Channel>
            </u:GetMute>
        """.trimIndent()
        val xml = sendSoapAction(renderingUrl, endpoints.renderingServiceType, "GetMute", body)
        val raw = extractXmlTag(xml, "CurrentMute").orEmpty().trim()
        raw == "1" || raw.equals("true", ignoreCase = true)
    }

    suspend fun getPositionInfo(device: CastDevice): Result<DlnaPositionInfo> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP AVTransport endpoint")
        val body = """
            <u:GetPositionInfo xmlns:u="${endpoints.avTransportServiceType}">
              <InstanceID>0</InstanceID>
            </u:GetPositionInfo>
        """.trimIndent()
        val xml = sendSoapAction(
            endpoints.avTransportControlUrl,
            endpoints.avTransportServiceType,
            "GetPositionInfo",
            body,
        )
        val relTime = extractXmlTag(xml, "RelTime") ?: "00:00:00"
        val duration = extractXmlTag(xml, "TrackDuration") ?: "00:00:00"
        DlnaPositionInfo(
            positionMs = parseUpnpTime(relTime),
            durationMs = parseUpnpTime(duration),
        )
    }

    suspend fun getTransportState(device: CastDevice): Result<DlnaTransportState> = runCatching {
        val endpoints = device.dlnaEndpoints
            ?: error("Missing UPnP AVTransport endpoint")
        val body = """
            <u:GetTransportInfo xmlns:u="${endpoints.avTransportServiceType}">
              <InstanceID>0</InstanceID>
            </u:GetTransportInfo>
        """.trimIndent()
        val xml = sendSoapAction(
            endpoints.avTransportControlUrl,
            endpoints.avTransportServiceType,
            "GetTransportInfo",
            body,
        )
        val state = extractXmlTag(xml, "CurrentTransportState").orEmpty().uppercase(Locale.US)
        val mappedStatus = mapTransportState(state)
        DlnaTransportState(
            status = mappedStatus,
            isPlaying = mappedStatus == PlaybackStatus.PLAYING,
            isBuffering = mappedStatus == PlaybackStatus.BUFFERING,
            rawState = state,
        )
    }

    private suspend fun sendSoapAction(
        controlUrl: String,
        serviceType: String,
        action: String,
        bodyXml: String,
    ): String = withContext(Dispatchers.IO) {
        val envelope = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                $bodyXml
              </s:Body>
            </s:Envelope>
        """.trimIndent()

        val request = Request.Builder()
            .url(controlUrl)
            .addHeader("SOAPACTION", "\"$serviceType#$action\"")
            .addHeader("Content-Type", "text/xml; charset=\"utf-8\"")
            .post(envelope.toRequestBody(xmlMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val responseText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val fault = extractXmlTag(responseText, "errorDescription")
                    ?.takeIf { it.isNotBlank() }
                    ?: extractXmlTag(responseText, "faultstring")?.takeIf { it.isNotBlank() }
                throw IllegalStateException(
                    fault ?: "UPnP $action failed (HTTP ${response.code})"
                )
            }
            responseText
        }
    }

    private fun extractXmlTag(xml: String, targetTag: String): String? {
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))
            var inside = false
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        if (parser.name.substringAfter(':').equals(targetTag, ignoreCase = true)) {
                            inside = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inside) return parser.text?.trim()
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.substringAfter(':').equals(targetTag, ignoreCase = true)) {
                            inside = false
                        }
                    }
                }
                event = parser.next()
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        internal fun escapeXml(input: String): String {
            return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;")
        }

        internal fun formatUpnpTime(ms: Long): String {
            val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        }

        internal fun parseUpnpTime(raw: String): Long {
            if (raw.isBlank() || raw.equals("NOT_IMPLEMENTED", ignoreCase = true)) return 0L
            val parts = raw.substringBefore('.').split(":")
            if (parts.size != 3) return 0L
            val h = parts[0].toLongOrNull() ?: return 0L
            val m = parts[1].toLongOrNull() ?: return 0L
            val s = parts[2].toLongOrNull() ?: return 0L
            return ((h * 3600L) + (m * 60L) + s) * 1000L
        }

        internal fun mapTransportState(rawState: String): PlaybackStatus {
            return when (rawState.trim().uppercase(Locale.US)) {
                "PLAYING" -> PlaybackStatus.PLAYING
                "PAUSED_PLAYBACK" -> PlaybackStatus.PAUSED
                "TRANSITIONING" -> PlaybackStatus.BUFFERING
                "STOPPED" -> PlaybackStatus.STOPPED
                "NO_MEDIA_PRESENT" -> PlaybackStatus.IDLE
                else -> PlaybackStatus.IDLE
            }
        }

        internal fun resolveMimeType(url: String, explicitMime: String?): String {
            if (!explicitMime.isNullOrBlank()) return explicitMime
            val lower = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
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
    }
}
