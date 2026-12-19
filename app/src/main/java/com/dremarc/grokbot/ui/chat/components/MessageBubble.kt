package com.dremarc.grokbot.ui.chat.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image as ImageIcon
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.dremarc.grokbot.data.voice.VoicePhase
import com.dremarc.grokbot.ui.chat.ToolLine
import com.dremarc.grokbot.ui.chat.ToolLines.splitActions
import com.dremarc.grokbot.ui.components.ZafiroOrb
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.grokbot.domain.model.AttachmentInfo
import com.dremarc.grokbot.domain.model.AttachmentKind
import com.dremarc.grokbot.domain.model.WebSource
import com.dremarc.grokbot.ui.common.copyToClipboard
import com.dremarc.grokbot.ui.common.openUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun UserMessage(
    text: String,
    attachments: List<AttachmentInfo>,
) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                attachments.forEach { AttachmentLabel(it) }
                if (text.isNotBlank()) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
fun AssistantMessage(
    text: String,
    sources: List<WebSource>,
    imagePath: String?,
    isStreaming: Boolean,
    isSpeaking: Boolean,
    onSpeak: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSaveImage: (String) -> Unit,
    toolActivity: List<ToolLine> = emptyList(),
) {
    val context = LocalContext.current
    // Saved answers keep their phone actions as "> ⚡ ..." lines: show them as chips.
    val (savedActions, body) = remember(text) { splitActions(text) }
    val actions = toolActivity.ifEmpty { savedActions }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ZafiroOrb(
                size = 22.dp,
                phase = when {
                    isStreaming -> VoicePhase.Thinking
                    isSpeaking -> VoicePhase.Speaking
                    else -> VoicePhase.Idle
                },
            )
            Text(
                text = "Zafiro",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        actions.forEach { ToolActivityChip(it) }
        if (imagePath != null) {
            GeneratedImage(imagePath)
        }
        if (body.isNotBlank()) {
            MarkdownText(text = if (isStreaming) "$body ▍" else body)
        } else if (isStreaming && imagePath == null && actions.isEmpty()) {
            TypingDots()
        }
        if (sources.isNotEmpty()) {
            SourceChips(sources = sources, onOpen = { openUrl(context, it.url) })
        }
        if (!isStreaming) {
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                SmallAction(Icons.Filled.ContentCopy, "Copiar mensaje") { copyToClipboard(context, body) }
                SmallAction(
                    if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                    if (isSpeaking) "Detener lectura" else "Leer en voz alta",
                    tint = if (isSpeaking) MaterialTheme.colorScheme.primary else null,
                    onClick = if (isSpeaking) onStopSpeaking else onSpeak,
                )
                if (imagePath != null) {
                    SmallAction(Icons.Filled.Download, "Guardar imagen") { onSaveImage(imagePath) }
                }
            }
        }
    }
}

@Composable
private fun SmallAction(
    icon: ImageVector,
    description: String,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ToolActivityChip(line: ToolLine) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (line.failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            when {
                !line.done -> CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                line.failed -> Icon(Icons.Filled.ErrorOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                else -> Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Text(
                text = line.label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, delayMillis = index * 150),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dot$index",
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(alpha)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
    }
}


@Composable
fun SourceChips(
    sources: List<WebSource>,
    onOpen: (WebSource) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        sources.forEach { source ->
            AssistChip(
                onClick = { onOpen(source) },
                label = {
                    Text(text = source.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                leadingIcon = {
                    Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                modifier = Modifier.widthIn(max = 240.dp),
            )
        }
    }
}

@Composable
private fun AttachmentLabel(info: AttachmentInfo) {
    val icon = when (info.kind) {
        AttachmentKind.IMAGE -> Icons.Filled.ImageIcon
        AttachmentKind.PDF -> Icons.Filled.PictureAsPdf
        AttachmentKind.TEXT -> Icons.Filled.Description
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(
            text = info.name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GeneratedImage(path: String) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(path)?.asImageBitmap()
        }
    }
    bitmap?.let { image ->
        Image(
            bitmap = image,
            contentDescription = "Imagen generada",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
        )
    }
}
