package com.example.mindarena.ludo.ui.extras

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.model.LudoAdminMonitoringSnapshot
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.OnlineStatusIndicator
import com.example.mindarena.ludo.ui.components.PremiumEmptyState
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AdminMonitorSection(val label: String) {
    OVERVIEW("Overview"),
    PLAYERS("Players"),
    WALLETS("Wallets"),
    MATCHES("Matches"),
    SKILL("Skill"),
    REPORTS("Reports")
}

/**
 * Authorized-only read-only Royal Ludo Firebase RTDB Monitoring View.
 * Strictly guarded by /ludoAdmins/{uid} == true on both RTDB rules and ViewModel state.
 * Contains zero ads and never exposes unrestricted general chat room messages.
 */
@Composable
fun RoyalLudoAdminScreen(
    isAuthorized: Boolean,
    isLoading: Boolean,
    snapshot: LudoAdminMonitoringSnapshot?,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    var selectedSection by remember { mutableStateOf(AdminMonitorSection.OVERVIEW) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(isAuthorized) {
        if (isAuthorized && snapshot == null && !isLoading) {
            onRefresh()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.background, colors.elevatedSurface)))
            .statusBarsPadding()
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
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("ludo_admin_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }
                Column {
                    Text(
                        text = "ROYAL LUDO ADMIN MONITOR",
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "Read-only Firebase RTDB audit • Zero ads",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (isAuthorized) {
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier.testTag("ludo_admin_refresh_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh monitoring data",
                        tint = colors.goldAccent
                    )
                }
            }
        }

        if (!isAuthorized) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                PremiumEmptyState(
                    icon = Icons.Default.Lock,
                    title = "Administrator Access Required",
                    description = "Monitoring data is protected by Firebase RTDB security rules (/ludoAdmins/{uid} == true). Regular accounts cannot access cross-player telemetry.",
                    actionLabel = "Go Back",
                    onActionClick = onBack
                )
            }
            return
        }

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(AdminMonitorSection.entries, key = { it.name }) { section ->
                val selected = section == selectedSection
                FilterChip(
                    selected = selected,
                    onClick = { selectedSection = section },
                    label = {
                        Text(
                            text = section.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.goldAccent.copy(alpha = 0.18f),
                        selectedLabelColor = colors.goldAccent,
                        containerColor = colors.secondaryGlass,
                        labelColor = colors.textSecondary
                    )
                )
            }
        }

        if (isLoading && snapshot == null) {
            RoyalLoadingIndicator(message = "Loading RTDB monitoring snapshot...")
            return
        }

        if (snapshot == null) {
            Column(modifier = Modifier.padding(16.dp)) {
                PremiumEmptyState(
                    icon = Icons.Default.AdminPanelSettings,
                    title = "Monitoring Snapshot Unavailable",
                    description = "Tap Refresh to query /ludoProfiles, /ludoWallets, /ludoMatches, /ludoCoinTransactions, and /ludoChatReports.",
                    actionLabel = "Load Snapshot",
                    onActionClick = onRefresh
                )
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassPanel(accentBorderColor = colors.goldBorder) {
                    Text(
                        text = "Read-Only RTDB Telemetry • Synced ${formatMonitorTime(snapshot.loadedAtMillis)}",
                        color = colors.goldAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Client-only Firebase RTDB monitoring view. Server-side Cloud Functions are not deployed; all values come directly from saved Firebase RTDB nodes.",
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            when (selectedSection) {
                AdminMonitorSection.OVERVIEW -> {
                    item {
                        RoyalGameCard(highlightBorder = colors.accentBorder) {
                            Text(
                                text = "ARENA OPERATIONS OVERVIEW",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            AdminMetricRow("Registered Ludo Players", "${snapshot.totalRegisteredPlayers}")
                            AdminMetricRow("Currently Online", "${snapshot.activeOnlinePlayers}")
                            AdminMetricRow("Total Recorded Matches", "${snapshot.totalMatchesRecorded}")
                            AdminMetricRow("Completed / Cancelled", "${snapshot.completedMatchesCount} / ${snapshot.cancelledMatchesCount}")
                            AdminMetricRow("Solo vs Team Matches", "${snapshot.soloMatchesCount} / ${snapshot.teamMatchesCount}")
                            AdminMetricRow("Coins Granted (Total)", "%,d Coins".format(snapshot.totalCoinsDistributed))
                            AdminMetricRow("Base / Skill / 72h Recovery", "%,d / %,d / %,d".format(
                                snapshot.totalBaseRewardsDistributed,
                                snapshot.totalSkillBonusesDistributed,
                                snapshot.totalRecoveryBonusesDistributed
                            ))
                            AdminMetricRow("Coins Spent on Cosmetics", "%,d Coins".format(snapshot.totalCoinsSpentOnCosmetics))
                            AdminMetricRow("Active 72h Cooldown Wallets", "${snapshot.activeZeroBalanceCooldownCount}")
                            AdminMetricRow("Pending Chat Reports", "${snapshot.reports.size}")
                        }
                    }
                }

                AdminMonitorSection.PLAYERS -> {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = "Search players", tint = colors.accentCyan)
                            },
                            placeholder = {
                                Text("Search UID, KSH Player ID, or Name", color = colors.textSecondary, fontSize = 13.sp)
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.subtleBorder,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val trimmed = searchQuery.trim()
                    val filteredPlayers = if (trimmed.isBlank()) {
                        snapshot.players
                    } else {
                        snapshot.players.filter {
                            it.uid.contains(trimmed, ignoreCase = true) ||
                                it.playerId.contains(trimmed, ignoreCase = true) ||
                                it.displayName.contains(trimmed, ignoreCase = true)
                        }
                    }
                    if (filteredPlayers.isEmpty()) {
                        item {
                            PremiumEmptyState(
                                title = "No Matching Players",
                                description = "Try another Firebase UID, KSH-XXXXXX ID, or display name."
                            )
                        }
                    } else {
                        items(filteredPlayers, key = { it.uid }) { p ->
                            RoyalGameCard(highlightBorder = colors.subtleBorder) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = p.displayName,
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${p.playerId} • UID: ${p.uid}",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OnlineStatusIndicator(isOnline = p.isOnline)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                AdminMetricRow("Level / XP", "Lvl ${p.arenaLevel} (${p.arenaTitle}) • %,d XP".format(p.xp))
                                AdminMetricRow("Matches / Wins", "${p.matchesPlayed} played / ${p.matchesWon} won")
                                AdminMetricRow("Wallet Balance", p.walletBalance?.let { "%,d Coins".format(it) } ?: "Not initialized")
                                AdminMetricRow("Earned / Spent", "%,d / %,d Coins".format(p.totalCoinsEarned, p.totalCoinsSpent))
                                AdminMetricRow("Recovery Bonuses / Cosmetics", "${p.recoveryBonusCount}x • ${p.ownedCosmeticsCount} owned")
                                AdminMetricRow("Royal Crown", if (p.crownClaimed) "Claimed" else "Not claimed")
                            }
                        }
                    }
                }

                AdminMonitorSection.WALLETS -> {
                    item {
                        RoyalGameCard(highlightBorder = colors.goldBorder) {
                            Text(
                                text = "COIN LEDGER SUMMARY",
                                color = colors.goldAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            AdminMetricRow("Total Coins Granted", "%,d Coins".format(snapshot.totalCoinsDistributed))
                            AdminMetricRow("Base Match Rewards", "%,d Coins".format(snapshot.totalBaseRewardsDistributed))
                            AdminMetricRow("Validated Skill Bonuses", "%,d Coins".format(snapshot.totalSkillBonusesDistributed))
                            AdminMetricRow("72h Zero-Balance Recovery", "%,d Coins".format(snapshot.totalRecoveryBonusesDistributed))
                            AdminMetricRow("Cosmetic Store Spending", "%,d Coins".format(snapshot.totalCoinsSpentOnCosmetics))
                        }
                    }
                    if (snapshot.recentTransactions.isEmpty()) {
                        item {
                            PremiumEmptyState(
                                title = "No Ledger Entries Yet",
                                description = "Recent Royal Gold Coin ledger records will appear here once transactions occur."
                            )
                        }
                    } else {
                        items(snapshot.recentTransactions, key = { "${it.id}_${it.createdAt}" }) { tx ->
                            GlassPanel(accentBorderColor = colors.subtleBorder) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${tx.type.label}: ${tx.title}",
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Tx: ${tx.id} • ${tx.timestampLabel}",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = "Bal: %,d -> %,d Coins".format(tx.balanceBefore, tx.balanceAfter),
                                            color = colors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Text(
                                        text = if (tx.amountDelta >= 0) "+${tx.amountDelta}" else "${tx.amountDelta}",
                                        color = if (tx.amountDelta >= 0) colors.onlineGreen else colors.goldAccent,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }

                AdminMonitorSection.MATCHES -> {
                    if (snapshot.recentMatches.isEmpty()) {
                        item {
                            PremiumEmptyState(
                                title = "No Finalized Matches",
                                description = "Completed Royal Ludo matches saved under /ludoMatches will appear here."
                            )
                        }
                    } else {
                        items(snapshot.recentMatches, key = { it.matchId }) { m ->
                            RoyalGameCard(highlightBorder = colors.subtleBorder) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${m.matchFormat.shortLabel} • ${m.gameMode.title}",
                                        color = colors.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = m.completionStatus,
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                AdminMetricRow("Match ID", m.matchId)
                                AdminMetricRow("Room Type", m.roomType.name)
                                AdminMetricRow("Participants", "${m.participantUids.size} (${m.participantPlayerIds.joinToString()})")
                                m.winningTeamId?.let { AdminMetricRow("Winning Team", it) }
                                AdminMetricRow("Finalized", formatMonitorTime(m.finalizedAt))
                            }
                        }
                    }
                }

                AdminMonitorSection.SKILL -> {
                    item {
                        RoyalGameCard(highlightBorder = colors.accentBorder) {
                            Text(
                                text = "SKILL BONUS ANALYTICS",
                                color = colors.accentCyan,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            AdminMetricRow("Average Validated Skill Score", String.format(Locale.US, "%.1f / 100", snapshot.averageSkillScore))
                            AdminMetricRow("Average Eligible Skill Bonus", String.format(Locale.US, "%.1f / 20 Coins", snapshot.averageSkillBonusCoins))
                            AdminMetricRow("Total Skill Bonuses Granted", "%,d Coins".format(snapshot.totalSkillBonusesDistributed))
                        }
                    }
                    val skilledParticipants = snapshot.recentMatches.flatMap { match ->
                        match.participants.values.map { p -> match.matchId to p }
                    }
                    items(skilledParticipants, key = { "${it.first}_${it.second.uid}" }) { (matchId, p) ->
                        GlassPanel(accentBorderColor = colors.subtleBorder) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${p.displayName} (${p.playerId})",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Score ${p.skillScore} • +${p.skillBonusCoins} Bonus",
                                    color = colors.goldAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Text(
                                text = "Match $matchId • Finished ${p.finishedTokens} • Captures ${p.opponentCaptures} • Base +${p.baseRewardCoins} • XP +${p.xpReward}",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                AdminMonitorSection.REPORTS -> {
                    if (snapshot.reports.isEmpty()) {
                        item {
                            PremiumEmptyState(
                                title = "No Reported Chat Messages",
                                description = "Only user-flagged content under /ludoChatReports is reviewed here; private room chat is never exposed for general browsing."
                            )
                        }
                    } else {
                        items(snapshot.reports, key = { it.reportId }) { rep ->
                            RoyalGameCard(highlightBorder = colors.danger.copy(alpha = 0.55f)) {
                                Text(
                                    text = "Report ${rep.reportId} • ${rep.chatContext.name}",
                                    color = colors.danger,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                AdminMetricRow("Room ID", rep.roomId)
                                AdminMetricRow("Reported UID", rep.reportedUid)
                                AdminMetricRow("Reporter UID", rep.reporterUid)
                                AdminMetricRow("Reason", rep.reason)
                                AdminMetricRow("Excerpt", rep.messageExcerpt)
                                AdminMetricRow("Submitted", formatMonitorTime(rep.createdAt))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminMetricRow(label: String, value: String) {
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
            fontSize = 12.sp,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.55f)
        )
    }
}

private fun formatMonitorTime(millis: Long): String {
    if (millis <= 0L) return "Unknown"
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(millis))
}
