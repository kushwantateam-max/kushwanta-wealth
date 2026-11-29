package com.example.mindarena.social.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.social.domain.SocialBlockedUser
import com.example.mindarena.social.domain.SocialDestination
import com.example.mindarena.social.domain.SocialInvitePrivacy
import com.example.mindarena.social.domain.SocialMessagingPrivacy
import com.example.mindarena.social.domain.SocialMutedConversation
import com.example.mindarena.social.domain.SocialNotification
import com.example.mindarena.social.domain.SocialNotificationType
import com.example.mindarena.social.domain.SocialPrivacySettings
import com.example.mindarena.social.domain.SocialPureRules
import com.example.mindarena.social.domain.SocialReportReason
import com.example.mindarena.social.domain.SocialSpectatorPrivacy
import com.example.mindarena.social.viewmodel.SocialReportTarget
import com.example.mindarena.social.viewmodel.SocialUiState

@Composable
fun SocialNotificationsScreen(
    notifications: List<SocialNotification>,
    onNotificationClick: (SocialNotification) -> Unit,
    onMarkAllRead: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("social_notifications_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 600.dp)) {
            SocialTopBar(
                title = "Social Notifications",
                subtitle = "${notifications.count { !it.isRead }} unread",
                onBack = onBack,
                actions = {
                    if (notifications.any { !it.isRead }) {
                        Surface(
                            onClick = onMarkAllRead,
                            shape = RoundedCornerShape(12.dp),
                            color = colors.accentCyan.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, colors.accentBorder),
                            modifier = Modifier.padding(end = 8.dp).testTag("mark_all_notifs_read_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                                Text("Read All", color = colors.accentCyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (notifications.isEmpty()) {
                    item {
                        RoyalGameCard {
                            Text("All Caught Up", color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Friend requests, direct messages, play invitations, and spectator updates will appear here in real time.",
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                } else {
                    items(notifications, key = { it.notificationId }) { notif ->
                        val icon = when (notif.type) {
                            SocialNotificationType.FRIEND_REQUEST_RECEIVED,
                            SocialNotificationType.FRIEND_REQUEST_ACCEPTED -> Icons.Default.PersonAdd
                            SocialNotificationType.NEW_DIRECT_MESSAGE -> Icons.AutoMirrored.Filled.Chat
                            SocialNotificationType.PLAY_INVITATION_RECEIVED,
                            SocialNotificationType.PLAY_INVITATION_RESPONSE -> Icons.Default.SportsEsports
                            SocialNotificationType.SPECTATOR_JOINED,
                            SocialNotificationType.SPECTATOR_LEFT,
                            SocialNotificationType.SPECTATOR_PERMISSION_CHANGED -> Icons.Default.RemoveRedEye
                        }
                        val tint = if (!notif.isRead) colors.accentCyan else colors.textSecondary
                        RoyalGameCard(
                            highlightBorder = if (!notif.isRead) colors.accentBorder else null,
                            onClick = { onNotificationClick(notif) },
                            contentPadding = PaddingValues(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("social_notif_${notif.notificationId}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(tint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = notif.title,
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = SocialPureRules.formatLocalTime(notif.createdAt),
                                            color = colors.textSecondary,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = notif.body,
                                        color = colors.textSecondary,
                                        fontSize = 12.5.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SocialPrivacySettingsScreen(
    uiState: SocialUiState,
    onSavePrivacy: (SocialPrivacySettings) -> Unit,
    onNavigate: (SocialDestination) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val current = uiState.privacySettings

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("social_privacy_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 600.dp)) {
            SocialTopBar(
                title = "Social & Privacy Settings",
                subtitle = "Real-time access & safety controls",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    RoyalGameCard(highlightBorder = colors.accentBorder) {
                        Text("DIRECT MESSAGING", color = colors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(modifier = Modifier.height(8.dp))
                        SocialMessagingPrivacy.entries.forEach { option ->
                            PrivacyOptionRow(
                                title = option.label,
                                subtitle = option.subtitle,
                                selected = current.messagingPrivacy == option,
                                onClick = { onSavePrivacy(current.copy(messagingPrivacy = option)) }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }

                item {
                    RoyalGameCard {
                        Text("PLAY INVITATIONS", color = colors.goldAccent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(modifier = Modifier.height(8.dp))
                        SocialInvitePrivacy.entries.forEach { option ->
                            PrivacyOptionRow(
                                title = option.label,
                                subtitle = option.subtitle,
                                selected = current.invitePrivacy == option,
                                onClick = { onSavePrivacy(current.copy(invitePrivacy = option)) }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }

                item {
                    RoyalGameCard {
                        Text("LIVE SPECTATOR ACCESS", color = colors.goldAccent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(modifier = Modifier.height(8.dp))
                        SocialSpectatorPrivacy.entries.forEach { option ->
                            PrivacyOptionRow(
                                title = option.label,
                                subtitle = option.subtitle,
                                selected = current.spectatorPrivacy == option,
                                onClick = { onSavePrivacy(current.copy(spectatorPrivacy = option)) }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }

                item {
                    RoyalGameCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Show Online & Live Match Activity",
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "When off, friends see you as Offline and cannot spectate.",
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            Switch(
                                checked = current.showOnlineActivity,
                                onCheckedChange = { enabled ->
                                    onSavePrivacy(current.copy(showOnlineActivity = enabled))
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.onAccent,
                                    checkedTrackColor = colors.accentCyan
                                ),
                                modifier = Modifier.testTag("privacy_show_online_switch")
                            )
                        }
                    }
                }

                item {
                    RoyalGameCard {
                        Text("BLOCKED & MUTED LISTS", color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(modifier = Modifier.height(10.dp))
                        RoyalSecondaryButton(
                            text = "Blocked Users (${uiState.blockedUsers.size})",
                            icon = Icons.Default.Block,
                            onClick = { onNavigate(SocialDestination.BlockedUsers) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "open_blocked_users_btn"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        RoyalSecondaryButton(
                            text = "Muted Conversations (${uiState.mutedConversations.size})",
                            icon = Icons.AutoMirrored.Filled.VolumeOff,
                            onClick = { onNavigate(SocialDestination.MutedConversations) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "open_muted_conversations_btn"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = RoyalLudoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.accentCyan.copy(alpha = 0.14f) else colors.secondaryGlass,
        border = BorderStroke(1.dp, if (selected) colors.accentCyan else colors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (selected) colors.accentCyan else colors.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )
            }
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = "Selected", tint = colors.accentCyan, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun SocialBlockedUsersScreen(
    blockedUsers: List<SocialBlockedUser>,
    onUnblock: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("social_blocked_users_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 600.dp)) {
            SocialTopBar(
                title = "Blocked Users",
                subtitle = "${blockedUsers.size} blocked accounts",
                onBack = onBack
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (blockedUsers.isEmpty()) {
                    item {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Text("You haven't blocked any users.", color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                } else {
                    items(blockedUsers, key = { it.uid }) { user ->
                        RoyalGameCard(contentPadding = PaddingValues(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PlayerAvatar(displayName = user.displayName, photoUrl = user.photoUrl, size = 42.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.displayName, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text(user.playerId, color = colors.textSecondary, fontSize = 11.5.sp)
                                }
                                RoyalSecondaryButton(
                                    text = "Unblock",
                                    onClick = { onUnblock(user.uid) },
                                    testTag = "unblock_user_${user.uid}"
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
fun SocialMutedConversationsScreen(
    mutedList: List<SocialMutedConversation>,
    onUnmute: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("social_muted_conversations_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 600.dp)) {
            SocialTopBar(
                title = "Muted Conversations",
                subtitle = "${mutedList.size} muted chats",
                onBack = onBack
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (mutedList.isEmpty()) {
                    item {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Text("No muted conversations.", color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                } else {
                    items(mutedList, key = { it.otherUid }) { item ->
                        RoyalGameCard(contentPadding = PaddingValues(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PlayerAvatar(displayName = item.displayName, photoUrl = item.photoUrl, size = 42.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.displayName, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text(item.playerId, color = colors.textSecondary, fontSize = 11.5.sp)
                                }
                                RoyalSecondaryButton(
                                    text = "Unmute",
                                    onClick = { onUnmute(item.otherUid) },
                                    testTag = "unmute_user_${item.otherUid}"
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
fun SocialReportDialog(
    target: SocialReportTarget,
    busy: Boolean,
    onSubmit: (SocialReportReason, String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = RoyalLudoTheme.colors
    var selectedReason by remember { mutableStateOf(SocialReportReason.HARASSMENT) }
    var details by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        RoyalGameCard(highlightBorder = colors.goldBorder) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Flag, contentDescription = null, tint = colors.goldAccent)
                Text(
                    text = "Report ${target.displayName}",
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Select a reason and optionally add context for moderation review.",
                color = colors.textSecondary,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SocialReportReason.entries.forEach { reason ->
                    val active = reason == selectedReason
                    Surface(
                        onClick = { selectedReason = reason },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) colors.goldAccent.copy(alpha = 0.16f) else colors.secondaryGlass,
                        border = BorderStroke(1.dp, if (active) colors.goldAccent else colors.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = reason.label,
                            color = if (active) colors.goldAccent else colors.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = details,
                onValueChange = { details = it.take(SocialPureRules.MAX_REPORT_DETAILS_LENGTH) },
                label = { Text("Details (optional)", color = colors.textSecondary) },
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.goldAccent,
                    unfocusedBorderColor = colors.subtleBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("social_report_details_input")
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RoyalSecondaryButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                RoyalPrimaryButton(
                    text = if (busy) "Submitting..." else "Submit Report",
                    enabled = !busy,
                    useGoldStyle = true,
                    onClick = { onSubmit(selectedReason, details) },
                    modifier = Modifier.weight(1f),
                    testTag = "social_report_submit_btn"
                )
            }
        }
    }
}
