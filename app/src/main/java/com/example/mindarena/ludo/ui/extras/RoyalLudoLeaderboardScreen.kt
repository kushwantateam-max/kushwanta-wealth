package com.example.mindarena.ludo.ui.extras

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoLeaderboardCategory
import com.example.mindarena.ludo.domain.model.LudoLeaderboardPreviewEntry
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.ui.components.ArenaLevelCard
import com.example.mindarena.ludo.ui.components.OnlineStatusIndicator
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.PremiumEmptyState
import com.example.mindarena.ludo.ui.components.PremiumSectionHeader
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

@Composable
fun RoyalLudoLeaderboardScreen(
    leaderboardState: LudoDataState<List<LudoLeaderboardPreviewEntry>>,
    profile: LudoProfile?,
    selectedCategory: LudoLeaderboardCategory = LudoLeaderboardCategory.XP,
    onSelectCategory: (LudoLeaderboardCategory) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val sortedEntries = remember(leaderboardState, selectedCategory) {
        if (leaderboardState is LudoDataState.Ready) {
            sortLeaderboardEntries(leaderboardState.data, selectedCategory)
        } else {
            emptyList()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("royal_ludo_leaderboard_screen"),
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
                        text = "ROYAL LUDO LEADERBOARD",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "Live Firebase RTDB /ludoLeaderboard standings",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (profile != null) {
            item {
                ArenaLevelCard(
                    level = profile.arenaLevel,
                    title = profile.arenaTitle,
                    xp = profile.xp,
                    nextLevelXp = profile.nextLevelXp,
                    progressRatio = profile.xpProgressRatio,
                    rank = profile.arenaRank
                )
            }
        }

        item {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(LudoLeaderboardCategory.entries, key = { it.name }) { category ->
                    val selected = category == selectedCategory
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectCategory(category) },
                        label = {
                            Text(
                                text = category.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.goldAccent.copy(alpha = 0.18f),
                            selectedLabelColor = colors.goldAccent,
                            containerColor = colors.secondaryGlass,
                            labelColor = colors.textSecondary
                        ),
                        modifier = Modifier.testTag("ludo_lb_tab_${category.name.lowercase()}")
                    )
                }
            }
        }

        item {
            PremiumSectionHeader(
                title = "Royal Ludo Standings • ${selectedCategory.label}",
                subtitle = when (selectedCategory) {
                    LudoLeaderboardCategory.XP -> "Ranked by verified Royal Ludo Arena XP"
                    LudoLeaderboardCategory.LEVEL -> "Ranked by Arena Level & cumulative XP"
                    LudoLeaderboardCategory.SOLO_WINS -> "Ranked by 2P & 4P Solo match victories"
                    LudoLeaderboardCategory.TEAM_WINS -> "Ranked by 1v1 & 2v2 Team match victories"
                    LudoLeaderboardCategory.BEST_WIN_STREAK -> "Ranked by highest all-time win streak"
                },
                badge = "5-TAB LIVE"
            )
        }

        when (leaderboardState) {
            LudoDataState.Loading -> item { RoyalLoadingIndicator("Loading Royal Ludo standings...") }
            is LudoDataState.Unavailable -> item {
                PremiumEmptyState(title = "Standings Unavailable", description = leaderboardState.reason)
            }
            is LudoDataState.Ready -> {
                if (sortedEntries.isEmpty()) {
                    item {
                        PremiumEmptyState(
                            icon = Icons.Default.EmojiEvents,
                            title = "No Completed Ludo Matches Yet",
                            description = "Complete your first Royal Ludo Online match to appear on the live Ludo leaderboard."
                        )
                    }
                } else {
                    itemsIndexed(sortedEntries, key = { _, e -> e.uid }) { idx, entry ->
                        val displayRank = idx + 1
                        val frameColor = RoyalLudoCosmeticCatalog.findById(entry.equippedFrameId)
                            ?.let { Color(it.primaryHex) }
                        val badgeShort = when (entry.equippedBadgeId) {
                            RoyalLudoCosmeticCatalog.ROYAL_CROWN_BADGE_ID -> "CROWN"
                            else -> RoyalLudoCosmeticCatalog.findById(entry.equippedBadgeId)?.badgeLabel
                        }
                        val metricLabel = when (selectedCategory) {
                            LudoLeaderboardCategory.XP -> "%,d XP".format(entry.xp)
                            LudoLeaderboardCategory.LEVEL -> "LVL ${entry.level}"
                            LudoLeaderboardCategory.SOLO_WINS -> "${entry.soloWins} Solo W"
                            LudoLeaderboardCategory.TEAM_WINS -> "${entry.teamWins} Team W"
                            LudoLeaderboardCategory.BEST_WIN_STREAK -> "${entry.bestWinStreak} Streak"
                        }

                        RoyalGameCard(
                            highlightBorder = if (entry.isCurrentUser) colors.accentCyan else colors.subtleBorder,
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (displayRank <= 3) colors.goldAccent.copy(alpha = 0.16f) else colors.secondaryGlass,
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (displayRank <= 3) colors.goldBorder else colors.subtleBorder
                                    )
                                ) {
                                    Text(
                                        text = "#$displayRank",
                                        color = if (displayRank <= 3) colors.goldAccent else colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }

                                PlayerAvatar(
                                    displayName = entry.displayName,
                                    photoUrl = entry.photoUrl,
                                    size = 42.dp,
                                    borderColor = if (entry.isCurrentUser) colors.accentCyan else colors.subtleBorder,
                                    frameHighlightColor = frameColor,
                                    badgeLabel = badgeShort,
                                    isOnline = entry.isOnline
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = entry.displayName,
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (!entry.equippedTitle.isNullOrBlank()) {
                                            Text(
                                                text = entry.equippedTitle,
                                                color = colors.goldAccent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    val statsSummary = buildString {
                                        if (entry.playerId.isNotBlank()) {
                                            append(entry.playerId).append(" • ")
                                        }
                                        append("Lvl ${entry.level} • ${entry.matchesWon}W/${entry.matchesPlayed}M (${entry.winRatePercent}%)")
                                    }
                                    Text(
                                        text = statsSummary,
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = metricLabel,
                                        color = if (displayRank <= 3) colors.goldAccent else colors.accentCyan,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    OnlineStatusIndicator(isOnline = entry.isOnline)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun sortLeaderboardEntries(
    entries: List<LudoLeaderboardPreviewEntry>,
    category: LudoLeaderboardCategory
): List<LudoLeaderboardPreviewEntry> {
    val comparator = when (category) {
        LudoLeaderboardCategory.XP ->
            compareByDescending<LudoLeaderboardPreviewEntry> { it.xp }
                .thenByDescending { it.matchesWon }
                .thenBy { it.displayName }
        LudoLeaderboardCategory.LEVEL ->
            compareByDescending<LudoLeaderboardPreviewEntry> { it.level }
                .thenByDescending { it.xp }
                .thenBy { it.displayName }
        LudoLeaderboardCategory.SOLO_WINS ->
            compareByDescending<LudoLeaderboardPreviewEntry> { it.soloWins }
                .thenByDescending { it.xp }
                .thenBy { it.displayName }
        LudoLeaderboardCategory.TEAM_WINS ->
            compareByDescending<LudoLeaderboardPreviewEntry> { it.teamWins }
                .thenByDescending { it.xp }
                .thenBy { it.displayName }
        LudoLeaderboardCategory.BEST_WIN_STREAK ->
            compareByDescending<LudoLeaderboardPreviewEntry> { it.bestWinStreak }
                .thenByDescending { it.matchesWon }
                .thenBy { it.displayName }
    }
    return entries.sortedWith(comparator).mapIndexed { index, item ->
        item.copy(rank = index + 1)
    }
}
