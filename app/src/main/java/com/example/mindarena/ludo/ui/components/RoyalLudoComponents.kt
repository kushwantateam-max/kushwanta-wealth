package com.example.mindarena.ludo.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.domain.util.AvatarResolver
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.navigation.LudoBottomTab
import com.example.mindarena.ludo.navigation.LudoDestination
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

/**
 * Reusable Royal Ludo Design System Components.
 * All tokens adapt dynamically to KUSHWANTA Light & Dark modes.
 */

@Composable
fun RoyalGameCard(
    modifier: Modifier = Modifier,
    highlightBorder: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = RoyalLudoTheme.colors
    val cardModifier = if (onClick != null) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }
    Surface(
        modifier = cardModifier,
        shape = RoundedCornerShape(22.dp),
        color = colors.elevatedSurface,
        border = BorderStroke(
            width = 1.dp,
            color = highlightBorder ?: colors.subtleBorder
        ),
        tonalElevation = if (colors.isDark) 2.dp else 1.dp,
        shadowElevation = if (colors.isDark) 6.dp else 3.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    accentBorderColor: Color? = null,
    cornerRadius: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = RoyalLudoTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = colors.secondaryGlass,
        border = BorderStroke(
            width = 1.dp,
            color = accentBorderColor ?: colors.subtleBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun RoyalPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    useGoldStyle: Boolean = false,
    testTag: String? = null
) {
    val colors = RoyalLudoTheme.colors
    val bgColor = if (useGoldStyle) colors.goldAccent else colors.accentCyan
    val contentColor = if (useGoldStyle) colors.onGold else colors.onAccent

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = bgColor,
            contentColor = contentColor,
            disabledContainerColor = colors.secondaryGlass,
            disabledContentColor = colors.textSecondary
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        modifier = modifier
            .heightIn(min = 50.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun RoyalSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    borderColor: Color? = null,
    testTag: String? = null
) {
    val colors = RoyalLudoTheme.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, borderColor ?: colors.accentBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.secondaryGlass,
            contentColor = colors.textPrimary,
            disabledContentColor = colors.textSecondary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentCyan,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PlayerAvatar(
    displayName: String,
    photoUrl: String?,
    size: Dp = 48.dp,
    borderColor: Color? = null,
    isOnline: Boolean? = null,
    frameHighlightColor: Color? = null,
    badgeLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val ringColor = frameHighlightColor ?: borderColor ?: colors.accentCyan
    val ringWidth = if (frameHighlightColor != null) 2.5.dp else 1.8.dp
    val initials = displayName
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "K" }

    Box(modifier = modifier.size(size)) {
        val isPreset = AvatarResolver.isPresetAvatar(photoUrl)
        val presetStyle = if (isPreset) AvatarResolver.resolvePresetStyle(photoUrl) else null
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    if (presetStyle != null) {
                        Brush.linearGradient(
                            listOf(
                                Color(presetStyle.startColorArgb),
                                Color(presetStyle.endColorArgb)
                            )
                        )
                    } else {
                        Brush.linearGradient(
                            listOf(
                                colors.secondaryGlass,
                                colors.elevatedSurface
                            )
                        )
                    }
                )
                .border(
                    ringWidth,
                    if (frameHighlightColor == null && borderColor == null && presetStyle != null) {
                        Color(presetStyle.accentColorArgb)
                    } else {
                        ringColor
                    },
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = presetStyle?.let { Color(it.accentColorArgb) } ?: colors.goldAccent,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.34f).sp
            )
            if (!photoUrl.isNullOrBlank() && !isPreset) {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = "$displayName avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }
        if (!badgeLabel.isNullOrBlank()) {
            Surface(
                modifier = Modifier.align(Alignment.TopEnd),
                shape = RoundedCornerShape(999.dp),
                color = colors.goldAccent
            ) {
                Text(
                    text = badgeLabel,
                    color = colors.onGold,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
        if (isOnline != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size * 0.28f).coerceAtLeast(10.dp))
                    .clip(CircleShape)
                    .background(if (isOnline) colors.onlineGreen else colors.offlineGray)
                    .border(1.5.dp, colors.elevatedSurface, CircleShape)
            )
        }
    }
}

@Composable
fun OnlineStatusIndicator(
    isOnline: Boolean,
    label: String = if (isOnline) "Online" else "Offline",
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val dotColor = if (isOnline) colors.onlineGreen else colors.offlineGray
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = dotColor.copy(alpha = 0.14f),
        border = BorderStroke(0.8.dp, dotColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun GoldCoinDisplay(
    balance: Long?,
    statusLabel: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val isZero = balance == 0L
    val pillColor = if (isZero) colors.danger.copy(alpha = 0.14f) else colors.goldAccent.copy(alpha = 0.14f)
    val pillBorder = if (isZero) colors.danger.copy(alpha = 0.45f) else colors.goldBorder

    Surface(
        modifier = modifier
            .heightIn(min = 38.dp)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(999.dp),
        color = pillColor,
        border = BorderStroke(1.dp, pillBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MonetizationOn,
                contentDescription = "Royal Gold Coins",
                tint = if (isZero) colors.danger else colors.goldAccent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = when {
                    balance != null -> "%,d".format(balance)
                    statusLabel != null -> statusLabel
                    else -> "Syncing"
                },
                color = if (isZero) colors.danger else colors.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PremiumPlayerCard(
    displayName: String,
    playerIdLabel: String,
    photoUrl: String?,
    tokenColor: LudoTokenColor,
    isHost: Boolean,
    isOnline: Boolean,
    isReady: Boolean,
    isEmptySlot: Boolean,
    teamId: String? = null,
    frameHighlightColor: Color? = null,
    modifier: Modifier = Modifier,
    onInviteClick: (() -> Unit)? = null
) {
    val colors = RoyalLudoTheme.colors
    val seatColor = colors.tokenColor(tokenColor)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (isEmptySlot) colors.secondaryGlass.copy(alpha = 0.72f) else colors.elevatedSurface,
        border = BorderStroke(
            width = if (isReady || isHost) 1.3.dp else 1.dp,
            color = if (isEmptySlot) colors.subtleBorder else seatColor.copy(alpha = 0.65f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isEmptySlot) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(seatColor.copy(alpha = 0.14f))
                        .border(1.2.dp, seatColor.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = "Open player slot",
                        tint = seatColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                PlayerAvatar(
                    displayName = displayName,
                    photoUrl = photoUrl,
                    size = 44.dp,
                    borderColor = seatColor,
                    frameHighlightColor = frameHighlightColor,
                    isOnline = isOnline
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = displayName,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isHost) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.goldAccent.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "HOST",
                                color = colors.goldAccent,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (!teamId.isNullOrBlank()) {
                        val isAlpha = teamId == "TEAM_ALPHA"
                        val teamColor = if (isAlpha) colors.goldAccent else colors.accentCyan
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = teamColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = if (isAlpha) "TEAM A" else "TEAM B",
                                color = teamColor,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(seatColor)
                    )
                    Text(
                        text = "${tokenColor.displayName} • $playerIdLabel",
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            when {
                isEmptySlot && onInviteClick != null -> {
                    RoyalSecondaryButton(
                        text = "Invite",
                        onClick = onInviteClick,
                        borderColor = seatColor.copy(alpha = 0.55f)
                    )
                }
                isReady -> {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.onlineGreen.copy(alpha = 0.15f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Ready",
                                tint = colors.onlineGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "READY",
                                color = colors.onlineGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
                !isEmptySlot -> {
                    Text(
                        text = "STANDBY",
                        color = colors.textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun ArenaLevelCard(
    level: Int,
    title: String,
    xp: Long,
    nextLevelXp: Long,
    progressRatio: Float,
    rank: Int?,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val animatedProgress by animateFloatAsState(
        targetValue = progressRatio.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 600),
        label = "royalLudoXp"
    )

    RoyalGameCard(
        modifier = modifier,
        highlightBorder = colors.accentBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.goldAccent.copy(alpha = 0.16f))
                        .border(1.dp, colors.goldBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Stars,
                        contentDescription = "Arena Level",
                        tint = colors.goldAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = "LEVEL $level • $title",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (rank != null) "Royal Ludo Rank #$rank" else "Royal Ludo Arena Progression",
                        color = colors.accentCyan,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Text(
                text = "%,d XP".format(xp),
                color = colors.goldAccent,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = colors.accentCyan,
            trackColor = colors.secondaryGlass,
            strokeCap = StrokeCap.Round
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Royal Ludo Arena • Separate from KUSHWANTA XP",
                color = colors.textSecondary,
                fontSize = 11.sp
            )
            Text(
                text = "Next: %,d XP".format(nextLevelXp),
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun PremiumSectionHeader(
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }
        }
        if (!badge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = colors.accentCyan.copy(alpha = 0.12f),
                border = BorderStroke(0.8.dp, colors.accentBorder)
            ) {
                Text(
                    text = badge,
                    color = colors.accentCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.7.sp,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun RoyalGameModeCard(
    mode: LudoGameMode,
    isSelected: Boolean,
    showCoinCost: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val border = if (isSelected) colors.accentCyan else colors.subtleBorder

    RoyalGameCard(
        modifier = modifier,
        highlightBorder = border,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = mode.title,
                color = colors.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isSelected) colors.accentCyan.copy(alpha = 0.16f) else colors.secondaryGlass
            ) {
                Text(
                    text = "${mode.tokensPerPlayer} TOKEN${if (mode.tokensPerPlayer > 1) "S" else ""}",
                    color = if (isSelected) colors.accentCyan else colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = mode.subtitle,
            color = colors.textSecondary,
            fontSize = 12.sp
        )
        if (showCoinCost) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "0 Coins Entry • Free to play with system match & skill rewards",
                color = colors.goldAccent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun RoyalDialog(
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = RoyalLudoTheme.colors
    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colors.elevatedSurface,
            border = BorderStroke(1.2.dp, colors.goldBorder),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.goldAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = colors.goldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                content()
            }
        }
    }
}

@Composable
fun RoyalBottomNavigation(
    currentDestination: LudoDestination,
    onSelectTab: (LudoBottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    NavigationBar(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("royal_ludo_bottom_nav"),
        containerColor = colors.elevatedSurface,
        tonalElevation = 4.dp
    ) {
        LudoBottomTab.entries.forEach { tab ->
            val selected = currentDestination.routeId == tab.destination.routeId
            val icon = when (tab) {
                LudoBottomTab.HOME -> Icons.Default.Home
                LudoBottomTab.FRIENDS -> Icons.Default.Group
                LudoBottomTab.WALLET -> Icons.Default.AccountBalanceWallet
                LudoBottomTab.PROFILE -> Icons.Default.Person
            }
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.label
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.accentCyan,
                    selectedTextColor = colors.accentCyan,
                    unselectedIconColor = colors.textSecondary,
                    unselectedTextColor = colors.textSecondary,
                    indicatorColor = colors.accentCyan.copy(alpha = 0.14f)
                )
            )
        }
    }
}

@Composable
fun RoyalLoadingIndicator(
    message: String = "Syncing Royal Arena...",
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(
            color = colors.accentCyan,
            trackColor = colors.secondaryGlass,
            strokeWidth = 3.dp
        )
        Text(
            text = message,
            color = colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun PremiumEmptyState(
    icon: ImageVector = Icons.Default.EmojiEvents,
    title: String,
    description: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    GlassPanel(
        modifier = modifier.fillMaxWidth(),
        accentBorderColor = colors.subtleBorder,
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(colors.accentCyan.copy(alpha = 0.12f))
                    .border(1.dp, colors.accentBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = colors.accentCyan,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                color = colors.textSecondary,
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
            if (!actionLabel.isNullOrBlank() && onActionClick != null) {
                Spacer(modifier = Modifier.height(4.dp))
                RoyalSecondaryButton(
                    text = actionLabel,
                    onClick = onActionClick
                )
            }
        }
    }
}
