package com.example.mindarena.ludo.ui.extras

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.model.LobbyEntryTab
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoMatchHistoryItem
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.ui.components.PremiumEmptyState
import com.example.mindarena.ludo.ui.components.RoyalDialog
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

private enum class HistoryFilter(val label: String) {
    ALL("All Matches"),
    SOLO("Solo"),
    TEAM("Team")
}

@Composable
fun RoyalLudoHistoryScreen(
    historyState: LudoDataState<List<LudoMatchHistoryItem>>,
    hasMoreHistory: Boolean = false,
    isLoadingOlderHistory: Boolean = false,
    onLoadOlderHistory: () -> Unit = {},
    onPlayNow: (LobbyEntryTab) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    var selectedMatchForDetails by remember { mutableStateOf<LudoMatchHistoryItem?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("royal_ludo_history_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        text = "GAME HISTORY",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "Completed Royal Ludo match archive",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryFilter.entries.forEach { option ->
                    val selected = filter == option
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { filter = option },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) colors.accentCyan.copy(alpha = 0.16f) else colors.secondaryGlass,
                        border = BorderStroke(1.dp, if (selected) colors.accentCyan else colors.subtleBorder)
                    ) {
                        Text(
                            text = option.label,
                            color = if (selected) colors.accentCyan else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        when (historyState) {
            LudoDataState.Loading -> item { RoyalLoadingIndicator("Loading match history...") }
            is LudoDataState.Unavailable -> item {
                PremiumEmptyState(title = "History Unavailable", description = historyState.reason)
            }
            is LudoDataState.Ready -> {
                val filtered = historyState.data.filter { item ->
                    when (filter) {
                        HistoryFilter.ALL -> true
                        HistoryFilter.SOLO -> item.matchFormat.isSoloFormat
                        HistoryFilter.TEAM -> item.matchFormat.isTeamFormat
                    }
                }
                if (filtered.isEmpty()) {
                    item {
                        PremiumEmptyState(
                            icon = Icons.Default.History,
                            title = "No Royal Ludo Matches Recorded Yet",
                            description = "Play a Solo or Team online match—your verified placements, base & skill coin rewards, and XP gains appear here automatically.",
                            actionLabel = "Open Match Lobby",
                            onActionClick = { onPlayNow(LobbyEntryTab.ONLINE_MATCHMAKING) }
                        )
                    }
                } else {
                    items(filtered, key = { it.matchId }) { item ->
                        val outcomeColor = when (item.resultLabel.uppercase()) {
                            "WIN" -> colors.onlineGreen
                            "DRAW" -> colors.goldAccent
                            else -> colors.danger
                        }
                        RoyalGameCard(
                            highlightBorder = outcomeColor.copy(alpha = 0.35f),
                            onClick = { selectedMatchForDetails = item }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = outcomeColor.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = item.resultLabel.uppercase(),
                                                color = outcomeColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = "${item.matchFormat.shortLabel} • ${item.mode.title} • #${item.placement}",
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (!item.teamLabel.isNullOrBlank()) {
                                        Text(
                                            text = item.teamLabel,
                                            color = colors.goldAccent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    if (item.opponentNames.isNotEmpty()) {
                                        Text(
                                            text = "Opponents: ${item.opponentNames.joinToString(", ")}",
                                            color = colors.textSecondary,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (item.playerColors.isNotEmpty()) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                item.playerColors.forEach { tc ->
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(tc.primaryHex))
                                                            .border(0.8.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "${item.durationLabel} • ${item.dateLabel}",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "+${item.xpEarned} XP",
                                        color = colors.accentCyan,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    if (item.totalCoinsAwarded > 0L) {
                                        Text(
                                            text = "+${item.totalCoinsAwarded} Coins",
                                            color = colors.goldAccent,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    } else {
                                        Text(
                                            text = item.completionStatus,
                                            color = colors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (hasMoreHistory) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isLoadingOlderHistory) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(28.dp),
                                        color = colors.accentCyan,
                                        strokeWidth = 2.5.dp
                                    )
                                } else {
                                    RoyalSecondaryButton(
                                        text = "Load Older Matches",
                                        onClick = onLoadOlderHistory,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val details = selectedMatchForDetails
    if (details != null) {
        RoyalDialog(
            title = "Match Details",
            onDismissRequest = { selectedMatchForDetails = null },
            icon = Icons.Default.EmojiEvents
        ) {
            DetailRow("Result", "${details.resultLabel} (Rank #${details.placement}/${details.playerCount})")
            DetailRow("Format", "${details.matchFormat.label} • ${details.mode.title}")
            DetailRow("Status", details.completionStatus)
            details.teamLabel?.let { DetailRow("Team", it) }
            DetailRow("Entry Fee", "0 Coins (Free to Play)")
            DetailRow("Base Coin Reward", "+${details.baseRewardCoins} Coins")
            DetailRow("Skill Bonus", "+${details.skillBonusCoins} Coins (Score ${details.skillScore}/100)")
            DetailRow("Total Coins Awarded", "+${details.totalCoinsAwarded} Royal Gold Coins")
            DetailRow("Duration", details.durationLabel)
            DetailRow("Completed", details.dateLabel)
            DetailRow("Arena XP Earned", "+${details.xpEarned} XP")
            if (details.opponentNames.isNotEmpty()) {
                DetailRow("Opponents", details.opponentNames.joinToString(", "))
            }
            if (details.matchId.isNotBlank()) {
                DetailRow("Match ID", details.matchId)
            }
            details.rewardTransactionId?.let { DetailRow("Reward Tx", it) }
            Spacer(modifier = Modifier.height(6.dp))
            RoyalSecondaryButton(
                text = "Close",
                onClick = { selectedMatchForDetails = null },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val colors = RoyalLudoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = colors.textSecondary, fontSize = 12.sp)
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
