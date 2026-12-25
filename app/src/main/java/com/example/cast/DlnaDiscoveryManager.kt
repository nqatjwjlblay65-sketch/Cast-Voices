package com.example.cast

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import android.util.Xml
import com.example.model.CastDevice
import com.example.model.CastProtocol
import com.example.model.DlnaServiceEndpoints
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DlnaDiscoveryManager(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build(),
) {
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val _devices = MutableStateFlow<List<CastDevice>>(emptyList())
    val devices: StateFlow<List<CastDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val discoveredMap = ConcurrentHashMap<String, CastDevice>()
    private val inspectedLocations = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var activeSocket: DatagramSocket? = null

    suspend fun scan(timeoutMs: Long = 8_000L) = withContext(Dispatchers.IO) {
        if (_isScanning.value) return@withContext
        _isScanning.value = true
        _lastError.value = null
        discoveredMap.clear()
        inspectedLocations.clear()
        _devices.value = emptyList()

        val multicastLock = try {
            wifiManager?.createMulticastLock("CastVoicesSsdpLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire MulticastLock", e)
            null
        }

        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                soTimeout = 750
                reuseAddress = true
                broadcast = true
            }
            activeSocket = socket

            val ssdpGroup = InetAddress.getByName(SSDP_ADDRESS)
            val targets = listOf(
                MEDIA_RENDERER_ST,
                MEDIA_RENDERER_V2_ST,
                AV_TRANSPORT_ST,
            )

            // Send initial SSDP M-SEARCH burst
            targets.forEach { target ->
                val payload = buildMSearchMessage(target).toByteArray(Charsets.UTF_8)
                val packet = DatagramPacket(payload, payload.size, ssdpGroup, SSDP_PORT)
                try {
                    socket.send(packet)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed sending SSDP M-SEARCH for $target", e)
                    _lastError.value = e.localizedMessage
                }
            }

            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(4096)
            var sentFollowUp = false

            while (currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
                if (!sentFollowUp && deadline - System.currentTimeMillis() < timeoutMs / 2) {
                    sentFollowUp = true
                    targets.forEach { target ->
                        val payload = buildMSearchMessage(target).toByteArray(Charsets.UTF_8)
                        val packet = DatagramPacket(payload, payload.size, ssdpGroup, SSDP_PORT)
                        try {
                            socket.send(packet)
                        } catch (_: Exception) {
                        }
                    }
                }

                val receivePacket = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(receivePacket)
                    val responseText = String(
                        receivePacket.data,
                        receivePacket.offset,
                        receivePacket.length,
                        Charsets.UTF_8,
                    )
                    val location = extractHeader(responseText, "LOCATION")
                    if (!location.isNullOrBlank() && inspectedLocations.add(location)) {
                        val device = fetchAndParseDevice(location)
                        if (device != null) {
                            discoveredMap[device.id] = device
                            _devices.value = discoveredMap.values.sortedBy { it.name.lowercase() }
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    // Normal receive loop poll
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (currentCoroutineContext().isActive) {
                        Log.w(TAG, "SSDP receive error", e)
                    }
                    break
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "DLNA SSDP scan failed", e)
            _lastError.value = e.localizedMessage
        } finally {
            activeSocket = null
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            try {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                }
            } catch (_: Exception) {
            }
            _isScanning.value = false
        }
    }

    fun stopScan() {
        try {
            activeSocket?.close()
        } catch (_: Exception) {
        }
        activeSocket = null
        _isScanning.value = false
    }

    fun clearError() {
        _lastError.value = null
    }

    private fun buildMSearchMessage(searchTarget: String): String {
        return "M-SEARCH * HTTP/1.1\r\n" +
            "HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n" +
            "MAN: \"ssdp:discover\"\r\n" +
            "MX: 2\r\n" +
            "ST: $searchTarget\r\n" +
            "USER-AGENT: Android/9+ UPnP/1.1 CastVoices/1.0\r\n\r\n"
    }

    private fun extractHeader(response: String, headerName: String): String? {
        val target = "$headerName:"
        response.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith(target, ignoreCase = true)) {
                return trimmed.substring(target.length).trim()
            }
        }
        return null
    }

    private fun fetchAndParseDevice(locationUrl: String): CastDevice? {
        if (!locationUrl.startsWith("http://", ignoreCase = true) &&
            !locationUrl.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        return try {
            val request = Request.Builder().url(locationUrl).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val xml = response.body?.string() ?: return null
                parseDeviceXml(locationUrl, xml)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Skipping non-renderer description at $locationUrl: ${e.message}")
            null
        }
    }

    private fun parseDeviceXml(locationUrl: String, xml: String): CastDevice? {
        var friendlyName: String? = null
        var manufacturer: String? = null
        var modelName: String? = null
        var udn: String? = null
        var urlBase: String? = null

        var inService = false
        var currentServiceType: String? = null
        var currentControlUrl: String? = null

        var avTransportUrl: String? = null
        var avTransportType: String? = null
        var renderingUrl: String? = null
        var renderingType: String? = null

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var currentTag: String? = null
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tagName = parser.name.substringAfter(':')
                    currentTag = tagName
                    if (tagName.equals("service", ignoreCase = true)) {
                        inService = true
                        currentServiceType = null
                        currentControlUrl = null
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text?.trim().orEmpty()
                    if (text.isNotEmpty() && currentTag != null) {
                        if (inService) {
                            when (currentTag.lowercase()) {
                                "servicetype" -> currentServiceType = text
                                "controlurl" -> currentControlUrl = text
                            }
                        } else {
                            when (currentTag.lowercase()) {
                                "urlbase" -> if (urlBase == null) urlBase = text
                                "friendlyname" -> if (friendlyName == null) friendlyName = text
                                "manufacturer" -> if (manufacturer == null) manufacturer = text
                                "modelname" -> if (modelName == null) modelName = text
                                "udn" -> if (udn == null) udn = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tagName = parser.name.substringAfter(':')
                    if (tagName.equals("service", ignoreCase = true)) {
                        val sType = currentServiceType.orEmpty()
                        val cUrl = currentControlUrl.orEmpty()
                        if (sType.contains("AVTransport", ignoreCase = true) && cUrl.isNotBlank()) {
                            avTransportType = sType
                            avTransportUrl = resolveControlUrl(locationUrl, urlBase, cUrl)
                        } else if (sType.contains("RenderingControl", ignoreCase = true) && cUrl.isNotBlank()) {
                            renderingType = sType
                            renderingUrl = resolveControlUrl(locationUrl, urlBase, cUrl)
                        }
                        inService = false
                    }
                    currentTag = null
                }
            }
            eventType = parser.next()
        }

        val resolvedAvTransport = avTransportUrl ?: return null
        val host = try {
            URI(locationUrl).host
        } catch (_: Exception) {
            null
        }
        val subtitleParts = listOfNotNull(
            manufacturer?.takeIf { it.isNotBlank() },
            modelName?.takeIf { it.isNotBlank() },
        )
        val subtitle = if (subtitleParts.isNotEmpty()) {
            subtitleParts.joinToString(" · ")
        } else {
            host ?: "DLNA MediaRenderer"
        }

        return CastDevice(
            id = udn?.takeIf { it.isNotBlank() } ?: locationUrl,
            name = friendlyName?.takeIf { it.isNotBlank() } ?: host ?: "DLNA TV",
            protocol = CastProtocol.DLNA,
            subtitle = subtitle,
            hostAddress = host,
            dlnaEndpoints = DlnaServiceEndpoints(
                avTransportControlUrl = resolvedAvTransport,
                renderingControlUrl = renderingUrl,
                avTransportServiceType = avTransportType ?: AV_TRANSPORT_ST,
                renderingServiceType = renderingType ?: "urn:schemas-upnp-org:service:RenderingControl:1",
            ),
        )
    }

    private fun resolveControlUrl(locationUrl: String, urlBase: String?, controlUrl: String): String {
        if (controlUrl.startsWith("http://", ignoreCase = true) ||
            controlUrl.startsWith("https://", ignoreCase = true)
        ) {
            return controlUrl
        }
        return try {
            val base = URI(urlBase?.takeIf { it.isNotBlank() } ?: locationUrl)
            base.resolve(controlUrl).toString()
        } catch (_: Exception) {
            controlUrl
        }
    }

    companion object {
        private const val TAG = "DlnaDiscoveryManager"
        private const val SSDP_ADDRESS = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private const val MEDIA_RENDERER_ST = "urn:schemas-upnp-org:device:MediaRenderer:1"
        private const val MEDIA_RENDERER_V2_ST = "urn:schemas-upnp-org:device:MediaRenderer:2"
        private const val AV_TRANSPORT_ST = "urn:schemas-upnp-org:service:AVTransport:1"
    }
}
