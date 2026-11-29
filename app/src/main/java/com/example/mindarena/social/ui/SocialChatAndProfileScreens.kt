package com.example.mindarena.social.ui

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.social.domain.SocialDirectMessage
import com.example.mindarena.social.domain.SocialFriend
import com.example.mindarena.social.domain.SocialPureRules
import com.example.mindarena.social.viewmodel.SocialReportTarget
import com.example.mindarena.social.viewmodel.SocialUiState

@Composable
fun SocialFriendProfileScreen(
    friendUid: String,
    uiState: SocialUiState,
    onOpenChat: (String) -> Unit,
    onOpenPlayInvite: (SocialFriend) -> Unit,
    onSpectateFriend: (SocialFriend) -> Unit,
    onRemoveFriend: (SocialFriend) -> Unit,
    onToggleMute: (SocialFriend) -> Unit,
    onBlockFriend: (SocialFriend) -> Unit,
    onReportFriend: (SocialReportTarget) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val friend = uiState.friends.firstOrNull { it.uid == friendUid }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("social_friend_profile_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            SocialTopBar(
                title = "Friend Profile",
                subtitle = friend?.playerId,
                onBack = onBack
            )

            if (friend == null) {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    RoyalGameCard {
                        Text("Friend Record Unavailable", color = colors.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("This player is no longer in your friends list.", color = colors.textSecondary, fontSize = 13.sp)
                    }
                }
                return@Column
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    RoyalGameCard(highlightBorder = colors.accentBorder) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            PlayerAvatar(
                                displayName = friend.displayName,
                                photoUrl = friend.photoUrl,
                                size = 78.dp,
                                isOnline = friend.presence.isOnline
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = friend.displayName,
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "${friend.playerId} • Arena Level ${friend.arenaLevel}",
                                color = colors.accentCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            SocialPresenceBadge(presence = friend.presence)
                            if (friend.addedAt > 0L) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Friends since ${SocialPureRules.formatLocalDateTime(friend.addedAt)}",
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }
                }

                if (!friend.isBlocked) {
                    item {
                        RoyalGameCard {
                            Text(
                                text = "ACTIONS",
                                color = colors.goldAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RoyalPrimaryButton(
                                    text = "Message",
                                    icon = Icons.AutoMirrored.Filled.Chat,
                                    onClick = { onOpenChat(friend.uid) },
                                    modifier = Modifier.weight(1f),
                                    testTag = "profile_message_friend_btn"
                                )
                                RoyalPrimaryButton(
                                    text = "Invite",
                                    icon = Icons.Default.SportsEsports,
                                    enabled = friend.presence.isOnline,
                                    useGoldStyle = true,
                                    onClick = { onOpenPlayInvite(friend) },
                                    modifier = Modifier.weight(1f),
                                    testTag = "profile_invite_friend_btn"
                                )
                            }
                            if (friend.canSpectate) {
                                Spacer(modifier = Modifier.height(10.dp))
                                RoyalPrimaryButton(
                                    text = "Spectate Live Match (${friend.presence.currentGameLabel})",
                                    icon = Icons.Default.RemoveRedEye,
                                    useGoldStyle = true,
                                    onClick = { onSpectateFriend(friend) },
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "profile_spectate_friend_btn"
                                )
                            } else if (!friend.spectateReason.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Spectate: ${friend.spectateReason}",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    RoyalGameCard {
                        Text(
                            text = "SAFETY & MANAGEMENT",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        RoyalSecondaryButton(
                            text = if (friend.isMuted) "Unmute Notifications" else "Mute Conversation",
                            icon = if (friend.isMuted) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            onClick = { onToggleMute(friend) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "profile_mute_friend_btn"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        RoyalSecondaryButton(
                            text = "Remove Friend",
                            icon = Icons.Default.PersonRemove,
                            borderColor = colors.danger.copy(alpha = 0.55f),
                            onClick = { onRemoveFriend(friend) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "profile_remove_friend_btn"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        RoyalSecondaryButton(
                            text = "Block User",
                            icon = Icons.Default.Block,
                            borderColor = colors.danger.copy(alpha = 0.7f),
                            onClick = { onBlockFriend(friend) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "profile_block_friend_btn"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        RoyalSecondaryButton(
                            text = "Report Player",
                            icon = Icons.Default.Flag,
                            borderColor = colors.goldBorder,
                            onClick = {
                                onReportFriend(
                                    SocialReportTarget(
                                        uid = friend.uid,
                                        displayName = friend.displayName,
                                        contextType = "FRIEND_PROFILE"
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "profile_report_friend_btn"
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SocialDirectChatScreen(
    otherUid: String,
    uiState: SocialUiState,
    onDraftChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onRetryFailed: (SocialDirectMessage) -> Unit,
    onOpenFriendProfile: (String) -> Unit,
    onOpenPlayInvite: (SocialFriend) -> Unit,
    onToggleMute: (SocialFriend) -> Unit,
    onBlockFriend: (SocialFriend) -> Unit,
    onReportTarget: (SocialReportTarget) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val selfUid = uiState.profile?.uid.orEmpty()
    val friend = uiState.friends.firstOrNull { it.uid == otherUid }
    val convSummary = uiState.conversations.firstOrNull { it.otherUid == otherUid }
    val displayName = friend?.displayName ?: convSummary?.otherName ?: "Friend"
    val playerId = friend?.playerId ?: convSummary?.otherPlayerId ?: "KSH-000000"
    val isBlocked = friend?.isBlocked == true || convSummary?.isBlocked == true
    val canSend = friend != null && !isBlocked
    var showMenu by remember { mutableStateOf(false) }

    val combinedMessages = remember(uiState.activeChatMessages, uiState.failedLocalMessages, otherUid, selfUid) {
        val convId = if (selfUid.isNotBlank()) SocialPureRules.conversationId(selfUid, otherUid) else ""
        (uiState.activeChatMessages + uiState.failedLocalMessages.filter { it.conversationId == convId })
            .sortedBy { it.createdAt }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(combinedMessages.size) {
        if (combinedMessages.isNotEmpty()) {
            listState.animateScrollToItem(combinedMessages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("social_direct_chat_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            SocialTopBar(
                title = displayName,
                subtitle = when {
                    uiState.isOtherTyping -> "Typing..."
                    friend?.presence?.isOnline == true -> "$playerId • ${friend.presence.activityStatus.label}"
                    else -> "$playerId • Offline"
                },
                onBack = onBack,
                actions = {
                    if (friend != null && friend.presence.isOnline && !isBlocked) {
                        IconButton(
                            onClick = { onOpenPlayInvite(friend) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SportsEsports,
                                contentDescription = "Invite to Play",
                                tint = colors.goldAccent
                            )
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("direct_chat_menu_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Chat Options",
                                tint = colors.textPrimary
                            )
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (friend != null) {
                                DropdownMenuItem(
                                    text = { Text("View Profile") },
                                    onClick = {
                                        showMenu = false
                                        onOpenFriendProfile(friend.uid)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (friend.isMuted) "Unmute Chat" else "Mute Chat") },
                                    onClick = {
                                        showMenu = false
                                        onToggleMute(friend)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Block User") },
                                    onClick = {
                                        showMenu = false
                                        onBlockFriend(friend)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Report Conversation") },
                                onClick = {
                                    showMenu = false
                                    onReportTarget(
                                        SocialReportTarget(
                                            uid = otherUid,
                                            displayName = displayName,
                                            contextType = "DIRECT_CHAT"
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (combinedMessages.isEmpty()) {
                    item {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Private messages with $displayName are persisted in your Kushwanta account. Say hello or send a match invite!",
                                color = colors.textSecondary,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                } else {
                    items(combinedMessages, key = { it.messageId }) { msg ->
                        val isMine = msg.senderUid == selfUid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (isMine) 16.dp else 4.dp,
                                    bottomEnd = if (isMine) 4.dp else 16.dp
                                ),
                                color = if (isMine) colors.accentCyan.copy(alpha = 0.16f) else colors.elevatedSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isMine) colors.accentBorder else colors.subtleBorder
                                ),
                                modifier = Modifier.widthIn(max = 290.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = msg.text,
                                        color = colors.textPrimary,
                                        fontSize = 13.5.sp,
                                        lineHeight = 18.sp
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = SocialPureRules.formatLocalTime(msg.createdAt),
                                            color = colors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                        if (isMine) {
                                            SocialDeliveryReceiptChip(
                                                status = msg.status,
                                                onRetry = if (msg.status == com.example.mindarena.social.domain.SocialDeliveryStatus.FAILED) {
                                                    { onRetryFailed(msg) }
                                                } else null
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.isOtherTyping) {
                Text(
                    text = "$displayName is typing...",
                    color = colors.accentCyan,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.Start)
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                )
            }

            if (!canSend) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.secondaryGlass,
                    border = BorderStroke(1.dp, colors.subtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (isBlocked) {
                            "Messaging disabled because a user block is active."
                        } else {
                            "You can only send direct messages to accepted friends."
                        },
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.chatDraft,
                        onValueChange = onDraftChange,
                        placeholder = { Text("Message $displayName...", color = colors.textSecondary, fontSize = 13.sp) },
                        maxLines = 3,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { onSendMessage() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.subtleBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("direct_chat_input")
                    )
                    Surface(
                        onClick = onSendMessage,
                        enabled = uiState.chatDraft.isNotBlank() && !uiState.isSendingMessage,
                        shape = CircleShape,
                        color = if (uiState.chatDraft.isNotBlank()) colors.accentCyan else colors.secondaryGlass,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("direct_chat_send_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Direct Message",
                                tint = if (uiState.chatDraft.isNotBlank()) colors.onAccent else colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
