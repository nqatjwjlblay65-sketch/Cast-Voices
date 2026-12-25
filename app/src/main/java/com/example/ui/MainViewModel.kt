package com.example.ui

import android.app.Application
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cast.CastSessionHolder
import com.example.cast.CastUiState
import com.example.cast.UnifiedCastCoordinator
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.model.AppDestination
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.CastDevice
import com.example.model.CastFilter
import com.example.model.MediaTrackOption
import com.example.model.PlaybackSnapshot
import com.example.model.SearchEngine
import com.example.model.StreamSource
import com.example.playback.MediaPlaybackController
import com.example.ui.components.isLikelyAudioUrl
import com.example.ui.components.isLikelyMediaStreamUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLEncoder

data class BrowserUiState(
    val addressBarText: String = "",
    val activePageUrl: String? = null,
    val activePageTitle: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val desktopMode: Boolean = false,
    val detectedStreams: List<StreamSource> = emptyList(),
    val hasBlobOnlyVideo: Boolean = false,
    val pageError: String? = null,
    val clearCacheSignal: Int = 0,
    val reloadSignal: Int = 0,
    val stopLoadSignal: Int = 0,
    val backSignal: Int = 0,
    val forwardSignal: Int = 0,
    val loadRequestId: Long = 0L,
    val pendingLoadUrl: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesRepo = UserPreferencesRepository(application)
    val playbackController = MediaPlaybackController(application, viewModelScope)
    val castCoordinator: UnifiedCastCoordinator = CastSessionHolder.get(application)

    val preferences: StateFlow<UserPreferences> = preferencesRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = UserPreferences(),
    )

    val playbackState: StateFlow<PlaybackSnapshot> = playbackController.snapshot
    val castState: StateFlow<CastUiState> = castCoordinator.uiState

    private val _selectedDestination = MutableStateFlow(AppDestination.BROWSER)
    val selectedDestination: StateFlow<AppDestination> = _selectedDestination.asStateFlow()

    private val _browserState = MutableStateFlow(BrowserUiState())
    val browserState: StateFlow<BrowserUiState> = _browserState.asStateFlow()

    private val _showSettingsSheet = MutableStateFlow(false)
    val showSettingsSheet: StateFlow<Boolean> = _showSettingsSheet.asStateFlow()

    private val _showDirectUrlDialog = MutableStateFlow(false)
    val showDirectUrlDialog: StateFlow<Boolean> = _showDirectUrlDialog.asStateFlow()

    private val _directUrlInitialCast = MutableStateFlow(false)
    val directUrlInitialCast: StateFlow<Boolean> = _directUrlInitialCast.asStateFlow()

    private var desktopModeInitialized = false
    private var isAddressBarFocused = false

    init {
        playbackController.connect()
        castCoordinator.resumeExistingSession()
        viewModelScope.launch {
            preferences.collect { prefs ->
                if (!desktopModeInitialized) {
                    desktopModeInitialized = true
                    _browserState.update { it.copy(desktopMode = prefs.desktopUserAgentDefault) }
                }
            }
        }
    }

    fun selectDestination(destination: AppDestination) {
        _selectedDestination.value = destination
    }

    fun openSettings() {
        _showSettingsSheet.value = true
    }

    fun closeSettings() {
        _showSettingsSheet.value = false
    }

    fun openDirectUrlDialog(castImmediately: Boolean = false) {
        _directUrlInitialCast.value = castImmediately
        _showDirectUrlDialog.value = true
    }

    fun closeDirectUrlDialog() {
        _showDirectUrlDialog.value = false
    }

    fun clearDetectedStreams() {
        _browserState.update {
            it.copy(
                detectedStreams = emptyList(),
                hasBlobOnlyVideo = false,
            )
        }
    }

    // Preferences
    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepo.setLanguage(language) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferencesRepo.setThemeMode(mode) }
    }

    fun setSearchEngine(engine: SearchEngine) {
        viewModelScope.launch { preferencesRepo.setSearchEngine(engine) }
    }

    fun setDesktopUserAgentDefault(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setDesktopUserAgentDefault(enabled) }
        _browserState.update { it.copy(desktopMode = enabled) }
    }

    fun clearBrowserHistoryAndCache() {
        viewModelScope.launch { preferencesRepo.clearHistory() }
        _browserState.update {
            it.copy(
                clearCacheSignal = it.clearCacheSignal + 1,
                detectedStreams = emptyList(),
                hasBlobOnlyVideo = false,
            )
        }
    }

    // Browser actions
    fun updateAddressBarText(text: String) {
        _browserState.update { it.copy(addressBarText = text) }
    }

    fun onAddressFocusChanged(focused: Boolean) {
        isAddressBarFocused = focused
    }

    fun submitAddressOrSearch(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return

        if (isLikelyMediaStreamUrl(trimmed) && (trimmed.startsWith("http://") || trimmed.startsWith("https://"))) {
            val stream = StreamSource(
                url = trimmed,
                title = trimmed.substringAfterLast('/').substringBefore('?').ifBlank { trimmed },
                isAudioOnly = isLikelyAudioUrl(trimmed),
            )
            playStream(stream)
            return
        }

        val resolvedUrl = resolveUrlOrSearch(trimmed, preferences.value.searchEngine)
        loadBrowserUrl(resolvedUrl)
    }

    fun loadBrowserUrl(url: String) {
        _browserState.update {
            it.copy(
                addressBarText = url,
                activePageUrl = url,
                pendingLoadUrl = url,
                loadRequestId = it.loadRequestId + 1L,
                detectedStreams = emptyList(),
                hasBlobOnlyVideo = false,
                pageError = null,
            )
        }
    }

    fun consumePendingLoad() {
        _browserState.update { it.copy(pendingLoadUrl = null) }
    }

    fun goHome() {
        _browserState.update {
            it.copy(
                activePageUrl = null,
                activePageTitle = "",
                addressBarText = "",
                isLoading = false,
                progress = 0,
                canGoBack = false,
                canGoForward = false,
                detectedStreams = emptyList(),
                hasBlobOnlyVideo = false,
                pageError = null,
            )
        }
    }

    fun requestBrowserBack() {
        _browserState.update { it.copy(backSignal = it.backSignal + 1) }
    }

    fun requestBrowserForward() {
        _browserState.update { it.copy(forwardSignal = it.forwardSignal + 1) }
    }

    fun requestBrowserReload() {
        _browserState.update { it.copy(reloadSignal = it.reloadSignal + 1, pageError = null) }
    }

    fun requestBrowserStop() {
        _browserState.update { it.copy(stopLoadSignal = it.stopLoadSignal + 1, isLoading = false) }
    }

    fun toggleDesktopMode() {
        _browserState.update {
            it.copy(
                desktopMode = !it.desktopMode,
                reloadSignal = it.reloadSignal + 1,
            )
        }
    }

    fun onPageStarted(url: String) {
        _browserState.update { prev ->
            val previousBase = prev.activePageUrl?.substringBefore('#')
            val nextBase = url.substringBefore('#')
            val navigatedToNewPage = previousBase != null && !previousBase.equals(nextBase, ignoreCase = true)
            prev.copy(
                activePageUrl = url,
                addressBarText = if (isAddressBarFocused) prev.addressBarText else url,
                isLoading = true,
                pageError = null,
                detectedStreams = if (navigatedToNewPage) emptyList() else prev.detectedStreams,
                hasBlobOnlyVideo = if (navigatedToNewPage) false else prev.hasBlobOnlyVideo,
            )
        }
    }

    fun onPageFinished(url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) {
        _browserState.update { prev ->
            prev.copy(
                activePageUrl = url,
                activePageTitle = title,
                addressBarText = if (isAddressBarFocused) prev.addressBarText else url,
                isLoading = false,
                progress = 100,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
            )
        }
        viewModelScope.launch {
            preferencesRepo.recordVisitedPage(url, title)
        }
    }

    fun onPageProgressChanged(progress: Int) {
        _browserState.update {
            it.copy(
                progress = progress,
                isLoading = progress in 1..99,
            )
        }
    }

    fun onNavHistoryChanged(canGoBack: Boolean, canGoForward: Boolean) {
        _browserState.update {
            it.copy(canGoBack = canGoBack, canGoForward = canGoForward)
        }
    }

    fun onPageError(description: String) {
        _browserState.update {
            it.copy(
                isLoading = false,
                pageError = description,
            )
        }
    }

    fun onStreamDetected(url: String, title: String?, mimeType: String?) {
        val clean = url.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) return
        val currentPageUrl = _browserState.value.activePageUrl
        val resolvedTitle = title?.takeIf { it.isNotBlank() }
            ?: _browserState.value.activePageTitle.takeIf { it.isNotBlank() }
            ?: clean.substringAfterLast('/').substringBefore('?').ifBlank { clean }

        val candidate = StreamSource(
            url = clean,
            title = resolvedTitle,
            mimeType = mimeType,
            pageUrl = currentPageUrl,
            isAudioOnly = mimeType?.startsWith("audio/") == true || isLikelyAudioUrl(clean),
        )
        _browserState.update { state ->
            if (state.detectedStreams.any { it.url == clean }) {
                state
            } else {
                state.copy(detectedStreams = listOf(candidate) + state.detectedStreams.take(19))
            }
        }
    }

    fun onBlobOrMseDetected() {
        _browserState.update { state ->
            if (state.hasBlobOnlyVideo) state else state.copy(hasBlobOnlyVideo = true)
        }
    }

    // Handle external ACTION_SEND intent text
    fun handleSharedText(sharedText: String?) {
        if (sharedText.isNullOrBlank()) return
        val extracted = Regex("https?://\\S+").find(sharedText)?.value ?: sharedText.trim()
        submitAddressOrSearch(extracted)
    }

    // Playback + Cast orchestration
    fun playStream(source: StreamSource, navigateToPlayer: Boolean = true) {
        val castConnected = castState.value.connectedDevice != null
        if (castConnected) {
            playbackController.pause()
            castCoordinator.castMedia(source, startPositionMs = 0L)
        } else {
            playbackController.loadAndPlay(source, autoPlay = true)
        }
        if (navigateToPlayer) {
            _selectedDestination.value = AppDestination.PLAYER
        }
    }

    fun castStream(source: StreamSource) {
        val connected = castState.value.connectedDevice
        if (connected != null) {
            val localPos = if (playbackState.value.currentMedia?.url == source.url) {
                playbackState.value.positionMs
            } else {
                0L
            }
            playbackController.pause()
            castCoordinator.castMedia(source, startPositionMs = localPos)
            _selectedDestination.value = AppDestination.CAST
        } else {
            // Prepare media in player state & navigate to Cast screen to pick a real TV
            playbackController.loadAndPlay(source, autoPlay = false)
            _selectedDestination.value = AppDestination.CAST
            castCoordinator.startScan()
        }
    }

    fun castCurrentMedia() {
        val current = playbackState.value.currentMedia
            ?: _browserState.value.detectedStreams.firstOrNull()
            ?: return
        val pos = if (playbackState.value.currentMedia?.url == current.url) {
            playbackState.value.positionMs
        } else {
            0L
        }
        playbackController.pause()
        castCoordinator.castMedia(current, startPositionMs = pos)
    }

    fun toggleActivePlayPause() {
        if (castState.value.connectedDevice != null && castState.value.activeCastMedia != null) {
            castCoordinator.togglePlayPause()
        } else {
            playbackController.togglePlayPause()
        }
    }

    fun seekActiveForward(deltaMs: Long = 10_000L) {
        if (castState.value.connectedDevice != null && castState.value.activeCastMedia != null) {
            castCoordinator.seekForward(deltaMs)
        } else {
            playbackController.seekForward(deltaMs)
        }
    }

    fun seekActiveBackward(deltaMs: Long = 10_000L) {
        if (castState.value.connectedDevice != null && castState.value.activeCastMedia != null) {
            castCoordinator.seekBackward(deltaMs)
        } else {
            playbackController.seekBackward(deltaMs)
        }
    }

    fun seekActiveTo(positionMs: Long) {
        if (castState.value.connectedDevice != null && castState.value.activeCastMedia != null) {
            castCoordinator.seekTo(positionMs)
        } else {
            playbackController.seekTo(positionMs)
        }
    }

    fun stopActivePlayback() {
        if (castState.value.connectedDevice != null && castState.value.activeCastMedia != null) {
            castCoordinator.stopRemotePlayback()
        } else {
            playbackController.stopPlayback()
        }
    }

    fun toggleActiveMute() {
        if (castState.value.connectedDevice != null) {
            castCoordinator.toggleMute()
        } else {
            playbackController.toggleMute()
        }
    }

    fun setActiveVolume(volume01: Float) {
        if (castState.value.connectedDevice != null) {
            castCoordinator.setVolume(volume01)
        } else {
            playbackController.setVolume(volume01)
        }
    }

    fun selectActiveSubtitleTrack(track: MediaTrackOption?) {
        if (castState.value.connectedDevice != null) {
            castCoordinator.selectSubtitleTrack(track)
        } else {
            playbackController.selectSubtitleTrack(track)
        }
    }

    fun selectActiveAudioTrack(track: MediaTrackOption) {
        if (castState.value.connectedDevice != null) {
            castCoordinator.selectAudioTrack(track)
        } else {
            playbackController.selectAudioTrack(track)
        }
    }

    fun setCastFilter(filter: CastFilter) {
        castCoordinator.setFilter(filter)
    }

    fun startCastScan() {
        castCoordinator.startScan()
    }

    fun stopCastScan() {
        castCoordinator.stopScan()
    }

    fun connectToDevice(device: CastDevice) {
        val currentMedia = playbackState.value.currentMedia
            ?: _browserState.value.detectedStreams.firstOrNull()
        if (currentMedia != null) {
            playbackController.pause()
        }
        castCoordinator.connect(device, currentMedia)
    }

    fun disconnectDevice() {
        castCoordinator.disconnect()
    }

    private fun resolveUrlOrSearch(input: String, engine: SearchEngine): String {
        val lower = input.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return input
        }
        val looksLikeHost = !input.contains(' ') &&
            Patterns.WEB_URL.matcher(input).matches() &&
            input.contains('.')
        if (looksLikeHost) {
            return "https://$input"
        }
        val encoded = URLEncoder.encode(input, "UTF-8")
        return engine.searchUrlPrefix + encoded
    }

    override fun onCleared() {
        // Release only the local MediaController binding; do NOT stop PlaybackService
        // or disconnect CastSessionHolder so TV & background playback continue uninterrupted.
        playbackController.release()
        super.onCleared()
    }
}
