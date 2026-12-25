package com.example

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.example.cast.CastKeepAliveService
import com.example.model.AppDestination
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.ui.MainViewModel
import com.example.ui.components.DirectUrlDialog
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.SettingsSheet
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.CastScreen
import com.example.ui.screens.DetectedMediaScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.theme.CastVoicesTheme
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (preferences.themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemDark
            }

            val resolvedLocale = remember(preferences.language) {
                when (preferences.language) {
                    AppLanguage.ENGLISH -> Locale.forLanguageTag("en")
                    AppLanguage.ARABIC -> Locale.forLanguageTag("ar")
                    AppLanguage.SYSTEM -> {
                        val sys = resources.configuration.locales.get(0) ?: Locale.getDefault()
                        if (sys.language.startsWith("ar")) Locale.forLanguageTag("ar") else Locale.forLanguageTag("en")
                    }
                }
            }
            val isArabic = resolvedLocale.language.startsWith("ar")
            val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

            val baseContext = LocalContext.current
            val localizedConfiguration = remember(baseContext, resolvedLocale) {
                Configuration(baseContext.resources.configuration).apply {
                    setLocale(resolvedLocale)
                    setLayoutDirection(resolvedLocale)
                }
            }
            val localizedContext = remember(baseContext, localizedConfiguration) {
                val localizedResources = baseContext.createConfigurationContext(localizedConfiguration).resources
                object : ContextWrapper(baseContext) {
                    override fun getResources(): Resources = localizedResources
                    override fun createConfigurationContext(overrideConfiguration: Configuration): Context {
                        return baseContext.createConfigurationContext(overrideConfiguration)
                    }
                }
            }

            CompositionLocalProvider(
                LocalConfiguration provides localizedConfiguration,
                LocalContext provides localizedContext,
                LocalLayoutDirection provides layoutDirection,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
                LocalLifecycleOwner provides this@MainActivity,
                LocalViewModelStoreOwner provides this@MainActivity,
            ) {
                CastVoicesTheme(
                    darkTheme = useDarkTheme,
                    isArabic = isArabic,
                ) {
                    CastVoicesAppShell(
                        viewModel = viewModel,
                        isArabic = isArabic,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(CastKeepAliveService.EXTRA_OPEN_PLAYER, false) == true) {
            viewModel.selectDestination(AppDestination.PLAYER)
            return
        }
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            viewModel.handleSharedText(sharedText)
        }
    }
}

@Composable
private fun CastVoicesAppShell(
    viewModel: MainViewModel,
    isArabic: Boolean,
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val destination by viewModel.selectedDestination.collectAsStateWithLifecycle()
    val browserState by viewModel.browserState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val castState by viewModel.castState.collectAsStateWithLifecycle()
    val playerRef by viewModel.playbackController.playerRef.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettingsSheet.collectAsStateWithLifecycle()
    val showDirectUrl by viewModel.showDirectUrlDialog.collectAsStateWithLifecycle()
    val directUrlCastInitial by viewModel.directUrlInitialCast.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val clearedMessage = stringResource(R.string.browser_clear_history_done)
    val copiedUrlMessage = stringResource(R.string.media_url_copied_toast)
    val context = LocalContext.current
    var askedNotifPermission by remember { mutableStateOf(false) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    // Quietly request notification permission once on Android 13+ when active playback or casting begins
    LaunchedEffect(playbackState.isPlaying, castState.connectedDevice?.id) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !askedNotifPermission &&
            (playbackState.isPlaying || castState.connectedDevice != null) &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askedNotifPermission = true
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val sentToastFormat = stringResource(R.string.cast_sent_to_device)
    LaunchedEffect(castState.statusNotice) {
        val deviceName = castState.statusNotice
        if (!deviceName.isNullOrBlank()) {
            snackbarHostState.showSnackbar(String.format(sentToastFormat, deviceName))
            viewModel.castCoordinator.clearNotice()
        }
    }

    // Back from secondary tabs returns to Browser tab first
    BackHandler(enabled = destination != AppDestination.BROWSER) {
        viewModel.selectDestination(AppDestination.BROWSER)
    }

    val isCastingMedia = castState.connectedDevice != null && castState.activeCastMedia != null
    val miniMediaTitle = when {
        isCastingMedia -> castState.activeCastMedia?.title
        playbackState.currentMedia != null -> playbackState.currentMedia?.title
        else -> null
    }
    val miniMediaSubtitle = when {
        isCastingMedia -> stringResource(R.string.player_casting_to, castState.connectedDevice?.name.orEmpty())
        playbackState.currentMedia != null -> stringResource(R.string.player_playing_local)
        else -> ""
    }
    val showMiniPlayer = miniMediaTitle != null && destination != AppDestination.PLAYER

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    Column {
                        AnimatedVisibility(
                            visible = showMiniPlayer,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            MiniPlayerBar(
                                title = miniMediaTitle.orEmpty(),
                                subtitle = miniMediaSubtitle,
                                isPlaying = if (isCastingMedia) castState.isRemotePlaying else playbackState.isPlaying,
                                isBuffering = if (isCastingMedia) castState.isRemoteBuffering else playbackState.isBuffering,
                                isCasting = isCastingMedia,
                                positionMs = if (isCastingMedia) castState.remotePositionMs else playbackState.positionMs,
                                durationMs = if (isCastingMedia) castState.remoteDurationMs else playbackState.durationMs,
                                onOpenPlayer = { viewModel.selectDestination(AppDestination.PLAYER) },
                                onTogglePlayPause = viewModel::toggleActivePlayPause,
                                onSeekBack = { viewModel.seekActiveBackward() },
                                onSeekForward = { viewModel.seekActiveForward() },
                            )
                        }
                        CastVoicesBottomBar(
                            current = destination,
                            detectedMediaCount = browserState.detectedStreams.size,
                            isCastConnected = castState.connectedDevice != null,
                            onSelect = viewModel::selectDestination,
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            ) {
                if (useRail) {
                    CastVoicesNavRail(
                        current = destination,
                        detectedMediaCount = browserState.detectedStreams.size,
                        isCastConnected = castState.connectedDevice != null,
                        onSelect = viewModel::selectDestination,
                    )
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Box(modifier = Modifier.weight(1f)) {
                        BrowserScreen(
                            browserState = browserState,
                            recentPages = preferences.recentPages,
                            searchEngine = preferences.searchEngine,
                            isArabic = isArabic,
                            onAddressChanged = viewModel::updateAddressBarText,
                            onSubmitAddress = viewModel::submitAddressOrSearch,
                            onLoadUrl = viewModel::loadBrowserUrl,
                            onConsumePendingLoad = viewModel::consumePendingLoad,
                            onGoHome = viewModel::goHome,
                            onBackClick = viewModel::requestBrowserBack,
                            onForwardClick = viewModel::requestBrowserForward,
                            onReloadClick = viewModel::requestBrowserReload,
                            onStopClick = viewModel::requestBrowserStop,
                            onToggleDesktopMode = viewModel::toggleDesktopMode,
                            onPageStarted = viewModel::onPageStarted,
                            onPageFinished = viewModel::onPageFinished,
                            onProgressChanged = viewModel::onPageProgressChanged,
                            onNavHistoryChanged = viewModel::onNavHistoryChanged,
                            onPageError = viewModel::onPageError,
                            onStreamDetected = viewModel::onStreamDetected,
                            onOpenMediaScreen = { viewModel.selectDestination(AppDestination.MEDIA) },
                            onOpenDirectUrlDialog = { viewModel.openDirectUrlDialog(false) },
                            onToggleLanguage = {
                                viewModel.setLanguage(if (isArabic) AppLanguage.ENGLISH else AppLanguage.ARABIC)
                            },
                            onOpenSettings = viewModel::openSettings,
                            connectedDeviceName = castState.connectedDevice?.name,
                            isCastingMedia = isCastingMedia,
                            onOpenCastScreen = { viewModel.selectDestination(AppDestination.CAST) },
                            onAddressFocusChanged = viewModel::onAddressFocusChanged,
                            onBlobOrMseDetected = viewModel::onBlobOrMseDetected,
                            isVisible = destination == AppDestination.BROWSER,
                            modifier = if (destination == AppDestination.BROWSER) {
                                Modifier
                            } else {
                                Modifier.clearAndSetSemantics {}
                            },
                        )

                        if (destination == AppDestination.MEDIA) {
                            androidx.compose.material3.Surface(
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {},
                                    ),
                            ) {
                                DetectedMediaScreen(
                                    streams = browserState.detectedStreams,
                                    hasBlobOnlyVideo = browserState.hasBlobOnlyVideo,
                                    activePageTitle = browserState.activePageTitle,
                                    activePageUrl = browserState.activePageUrl,
                                    connectedDeviceName = castState.connectedDevice?.name,
                                    onPlayStream = { viewModel.playStream(it) },
                                    onCastStream = { viewModel.castStream(it) },
                                    onClearStreams = viewModel::clearDetectedStreams,
                                    onOpenBrowser = { viewModel.selectDestination(AppDestination.BROWSER) },
                                    onOpenCastScreen = {
                                        viewModel.selectDestination(AppDestination.CAST)
                                        viewModel.startCastScan()
                                    },
                                    onOpenDirectUrlDialog = { viewModel.openDirectUrlDialog(false) },
                                    onOpenSettings = viewModel::openSettings,
                                    onStreamUrlCopied = {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(copiedUrlMessage)
                                        }
                                    },
                                )
                            }
                        } else if (destination == AppDestination.PLAYER) {
                            androidx.compose.material3.Surface(
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {},
                                    ),
                            ) {
                                PlayerScreen(
                                    playbackState = playbackState,
                                    castState = castState,
                                    playerRef = playerRef,
                                    onTogglePlayPause = viewModel::toggleActivePlayPause,
                                    onSeekBack = { viewModel.seekActiveBackward() },
                                    onSeekForward = { viewModel.seekActiveForward() },
                                    onSeekTo = viewModel::seekActiveTo,
                                    onStopPlayback = viewModel::stopActivePlayback,
                                    onToggleMute = viewModel::toggleActiveMute,
                                    onVolumeChange = viewModel::setActiveVolume,
                                    onSelectSubtitleTrack = viewModel::selectActiveSubtitleTrack,
                                    onSelectAudioTrack = viewModel::selectActiveAudioTrack,
                                    onSpeedSelected = { viewModel.playbackController.setPlaybackSpeed(it) },
                                    onOpenCastScreen = {
                                        viewModel.selectDestination(AppDestination.CAST)
                                        viewModel.startCastScan()
                                    },
                                    onOpenBrowser = { viewModel.selectDestination(AppDestination.BROWSER) },
                                    onOpenDirectUrlDialog = { viewModel.openDirectUrlDialog(false) },
                                    onClearError = {
                                        if (isCastingMedia) {
                                            viewModel.castCoordinator.clearError()
                                        } else {
                                            viewModel.playbackController.clearError()
                                        }
                                    },
                                    onOpenSettings = viewModel::openSettings,
                                )
                            }
                        } else if (destination == AppDestination.CAST) {
                            androidx.compose.material3.Surface(
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {},
                                    ),
                            ) {
                                CastScreen(
                                    castState = castState,
                                    currentLocalMedia = playbackState.currentMedia
                                        ?: browserState.detectedStreams.firstOrNull(),
                                    routeSelector = viewModel.castCoordinator.chromecastManager.getMediaRouteSelector(),
                                    onStartScan = viewModel::startCastScan,
                                    onStopScan = viewModel::stopCastScan,
                                    onFilterSelected = viewModel::setCastFilter,
                                    onConnectDevice = viewModel::connectToDevice,
                                    onDisconnectDevice = viewModel::disconnectDevice,
                                    onCastCurrentMedia = viewModel::castCurrentMedia,
                                    onOpenPlayer = { viewModel.selectDestination(AppDestination.PLAYER) },
                                    onOpenDirectUrlForCast = { viewModel.openDirectUrlDialog(true) },
                                    onClearError = { viewModel.castCoordinator.clearError() },
                                    onOpenSettings = viewModel::openSettings,
                                )
                            }
                        }
                    }

                    if (useRail && showMiniPlayer) {
                        MiniPlayerBar(
                            title = miniMediaTitle.orEmpty(),
                            subtitle = miniMediaSubtitle,
                            isPlaying = if (isCastingMedia) castState.isRemotePlaying else playbackState.isPlaying,
                            isBuffering = if (isCastingMedia) castState.isRemoteBuffering else playbackState.isBuffering,
                            isCasting = isCastingMedia,
                            positionMs = if (isCastingMedia) castState.remotePositionMs else playbackState.positionMs,
                            durationMs = if (isCastingMedia) castState.remoteDurationMs else playbackState.durationMs,
                            onOpenPlayer = { viewModel.selectDestination(AppDestination.PLAYER) },
                            onTogglePlayPause = viewModel::toggleActivePlayPause,
                            onSeekBack = { viewModel.seekActiveBackward() },
                            onSeekForward = { viewModel.seekActiveForward() },
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        SettingsSheet(
            preferences = preferences,
            onDismiss = viewModel::closeSettings,
            onLanguageSelected = viewModel::setLanguage,
            onThemeSelected = viewModel::setThemeMode,
            onSearchEngineSelected = viewModel::setSearchEngine,
            onDesktopUaChanged = viewModel::setDesktopUserAgentDefault,
            onClearHistory = {
                viewModel.clearBrowserHistoryAndCache()
                viewModel.closeSettings()
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(clearedMessage)
                }
            },
        )
    }

    if (showDirectUrl) {
        DirectUrlDialog(
            initialCastAction = directUrlCastInitial,
            onDismiss = viewModel::closeDirectUrlDialog,
            onPlayStream = { viewModel.playStream(it) },
            onCastStream = { viewModel.castStream(it) },
        )
    }
}

@Composable
private fun CastVoicesBottomBar(
    current: AppDestination,
    detectedMediaCount: Int,
    isCastConnected: Boolean,
    onSelect: (AppDestination) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
    ) {
        val navColors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        NavigationBarItem(
            selected = current == AppDestination.BROWSER,
            onClick = { onSelect(AppDestination.BROWSER) },
            icon = {
                Icon(
                    imageVector = if (current == AppDestination.BROWSER) Icons.Rounded.Language else Icons.Outlined.Language,
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.nav_browser), maxLines = 1) },
            colors = navColors,
            modifier = Modifier.testTag("nav_browser_tab"),
        )

        NavigationBarItem(
            selected = current == AppDestination.MEDIA,
            onClick = { onSelect(AppDestination.MEDIA) },
            icon = {
                if (detectedMediaCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) {
                                Text(detectedMediaCount.toString(), maxLines = 1)
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (current == AppDestination.MEDIA) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary,
                            contentDescription = null,
                        )
                    }
                } else {
                    Icon(
                        imageVector = if (current == AppDestination.MEDIA) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary,
                        contentDescription = null,
                    )
                }
            },
            label = { Text(stringResource(R.string.nav_media), maxLines = 1) },
            colors = navColors,
            modifier = Modifier.testTag("nav_media_tab"),
        )

        NavigationBarItem(
            selected = current == AppDestination.PLAYER,
            onClick = { onSelect(AppDestination.PLAYER) },
            icon = {
                Icon(
                    imageVector = if (current == AppDestination.PLAYER) Icons.Rounded.PlayCircle else Icons.Outlined.PlayCircle,
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.nav_player), maxLines = 1) },
            colors = navColors,
            modifier = Modifier.testTag("nav_player_tab"),
        )

        NavigationBarItem(
            selected = current == AppDestination.CAST,
            onClick = { onSelect(AppDestination.CAST) },
            icon = {
                if (isCastConnected) {
                    BadgedBox(badge = { Badge(containerColor = MaterialTheme.colorScheme.primary) }) {
                        Icon(
                            imageVector = Icons.Rounded.CastConnected,
                            contentDescription = null,
                        )
                    }
                } else {
                    Icon(
                        imageVector = if (current == AppDestination.CAST) Icons.Rounded.CastConnected else Icons.Outlined.Cast,
                        contentDescription = null,
                    )
                }
            },
            label = { Text(stringResource(R.string.nav_cast), maxLines = 1) },
            colors = navColors,
            modifier = Modifier.testTag("nav_cast_tab"),
        )
    }
}

@Composable
private fun CastVoicesNavRail(
    current: AppDestination,
    detectedMediaCount: Int,
    isCastConnected: Boolean,
    onSelect: (AppDestination) -> Unit,
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val railColors = NavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        NavigationRailItem(
            selected = current == AppDestination.BROWSER,
            onClick = { onSelect(AppDestination.BROWSER) },
            icon = { Icon(Icons.Rounded.Language, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_browser), maxLines = 1) },
            colors = railColors,
            modifier = Modifier.testTag("rail_browser_tab"),
        )
        NavigationRailItem(
            selected = current == AppDestination.MEDIA,
            onClick = { onSelect(AppDestination.MEDIA) },
            icon = {
                if (detectedMediaCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) {
                                Text(detectedMediaCount.toString(), maxLines = 1)
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null)
                    }
                } else {
                    Icon(Icons.Outlined.VideoLibrary, contentDescription = null)
                }
            },
            label = { Text(stringResource(R.string.nav_media), maxLines = 1) },
            colors = railColors,
            modifier = Modifier.testTag("rail_media_tab"),
        )
        NavigationRailItem(
            selected = current == AppDestination.PLAYER,
            onClick = { onSelect(AppDestination.PLAYER) },
            icon = { Icon(Icons.Rounded.PlayCircle, contentDescription = null) },
            label = { Text(stringResource(R.string.nav_player), maxLines = 1) },
            colors = railColors,
            modifier = Modifier.testTag("rail_player_tab"),
        )
        NavigationRailItem(
            selected = current == AppDestination.CAST,
            onClick = { onSelect(AppDestination.CAST) },
            icon = {
                Icon(
                    imageVector = if (isCastConnected) Icons.Rounded.CastConnected else Icons.Outlined.Cast,
                    contentDescription = null,
                )
            },
            label = { Text(stringResource(R.string.nav_cast), maxLines = 1) },
            colors = railColors,
            modifier = Modifier.testTag("rail_cast_tab"),
        )
    }
}
