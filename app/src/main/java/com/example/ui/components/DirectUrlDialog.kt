package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.StreamSource
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun DirectUrlDialog(
    initialCastAction: Boolean,
    onDismiss: () -> Unit,
    onPlayStream: (StreamSource) -> Unit,
    onCastStream: (StreamSource) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var urlText by remember { mutableStateOf("") }
    var titleText by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    fun buildSourceOrNull(): StreamSource? {
        val trimmed = urlText.trim()
        if (!isValidHttpUrl(trimmed)) {
            showError = true
            return null
        }
        val title = titleText.trim().ifBlank {
            trimmed.substringAfterLast('/').substringBefore('?').ifBlank { trimmed }
        }
        return StreamSource(
            url = trimmed,
            title = title,
            isAudioOnly = isLikelyAudioUrl(trimmed),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.player_url_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = urlText,
                    onValueChange = {
                        urlText = it
                        if (showError) showError = false
                    },
                    label = { Text(stringResource(R.string.player_url_dialog_hint)) },
                    singleLine = true,
                    isError = showError,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        textDirection = TextDirection.Ltr,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) {
                                    urlText = pasted
                                    showError = false
                                }
                            },
                            modifier = Modifier.testTag("paste_stream_url_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = stringResource(R.string.action_paste),
                            )
                        }
                    },
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.player_url_invalid)) }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_url_input"),
                )
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text(stringResource(R.string.player_url_dialog_title_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_url_title_input"),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!initialCastAction) {
                    TextButton(
                        onClick = {
                            buildSourceOrNull()?.let {
                                onCastStream(it)
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("direct_url_cast_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cast,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.browser_stream_cast))
                    }
                    Button(
                        onClick = {
                            buildSourceOrNull()?.let {
                                onPlayStream(it)
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("direct_url_play_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.browser_stream_play))
                    }
                } else {
                    Button(
                        onClick = {
                            buildSourceOrNull()?.let {
                                onCastStream(it)
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("direct_url_cast_confirm_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cast,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.browser_stream_cast))
                    }
                }
            }
        },
    )
}
