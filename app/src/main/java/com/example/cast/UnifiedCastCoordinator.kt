package com.example.cast

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.model.CastDevice
import com.example.model.CastFilter
import com.example.model.CastProtocol
import com.example.model.MediaTrackOption
import com.example.model.PlaybackStatus
import com.example.model.StreamSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.Inet4Address

data class CastUiState(
    val isWifiConnected: Boolean = false,
    val localIpAddress: String? = null,
    val isChromecastSdkReady: Boolean = false,
    val isScanning: Boolean = false,
    val isDlnaScanning: Boolean = false,
    val filter: CastFilter = CastFilter.ALL,
    val allDevices: List<CastDevice> = emptyList(),
    val connectedDevice: CastDevice? = null,
    val isConnecting: Boolean = false,
    val remoteStatus: PlaybackStatus = PlaybackStatus.IDLE,
    val isRemotePlaying: Boolean = false,
    val isRemoteBuffering: Boolean = false,
    val remotePositionMs: Long = 0L,
    val remoteDurationMs: Long = 0L,
    val remoteVolume: Float = 1.0f,
    val isRemoteMuted: Boolean = false,
    val supportsVolumeControl: Boolean = true,
    val supportsSubtitleSelection: Boolean = false,
    val supportsAudioTrackSelection: Boolean = false,
    val subtitleTracks: List<MediaTrackOption> = emptyList(),
    val audioTracks: List<MediaTrackOption> = emptyList(),
    val activeCastMedia: StreamSource? = null,
    val errorMessage: String? = null,
    val statusNotice: String? = null,
) {
    val visibleDevices: List<CastDevice>
        get() = when (filter) {
            CastFilter.ALL -> allDevices
            CastFilter.CHROMECAST -> allDevices.filter { it.protocol == CastProtocol.CHROMECAST }
            CastFilter.DLNA -> allDevices.filter { it.protocol == CastProtocol.DLNA }
        }
}

private data class DlnaSessionState(
    val connectedDevice: CastDevice? = null,
    val isConnecting: Boolean = false,
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val activeMedia: StreamSource? = null,
)

private data class NetworkInfoState(
    val isWifiConnected: Boolean = false,
    val localIp: String? = null,
)

private data class CoordinatorMetaState(
    val filter: CastFilter = CastFilter.ALL,
    val errorMessage: String? = null,
    val statusNotice: String? = null,
    val dlnaLastError: String? = null,
)

class UnifiedCastCoordinator(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    val chromecastManager = ChromecastManager(appContext, scope)
    private val dlnaDiscoveryManager = DlnaDiscoveryManager(appContext)
    private val dlnaController = DlnaController()

    private var dlnaScanJob: Job? = null
    private var dlnaPollJob: Job? = null

    private val _selectedFilter = MutableStateFlow(CastFilter.ALL)
    private val _networkInfo = MutableStateFlow(NetworkInfoState())
    private val _dlnaSession = MutableStateFlow(DlnaSessionState())
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _statusNotice = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(CastUiState())
    val uiState: StateFlow<CastUiState> = _uiState.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refreshNetworkStatus()
        override fun onLost(network: Network) = refreshNetworkStatus()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refreshNetworkStatus()
    }

    init {
        chromecastManager.initialize()
        refreshNetworkStatus()
        try {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            connectivityManager?.registerNetworkCallback(request, networkCallback)
        } catch (_: Exception) {
        }

        val metaFlow = combine(
            _selectedFilter,
            _errorMessage,
            _statusNotice,
            dlnaDiscoveryManager.lastError,
        ) { filter, err, notice, dlnaErr ->
            CoordinatorMetaState(
                filter = filter,
                errorMessage = err,
                statusNotice = notice,
                dlnaLastError = dlnaErr,
            )
        }

        val discoveryFlow = combine(
            dlnaDiscoveryManager.devices,
            dlnaDiscoveryManager.isScanning,
        ) { devices, scanning ->
            devices to scanning
        }

        scope.launch {
            combine(
                chromecastManager.state,
                _dlnaSession,
                discoveryFlow,
                _networkInfo,
                metaFlow,
            ) { cc, dlna, (dlnaDevices, dlnaScanning), net, meta ->
                val isCcConnected = cc.connectedDeviceId != null
                val activeDevice = when {
                    isCcConnected -> CastDevice(
                        id = cc.connectedDeviceId!!,
                        name = cc.connectedDeviceName ?: "Chromecast",
                        protocol = CastProtocol.CHROMECAST,
                        subtitle = "Google Cast",
                        routeId = cc.connectedDeviceId,
                    )
                    dlna.connectedDevice != null -> dlna.connectedDevice
                    else -> null
                }
                val mergedDevices = (cc.devices + dlnaDevices).distinctBy { "${it.protocol}:${it.id}" }

                val hasDlnaRendering = dlna.connectedDevice?.dlnaEndpoints?.renderingControlUrl != null
                CastUiState(
                    isWifiConnected = net.isWifiConnected,
                    localIpAddress = net.localIp,
                    isChromecastSdkReady = cc.isAvailable && cc.isInitialized,
                    isScanning = dlnaScanning,
                    isDlnaScanning = dlnaScanning,
                    filter = meta.filter,
                    allDevices = mergedDevices,
                    connectedDevice = activeDevice,
                    isConnecting = cc.isConnecting || dlna.isConnecting,
                    remoteStatus = if (isCcConnected) cc.status else dlna.status,
                    isRemotePlaying = if (isCcConnected) cc.isPlaying else dlna.isPlaying,
                    isRemoteBuffering = if (isCcConnected) cc.isBuffering else dlna.isBuffering,
                    remotePositionMs = if (isCcConnected) cc.positionMs else dlna.positionMs,
                    remoteDurationMs = if (isCcConnected) cc.durationMs else dlna.durationMs,
                    remoteVolume = if (isCcConnected) cc.volume else dlna.volume,
                    isRemoteMuted = if (isCcConnected) cc.isMuted else dlna.isMuted,
                    supportsVolumeControl = when {
                        isCcConnected -> true
                        dlna.connectedDevice != null -> hasDlnaRendering
                        else -> true
                    },
                    supportsSubtitleSelection = isCcConnected,
                    supportsAudioTrackSelection = isCcConnected,
                    subtitleTracks = if (isCcConnected) cc.subtitleTracks else emptyList(),
                    audioTracks = if (isCcConnected) cc.audioTracks else emptyList(),
                    activeCastMedia = if (isCcConnected) cc.activeMedia else dlna.activeMedia,
                    errorMessage = meta.errorMessage ?: cc.errorMessage ?: meta.dlnaLastError,
                    statusNotice = meta.statusNotice,
                )
            }.collect { merged ->
                _uiState.value = merged
            }
        }
    }

    fun resumeExistingSession() {
        refreshNetworkStatus()
        chromecastManager.initialize()
        val dlnaDevice = _dlnaSession.value.connectedDevice
        if (dlnaDevice != null && dlnaPollJob?.isActive != true) {
            CastKeepAliveService.start(appContext)
            startDlnaPolling(dlnaDevice)
        }
    }

    fun setFilter(filter: CastFilter) {
        _selectedFilter.value = filter
    }

    fun startScan() {
        refreshNetworkStatus()
        _errorMessage.value = null
        dlnaDiscoveryManager.clearError()
        chromecastManager.clearError()
        chromecastManager.startDiscovery()
        dlnaScanJob?.cancel()
        dlnaScanJob = scope.launch {
            try {
                dlnaDiscoveryManager.scan(timeoutMs = 8_000L)
            } finally {
                chromecastManager.stopDiscovery()
            }
        }
    }

    fun stopScan() {
        dlnaScanJob?.cancel()
        dlnaScanJob = null
        dlnaDiscoveryManager.stopScan()
        chromecastManager.stopDiscovery()
    }

    fun connect(device: CastDevice, mediaToLoad: StreamSource?) {
        _errorMessage.value = null
        when (device.protocol) {
            CastProtocol.CHROMECAST -> {
                if (_dlnaSession.value.connectedDevice != null) disconnect()
                chromecastManager.connect(device, mediaToLoad)
            }
            CastProtocol.DLNA -> {
                if (chromecastManager.state.value.connectedDeviceId != null) {
                    chromecastManager.disconnect()
                }
                scope.launch {
                    _dlnaSession.update {
                        it.copy(
                            connectedDevice = device,
                            isConnecting = true,
                            status = if (mediaToLoad != null) PlaybackStatus.LOADING else PlaybackStatus.IDLE,
                            isBuffering = mediaToLoad != null,
                            activeMedia = mediaToLoad,
                            positionMs = 0L,
                            durationMs = 0L,
                        )
                    }
                    CastKeepAliveService.start(appContext)
                    if (mediaToLoad != null) {
                        val result = dlnaController.loadAndPlay(device, mediaToLoad)
                        result.onSuccess {
                            _dlnaSession.update {
                                it.copy(
                                    isConnecting = false,
                                    isBuffering = false,
                                    isPlaying = true,
                                    status = PlaybackStatus.PLAYING,
                                )
                            }
                            _statusNotice.value = device.name
                            startDlnaPolling(device)
                        }.onFailure { err ->
                            _errorMessage.value = err.localizedMessage ?: "DLNA playback failed"
                            _dlnaSession.value = DlnaSessionState()
                            CastKeepAliveService.stop(appContext)
                        }
                    } else {
                        _dlnaSession.update { it.copy(isConnecting = false) }
                        _statusNotice.value = device.name
                        startDlnaPolling(device)
                    }
                }
            }
        }
    }

    fun castMedia(source: StreamSource, startPositionMs: Long = 0L) {
        val ccConnected = chromecastManager.state.value.connectedDeviceId != null
        val dlnaDevice = _dlnaSession.value.connectedDevice
        when {
            ccConnected -> {
                chromecastManager.loadMedia(source, startPositionMs)
                _statusNotice.value = chromecastManager.state.value.connectedDeviceName
            }
            dlnaDevice != null -> {
                CastKeepAliveService.start(appContext)
                scope.launch {
                    _dlnaSession.update {
                        it.copy(
                            isBuffering = true,
                            status = PlaybackStatus.LOADING,
                            activeMedia = source,
                            positionMs = 0L,
                            durationMs = 0L,
                        )
                    }
                    val result = dlnaController.loadAndPlay(dlnaDevice, source)
                    result.onSuccess {
                        _dlnaSession.update {
                            it.copy(
                                isBuffering = false,
                                isPlaying = true,
                                status = PlaybackStatus.PLAYING,
                            )
                        }
                        if (startPositionMs > 2_000L) {
                            dlnaController.seek(dlnaDevice, startPositionMs)
                        }
                        _statusNotice.value = dlnaDevice.name
                        startDlnaPolling(dlnaDevice)
                    }.onFailure { err ->
                        _dlnaSession.update { it.copy(isBuffering = false, status = PlaybackStatus.IDLE) }
                        _errorMessage.value = err.localizedMessage ?: "DLNA load failed"
                    }
                }
            }
        }
    }

    fun disconnect() {
        dlnaPollJob?.cancel()
        dlnaPollJob = null
        val dlnaDevice = _dlnaSession.value.connectedDevice
        if (dlnaDevice != null) {
            scope.launch { dlnaController.stop(dlnaDevice) }
            _dlnaSession.value = DlnaSessionState()
            CastKeepAliveService.stop(appContext)
        }
        if (chromecastManager.state.value.connectedDeviceId != null) {
            chromecastManager.disconnect()
        }
    }

    fun togglePlayPause() {
        if (chromecastManager.state.value.connectedDeviceId != null) {
            chromecastManager.togglePlayPause()
            return
        }
        val current = _dlnaSession.value
        val dlnaDevice = current.connectedDevice ?: return
        scope.launch {
            val result = if (current.isPlaying) {
                dlnaController.pause(dlnaDevice)
            } else {
                dlnaController.play(dlnaDevice)
            }
            result.onSuccess {
                val nowPlaying = !current.isPlaying
                _dlnaSession.update {
                    it.copy(
                        isPlaying = nowPlaying,
                        status = if (nowPlaying) PlaybackStatus.PLAYING else PlaybackStatus.PAUSED,
                    )
                }
            }.onFailure {
                _errorMessage.value = it.localizedMessage
            }
        }
    }

    fun seekForward(deltaMs: Long = 10_000L) {
        if (chromecastManager.state.value.connectedDeviceId != null) {
            chromecastManager.seekForward(deltaMs)
            return
        }
        val current = _dlnaSession.value
        val target = current.positionMs + deltaMs
        val clamped = if (current.durationMs > 0L) target.coerceAtMost(current.durationMs) else target
        seekTo(clamped)
    }

    fun seekBackward(deltaMs: Long = 10_000L) {
        if (chromecastManager.state.value.connectedDeviceId != null) {
            chromecastManager.seekBackward(deltaMs)
            return
        }
        seekTo((_dlnaSession.value.positionMs - deltaMs).coerceAtLeast(0L))
    }

    fun seekTo(positionMs: Long) {
        if (chromecastManager.state.value.connectedDeviceId != null) {
            chromecastManager.seekTo(positionMs)
            return
        }
        val dlnaDevice = _dlnaSession.value.connectedDevice ?: return
        val safePos = positionMs.coerceAtLeast(0L)
        scope.launch {
            dlnaController.seek(dlnaDevice, safePos)
                .onSuccess { _dlnaSession.update { it.copy(positionMs = safePos) } }
                .onFailure { _errorMessage.value = it.localizedMessage }
        }
    }

    fun stopRemotePlayback() {
        if (chromecastManager.state.value.connectedDeviceId != null) {
            chromecastManager.stopMedia()
            return
        }
        val dlnaDevice = _dlnaSession.value.connectedDevice ?: return
        scope.launch {
            dlnaController.stop(dlnaDevice)
                .onSuccess {
                    _dlnaSession.update {
                        it.copy(
                            isPlaying = false,
                            status = PlaybackStatus.STOPPED,
                            positionMs = 0L,
                        )
                    }
                }
                .onFailure { _errorMessage.value = it.localizedMessage }
        }
    }

    fun setVolume(volume01: Float) {
        val clamped = volume01.coerceIn(0f, 1f)
        if (chromecastManager.state.value.connectedDeviceId != null) {
            chromecastManager.setVolume(clamped)
            return
        }
        val dlnaDevice = _dlnaSession.value.connectedDevice ?: return
        _dlnaSession.update { it.copy(volume = clamped) }
        scope.launch {
            dlnaController.setVolume(dlnaDevice, clamped)
                .onFailure { _errorMessage.value = it.localizedMessage }
        }
    }

    fun toggleMute() {
        if (chromecastManager.state.value.connectedDeviceId != null) {
            chromecastManager.setMute(!chromecastManager.state.value.isMuted)
            return
        }
        val current = _dlnaSession.value
        val dlnaDevice = current.connectedDevice ?: return
        val targetMuted = !current.isMuted
        _dlnaSession.update { it.copy(isMuted = targetMuted) }
        scope.launch {
            dlnaController.setMute(dlnaDevice, targetMuted)
                .onFailure { err ->
                    _dlnaSession.update { it.copy(isMuted = current.isMuted) }
                    _errorMessage.value = err.localizedMessage
                }
        }
    }

    fun selectSubtitleTrack(track: MediaTrackOption?) {
        if (chromecastManager.state.value.connectedDeviceId != null) {
            chromecastManager.selectSubtitleTrack(track?.castTrackId)
        }
    }

    fun selectAudioTrack(track: MediaTrackOption) {
        if (chromecastManager.state.value.connectedDeviceId != null) {
            track.castTrackId?.let { chromecastManager.selectAudioTrack(it) }
        }
    }

    fun clearError() {
        _errorMessage.value = null
        chromecastManager.clearError()
        dlnaDiscoveryManager.clearError()
    }

    fun clearNotice() {
        _statusNotice.value = null
    }

    private fun startDlnaPolling(device: CastDevice) {
        dlnaPollJob?.cancel()
        dlnaPollJob = scope.launch {
            var tick = 0
            while (isActive && _dlnaSession.value.connectedDevice?.id == device.id) {
                dlnaController.getTransportState(device).onSuccess { st ->
                    _dlnaSession.update {
                        it.copy(
                            status = st.status,
                            isPlaying = st.isPlaying,
                            isBuffering = st.isBuffering,
                        )
                    }
                }
                dlnaController.getPositionInfo(device).onSuccess { pos ->
                    _dlnaSession.update {
                        it.copy(
                            positionMs = pos.positionMs,
                            durationMs = pos.durationMs,
                        )
                    }
                }
                // Sync TV volume & mute periodically when TV exposes RenderingControl
                if (tick % 3 == 0 && device.dlnaEndpoints?.renderingControlUrl != null) {
                    dlnaController.getVolume(device).onSuccess { vol ->
                        _dlnaSession.update { it.copy(volume = vol) }
                    }
                    dlnaController.getMute(device).onSuccess { muted ->
                        _dlnaSession.update { it.copy(isMuted = muted) }
                    }
                }
                tick++
                delay(1500L)
            }
        }
    }

    private fun refreshNetworkStatus() {
        val cm = connectivityManager ?: return
        val activeNetwork = cm.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }
        val ipv4 = linkProps?.linkAddresses
            ?.map { it.address }
            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
        _networkInfo.value = NetworkInfoState(
            isWifiConnected = onWifi,
            localIp = ipv4,
        )
    }
}
