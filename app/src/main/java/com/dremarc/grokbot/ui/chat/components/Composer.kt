package com.dremarc.grokbot.ui.chat.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dremarc.grokbot.domain.model.Attachment
import com.dremarc.grokbot.ui.theme.ZafiroColors

/**
 * Bottom input bar: a rounded "pill" with attach menu, text field and one main action
 * that changes with context (conversation mode, send, or stop).
 */
@Composable
fun Composer(
    draft: String,
    onDraftChange: (String) -> Unit,
    attachments: List<Attachment>,
    onRemoveAttachment: (Int) -> Unit,
    webSearchEnabled: Boolean,
    onToggleWebSearch: (Boolean) -> Unit,
    isStreaming: Boolean,
    isGeneratingImage: Boolean,
    isListening: Boolean,
    micLevel: Float,
    onAttachGallery: () -> Unit,
    onAttachCamera: () -> Unit,
    onAttachDocument: () -> Unit,
    onMicClick: () -> Unit,
    onConversationClick: () -> Unit,
    onImageClick: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    var attachMenuOpen by remember { mutableStateOf(false) }
    val canSend = draft.isNotBlank() || attachments.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = webSearchEnabled,
                onClick = { onToggleWebSearch(!webSearchEnabled) },
                label = { Text("Búsqueda web") },
                leadingIcon = {
                    Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
            attachments.forEachIndexed { index, attachment ->
                InputChip(
                    selected = false,
                    onClick = { onRemoveAttachment(index) },
                    label = { Text(attachment.name, maxLines = 1) },
                    trailingIcon = {
                        Icon(Icons.Filled.Close, contentDescription = "Quitar adjunto", modifier = Modifier.size(16.dp))
                    },
                    shape = RoundedCornerShape(50),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Box {
                    IconButton(onClick = { attachMenuOpen = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "Adjuntar o crear")
                    }
                    DropdownMenu(expanded = attachMenuOpen, onDismissRequest = { attachMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Imagen de la galería") },
                            leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null) },
                            onClick = {
                                attachMenuOpen = false
                                onAttachGallery()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Hacer una foto") },
                            leadingIcon = { Icon(Icons.Filled.PhotoCamera, contentDescription = null) },
                            onClick = {
                                attachMenuOpen = false
                                onAttachCamera()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("PDF o archivo de texto") },
                            leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                            onClick = {
                                attachMenuOpen = false
                                onAttachDocument()
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Generar imagen (/imagine)") },
                            leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                            enabled = !isGeneratingImage,
                            onClick = {
                                attachMenuOpen = false
                                onImageClick()
                            },
                        )
                    }
                }

                TextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = {
                        Text(if (isListening) "Te escucho…" else "Pregúntale a Zafiro")
                    },
                    maxLines = 6,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )

                // Dictation mic: grows with your voice while it listens.
                val micScale by animateFloatAsState(
                    targetValue = if (isListening) 1f + micLevel * 0.35f else 1f,
                    animationSpec = tween(100),
                    label = "mic",
                )
                IconButton(onClick = onMicClick, modifier = Modifier.scale(micScale)) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = if (isListening) "Detener dictado" else "Dictar por voz",
                        tint = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val mode = when {
                    isStreaming -> MainAction.Stop
                    canSend -> MainAction.Send
                    else -> MainAction.Talk
                }
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
                    label = "main-action",
                ) { action ->
                    MainActionButton(
                        action = action,
                        onClick = when (action) {
                            MainAction.Stop -> onStop
                            MainAction.Send -> onSend
                            MainAction.Talk -> onConversationClick
                        },
                    )
                }
            }
        }
    }
}

private enum class MainAction { Talk, Send, Stop }

@Composable
private fun MainActionButton(action: MainAction, onClick: () -> Unit) {
    val (icon, description) = when (action) {
        MainAction.Talk -> Icons.Filled.GraphicEq to "Hablar con Zafiro (modo conversación)"
        MainAction.Send -> Icons.AutoMirrored.Filled.Send to "Enviar"
        MainAction.Stop -> Icons.Filled.Stop to "Detener respuesta"
    }
    Box(
        modifier = Modifier
            .padding(4.dp)
            .size(44.dp)
            .clip(CircleShape)
            .background(
                if (action == MainAction.Stop) {
                    androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.surfaceVariant)
                } else {
                    ZafiroColors.brand
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = if (action == MainAction.Stop) MaterialTheme.colorScheme.onSurface else Color.White,
            )
        }
    }
}
