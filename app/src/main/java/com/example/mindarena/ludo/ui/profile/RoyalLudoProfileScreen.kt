package com.example.mindarena.ludo.ui.profile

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.WorkspacePremium
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.model.LudoCoinWallet
import com.example.mindarena.ludo.domain.model.LudoCoinWalletStatus
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoMatchHistoryItem
import com.example.mindarena.ludo.domain.model.LudoPlayerCosmeticsState
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoRegistrationStatus
import com.example.mindarena.ludo.domain.model.LudoRoyalCrownState
import com.example.mindarena.ludo.navigation.LudoDestination
import com.example.mindarena.ludo.ui.components.ArenaLevelCard
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.OnlineStatusIndicator
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.PremiumSectionHeader
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

@Composable
fun RoyalLudoProfileScreen(
    profileState: LudoDataState<LudoProfile>,
    wallet: LudoCoinWallet? = null,
    recentMatches: List<LudoMatchHistoryItem> = emptyList(),
    cosmeticsState: LudoPlayerCosmeticsState = LudoPlayerCosmeticsState(),
    crownState: LudoRoyalCrownState = LudoRoyalCrownState(),
    isClaimingCrown: Boolean = false,
    onClaimRoyalCrown: () -> Unit = {},
    onBack: () -> Unit,
    onNavigate: (LudoDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val clipboard = LocalClipboardManager.current
    var copiedMessage by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("royal_ludo_profile_screen"),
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
                        text = "ROYAL PLAYER PASSPORT",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "Royal Ludo identity, stats & coin balance",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        when (profileState) {
            LudoDataState.Loading -> {
                item { RoyalLoadingIndicator("Loading KUSHWANTA Identity...") }
            }
            is LudoDataState.Unavailable -> {
                item {
                    GlassPanel {
                        Text(
                            text = profileState.reason,
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            is LudoDataState.Ready -> {
                val profile = profileState.data
                val equippedFrame = RoyalLudoCosmeticCatalog.findById(
                    cosmeticsState.equippedProfileFrameId ?: profile.equippedFrameId
                )
                val equippedEffect = RoyalLudoCosmeticCatalog.findById(
                    cosmeticsState.equippedProfileEffectId ?: profile.equippedProfileEffectId
                )
                val equippedTitle = RoyalLudoCosmeticCatalog.titleTextForId(
                    cosmeticsState.equippedProfileTitleId
                ) ?: profile.equippedTitle
                val equippedBadge = cosmeticsState.equippedProfileBadgeId ?: profile.equippedBadgeId
                val badgeLabel = when (equippedBadge) {
                    RoyalLudoCosmeticCatalog.ROYAL_CROWN_BADGE_ID -> "CROWN"
                    else -> RoyalLudoCosmeticCatalog.findById(equippedBadge)?.badgeLabel
                }

                item {
                    RoyalGameCard(
                        highlightBorder = equippedEffect?.let { Color(it.primaryHex) } ?: colors.goldBorder
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PlayerAvatar(
                                displayName = profile.displayName,
                                photoUrl = profile.photoUrl,
                                size = 92.dp,
                                borderColor = colors.goldAccent,
                                frameHighlightColor = equippedFrame?.let { Color(it.primaryHex) },
                                badgeLabel = badgeLabel,
                                isOnline = profile.isOnline
                            )

                            Text(
                                text = profile.displayName,
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black
                            )
                            if (!equippedTitle.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = colors.goldAccent.copy(alpha = 0.16f),
                                    border = BorderStroke(0.8.dp, colors.goldBorder)
                                ) {
                                    Text(
                                        text = equippedTitle,
                                        color = colors.goldAccent,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OnlineStatusIndicator(isOnline = profile.isOnline)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = colors.accentCyan.copy(alpha = 0.14f),
                                    border = BorderStroke(0.8.dp, colors.accentBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VerifiedUser,
                                            contentDescription = "Auth Provider",
                                            tint = colors.accentCyan,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = profile.authProviderLabel,
                                            color = colors.accentCyan,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // KSH-XXXXXX Player ID contract box
                            GlassPanel(
                                modifier = Modifier.fillMaxWidth(),
                                accentBorderColor = colors.accentBorder,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "ROYAL LUDO PLAYER ID (KSH-XXXXXX)",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.6.sp
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = profile.playerId.displayCode,
                                            color = if (profile.playerId.isRegistered) colors.goldAccent else colors.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = when (profile.playerId.status) {
                                                LudoRegistrationStatus.REGISTERED -> "Permanent ID verified on Firebase RTDB"
                                                LudoRegistrationStatus.PENDING_PART2_REGISTRATION ->
                                                    "Syncing permanent KSH-XXXXXX ID with Firebase RTDB..."
                                                LudoRegistrationStatus.UNAUTHENTICATED ->
                                                    "Sign in to KUSHWANTA to claim your unique KSH Player ID"
                                            },
                                            color = colors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    IconButton(
                                        enabled = profile.playerId.isRegistered,
                                        onClick = {
                                            profile.playerId.rawCode?.let { code ->
                                                clipboard.setText(AnnotatedString(code))
                                                copiedMessage = "Copied $code"
                                            }
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy Player ID",
                                            tint = if (profile.playerId.isRegistered) colors.accentCyan else colors.textSecondary
                                        )
                                    }
                                }
                            }

                            if (!copiedMessage.isNullOrBlank()) {
                                Text(
                                    text = copiedMessage!!,
                                    color = colors.accentCyan,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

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

                // Royal Crown 7-Day Streak Card
                item {
                    val streakDays = crownState.currentAppStreakDays.coerceAtLeast(profile.streakDays)
                    RoyalGameCard(
                        highlightBorder = if (crownState.crownClaimed || crownState.crownEligible) colors.goldAccent else colors.accentBorder
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WorkspacePremium,
                                contentDescription = "Royal Crown Milestone",
                                tint = colors.goldAccent,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ROYAL CROWN • 7-DAY STREAK",
                                    color = colors.goldAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = when {
                                        crownState.crownClaimed -> "Claimed • Crown Sovereign Title & Badge Active"
                                        crownState.crownEligible -> "7/7 Days Complete! Claim your exclusive Royal Crown now."
                                        else -> "$streakDays / ${crownState.requiredStreakDays} consecutive days completed"
                                    },
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (crownState.crownEligible && !crownState.crownClaimed) {
                            Spacer(modifier = Modifier.height(10.dp))
                            RoyalPrimaryButton(
                                text = if (isClaimingCrown) "CLAIMING..." else "CLAIM ROYAL CROWN",
                                icon = Icons.Default.WorkspacePremium,
                                enabled = !isClaimingCrown,
                                useGoldStyle = true,
                                onClick = onClaimRoyalCrown,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "profile_claim_royal_crown_btn"
                            )
                        }
                    }
                }

                // Current Royal Gold Coins summary card
                item {
                    RoyalGameCard(
                        highlightBorder = colors.goldBorder,
                        onClick = { onNavigate(LudoDestination.CoinWallet) }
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
                                Icon(
                                    imageVector = Icons.Default.MonetizationOn,
                                    contentDescription = "Royal Gold Coins Balance",
                                    tint = colors.goldAccent,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column {
                                    Text(
                                        text = "ROYAL GOLD COINS BALANCE",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.6.sp
                                    )
                                    val balLabel = when {
                                        wallet?.balance != null -> "%,d Coins".format(wallet.balance)
                                        wallet?.status == LudoCoinWalletStatus.UNAUTHENTICATED -> "Sign in required"
                                        else -> "Syncing..."
                                    }
                                    Text(
                                        text = balLabel,
                                        color = if (wallet?.balance == 0L) colors.danger else colors.goldAccent,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                            Text(
                                text = "Open Wallet ->",
                                color = colors.accentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                item {
                    PremiumSectionHeader(
                        title = "Ludo Career Metrics",
                        subtitle = "Win rate: ${profile.statistics.winRatePercent}% • Synced from Firebase RTDB",
                        badge = if (profile.arenaRank != null) "RANK #${profile.arenaRank}" else "LIVE STATS"
                    )
                }

                item {
                    val s = profile.statistics
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileMetricBox("Completed", "${s.completedMatches}", colors.accentCyan, Modifier.weight(1f))
                            ProfileMetricBox("Wins", "${s.matchesWon}", colors.goldAccent, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileMetricBox("Losses / Draws", "${s.matchesLost} / ${s.matchesDrawn}", colors.textSecondary, Modifier.weight(1f))
                            ProfileMetricBox("Cancel / Abandon", "${s.cancelledMatches} / ${s.abandonedMatches}", colors.danger, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileMetricBox("Solo Wins", "${s.soloWins} / ${s.soloMatches}", colors.accentCyan, Modifier.weight(1f))
                            ProfileMetricBox("Team Wins", "${s.teamWins} / ${s.teamMatches}", colors.goldAccent, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileMetricBox("Best Streak", "${s.bestWinStreak} (Now ${s.currentWinStreak})", colors.onlineGreen, Modifier.weight(1f))
                            ProfileMetricBox("Highest Rank", s.highestRank?.let { "#$it" } ?: "—", colors.goldAccent, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileMetricBox("Tokens Home / Cap", "${s.totalTokensFinished} / ${s.totalCaptures}", colors.accentCyan, Modifier.weight(1f))
                            ProfileMetricBox("Highest Level", "Lvl ${s.highestLevel}", colors.goldAccent, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileMetricBox("Coins Earned / Spent", "%,d / %,d".format(s.totalCoinsEarned, s.totalCoinsSpent), colors.onlineGreen, Modifier.weight(1f))
                            ProfileMetricBox("Cosmetics Owned", "${cosmeticsState.ownedIds.size.coerceAtLeast(s.cosmeticPurchasesCount)}", colors.goldAccent, Modifier.weight(1f))
                        }
                    }
                }

                if (recentMatches.isNotEmpty()) {
                    item {
                        PremiumSectionHeader(
                            title = "Recent Match History",
                            subtitle = "Last ${recentMatches.take(3).size} verified matches",
                            badge = "RECENT"
                        )
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            recentMatches.take(3).forEach { match ->
                                GlassPanel(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${match.resultLabel} • ${match.matchFormat.shortLabel} (${match.mode.title})",
                                                color = colors.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${match.durationLabel} • ${match.dateLabel}",
                                                color = colors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "+${match.xpEarned} XP",
                                                color = colors.accentCyan,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            if (match.totalCoinsAwarded > 0L) {
                                                Text(
                                                    text = "+${match.totalCoinsAwarded} Coins",
                                                    color = colors.goldAccent,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoyalSecondaryButton(
                            text = "Open Cosmetic Store",
                            icon = Icons.Default.Palette,
                            onClick = { onNavigate(LudoDestination.CosmeticStore) },
                            borderColor = colors.goldBorder,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "profile_cosmetic_store_btn"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RoyalSecondaryButton(
                                text = "Coin Wallet",
                                icon = Icons.Default.AccountBalanceWallet,
                                onClick = { onNavigate(LudoDestination.CoinWallet) },
                                modifier = Modifier.weight(1f)
                            )
                            RoyalSecondaryButton(
                                text = "Match History",
                                icon = Icons.Default.History,
                                onClick = { onNavigate(LudoDestination.History) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileMetricBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    GlassPanel(
        modifier = modifier,
        contentPadding = PaddingValues(12.dp)
    ) {
        Text(
            text = value,
            color = accent,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
