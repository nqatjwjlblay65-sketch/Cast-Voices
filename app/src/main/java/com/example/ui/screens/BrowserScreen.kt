package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.model.BrowserHistoryEntry
import com.example.model.SearchEngine
import com.example.model.StreamSource
import com.example.ui.BrowserUiState
import com.example.ui.components.detectStreamFormatLabel
import com.example.ui.components.extractHostLabel
import com.example.ui.components.isLikelyMediaStreamUrl
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

private const val STREAM_INSPECTOR_JS = """
(function() {
  if (window.__castVoicesInjected) return;
  window.__castVoicesInjected = true;
  var blobReported = false;
  var mediaExtRegex = /\.(m3u8|mpd|mp4|m4v|webm|mkv|mov|mp3|aac|m4a|ogg|oga|wav|flac)(\?|#|$)/i;
  function report(url, title, mime) {
    if (!url || typeof url !== 'string') return;
    if (url.startsWith('http://') || url.startsWith('https://')) {
      try {
        window.CastVoicesBridge.onMediaFound(url, title || document.title || '', mime || '');
      } catch (e) {}
    } else if (!blobReported && (url.startsWith('blob:') || url.startsWith('mediasource:'))) {
      blobReported = true;
      try {
        window.CastVoicesBridge.onBlobOrMseDetected();
      } catch (e) {}
    }
  }
  function scanElement(el) {
    try {
      var title = document.title || '';
      if (el.currentSrc) report(el.currentSrc, title, el.type || '');
      if (el.src) report(el.src, title, el.type || '');
      var sources = el.querySelectorAll ? el.querySelectorAll('source') : [];
      for (var i = 0; i < sources.length; i++) {
        var s = sources[i];
        if (s.src) report(s.src, title, s.type || '');
      }
    } catch (e) {}
  }
  function scanMetaTags() {
    try {
      var title = document.title || '';
      var metas = document.querySelectorAll('meta[property="og:video"], meta[property="og:video:url"], meta[property="og:video:secure_url"], meta[property="og:audio"]');
      for (var i = 0; i < metas.length; i++) {
        var c = metas[i].getAttribute('content');
        if (c && mediaExtRegex.test(c)) report(c, title, '');
      }
      var ldScripts = document.querySelectorAll('script[type="application/ld+json"]');
      for (var j = 0; j < ldScripts.length; j++) {
        var raw = ldScripts[j].textContent || '';
        var matches = raw.match(/https?:\/\/[^"'\s]+\.(?:m3u8|mpd|mp4|m4v|webm|mp3|m4a)(?:\?[^"'\s]*)?/gi);
        if (matches) {
          for (var k = 0; k < matches.length; k++) {
            report(matches[k], title, '');
          }
        }
      }
    } catch (e) {}
  }
  function scanAll() {
    var nodes = document.querySelectorAll('video, audio');
    for (var i = 0; i < nodes.length; i++) scanElement(nodes[i]);
    scanMetaTags();
  }
  document.addEventListener('play', function(ev) { if (ev.target) scanElement(ev.target); }, true);
  document.addEventListener('loadedmetadata', function(ev) { if (ev.target) scanElement(ev.target); }, true);
  document.addEventListener('canplay', function(ev) { if (ev.target) scanElement(ev.target); }, true);
  var observerTimer = null;
  if (typeof MutationObserver !== 'undefined' && document.documentElement) {
    var observer = new MutationObserver(function() {
      if (observerTimer) return;
      observerTimer = setTimeout(function() {
        observerTimer = null;
        scanAll();
      }, 650);
    });
    observer.observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['src'] });
  }
  scanAll();
  setTimeout(scanAll, 2000);
})();
"""

@Composable
fun BrowserScreen(
    browserState: BrowserUiState,
    recentPages: List<BrowserHistoryEntry>,
    searchEngine: SearchEngine,
    isArabic: Boolean,
    onAddressChanged: (String) -> Unit,
    onSubmitAddress: (String) -> Unit,
    onLoadUrl: (String) -> Unit,
    onConsumePendingLoad: () -> Unit,
    onGoHome: () -> Unit,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onReloadClick: () -> Unit,
    onStopClick: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onPageStarted: (String) -> Unit,
    onPageFinished: (String, String, Boolean, Boolean) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onNavHistoryChanged: (Boolean, Boolean) -> Unit,
    onPageError: (String) -> Unit,
    onStreamDetected: (String, String?, String?) -> Unit,
    onOpenMediaScreen: () -> Unit,
    onOpenDirectUrlDialog: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenSettings: () -> Unit,
    connectedDeviceName: String? = null,
    isCastingMedia: Boolean = false,
    onOpenCastScreen: () -> Unit = {},
    onAddressFocusChanged: (Boolean) -> Unit = {},
    onBlobOrMseDetected: () -> Unit = {},
    isVisible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var dismissedBannerCount by remember { mutableIntStateOf(0) }

    val streamCount = browserState.detectedStreams.size
    LaunchedEffect(browserState.activePageUrl) {
        dismissedBannerCount = 0
    }
    LaunchedEffect(streamCount) {
        if (streamCount < dismissedBannerCount) {
            dismissedBannerCount = 0
        }
    }

    fun ensureWebView(): WebView {
        webViewRef?.let { return it }
        return createConfiguredWebView(
            context = context,
            desktopMode = browserState.desktopMode,
            onPageStarted = onPageStarted,
            onPageFinished = onPageFinished,
            onProgressChanged = onProgressChanged,
            onNavHistoryChanged = onNavHistoryChanged,
            onPageError = onPageError,
            onStreamDetected = onStreamDetected,
            onBlobOrMseDetected = onBlobOrMseDetected,
        ).also { created ->
            webViewRef = created
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    LaunchedEffect(browserState.desktopMode, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        wv.settings.userAgentString = if (browserState.desktopMode) {
            DESKTOP_USER_AGENT
        } else {
            WebSettings.getDefaultUserAgent(context)
        }
        wv.settings.useWideViewPort = browserState.desktopMode
        wv.settings.loadWithOverviewMode = browserState.desktopMode
    }

    LaunchedEffect(browserState.loadRequestId, browserState.pendingLoadUrl) {
        val pending = browserState.pendingLoadUrl ?: return@LaunchedEffect
        ensureWebView().loadUrl(pending)
        onConsumePendingLoad()
    }

    LaunchedEffect(browserState.backSignal) {
        if (browserState.backSignal > 0) {
            val wv = webViewRef
            if (wv != null && wv.canGoBack()) {
                wv.goBack()
            } else {
                onGoHome()
            }
        }
    }

    LaunchedEffect(browserState.forwardSignal) {
        if (browserState.forwardSignal > 0) {
            webViewRef?.takeIf { it.canGoForward() }?.goForward()
        }
    }

    LaunchedEffect(browserState.reloadSignal) {
        if (browserState.reloadSignal > 0 && browserState.activePageUrl != null) {
            webViewRef?.reload()
        }
    }

    LaunchedEffect(browserState.stopLoadSignal) {
        if (browserState.stopLoadSignal > 0) {
            webViewRef?.stopLoading()
        }
    }

    LaunchedEffect(browserState.clearCacheSignal) {
        if (browserState.clearCacheSignal > 0) {
            webViewRef?.clearCache(true)
            webViewRef?.clearHistory()
        }
    }

    BackHandler(enabled = isVisible && browserState.activePageUrl != null) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onGoHome()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Web Video Caster–style Casting-First Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Home / Cast Voices button
                    IconButton(
                        onClick = onGoHome,
                        modifier = Modifier.testTag("browser_home_button"),
                    ) {
                        Icon(
                            imageVector = if (browserState.activePageUrl != null) {
                                Icons.Rounded.Home
                            } else {
                                Icons.Rounded.Tv
                            },
                            contentDescription = stringResource(R.string.browser_home),
                            tint = if (browserState.activePageUrl == null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }

                    // Compact WVC-style Address / Search Input (not a Chrome rounded omnibox)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (browserState.isLoading) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val activeUrl = browserState.activePageUrl
                            val isHttps = activeUrl?.startsWith("https://", ignoreCase = true) == true
                            Icon(
                                imageVector = when {
                                    activeUrl == null -> Icons.Rounded.Search
                                    isHttps -> Icons.Rounded.Lock
                                    else -> Icons.Outlined.LockOpen
                                },
                                contentDescription = when {
                                    activeUrl == null -> null
                                    isHttps -> stringResource(R.string.browser_ssl_secure)
                                    else -> stringResource(R.string.browser_ssl_insecure)
                                },
                                tint = when {
                                    isHttps -> MaterialTheme.colorScheme.secondary
                                    activeUrl != null -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp),
                            )

                            Spacer(Modifier.width(8.dp))

                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (browserState.addressBarText.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.browser_address_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = browserState.addressBarText,
                                    onValueChange = onAddressChanged,
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontFamily = CairoFontFamily,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                        textDirection = TextDirection.ContentOrLtr,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Go,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            focusManager.clearFocus()
                                            onSubmitAddress(browserState.addressBarText)
                                        },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { onAddressFocusChanged(it.isFocused) }
                                        .testTag("browser_address_input"),
                                )
                            }

                            if (browserState.addressBarText.isNotEmpty()) {
                                IconButton(
                                    onClick = { onAddressChanged("") },
                                    modifier = Modifier.testTag("browser_clear_address_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.action_clear),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Prominent WVC Detected Media Counter Button
                    IconButton(
                        onClick = onOpenMediaScreen,
                        modifier = Modifier.testTag("browser_streams_button"),
                    ) {
                        if (streamCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ) {
                                        Text(
                                            text = streamCount.toString(),
                                            maxLines = 1,
                                        )
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VideoLibrary,
                                    contentDescription = stringResource(R.string.browser_open_media_list),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = stringResource(R.string.browser_open_media_list),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Cast TV Status Button
                    IconButton(
                        onClick = onOpenCastScreen,
                        modifier = Modifier.testTag("browser_header_cast_button"),
                    ) {
                        if (!connectedDeviceName.isNullOrBlank()) {
                            BadgedBox(
                                badge = { Badge(containerColor = MaterialTheme.colorScheme.primary) },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CastConnected,
                                    contentDescription = stringResource(R.string.nav_cast),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Cast,
                                contentDescription = stringResource(R.string.nav_cast),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    // Overflow Menu (keeps top bar uncluttered and casting-focused)
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("browser_more_menu_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.browser_more_menu),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browser_direct_url_cta)) },
                                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenDirectUrlDialog()
                                },
                                modifier = Modifier.testTag("menu_direct_url_item"),
                            )
                            if (browserState.activePageUrl != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (browserState.isLoading) R.string.browser_stop else R.string.browser_reload
                                            )
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (browserState.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        if (browserState.isLoading) onStopClick() else onReloadClick()
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (browserState.desktopMode) R.string.browser_mobile_mode
                                            else R.string.browser_desktop_mode
                                        )
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (browserState.desktopMode) Icons.Rounded.Smartphone
                                        else Icons.Rounded.DesktopWindows,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleDesktopMode()
                                },
                                modifier = Modifier.testTag("menu_desktop_toggle_item"),
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browser_switch_language_menu)) },
                                leadingIcon = { Icon(Icons.Rounded.Translate, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleLanguage()
                                },
                                modifier = Modifier.testTag("quick_language_toggle_button"),
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_settings)) },
                                leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenSettings()
                                },
                                modifier = Modifier.testTag("browser_settings_button"),
                            )
                        }
                    }
                }

                if (browserState.isLoading) {
                    LinearProgressIndicator(
                        progress = { (browserState.progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                if (isCastingMedia && !connectedDeviceName.isNullOrBlank()) {
                    Surface(
                        onClick = onOpenCastScreen,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("browser_active_cast_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CastConnected,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.browser_casting_continue_chip, connectedDeviceName),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Main Browser Viewport or WVC Casting Dashboard Start Page
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            webViewRef?.let { activeWebView ->
                AndroidView(
                    factory = { activeWebView },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (browserState.activePageUrl == null) {
                BrowserStartPage(
                    recentPages = recentPages,
                    searchEngine = searchEngine,
                    detectedStreamCount = streamCount,
                    connectedDeviceName = connectedDeviceName,
                    onSearchQuery = {
                        focusManager.clearFocus()
                        onSubmitAddress(it)
                    },
                    onOpenPage = onLoadUrl,
                    onOpenMediaScreen = onOpenMediaScreen,
                    onOpenCastScreen = onOpenCastScreen,
                    onOpenDirectUrlDialog = onOpenDirectUrlDialog,
                )
            }

            // Inline page error banner if loading failed
            val errorText = browserState.pageError
            if (errorText != null && browserState.activePageUrl != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.browser_error_loading, errorText),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = onReloadClick) {
                            Text(
                                text = stringResource(R.string.action_retry),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            // Bottom-docked WVC "New Media Detected" bar when streams are found on current webpage
            val showMediaBanner = browserState.activePageUrl != null &&
                streamCount > 0 &&
                streamCount > dismissedBannerCount
            androidx.compose.animation.AnimatedVisibility(
                visible = showMediaBanner,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                val latestStream = browserState.detectedStreams.first()
                val formatLabel = remember(latestStream.url, latestStream.mimeType) {
                    detectStreamFormatLabel(latestStream.url, latestStream.mimeType)
                }
                Surface(
                    onClick = onOpenMediaScreen,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detected_stream_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
                        ) {
                            Text(
                                text = formatLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.browser_new_media_banner, streamCount),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = latestStream.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { dismissedBannerCount = streamCount },
                            modifier = Modifier.testTag("dismiss_stream_banner_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_dismiss),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // Slim Browser Navigation Strip (shown only when actively browsing a webpage)
        if (browserState.activePageUrl != null) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.testTag("browser_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.browser_back),
                            )
                        }

                        IconButton(
                            onClick = onForwardClick,
                            enabled = browserState.canGoForward,
                            modifier = Modifier.testTag("browser_forward_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = stringResource(R.string.browser_forward),
                            )
                        }

                        IconButton(
                            onClick = {
                                if (browserState.isLoading) onStopClick() else onReloadClick()
                            },
                            modifier = Modifier.testTag("browser_reload_button"),
                        ) {
                            Icon(
                                imageVector = if (browserState.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                contentDescription = stringResource(
                                    if (browserState.isLoading) R.string.browser_stop else R.string.browser_reload
                                ),
                            )
                        }

                        IconButton(
                            onClick = onToggleDesktopMode,
                            modifier = Modifier.testTag("browser_desktop_toggle_button"),
                        ) {
                            Icon(
                                imageVector = if (browserState.desktopMode) Icons.Rounded.DesktopWindows else Icons.Rounded.Smartphone,
                                contentDescription = stringResource(
                                    if (browserState.desktopMode) R.string.browser_desktop_mode else R.string.browser_mobile_mode
                                ),
                                tint = if (browserState.desktopMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserStartPage(
    recentPages: List<BrowserHistoryEntry>,
    searchEngine: SearchEngine,
    detectedStreamCount: Int,
    connectedDeviceName: String?,
    onSearchQuery: (String) -> Unit,
    onOpenPage: (String) -> Unit,
    onOpenMediaScreen: () -> Unit,
    onOpenCastScreen: () -> Unit,
    onOpenDirectUrlDialog: () -> Unit,
) {
    var homeQuery by remember { mutableStateOf("") }
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surface,
            MaterialTheme.colorScheme.background,
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // WVC Casting Dashboard Header Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                        MaterialTheme.colorScheme.surfaceContainer,
                                    )
                                )
                            )
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(46.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Cast,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.browser_home_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.browser_home_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        // Inline Website / Search Launcher Card
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (homeQuery.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.browser_search_chip_label, searchEngine.displayName),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = homeQuery,
                                        onValueChange = { homeQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontFamily = CairoFontFamily,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                                            textDirection = TextDirection.ContentOrLtr,
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Uri,
                                            imeAction = ImeAction.Go,
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onGo = {
                                                if (homeQuery.isNotBlank()) {
                                                    onSearchQuery(homeQuery)
                                                }
                                            },
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("start_search_input"),
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        if (homeQuery.isNotBlank()) {
                                            onSearchQuery(homeQuery)
                                        }
                                    },
                                    enabled = homeQuery.isNotBlank(),
                                    modifier = Modifier.testTag("start_search_go_button"),
                                ) {
                                    Text(stringResource(R.string.browser_search_cta))
                                }
                            }
                        }
                    }
                }
            }

            // Quick Action Tiles Row (Real Live Status Only)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    QuickActionTile(
                        icon = if (!connectedDeviceName.isNullOrBlank()) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                        title = stringResource(R.string.browser_connect_tv_tile),
                        subtitle = connectedDeviceName ?: stringResource(R.string.browser_connect_tv_idle),
                        highlighted = !connectedDeviceName.isNullOrBlank(),
                        onClick = onOpenCastScreen,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_connect_tv_tile"),
                    )
                    QuickActionTile(
                        icon = Icons.Rounded.VideoLibrary,
                        title = stringResource(R.string.browser_detected_media_tile),
                        subtitle = if (detectedStreamCount > 0) {
                            stringResource(R.string.media_count_subtitle, detectedStreamCount)
                        } else {
                            stringResource(R.string.browser_detected_media_idle)
                        },
                        highlighted = detectedStreamCount > 0,
                        onClick = onOpenMediaScreen,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_detected_media_tile"),
                    )
                }
            }

            // Open Direct Stream URL Primary Action
            item {
                Button(
                    onClick = onOpenDirectUrlDialog,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("start_open_direct_url_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.browser_direct_url_cta))
                }
            }

            // Recent Pages Header
            item {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.browser_recent_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (recentPages.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(R.string.browser_recent_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(recentPages, key = { it.url }) { entry ->
                    Surface(
                        onClick = { onOpenPage(entry.url) },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = extractHostLabel(entry.url),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        textDirection = TextDirection.Ltr,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (highlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (highlighted) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (highlighted) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (highlighted) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createConfiguredWebView(
    context: android.content.Context,
    desktopMode: Boolean,
    onPageStarted: (String) -> Unit,
    onPageFinished: (String, String, Boolean, Boolean) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onNavHistoryChanged: (Boolean, Boolean) -> Unit,
    onPageError: (String) -> Unit,
    onStreamDetected: (String, String?, String?) -> Unit,
    onBlobOrMseDetected: () -> Unit,
): WebView {
    return WebView(context).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            if (desktopMode) {
                userAgentString = DESKTOP_USER_AGENT
                useWideViewPort = true
                loadWithOverviewMode = true
            }
        }

        val blobDetectedCallback = onBlobOrMseDetected
        addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onMediaFound(url: String, title: String?, mime: String?) {
                    post { onStreamDetected(url, title, mime) }
                }

                @JavascriptInterface
                fun onBlobOrMseDetected() {
                    post { blobDetectedCallback() }
                }
            },
            "CastVoicesBridge",
        )

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onProgressChanged(newProgress)
            }
        }

        webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (!url.isNullOrBlank()) {
                    onPageStarted(url)
                }
                if (view != null) {
                    onNavHistoryChanged(view.canGoBack(), view.canGoForward())
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (view != null && !url.isNullOrBlank()) {
                    onPageFinished(
                        url,
                        view.title.orEmpty(),
                        view.canGoBack(),
                        view.canGoForward(),
                    )
                    view.evaluateJavascript(STREAM_INSPECTOR_JS, null)
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString()
                if (!reqUrl.isNullOrBlank() && isLikelyMediaStreamUrl(reqUrl)) {
                    val mime = guessMimeFromUrl(reqUrl)
                    view?.post { onStreamDetected(reqUrl, view.title, mime) }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame == true) {
                    val desc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        error?.description?.toString() ?: "Network error"
                    } else {
                        "Network error"
                    }
                    onPageError(desc)
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val scheme = request?.url?.scheme?.lowercase() ?: return false
                return scheme != "http" && scheme != "https"
            }
        }
    }
}

private fun guessMimeFromUrl(url: String): String? {
    val clean = Uri.parse(url).path?.lowercase().orEmpty()
    return when {
        clean.endsWith(".m3u8") -> "application/x-mpegURL"
        clean.endsWith(".mpd") -> "application/dash+xml"
        clean.endsWith(".mp4") -> "video/mp4"
        clean.endsWith(".webm") -> "video/webm"
        clean.endsWith(".mp3") -> "audio/mpeg"
        clean.endsWith(".aac") -> "audio/aac"
        clean.endsWith(".m4a") -> "audio/mp4"
        clean.endsWith(".ogg") || clean.endsWith(".oga") -> "audio/ogg"
        else -> null
    }
}
