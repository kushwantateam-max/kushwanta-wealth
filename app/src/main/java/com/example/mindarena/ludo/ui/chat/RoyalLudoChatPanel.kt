package com.example.mindarena.ludo.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.PremiumEmptyState
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

private val QUICK_LUDO_EMOJIS = listOf("👏", "👑", "🎲", "🔥", "😅", "🤝", "⚡")
private val QUICK_LUDO_PHRASES = listOf(
    "Play Fast",
    "Nice Move!",
    "Oops!",
    "Your Turn",
    "Close Call!",
    "Good Game!"
)

/**
 * Separated Text & Emoji Chat Panel supporting both Lobby Chat and Floating Active-Match Overlay.
 * Strictly contains NO microphone / voice-chat / audio-recording features.
 */
@Composable
fun RoyalLudoChatPanel(
    title: String,
    subtitle: String,
    messages: List<LudoChatMessage>,
    inputText: String,
    quickEmojisEnabled: Boolean,
    isLoadingOlder: Boolean,
    onInputChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onQuickEmojiClick: (String) -> Unit,
    onQuickPhraseClick: (String) -> Unit,
    onLoadOlder: (() -> Unit)?,
    onReportMessage: ((LudoChatMessage) -> Unit)?,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
    isFloatingOverlay: Boolean = true
) {
    val colors = RoyalLudoTheme.colors
    val listState = rememberLazyListState()

    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val containerShape = if (isFloatingOverlay) {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    } else {
        RoundedCornerShape(20.dp)
    }

    val containerColor = if (isFloatingOverlay) {
        colors.elevatedSurface.copy(alpha = 0.92f)
    } else {
        colors.elevatedSurface
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isFloatingOverlay) {
                    Modifier.heightIn(min = 260.dp, max = 360.dp).imePadding()
                } else {
                    Modifier.heightIn(min = 240.dp, max = 320.dp)
                }
            )
            .testTag("royal_ludo_chat_panel"),
        shape = containerShape,
        color = containerColor,
        border = BorderStroke(1.2.dp, colors.accentBorder),
        shadowElevation = if (isFloatingOverlay) 14.dp else 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
                if (messages.size >= 20 && onLoadOlder != null) {
                    TextButton(
                        onClick = onLoadOlder,
                        enabled = !isLoadingOlder
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Load older messages",
                            tint = colors.accentCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = if (isLoadingOlder) "Loading..." else "Older",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Chat",
                            tint = colors.textPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    PremiumEmptyState(
                        title = "Table Chat Ready",
                        description = "Send a quick phrase, emoji reaction, or friendly message to your table."
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.isSelf) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            if (!msg.isSelf) {
                                PlayerAvatar(
                                    displayName = msg.senderName,
                                    photoUrl = msg.senderPhotoUrl,
                                    size = 28.dp
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (msg.isSelf) colors.accentCyan.copy(alpha = 0.16f) else colors.secondaryGlass,
                                border = BorderStroke(
                                    0.9.dp,
                                    if (msg.isSelf) colors.accentBorder else colors.subtleBorder
                                ),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)) {
                                    val senderHeader = buildString {
                                        append(msg.senderName)
                                        if (msg.senderPlayerId.isNotBlank()) {
                                            append(" (").append(msg.senderPlayerId).append(")")
                                        }
                                        append(" • ").append(msg.timestampLabel)
                                    }
                                    Text(
                                        text = senderHeader,
                                        color = colors.textSecondary,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = msg.messageText,
                                        color = colors.textPrimary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                            if (!msg.isSelf && onReportMessage != null) {
                                IconButton(
                                    onClick = { onReportMessage(msg) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Flag,
                                        contentDescription = "Report message",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Quick Phrases Strip
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(QUICK_LUDO_PHRASES) { phrase ->
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onQuickPhraseClick(phrase) },
                        shape = RoundedCornerShape(999.dp),
                        color = colors.secondaryGlass,
                        border = BorderStroke(0.8.dp, colors.subtleBorder)
                    ) {
                        Text(
                            text = phrase,
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (quickEmojisEnabled) {
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(QUICK_LUDO_EMOJIS) { emoji ->
                        Surface(
                            modifier = Modifier
                                .size(width = 44.dp, height = 36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onQuickEmojiClick(emoji) },
                            shape = RoundedCornerShape(10.dp),
                            color = colors.secondaryGlass,
                            border = BorderStroke(0.8.dp, colors.subtleBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 17.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    singleLine = true,
                    placeholder = { Text("Type message (max 180 chars)...", fontSize = 12.5.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.subtleBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onSendClick),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.accentCyan
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send Chat Message",
                            tint = colors.onAccent
                        )
                    }
                }
            }
        }
    }
}
