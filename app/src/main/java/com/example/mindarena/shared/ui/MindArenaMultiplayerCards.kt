package com.example.mindarena.shared.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.config.RoyalLudoAccessState
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

@Composable
fun SnakesLaddersHubCard(
    accessState: RoyalLudoAccessState,
    onOpenSnakesLadders: () -> Unit,
    modifier: Modifier = Modifier
) {
    ArenaMultiplayerSuiteHubCard(
        title = "SNAKES & LADDERS ONLINE",
        subtitle = "Classic 1–100 Board • Exact or Bounce Finish",
        playerCountBadge = "2P / 3P / 4P ONLINE",
        ctaLabel = "PLAY SNAKES & LADDERS",
        icon = Icons.Default.GridOn,
        accentColor = RoyalLudoTheme.colors.accentCyan,
        accessState = accessState,
        onClick = onOpenSnakesLadders,
        testTag = "snakes_ladders_hub_card",
        ctaTestTag = "snakes_ladders_open_cta",
        modifier = modifier
    )
}

@Composable
fun CardGamesHubCard(
    accessState: RoyalLudoAccessState,
    onOpenCardGames: () -> Unit,
    modifier: Modifier = Modifier
) {
    ArenaMultiplayerSuiteHubCard(
        title = "CASUAL CARD GAMES",
        subtitle = "Go Fish • Crazy Eights • Memory Match Cards",
        playerCountBadge = "2–4 PLAYERS • FREE",
        ctaLabel = "ENTER CARD GAMES",
        icon = Icons.Default.Style,
        accentColor = RoyalLudoTheme.colors.goldAccent,
        accessState = accessState,
        onClick = onOpenCardGames,
        testTag = "card_games_hub_card",
        ctaTestTag = "card_games_open_cta",
        modifier = modifier
    )
}

@Composable
private fun ArenaMultiplayerSuiteHubCard(
    title: String,
    subtitle: String,
    playerCountBadge: String,
    ctaLabel: String,
    icon: ImageVector,
    accentColor: Color,
    accessState: RoyalLudoAccessState,
    onClick: () -> Unit,
    testTag: String,
    ctaTestTag: String,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = accessState.isUnlocked, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        color = colors.elevatedSurface,
        border = BorderStroke(1.2.dp, if (accessState.isUnlocked) accentColor.copy(alpha = 0.55f) else colors.subtleBorder),
        shadowElevation = if (colors.isDark) 6.dp else 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(1.2.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = playerCountBadge,
                        color = accentColor,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Button(
                onClick = onClick,
                enabled = accessState.isUnlocked,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = if (accentColor == colors.goldAccent) colors.onGold else colors.onAccent,
                    disabledContainerColor = colors.secondaryGlass,
                    disabledContentColor = colors.textSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(ctaTestTag)
            ) {
                Icon(
                    imageVector = if (accessState.isUnlocked) Icons.Default.PlayArrow else Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (accessState.isUnlocked) ctaLabel else (accessState.lockReason ?: "LOCKED"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
            }
        }
    }
}
