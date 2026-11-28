package com.example.mindarena.ludo.ui.results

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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoMatchResult
import com.example.mindarena.ludo.domain.model.LudoPlayerCosmeticsState
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.ui.components.ArenaLevelCard
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.PremiumSectionHeader
import com.example.mindarena.ludo.ui.components.RoyalDialog
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.ludo.viewmodel.LudoLevelUpBanner

@Composable
fun RoyalLudoResultsScreen(
    result: LudoMatchResult,
    profile: LudoProfile?,
    cosmeticsState: LudoPlayerCosmeticsState = LudoPlayerCosmeticsState(),
    levelUpBanner: LudoLevelUpBanner? = null,
    onDismissLevelUp: () -> Unit = {},
    onPlayAgain: () -> Unit,
    onReturnToLobby: () -> Unit,
    onViewProfile: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val winnerAccent = colors.tokenColor(result.winnerTokenColor)
    val celebration = RoyalLudoCosmeticCatalog.celebrationEffectOrDefault(cosmeticsState.equippedCelebrationEffectId)
    val celebrationGlow = Color(celebration.primaryHex)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("royal_ludo_results_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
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
                        text = "MATCH RESULT SUMMARY",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "${result.mode.title} • ${result.durationLabel}",
                        color = colors.accentCyan,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // 1. Winner / Winning Team Spotlight (rendered with equipped Celebration Effect)
        item {
            RoyalGameCard(highlightBorder = celebrationGlow) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = celebrationGlow.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, celebrationGlow)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = "Winner Crown",
                                tint = celebrationGlow,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    result.isDraw -> "MATCH DRAW"
                                    result.winningTeamLabel != null -> "WINNING TEAM"
                                    else -> "ROYAL CHAMPION"
                                },
                                color = celebrationGlow,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.9.sp
                            )
                        }
                    }

                    PlayerAvatar(
                        displayName = result.winnerName,
                        photoUrl = result.winnerPhotoUrl,
                        size = 84.dp,
                        borderColor = winnerAccent,
                        frameHighlightColor = celebrationGlow,
                        isOnline = true
                    )

                    Text(
                        text = result.winningTeamLabel ?: result.winnerName,
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black
                    )

                    Text(
                        text = "${result.matchFormat.label} • ${result.mode.title} • ${result.durationLabel} • ${celebration.name}",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.accentCyan.copy(alpha = 0.14f),
                        border = BorderStroke(0.8.dp, colors.accentBorder)
                    ) {
                        Text(
                            text = "+${result.totalCoinsAwardedForSelf} Royal Gold Coins • +${result.xpEarnedForSelf} Arena XP",
                            color = colors.accentCyan,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // 3, 4, 5, 6, 8: Base Reward, Skill Bonus, Total Coins Awarded, XP Earned, Updated Coin Balance
        item {
            GlassPanel(accentBorderColor = colors.goldBorder) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MonetizationOn,
                            contentDescription = "System Reward Breakdown",
                            tint = colors.goldAccent
                        )
                        Text(
                            text = "REWARD & XP BREAKDOWN",
                            color = colors.goldAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp
                        )
                    }
                    result.updatedCoinBalance?.let { bal ->
                        Text(
                            text = "Balance: %,d Coins".format(bal),
                            color = colors.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                ResultBreakdownRow("Base Coin Reward", "+${result.baseRewardCoinsForSelf} Coins", colors.goldAccent)
                ResultBreakdownRow(
                    "Skill Bonus (Score ${result.skillScoreForSelf}/100)",
                    "+${result.skillBonusCoinsForSelf} Coins",
                    colors.accentCyan
                )
                ResultBreakdownRow("Total Coins Awarded", "+${result.totalCoinsAwardedForSelf} Coins", colors.onlineGreen)
                ResultBreakdownRow("Royal Ludo XP Earned", "+${result.xpEarnedForSelf} XP", colors.accentCyan)
                ResultBreakdownRow("Match Entry Fee", "0 Coins (System-Funded Rewards)", colors.textSecondary)
                result.rewardTransactionId?.let { txId ->
                    ResultBreakdownRow("Reward Audit Tx", txId, colors.textSecondary)
                }
            }
        }

        // 2. Final Player Positions & Standings
        item {
            PremiumSectionHeader(
                title = "Final Table Standings",
                subtitle = "Finalized placements, rewards & gameplay contributions"
            )
        }

        items(result.standings, key = { "${it.placement}_${it.displayName}_${it.uid}" }) { standing ->
            GlassPanel(
                accentBorderColor = if (standing.isLocalPlayer) colors.accentBorder else colors.subtleBorder
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "#${standing.placement}",
                        color = if (standing.placement == 1) colors.goldAccent else colors.textSecondary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black
                    )
                    PlayerAvatar(
                        displayName = standing.displayName,
                        photoUrl = standing.photoUrl,
                        size = 40.dp,
                        borderColor = colors.tokenColor(standing.tokenColor)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        val teamTag = standing.teamId?.let {
                            if (it == LudoMatchFormat.TEAM_ALPHA) " • Team A" else " • Team B"
                        }.orEmpty()
                        Text(
                            text = "${standing.displayName}$teamTag",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${standing.tokenColor.displayName} • Home ${standing.finishedTokensCount} • Cap ${standing.capturesCount} • Skill ${standing.skillScore}",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "+${standing.totalCoinsAwarded} Coins",
                            color = colors.goldAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "+${standing.xpEarned} XP",
                            color = colors.accentCyan,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // 7. Updated Level Progress
        item {
            ArenaLevelCard(
                level = profile?.arenaLevel ?: result.newArenaLevel,
                title = profile?.arenaTitle ?: "Royal Contender",
                xp = profile?.xp ?: result.updatedArenaXp,
                nextLevelXp = profile?.nextLevelXp ?: 150L,
                progressRatio = profile?.xpProgressRatio ?: 0f,
                rank = profile?.arenaRank
            )
        }

        // 9. Updated Match Statistics
        val stats = result.updatedStats ?: profile?.statistics
        if (stats != null) {
            item {
                GlassPanel(accentBorderColor = colors.subtleBorder) {
                    Text(
                        text = "UPDATED MATCH STATISTICS",
                        color = colors.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ResultBreakdownRow("Matches Played / Won", "${stats.matchesPlayed} / ${stats.matchesWon} (${stats.winRatePercent}%)", colors.goldAccent)
                    ResultBreakdownRow("Solo / Team Wins", "${stats.soloWins} Solo • ${stats.teamWins} Team", colors.accentCyan)
                    ResultBreakdownRow("Current / Best Win Streak", "${stats.currentWinStreak} / ${stats.bestWinStreak}", colors.onlineGreen)
                    ResultBreakdownRow("Lifetime Coins Earned", "%,d Coins".format(stats.totalCoinsEarned), colors.goldAccent)
                }
            }
        }

        // Post-Match Actions (Strictly Ad-Free)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RoyalPrimaryButton(
                    text = "PLAY AGAIN",
                    icon = Icons.Default.Replay,
                    onClick = onPlayAgain,
                    useGoldStyle = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RoyalSecondaryButton(
                        text = "Return Lobby",
                        icon = Icons.Default.MeetingRoom,
                        onClick = onReturnToLobby,
                        modifier = Modifier.weight(1f)
                    )
                    RoyalSecondaryButton(
                        text = "View Profile",
                        icon = Icons.Default.Person,
                        onClick = onViewProfile,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Celebratory Arena Level-Up Dialog (rendered strictly after confirmed Firebase DB update!)
    if (levelUpBanner != null) {
        RoyalDialog(
            title = "ARENA LEVEL UP!",
            onDismissRequest = onDismissLevelUp,
            icon = Icons.Default.Stars
        ) {
            Text(
                text = "Level ${levelUpBanner.previousLevel} -> Level ${levelUpBanner.newLevel}",
                color = colors.goldAccent,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "New Rank Title: ${levelUpBanner.newTitle}",
                color = colors.accentCyan,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Confirmed Royal Ludo XP: %,d XP (excess XP preserved).".format(levelUpBanner.updatedXp),
                color = colors.textSecondary,
                fontSize = 12.5.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            RoyalPrimaryButton(
                text = "AWESOME!",
                onClick = onDismissLevelUp,
                useGoldStyle = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ResultBreakdownRow(
    label: String,
    value: String,
    valueColor: Color
) {
    val colors = RoyalLudoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 12.sp
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
