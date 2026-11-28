package com.example.mindarena.social.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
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
import androidx.compose.ui.window.Dialog
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.social.domain.PlayInviteGameOption
import com.example.mindarena.social.domain.SocialFriend
import com.example.mindarena.social.viewmodel.ActiveSocialGameRoomContext

@Composable
fun SocialPlayInvitePickerDialog(
    friend: SocialFriend,
    activeRoomContext: ActiveSocialGameRoomContext?,
    busy: Boolean,
    onInviteToActiveRoom: () -> Unit,
    onCreateRoomAndInvite: (PlayInviteGameOption) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = RoyalLudoTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        RoyalGameCard(
            highlightBorder = colors.goldBorder,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .testTag("social_play_invite_picker_dialog")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PlayerAvatar(displayName = friend.displayName, photoUrl = friend.photoUrl, size = 40.dp, isOnline = friend.presence.isOnline)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Invite ${friend.displayName}",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Create a private room or invite into your active lobby",
                        color = colors.textSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }

            if (activeRoomContext != null) {
                Spacer(modifier = Modifier.height(12.dp))
                RoyalPrimaryButton(
                    text = "Invite to Current Room ${activeRoomContext.roomCode}",
                    icon = Icons.Default.SportsEsports,
                    enabled = !busy,
                    useGoldStyle = true,
                    onClick = onInviteToActiveRoom,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "invite_to_active_room_btn"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "OR CREATE NEW ROOM & INVITE",
                color = colors.accentCyan,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(PlayInviteGameOption.entries, key = { it.id }) { option ->
                    Surface(
                        onClick = { if (!busy) onCreateRoomAndInvite(option) },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.secondaryGlass,
                        border = BorderStroke(1.dp, colors.subtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("play_invite_option_${option.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.title,
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = option.subtitle,
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            Text(
                                text = "INVITE",
                                color = colors.goldAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            RoyalSecondaryButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * App-wide Incoming Play Invitation Popup receivable on any KUSHWANTA screen
 * without interrupting active live gameplay boards.
 */
@Composable
fun GlobalPlayInvitePopup(
    invitation: LudoInvitation,
    busy: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val colors = RoyalLudoTheme.colors
    val gameTitle = invitation.gameVariantLabel.ifBlank {
        when (invitation.gameSuite.uppercase()) {
            "SNAKES_LADDERS" -> "Snakes & Ladders"
            "CARD_GAMES" -> "Card Games"
            else -> "Royal Ludo • ${invitation.mode.title}"
        }
    }

    Dialog(onDismissRequest = onDecline) {
        RoyalGameCard(
            highlightBorder = colors.goldBorder,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("global_play_invite_popup")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PlayerAvatar(
                    displayName = invitation.senderName,
                    photoUrl = invitation.senderPhotoUrl,
                    size = 46.dp,
                    isOnline = true
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE MATCH INVITATION",
                        color = colors.goldAccent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = invitation.senderName,
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = invitation.senderPlayerId,
                        color = colors.accentCyan,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.secondaryGlass,
                border = BorderStroke(1.dp, colors.subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = gameTitle,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Room Code: ${invitation.roomCode} • Up to ${invitation.capacity.playerCount} Players",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RoyalSecondaryButton(
                    text = "Decline",
                    enabled = !busy,
                    borderColor = colors.danger.copy(alpha = 0.55f),
                    onClick = onDecline,
                    modifier = Modifier.weight(1f),
                    testTag = "global_invite_decline_btn"
                )
                RoyalPrimaryButton(
                    text = if (busy) "Joining..." else "Accept & Join",
                    enabled = !busy,
                    useGoldStyle = true,
                    onClick = onAccept,
                    modifier = Modifier.weight(1.2f),
                    testTag = "global_invite_accept_btn"
                )
            }
        }
    }
}
