package com.example.ui.screens

import android.content.Context
import android.content.ContextWrapper
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.mediarouter.app.MediaRouteChooserDialogFragment
import androidx.mediarouter.media.MediaRouteSelector
import coil.compose.AsyncImage
import com.example.R
import com.example.cast.CastUiState
import com.example.model.CastDevice
import com.example.model.CastFilter
import com.example.model.CastProtocol
import com.example.model.StreamSource
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CastScreen(
    castState: CastUiState,
    currentLocalMedia: StreamSource?,
    routeSelector: MediaRouteSelector?,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onFilterSelected: (CastFilter) -> Unit,
    onConnectDevice: (CastDevice) -> Unit,
    onDisconnectDevice: () -> Unit,
    onCastCurrentMedia: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDirectUrlForCast: () -> Unit,
    onClearError: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_cast_hero_1798201597928)
    } else {
        null
    }

    val connected = castState.connectedDevice

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.cast_screen_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            actions = {
                IconButton(
                    onClick = onOpenDirectUrlForCast,
                    modifier = Modifier.testTag("cast_open_direct_url_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = stringResource(R.string.browser_direct_url_cta),
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("cast_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.action_settings),
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Atmospheric Hero Banner Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 8.5f)
                        .clip(MaterialTheme.shapes.large),
                ) {
                    AsyncImage(
                        model = R.drawable.img_cast_hero_1798201597928,
                        contentDescription = null,
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ObsidianBlack.copy(alpha = 0.90f),
                                        ObsidianBlack.copy(alpha = 0.55f),
                                        Color.Transparent,
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = when {
                                    connected != null -> MaterialTheme.colorScheme.primary
                                    castState.isScanning -> MaterialTheme.colorScheme.primaryContainer
                                    else -> ObsidianBlack.copy(alpha = 0.72f)
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (castState.isScanning) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (connected != null) Icons.Rounded.CastConnected else Icons.Rounded.Radar,
                                            contentDescription = null,
                                            tint = if (connected != null) PureWhite else MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    Text(
                                        text = when {
                                            connected != null -> connected.protocol.name
                                            castState.isScanning -> stringResource(R.string.cast_hero_scanning_title)
                                            else -> "Chromecast · DLNA"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PureWhite,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = when {
                                    connected != null -> stringResource(R.string.cast_hero_connected_title, connected.name)
                                    castState.isScanning -> stringResource(R.string.cast_hero_scanning_title)
                                    else -> stringResource(R.string.cast_hero_idle_title)
                                },
                                style = MaterialTheme.typography.headlineMedium,
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    connected != null -> stringResource(
                                        R.string.cast_hero_connected_subtitle,
                                        connected.protocol.name,
                                    )
                                    castState.isScanning -> stringResource(R.string.cast_hero_scanning_subtitle)
                                    else -> stringResource(R.string.cast_hero_idle_subtitle)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = PureWhite.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Scan & System Picker Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            if (castState.isScanning) onStopScan() else onStartScan()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("cast_scan_button"),
                        colors = if (castState.isScanning) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                    ) {
                        if (castState.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (castState.isScanning) R.string.cast_stop_scan_btn else R.string.cast_scan_btn
                            )
                        )
                    }

                    if (castState.isChromecastSdkReady && routeSelector != null) {
                        OutlinedButton(
                            onClick = {
                                val activity = context.findAppCompatActivity()
                                if (activity != null && !activity.isFinishing) {
                                    val fragment = MediaRouteChooserDialogFragment()
                                    fragment.routeSelector = routeSelector
                                    fragment.show(activity.supportFragmentManager, "cast_route_picker")
                                }
                            },
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("cast_system_picker_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cast,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.cast_system_picker_btn),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Error banner (real Cast/DLNA errors)
            val errorMessage = castState.errorMessage
            if (!errorMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.cast_error_prefix, errorMessage),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onClearError) {
                                Text(
                                    text = stringResource(R.string.action_dismiss),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            }

            // Connected TV Status Card (all playback controls live inside the unified Player screen)
            if (connected != null) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CastConnected,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column {
                                        Text(
                                            text = connected.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = castState.activeCastMedia?.title
                                                ?: stringResource(R.string.cast_connected_badge),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = onDisconnectDevice,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error,
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("cast_disconnect_button"),
                                ) {
                                    Text(stringResource(R.string.cast_disconnect_btn))
                                }
                            }

                            if (castState.activeCastMedia != null) {
                                Button(
                                    onClick = onOpenPlayer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("cast_open_player_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.player_open_player_btn))
                                }
                            } else if (currentLocalMedia != null) {
                                Button(
                                    onClick = onCastCurrentMedia,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("cast_send_current_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Cast,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.cast_send_current_btn))
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.cast_no_media_to_cast),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Protocol Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.cast_devices_header, castState.visibleDevices.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = castState.filter == CastFilter.ALL,
                            onClick = { onFilterSelected(CastFilter.ALL) },
                            label = { Text(stringResource(R.string.cast_filter_all)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.testTag("cast_filter_all_chip"),
                        )
                        FilterChip(
                            selected = castState.filter == CastFilter.CHROMECAST,
                            onClick = { onFilterSelected(CastFilter.CHROMECAST) },
                            label = { Text(stringResource(R.string.cast_filter_chromecast)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.testTag("cast_filter_chromecast_chip"),
                        )
                        FilterChip(
                            selected = castState.filter == CastFilter.DLNA,
                            onClick = { onFilterSelected(CastFilter.DLNA) },
                            label = { Text(stringResource(R.string.cast_filter_dlna)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.testTag("cast_filter_dlna_chip"),
                        )
                    }
                }
            }

            // Real Discovered Devices OR Honest Empty State
            if (castState.visibleDevices.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (castState.isWifiConnected) Icons.Rounded.Tv else Icons.Rounded.WifiOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp),
                            )
                            Text(
                                text = stringResource(R.string.cast_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = when {
                                    !castState.isWifiConnected -> stringResource(R.string.cast_empty_no_wifi)
                                    castState.allDevices.isNotEmpty() && castState.filter != CastFilter.ALL -> {
                                        stringResource(R.string.cast_empty_filtered, castState.filter.name)
                                    }
                                    else -> stringResource(R.string.cast_empty_wifi)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                items(castState.visibleDevices, key = { "${it.protocol}:${it.id}" }) { device ->
                    val isThisConnected = connected?.id == device.id && connected.protocol == device.protocol
                    DeviceCard(
                        device = device,
                        isConnected = isThisConnected,
                        isConnecting = castState.isConnecting && isThisConnected,
                        onConnect = { onConnectDevice(device) },
                        onDisconnect = onDisconnectDevice,
                    )
                }
            }

            // Real Protocol Diagnostics Card (no fake readiness!)
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.cast_diagnostics_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        DiagnosticRow(
                            icon = Icons.Rounded.Cast,
                            title = stringResource(R.string.cast_diag_chromecast),
                            status = stringResource(
                                if (castState.isChromecastSdkReady) {
                                    R.string.cast_diag_cast_ready
                                } else {
                                    R.string.cast_diag_cast_unavailable
                                }
                            ),
                            isOk = castState.isChromecastSdkReady,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DiagnosticRow(
                            icon = Icons.Rounded.Router,
                            title = stringResource(R.string.cast_diag_dlna),
                            status = stringResource(
                                if (castState.isDlnaScanning) {
                                    R.string.cast_diag_dlna_scanning
                                } else {
                                    R.string.cast_diag_dlna_ready
                                }
                            ),
                            isOk = castState.isWifiConnected,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DiagnosticRow(
                            icon = if (castState.isWifiConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                            title = stringResource(R.string.cast_diag_wifi),
                            status = if (castState.isWifiConnected) {
                                stringResource(
                                    R.string.cast_diag_wifi_connected,
                                    castState.localIpAddress ?: "LAN",
                                )
                            } else {
                                stringResource(R.string.cast_diag_wifi_disconnected)
                            },
                            isOk = castState.isWifiConnected,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(
    device: CastDevice,
    isConnected: Boolean,
    isConnecting: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isConnected) 1.5.dp else 1.dp,
            color = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cast_device_card_${device.protocol.name.lowercase()}"),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = if (isConnected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (device.protocol == CastProtocol.CHROMECAST) {
                            Icons.Rounded.Cast
                        } else {
                            Icons.Rounded.Tv
                        },
                        contentDescription = null,
                        tint = if (isConnected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = device.protocol.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = device.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!device.hostAddress.isNullOrBlank()) {
                    Text(
                        text = device.hostAddress,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            textDirection = TextDirection.Ltr,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isConnected) {
                OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(stringResource(R.string.cast_disconnect_btn))
                }
            } else {
                Button(
                    onClick = onConnect,
                    enabled = !isConnecting,
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(
                        stringResource(
                            if (isConnecting) R.string.cast_connecting_badge else R.string.cast_connect_btn
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    status: String,
    isOk: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (isOk) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
        )
    }
}

private tailrec fun Context.findAppCompatActivity(): AppCompatActivity? = when (this) {
    is AppCompatActivity -> this
    is ContextWrapper -> baseContext.findAppCompatActivity()
    else -> null
}
