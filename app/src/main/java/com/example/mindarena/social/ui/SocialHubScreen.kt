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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.social.domain.SocialConversationSummary
import com.example.mindarena.social.domain.SocialDestination
import com.example.mindarena.social.domain.SocialFriend
import com.example.mindarena.social.domain.SocialFriendRequest
import com.example.mindarena.social.domain.SocialHubTab
import com.example.mindarena.social.domain.SocialPureRules
import com.example.mindarena.social.viewmodel.SocialUiState

@Composable
fun SocialHubScreen(
    uiState: SocialUiState,
    onSelectTab: (SocialHubTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSendFriendRequest: () -> Unit,
    onAcceptRequest: (SocialFriendRequest) -> Unit,
    onDeclineRequest: (SocialFriendRequest) -> Unit,
    onCancelSentRequest: (SocialFriendRequest) -> Unit,
    onOpenFriendProfile: (SocialFriend) -> Unit,
    onOpenDirectChat: (String) -> Unit,
    onOpenPlayInvite: (SocialFriend) -> Unit,
    onSpectateFriend: (SocialFriend) -> Unit,
    onNavigate: (SocialDestination) -> Unit,
    onCloseHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val myKsh = uiState.profile?.playerId?.rawCode ?: "Not Registered"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("social_hub_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            SocialTopBar(
                title = "Friends & Social Hub",
                subtitle = "Your ID: $myKsh",
                onBack = onCloseHub,
                actions = {
                    Box {
                        IconButton(
                            onClick = { onNavigate(SocialDestination.Notifications) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("social_notifications_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Social Notifications",
                                tint = if (uiState.unreadNotificationCount > 0) colors.accentCyan else colors.textPrimary
                            )
                        }
                        if (uiState.unreadNotificationCount > 0) {
                            Surface(
                                shape = CircleShape,
                                color = colors.danger,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = uiState.unreadNotificationCount.coerceAtMost(99).toString(),
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { onNavigate(SocialDestination.PrivacySettings) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("social_privacy_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Social Privacy Settings",
                            tint = colors.textPrimary
                        )
                    }
                }
            )

            if (!uiState.isAuthenticated) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    RoyalGameCard(highlightBorder = colors.goldBorder) {
                        Text(
                            text = "Sign In Required",
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Sign in with Google from your Profile to search KSH IDs, add friends, chat privately, send play invitations, and spectate live matches.",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
                return@Column
            }

            if (uiState.activeRoomContext != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.goldAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.goldBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Active Lobby: ${uiState.activeRoomContext.variantLabel} • Room ${uiState.activeRoomContext.roomCode}. Tap Invite next to any online friend.",
                        color = colors.goldAccent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // 4-Tab Bar: Friends | Requests | Add Friend | Chats
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SocialHubTab.entries.forEach { tab ->
                    val selected = uiState.selectedTab == tab
                    val badgeCount = when (tab) {
                        SocialHubTab.FRIENDS -> uiState.friends.count { it.canSpectate }
                        SocialHubTab.REQUESTS -> uiState.incomingRequests.size
                        SocialHubTab.SEARCH -> 0
                        SocialHubTab.CHATS -> uiState.unreadChatMessageCount
                    }
                    Surface(
                        onClick = { onSelectTab(tab) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) colors.accentCyan else colors.secondaryGlass,
                        border = BorderStroke(
                            1.dp,
                            if (selected) colors.accentCyan else colors.subtleBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("social_tab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tab.title,
                                color = if (selected) colors.onAccent else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (badgeCount > 0) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) colors.onAccent else colors.goldAccent
                                ) {
                                    Text(
                                        text = badgeCount.toString(),
                                        color = if (selected) colors.accentCyan else colors.onGold,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (uiState.selectedTab) {
                SocialHubTab.FRIENDS -> FriendsTabContent(
                    uiState = uiState,
                    onOpenFriendProfile = onOpenFriendProfile,
                    onOpenDirectChat = onOpenDirectChat,
                    onOpenPlayInvite = onOpenPlayInvite,
                    onSpectateFriend = onSpectateFriend,
                    onSwitchToSearch = { onSelectTab(SocialHubTab.SEARCH) }
                )

                SocialHubTab.REQUESTS -> RequestsTabContent(
                    incoming = uiState.incomingRequests,
                    sent = uiState.sentRequests,
                    busy = uiState.isActionBusy,
                    onAccept = onAcceptRequest,
                    onDecline = onDeclineRequest,
                    onCancelSent = onCancelSentRequest
                )

                SocialHubTab.SEARCH -> AddFriendTabContent(
                    uiState = uiState,
                    onSearchQueryChange = onSearchQueryChange,
                    onSubmitSearch = onSubmitSearch,
                    onSendFriendRequest = onSendFriendRequest
                )

                SocialHubTab.CHATS -> ChatsTabContent(
                    conversations = uiState.conversations,
                    onOpenDirectChat = onOpenDirectChat
                )
            }
        }
    }
}

@Composable
private fun FriendsTabContent(
    uiState: SocialUiState,
    onOpenFriendProfile: (SocialFriend) -> Unit,
    onOpenDirectChat: (String) -> Unit,
    onOpenPlayInvite: (SocialFriend) -> Unit,
    onSpectateFriend: (SocialFriend) -> Unit,
    onSwitchToSearch: () -> Unit
) {
    val colors = RoyalLudoTheme.colors
    if (uiState.friendsLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            RoyalLoadingIndicator("Syncing friends & presence...")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (uiState.friends.isEmpty()) {
            item {
                RoyalGameCard(highlightBorder = colors.accentBorder) {
                    Text(
                        text = "No Friends Added Yet",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Search players by their permanent KSH-XXXXXX Player ID to add real friends, message privately, send play invitations, or spectate live games.",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    RoyalPrimaryButton(
                        text = "Find Friends by KSH ID",
                        icon = Icons.Default.PersonAdd,
                        onClick = onSwitchToSearch,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            items(uiState.friends, key = { it.uid }) { friend ->
                FriendRowCard(
                    friend = friend,
                    onOpenProfile = { onOpenFriendProfile(friend) },
                    onMessageClick = { onOpenDirectChat(friend.uid) },
                    onInviteClick = { onOpenPlayInvite(friend) },
                    onSpectateClick = { onSpectateFriend(friend) }
                )
            }
        }
    }
}

@Composable
private fun FriendRowCard(
    friend: SocialFriend,
    onOpenProfile: () -> Unit,
    onMessageClick: () -> Unit,
    onInviteClick: () -> Unit,
    onSpectateClick: () -> Unit
) {
    val colors = RoyalLudoTheme.colors
    RoyalGameCard(
        highlightBorder = if (friend.canSpectate) colors.goldBorder else null,
        onClick = onOpenProfile,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("friend_card_${friend.uid}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlayerAvatar(
                displayName = friend.displayName,
                photoUrl = friend.photoUrl,
                size = 46.dp,
                isOnline = friend.presence.isOnline
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = friend.displayName,
                        color = colors.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (friend.isMuted) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Muted",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (friend.isBlocked) {
                        Text("Blocked", color = colors.danger, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    text = "${friend.playerId} • Arena Lvl ${friend.arenaLevel}",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                SocialPresenceBadge(presence = friend.presence)
            }

            if (!friend.isBlocked) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (friend.canSpectate) {
                        Surface(
                            onClick = onSpectateClick,
                            shape = CircleShape,
                            color = colors.goldAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, colors.goldAccent),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("spectate_friend_eye_${friend.uid}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.RemoveRedEye,
                                    contentDescription = "Spectate ${friend.displayName}'s live match",
                                    tint = colors.goldAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = onMessageClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_friend_btn_${friend.uid}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Chat,
                                contentDescription = "Message ${friend.displayName}",
                                tint = colors.accentCyan
                            )
                        }
                        if (friend.unreadMessageCount > 0) {
                            Surface(
                                shape = CircleShape,
                                color = colors.danger,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = friend.unreadMessageCount.coerceAtMost(99).toString(),
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onInviteClick,
                        enabled = friend.presence.isOnline,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("invite_friend_btn_${friend.uid}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SportsEsports,
                            contentDescription = "Invite ${friend.displayName} to play",
                            tint = if (friend.presence.isOnline) colors.goldAccent else colors.offlineGray
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestsTabContent(
    incoming: List<SocialFriendRequest>,
    sent: List<SocialFriendRequest>,
    busy: Boolean,
    onAccept: (SocialFriendRequest) -> Unit,
    onDecline: (SocialFriendRequest) -> Unit,
    onCancelSent: (SocialFriendRequest) -> Unit
) {
    val colors = RoyalLudoTheme.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "INCOMING REQUESTS (${incoming.size})",
                color = colors.accentCyan,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
        }
        if (incoming.isEmpty()) {
            item {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No incoming friend requests right now.",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(incoming, key = { "in_${it.requestId}" }) { req ->
                RoyalGameCard(
                    highlightBorder = colors.accentBorder,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PlayerAvatar(
                            displayName = req.senderName,
                            photoUrl = req.senderPhotoUrl,
                            size = 44.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = req.senderName,
                                color = colors.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${req.senderPlayerId} • Arena Lvl ${req.senderArenaLevel}",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        IconButton(
                            onClick = { onAccept(req) },
                            enabled = !busy,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("accept_friend_req_${req.requestId}")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Accept Friend Request", tint = colors.onlineGreen)
                        }
                        IconButton(
                            onClick = { onDecline(req) },
                            enabled = !busy,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("decline_friend_req_${req.requestId}")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Decline Friend Request", tint = colors.danger)
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "SENT REQUESTS (${sent.size})",
                color = colors.goldAccent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
        }
        if (sent.isEmpty()) {
            item {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No pending sent requests.",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(sent, key = { "sent_${it.requestId}" }) { req ->
                RoyalGameCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PlayerAvatar(
                            displayName = req.receiverName.ifBlank { "Player" },
                            photoUrl = req.receiverPhotoUrl,
                            size = 42.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = req.receiverName.ifBlank { req.receiverPlayerId },
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${req.receiverPlayerId} • Pending",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        RoyalSecondaryButton(
                            text = "Cancel",
                            enabled = !busy,
                            borderColor = colors.danger.copy(alpha = 0.6f),
                            onClick = { onCancelSent(req) },
                            testTag = "cancel_sent_req_${req.requestId}"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddFriendTabContent(
    uiState: SocialUiState,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSendFriendRequest: () -> Unit
) {
    val colors = RoyalLudoTheme.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            RoyalGameCard(highlightBorder = colors.accentBorder) {
                Text(
                    text = "Search Player by Permanent KSH ID",
                    color = colors.textPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Enter a friend's permanent KSH-XXXXXX code from their Profile or Game Home.",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("KSH-123456", color = colors.textSecondary) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = colors.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.subtleBorder
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("social_ksh_search_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                RoyalPrimaryButton(
                    text = if (uiState.searchLoading) "Searching..." else "Search Player Directory",
                    icon = Icons.Default.Search,
                    enabled = !uiState.searchLoading,
                    onClick = onSubmitSearch,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "social_ksh_search_submit"
                )
                if (uiState.searchLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    CircularProgressIndicator(
                        color = colors.accentCyan,
                        modifier = Modifier
                            .size(22.dp)
                            .align(Alignment.CenterHorizontally)
                    )
                }
                if (!uiState.searchMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = uiState.searchMessage,
                        color = colors.goldAccent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        val result = uiState.searchResult
        if (result != null) {
            item {
                val alreadyFriend = uiState.friends.any { it.uid == result.uid }
                val alreadySent = uiState.sentRequests.any { it.receiverUid == result.uid }
                RoyalGameCard(highlightBorder = colors.goldBorder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PlayerAvatar(
                            displayName = result.displayName,
                            photoUrl = result.photoUrl,
                            size = 52.dp,
                            isOnline = result.presence.isOnline
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = result.displayName,
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${result.playerId} • Arena Lvl ${result.arenaLevel}",
                                color = colors.accentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            SocialPresenceBadge(presence = result.presence)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    RoyalPrimaryButton(
                        text = when {
                            alreadyFriend -> "Already Friends"
                            alreadySent -> "Request Pending"
                            else -> "Send Friend Request"
                        },
                        icon = Icons.Default.PersonAdd,
                        enabled = !alreadyFriend && !alreadySent && !uiState.isActionBusy,
                        useGoldStyle = !alreadyFriend && !alreadySent,
                        onClick = onSendFriendRequest,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "social_send_friend_request_btn"
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatsTabContent(
    conversations: List<SocialConversationSummary>,
    onOpenDirectChat: (String) -> Unit
) {
    val colors = RoyalLudoTheme.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (conversations.isEmpty()) {
            item {
                RoyalGameCard {
                    Text(
                        text = "No Direct Chats Yet",
                        color = colors.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap the message icon next to any accepted friend to start a private conversation.",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(conversations, key = { it.conversationId }) { conv ->
                RoyalGameCard(
                    highlightBorder = if (conv.unreadCount > 0) colors.accentBorder else null,
                    onClick = { onOpenDirectChat(conv.otherUid) },
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("conv_card_${conv.otherUid}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PlayerAvatar(
                            displayName = conv.otherName,
                            photoUrl = conv.otherPhotoUrl,
                            size = 46.dp,
                            isOnline = conv.presence.isOnline
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = conv.otherName,
                                    color = colors.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = SocialPureRules.formatLocalTime(conv.lastMessageAt),
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = conv.lastMessageText.ifBlank { "No messages yet" },
                                    color = if (conv.unreadCount > 0) colors.textPrimary else colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (conv.unreadCount > 0) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (conv.isMuted) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                                            contentDescription = "Muted",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    if (conv.unreadCount > 0) {
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.accentCyan
                                        ) {
                                            Text(
                                                text = conv.unreadCount.coerceAtMost(99).toString(),
                                                color = colors.onAccent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
    }
}
