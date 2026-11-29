package com.example.mindarena.social.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.social.domain.SocialDeliveryStatus
import com.example.mindarena.social.domain.SocialPresenceActivity
import com.example.mindarena.social.domain.SocialPresenceInfo
import com.example.mindarena.social.domain.SocialPureRules
import com.example.mindarena.social.domain.SocialSpectatorPrivacy
import com.example.mindarena.social.domain.SpectatorViewer

@Composable
fun SocialTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {}
) {
    val colors = RoyalLudoTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("social_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            actions()
        }
    }
}

@Composable
fun SocialPresenceBadge(
    presence: SocialPresenceInfo,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val (dotColor, bgColor, label) = when (presence.activityStatus) {
        SocialPresenceActivity.IN_GAME -> Triple(
            colors.goldAccent,
            colors.goldAccent.copy(alpha = 0.14f),
            presence.currentGameLabel.ifBlank { "In Live Match" }
        )
        SocialPresenceActivity.SPECTATING -> Triple(
            colors.accentCyan,
            colors.accentCyan.copy(alpha = 0.14f),
            presence.currentGameLabel.ifBlank { "Spectating" }
        )
        SocialPresenceActivity.ONLINE -> Triple(
            colors.onlineGreen,
            colors.onlineGreen.copy(alpha = 0.14f),
            "Online"
        )
        SocialPresenceActivity.OFFLINE -> Triple(
            colors.offlineGray,
            colors.secondaryGlass,
            if (presence.lastSeenAt > 0L) {
                "Offline • ${SocialPureRules.formatLocalTime(presence.lastSeenAt)}"
            } else {
                "Offline"
            }
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(0.8.dp, dotColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                color = dotColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SocialDeliveryReceiptChip(
    status: SocialDeliveryStatus,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        when (status) {
            SocialDeliveryStatus.SENDING -> {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = "Sending",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(12.dp)
                )
                Text("Sending", color = colors.textSecondary, fontSize = 10.sp)
            }
            SocialDeliveryStatus.SENT -> {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Sent",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(12.dp)
                )
                Text("Sent", color = colors.textSecondary, fontSize = 10.sp)
            }
            SocialDeliveryStatus.DELIVERED -> {
                Icon(
                    imageVector = Icons.Default.DoneAll,
                    contentDescription = "Delivered",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(12.dp)
                )
                Text("Delivered", color = colors.textSecondary, fontSize = 10.sp)
            }
            SocialDeliveryStatus.READ -> {
                Icon(
                    imageVector = Icons.Default.DoneAll,
                    contentDescription = "Read",
                    tint = colors.accentCyan,
                    modifier = Modifier.size(12.dp)
                )
                Text("Read", color = colors.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            SocialDeliveryStatus.FAILED -> {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = "Failed",
                    tint = colors.danger,
                    modifier = Modifier.size(12.dp)
                )
                Text("Failed", color = colors.danger, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                if (onRetry != null) {
                    Surface(
                        onClick = onRetry,
                        shape = RoundedCornerShape(8.dp),
                        color = colors.danger.copy(alpha = 0.14f),
                        border = BorderStroke(0.8.dp, colors.danger.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Retry Send",
                                tint = colors.danger,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "Retry",
                                color = colors.danger,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact viewer-count badge usable inside active game boards (Royal Ludo, Snakes & Ladders, Go Fish, Crazy Eights)
 * and inside the Read-Only Spectator View.
 */
@Composable
fun SpectatorCountPill(
    viewerCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag("spectator_count_pill"),
        shape = RoundedCornerShape(999.dp),
        color = if (viewerCount > 0) colors.accentCyan.copy(alpha = 0.16f) else colors.secondaryGlass,
        border = BorderStroke(
            1.dp,
            if (viewerCount > 0) colors.accentBorder else colors.subtleBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Default.RemoveRedEye,
                contentDescription = "Live Spectators",
                tint = if (viewerCount > 0) colors.accentCyan else colors.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = viewerCount.toString(),
                color = if (viewerCount > 0) colors.accentCyan else colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

/**
 * Modal Viewer List + Match Spectator Controls for seated players / hosts.
 * Shows current spectators, allows removing any viewer, and switches live spectator privacy
 * (Friends Only / Enable Spectators / Disable Spectators).
 */
@Composable
fun SpectatorViewersModal(
    viewers: List<SpectatorViewer>,
    currentPrivacy: SocialSpectatorPrivacy,
    canModerate: Boolean,
    onSelectPrivacy: (SocialSpectatorPrivacy) -> Unit,
    onRemoveViewer: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = RoyalLudoTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        RoyalGameCard(
            highlightBorder = colors.accentBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.RemoveRedEye,
                        contentDescription = null,
                        tint = colors.accentCyan
                    )
                    Column {
                        Text(
                            text = "Live Viewers (${viewers.size})",
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (canModerate) "Manage who watches your match" else "Spectators watching this match",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Viewer List",
                        tint = colors.textSecondary
                    )
                }
            }

            if (canModerate) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "SPECTATOR ACCESS",
                    color = colors.goldAccent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SocialSpectatorPrivacy.entries.forEach { option ->
                        val selected = currentPrivacy == option
                        Surface(
                            onClick = { onSelectPrivacy(option) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) colors.accentCyan.copy(alpha = 0.14f) else colors.secondaryGlass,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.accentCyan else colors.subtleBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.label,
                                        color = if (selected) colors.accentCyan else colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = option.subtitle,
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = colors.accentCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            if (viewers.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.secondaryGlass,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                        Text(
                            text = "No spectators are watching right now.",
                            color = colors.textSecondary,
                            fontSize = 12.5.sp
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    viewers.forEach { viewer ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.secondaryGlass,
                            border = BorderStroke(0.8.dp, colors.subtleBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    PlayerAvatar(
                                        displayName = viewer.displayName,
                                        photoUrl = viewer.photoUrl,
                                        size = 36.dp,
                                        isOnline = true
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = viewer.displayName,
                                            color = colors.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${viewer.playerId} • Joined ${SocialPureRules.formatLocalTime(viewer.joinedAt)}",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (canModerate) {
                                    IconButton(
                                        onClick = { onRemoveViewer(viewer.uid) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("remove_viewer_${viewer.uid}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Block,
                                            contentDescription = "Remove Viewer ${viewer.displayName}",
                                            tint = colors.danger
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            RoyalPrimaryButton(
                text = "Done",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
