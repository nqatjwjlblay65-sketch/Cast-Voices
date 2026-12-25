package com.example.ui.screens

import android.view.ViewGroup
import android.widget.FrameLayout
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.cast.CastUiState
import com.example.model.CastProtocol
import com.example.model.MediaTrackKind
import com.example.model.MediaTrackOption
import com.example.model.PlaybackSnapshot
import com.example.model.PlaybackStatus
import com.example.ui.components.extractHostLabel
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    playbackState: PlaybackSnapshot,
    castState: CastUiState,
    playerRef: Player?,
    onTogglePlayPause: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onStopPlayback: () -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSelectSubtitleTrack: (MediaTrackOption?) -> Unit,
    onSelectAudioTrack: (MediaTrackOption) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onOpenCastScreen: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenDirectUrlDialog: () -> Unit,
    onClearError: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val connectedDevice = castState.connectedDevice
    val isRemoteActive = connectedDevice != null && castState.activeCastMedia != null
    val activeMedia = if (isRemoteActive) castState.activeCastMedia else playbackState.currentMedia
    val status = if (isRemoteActive) castState.remoteStatus else playbackState.status
    val isPlaying = if (isRemoteActive) castState.isRemotePlaying else playbackState.isPlaying
    val isBuffering = if (isRemoteActive) castState.isRemoteBuffering else playbackState.isBuffering
    val positionMs = if (isRemoteActive) castState.remotePositionMs else playbackState.positionMs
    val durationMs = if (isRemoteActive) castState.remoteDurationMs else playbackState.durationMs
    val volume = if (isRemoteActive) castState.remoteVolume else playbackState.volume
    val isMuted = if (isRemoteActive) castState.isRemoteMuted else playbackState.isMuted
    val supportsVolume = if (isRemoteActive) castState.supportsVolumeControl else true
    val supportsSubtitles = if (isRemoteActive) castState.supportsSubtitleSelection else true
    val supportsAudioTracks = if (isRemoteActive) castState.supportsAudioTrackSelection else true
    val subtitleTracks = if (isRemoteActive) castState.subtitleTracks else playbackState.subtitleTracks
    val audioTracks = if (isRemoteActive) castState.audioTracks else playbackState.audioTracks
    val isDlnaActive = isRemoteActive && connectedDevice?.protocol == CastProtocol.DLNA
    val hasActiveSubtitle = subtitleTracks.any { it.isSelected }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var isDraggingVolume by remember { mutableStateOf(false) }
    var draftVolume by remember { mutableFloatStateOf(volume) }
    var activeTrackSheet by remember { mutableStateOf<MediaTrackKind?>(null) }

    val statusText = when (status) {
        PlaybackStatus.PLAYING -> stringResource(R.string.player_status_playing)
        PlaybackStatus.PAUSED -> stringResource(R.string.player_status_paused)
        PlaybackStatus.BUFFERING -> stringResource(R.string.player_status_buffering)
        PlaybackStatus.LOADING -> stringResource(R.string.player_status_loading)
        PlaybackStatus.STOPPED -> stringResource(R.string.player_status_stopped)
        PlaybackStatus.ENDED -> stringResource(R.string.player_status_ended)
        PlaybackStatus.IDLE -> stringResource(R.string.player_status_idle)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = if (isRemoteActive) {
                            connectedDevice?.name.orEmpty()
                        } else {
                            stringResource(R.string.player_title)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isRemoteActive) {
                        Text(
                            text = "${connectedDevice?.protocol?.name} · $statusText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = onOpenDirectUrlDialog,
                    modifier = Modifier.testTag("player_open_url_dialog_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = stringResource(R.string.player_enter_url_btn),
                    )
                }
                IconButton(
                    onClick = onOpenCastScreen,
                    modifier = Modifier.testTag("player_top_cast_button"),
                ) {
                    Icon(
                        imageVector = if (connectedDevice != null) {
                            Icons.Rounded.CastConnected
                        } else {
                            Icons.Rounded.Cast
                        },
                        contentDescription = stringResource(R.string.nav_cast),
                        tint = if (connectedDevice != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("player_settings_button"),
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
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (activeMedia == null) {
                item {
                    EmptyPlayerCard(
                        onOpenBrowser = onOpenBrowser,
                        onOpenDirectUrlDialog = onOpenDirectUrlDialog,
                    )
                }
            } else {
                // 16:9 Cinema Viewport / Connected TV Stage
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(
                            1.dp,
                            if (isRemoteActive) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(MaterialTheme.shapes.large),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (!isRemoteActive && !activeMedia.isAudioOnly && playerRef != null) {
                                AndroidView(
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            useController = false
                                            layoutParams = FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                            )
                                            player = playerRef
                                        }
                                    },
                                    update = { view ->
                                        if (view.player !== playerRef) {
                                            view.player = playerRef
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                val stageBrush = Brush.radialGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                                        MaterialTheme.colorScheme.surfaceContainerLowest,
                                    )
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(stageBrush),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(20.dp),
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            border = BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                            ),
                                            modifier = Modifier.size(64.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isRemoteActive) {
                                                        Icons.Rounded.Tv
                                                    } else {
                                                        Icons.Rounded.GraphicEq
                                                    },
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(32.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (isRemoteActive) {
                                                stringResource(
                                                    R.string.player_casting_to,
                                                    connectedDevice?.name.orEmpty(),
                                                )
                                            } else {
                                                stringResource(R.string.player_playing_local)
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                                        ) {
                                            Text(
                                                text = statusText,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isPlaying) {
                                                    MaterialTheme.colorScheme.secondary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (isBuffering && !isRemoteActive) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.45f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }

                // Title, Host & Synchronized Status
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = activeMedia.title.ifBlank { stringResource(R.string.player_unknown_media) },
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isPlaying) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            ) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isPlaying) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Text(
                                text = extractHostLabel(activeMedia.url),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    textDirection = TextDirection.Ltr,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Error Banner (real TV or local errors)
                val errMsg = if (isRemoteActive) castState.errorMessage else playbackState.errorMessage
                if (!errMsg.isNullOrBlank()) {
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
                                Text(
                                    text = stringResource(R.string.player_error_prefix, errMsg),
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

                // Scrub Seek Bar + Timecodes
                item {
                    val displayFraction = if (isScrubbing) {
                        scrubFraction
                    } else if (durationMs > 0L) {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val displayPosMs = if (isScrubbing && durationMs > 0L) {
                        (scrubFraction * durationMs).toLong()
                    } else {
                        positionMs
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Slider(
                            value = displayFraction,
                            enabled = durationMs > 0L && (isRemoteActive || !playbackState.isLive),
                            onValueChange = { fraction ->
                                isScrubbing = true
                                scrubFraction = fraction
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    onSeekTo((scrubFraction * durationMs).toLong())
                                }
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ),
                            modifier = Modifier.testTag("player_seek_slider"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatDurationMs(displayPosMs),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (playbackState.isLive && !isRemoteActive) {
                                    stringResource(R.string.player_live_stream)
                                } else {
                                    formatDurationMs(durationMs)
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (playbackState.isLive && !isRemoteActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }

                // Primary Transport Cluster (Rewind 10s · Play/Pause · Forward 10s)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = onSeekBack,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .size(60.dp)
                                .testTag("player_seek_back_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = stringResource(R.string.player_seek_back),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }

                        Surface(
                            onClick = onTogglePlayPause,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .size(78.dp)
                                .testTag("player_play_pause_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isBuffering) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(34.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(
                                            if (isPlaying) R.string.player_pause else R.string.player_play
                                        ),
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = onSeekForward,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .size(60.dp)
                                .testTag("player_seek_forward_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = stringResource(R.string.player_seek_forward),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                    }
                }

                // Secondary Controls Row (Mute · Subtitles · Audio Track · Stop)
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PlayerActionButton(
                                    icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    label = stringResource(if (isMuted) R.string.player_unmute else R.string.player_mute),
                                    highlighted = isMuted,
                                    enabled = supportsVolume,
                                    onClick = onToggleMute,
                                    testTag = "player_mute_button",
                                )
                                PlayerActionButton(
                                    icon = Icons.Rounded.ClosedCaption,
                                    label = stringResource(R.string.player_subtitles_btn),
                                    highlighted = hasActiveSubtitle,
                                    enabled = true,
                                    onClick = { activeTrackSheet = MediaTrackKind.SUBTITLE },
                                    testTag = "player_subtitles_button",
                                )
                                PlayerActionButton(
                                    icon = Icons.Rounded.Audiotrack,
                                    label = stringResource(R.string.player_audio_track_btn),
                                    highlighted = audioTracks.size > 1,
                                    enabled = true,
                                    onClick = { activeTrackSheet = MediaTrackKind.AUDIO },
                                    testTag = "player_audio_tracks_button",
                                )
                                PlayerActionButton(
                                    icon = Icons.Rounded.Stop,
                                    label = stringResource(R.string.player_stop),
                                    highlighted = false,
                                    tint = MaterialTheme.colorScheme.error,
                                    enabled = true,
                                    onClick = onStopPlayback,
                                    testTag = "player_stop_button",
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Inline Volume Slider (controls real TV or local volume)
                            val shownVolume = if (isDraggingVolume) draftVolume else if (isMuted) 0f else volume
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                IconButton(
                                    onClick = onToggleMute,
                                    enabled = supportsVolume,
                                    modifier = Modifier.testTag("player_volume_mute_icon"),
                                ) {
                                    Icon(
                                        imageVector = if (isMuted || shownVolume == 0f) {
                                            Icons.AutoMirrored.Rounded.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Rounded.VolumeUp
                                        },
                                        contentDescription = stringResource(
                                            if (isMuted) R.string.player_unmute else R.string.player_mute
                                        ),
                                        tint = if (isMuted) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                Slider(
                                    value = shownVolume,
                                    enabled = supportsVolume,
                                    onValueChange = { v ->
                                        isDraggingVolume = true
                                        draftVolume = v
                                    },
                                    onValueChangeFinished = {
                                        isDraggingVolume = false
                                        onVolumeChange(draftVolume)
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("player_volume_slider"),
                                )
                                Text(
                                    text = "${(shownVolume * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(42.dp),
                                    textAlign = TextAlign.End,
                                )
                            }

                            if (!supportsVolume) {
                                Text(
                                    text = stringResource(R.string.player_volume_unsupported),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Local playback speed selector (shown only when playing locally)
                if (!isRemoteActive) {
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                                val label = if (speed == 1.0f) "1x" else "${speed}x"
                                FilterChip(
                                    selected = playbackState.playbackSpeed == speed,
                                    onClick = { onSpeedSelected(speed) },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                            ),
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                    modifier = Modifier.testTag("player_speed_${label}_chip"),
                                )
                            }
                        }
                    }
                }

                // Cast destination action (only when not already casting)
                if (!isRemoteActive) {
                    item {
                        Button(
                            onClick = onOpenCastScreen,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("player_send_to_tv_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cast,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.player_cast_action))
                        }
                    }
                }
            }
        }
    }

    val openSheetKind = activeTrackSheet
    if (openSheetKind != null) {
        TrackSelectionSheet(
            kind = openSheetKind,
            tracks = if (openSheetKind == MediaTrackKind.SUBTITLE) subtitleTracks else audioTracks,
            isSupported = if (openSheetKind == MediaTrackKind.SUBTITLE) supportsSubtitles else supportsAudioTracks,
            isDlna = isDlnaActive,
            onDismiss = { activeTrackSheet = null },
            onSelectSubtitle = { option ->
                onSelectSubtitleTrack(option)
                activeTrackSheet = null
            },
            onSelectAudio = { option ->
                onSelectAudioTrack(option)
                activeTrackSheet = null
            },
        )
    }
}

@Composable
private fun PlayerActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    tint: androidx.compose.ui.graphics.Color? = null,
) {
    val contentTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        tint != null -> tint
        highlighted -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        } else {
            androidx.compose.ui.graphics.Color.Transparent
        },
        modifier = Modifier.testTag(testTag),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentTint,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackSelectionSheet(
    kind: MediaTrackKind,
    tracks: List<MediaTrackOption>,
    isSupported: Boolean,
    isDlna: Boolean,
    onDismiss: () -> Unit,
    onSelectSubtitle: (MediaTrackOption?) -> Unit,
    onSelectAudio: (MediaTrackOption) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val titleRes = if (kind == MediaTrackKind.SUBTITLE) {
        R.string.player_subtitles_title
    } else {
        R.string.player_audio_tracks_title
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleLarge,
            )

            if (!isSupported && isDlna) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.player_tracks_dlna_unsupported),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (tracks.isEmpty()) {
                Text(
                    text = stringResource(
                        if (kind == MediaTrackKind.SUBTITLE) {
                            R.string.player_no_subtitles_available
                        } else {
                            R.string.player_no_audio_tracks_available
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (kind == MediaTrackKind.SUBTITLE) {
                        val noneSelected = tracks.none { it.isSelected }
                        item {
                            TrackOptionRow(
                                label = stringResource(R.string.player_track_off),
                                isSelected = noneSelected,
                                onClick = { onSelectSubtitle(null) },
                            )
                        }
                    }
                    items(tracks, key = { it.id }) { track ->
                        TrackOptionRow(
                            label = track.label,
                            subtitle = track.language?.uppercase(),
                            isSelected = track.isSelected,
                            onClick = {
                                if (kind == MediaTrackKind.SUBTITLE) {
                                    onSelectSubtitle(track)
                                } else {
                                    onSelectAudio(track)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank() && !label.equals(subtitle, ignoreCase = true)) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun EmptyPlayerCard(
    onOpenBrowser: () -> Unit,
    onOpenDirectUrlDialog: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(68.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.player_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.player_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onOpenBrowser,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("player_empty_open_browser_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.player_open_browser_btn))
            }
            OutlinedButton(
                onClick = onOpenDirectUrlDialog,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("player_empty_load_url_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.player_enter_url_btn))
            }
        }
    }
}
