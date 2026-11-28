package com.example.mindarena.ludo.ui.friends

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoFriend
import com.example.mindarena.ludo.domain.model.LudoFriendRequest
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.OnlineStatusIndicator
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.PremiumEmptyState
import com.example.mindarena.ludo.ui.components.PremiumSectionHeader
import com.example.mindarena.ludo.ui.components.RoyalDialog
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

@Composable
fun RoyalLudoFriendsScreen(
    searchQuery: String,
    searchLoading: Boolean,
    searchResult: LudoFriend?,
    searchStatusMessage: String?,
    friendsState: LudoDataState<List<LudoFriend>>,
    requestsState: LudoDataState<List<LudoFriendRequest>>,
    activeRoom: LudoRoom?,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSendFriendRequest: (LudoFriend) -> Unit,
    onAcceptFriendRequest: (LudoFriendRequest) -> Unit,
    onDeclineFriendRequest: (LudoFriendRequest) -> Unit,
    onInviteFriendToRoom: (LudoFriend) -> Unit,
    onRemoveFriend: (LudoFriend) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    overrideInvitableRoomCode: String? = null
) {
    val colors = RoyalLudoTheme.colors
    val activeInviteCode = overrideInvitableRoomCode
        ?: activeRoom?.takeIf { it.status.isJoinable && !it.isFull }?.roomCode
    val hasInvitableRoom = !activeInviteCode.isNullOrBlank()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("royal_ludo_friends_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }
                Column {
                    Text(
                        text = "FRIENDS & CHALLENGES",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "Find players via KSH-XXXXXX Player ID",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (hasInvitableRoom && !activeInviteCode.isNullOrBlank()) {
            item {
                GlassPanel(accentBorderColor = colors.goldBorder) {
                    Text(
                        text = "Active Room Ready: $activeInviteCode",
                        color = colors.goldAccent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Tap Invite beside any friend below to send a real-time table challenge.",
                        color = colors.textSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }
        }

        // Player ID Search Card
        item {
            RoyalGameCard(highlightBorder = colors.accentBorder) {
                Text(
                    text = "Find Player by KSH ID",
                    color = colors.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        label = { Text("KSH-123456") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.subtleBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    RoyalPrimaryButton(
                        text = if (searchLoading) "..." else "Find",
                        icon = Icons.Default.PersonSearch,
                        enabled = !searchLoading,
                        onClick = onSubmitSearch
                    )
                }
                if (!searchStatusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = searchStatusMessage,
                        color = if (searchResult != null) colors.accentCyan else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (searchResult != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    GlassPanel(accentBorderColor = colors.goldBorder) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PlayerAvatar(
                                displayName = searchResult.displayName,
                                photoUrl = searchResult.photoUrl,
                                size = 44.dp,
                                isOnline = searchResult.isOnline
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = searchResult.displayName,
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${searchResult.playerId} • Lv ${searchResult.arenaLevel}",
                                    color = colors.goldAccent,
                                    fontSize = 11.5.sp
                                )
                            }
                            RoyalPrimaryButton(
                                text = "Add",
                                icon = Icons.Default.PersonAdd,
                                useGoldStyle = true,
                                onClick = { onSendFriendRequest(searchResult) }
                            )
                        }
                    }
                }
            }
        }

        // Incoming Friend Requests
        item {
            PremiumSectionHeader(
                title = "Friend Requests",
                subtitle = "Real-time incoming requests"
            )
        }

        when (requestsState) {
            LudoDataState.Loading -> item { RoyalLoadingIndicator("Checking requests...") }
            is LudoDataState.Unavailable -> item {
                PremiumEmptyState(title = "Requests Unavailable", description = requestsState.reason)
            }
            is LudoDataState.Ready -> {
                if (requestsState.data.isEmpty()) {
                    item {
                        PremiumEmptyState(
                            icon = Icons.Default.MailOutline,
                            title = "No Pending Friend Requests",
                            description = "When players search your KSH-XXXXXX ID and send a request, you can accept or decline here."
                        )
                    }
                } else {
                    items(requestsState.data, key = { it.requestId }) { req ->
                        RoyalGameCard(highlightBorder = colors.goldBorder) {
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
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${req.senderPlayerId} • Lv ${req.senderArenaLevel}",
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                                IconButton(
                                    onClick = { onDeclineFriendRequest(req) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Decline request",
                                        tint = colors.danger
                                    )
                                }
                                IconButton(
                                    onClick = { onAcceptFriendRequest(req) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Accept request",
                                        tint = colors.onlineGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Friend List
        item {
            PremiumSectionHeader(
                title = "Royal Friends",
                subtitle = "Live online status & room invites"
            )
        }

        when (friendsState) {
            LudoDataState.Loading -> item { RoyalLoadingIndicator("Loading friend list...") }
            is LudoDataState.Unavailable -> item {
                PremiumEmptyState(title = "Friends Unavailable", description = friendsState.reason)
            }
            is LudoDataState.Ready -> {
                if (friendsState.data.isEmpty()) {
                    item {
                        PremiumEmptyState(
                            icon = Icons.Default.Group,
                            title = "No Friends Added Yet",
                            description = "Search KUSHWANTA players above by their unique KSH-XXXXXX ID to connect and challenge them."
                        )
                    }
                } else {
                    items(friendsState.data, key = { it.uid }) { friend ->
                        RoyalGameCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PlayerAvatar(
                                    displayName = friend.displayName,
                                    photoUrl = friend.photoUrl,
                                    size = 46.dp,
                                    isOnline = friend.isOnline
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = friend.displayName,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${friend.playerId} • Lv ${friend.arenaLevel}",
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    OnlineStatusIndicator(isOnline = friend.isOnline)
                                }
                                if (hasInvitableRoom) {
                                    RoyalSecondaryButton(
                                        text = "Invite",
                                        onClick = { onInviteFriendToRoom(friend) },
                                        borderColor = colors.goldBorder
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveFriend(friend) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Remove friend",
                                        tint = colors.textSecondary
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
fun LudoInvitationDialog(
    invitation: LudoInvitation,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val colors = RoyalLudoTheme.colors
    RoyalDialog(
        title = "ROYAL MATCH INVITATION",
        icon = Icons.Default.SportsEsports,
        onDismissRequest = onDecline
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.accentCyan.copy(alpha = 0.14f),
            border = BorderStroke(0.8.dp, colors.accentBorder)
        ) {
            Text(
                text = "ROOM ${invitation.roomCode} • LIVE INVITE",
                color = colors.accentCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PlayerAvatar(
                displayName = invitation.senderName,
                photoUrl = invitation.senderPhotoUrl,
                size = 54.dp,
                borderColor = colors.goldAccent,
                isOnline = true
            )
            Column {
                Text(
                    text = invitation.senderName,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Player ID: ${invitation.senderPlayerId}",
                    color = colors.goldAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = invitation.gameVariantLabel.ifBlank {
                        "${invitation.mode.title} • ${invitation.capacity.shortLabel} • ${invitation.playTier.label}"
                    },
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RoyalSecondaryButton(
                text = "Decline",
                onClick = onDecline,
                modifier = Modifier.weight(1f)
            )
            RoyalPrimaryButton(
                text = "Accept",
                onClick = onAccept,
                useGoldStyle = true,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
