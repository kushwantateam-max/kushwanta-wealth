package com.example.mindarena.ludo.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoCoinRepository
import com.example.mindarena.ludo.domain.model.LobbyEntryTab
import com.example.mindarena.ludo.domain.model.LudoCoinPolicyConstants
import com.example.mindarena.ludo.domain.model.LudoCoinWallet
import com.example.mindarena.ludo.domain.model.LudoCoinWalletStatus
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.PremiumEmptyState
import com.example.mindarena.ludo.ui.components.PremiumSectionHeader
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

import androidx.compose.material.icons.filled.Palette

@Composable
fun RoyalLudoCoinWalletScreen(
    walletState: LudoDataState<LudoCoinWallet>,
    selectedPlayTier: LudoPlayTier,
    selectedMode: LudoGameMode,
    welcomeBonusBannerMessage: String? = null,
    replenishSuccessBannerMessage: String? = null,
    onDismissWalletBanners: () -> Unit = {},
    onSelectPlayTier: (LudoPlayTier) -> Unit,
    onEnterLobby: (LobbyEntryTab) -> Unit,
    onOpenCosmeticStore: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val readyWalletBalance = (walletState as? LudoDataState.Ready)?.data?.balance ?: 0L
    val targetBalanceInt = readyWalletBalance.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    val animatedBalance by animateIntAsState(
        targetValue = targetBalanceInt,
        animationSpec = tween(durationMillis = 550),
        label = "royalCoinBalanceAnim"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("royal_ludo_wallet_screen"),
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
                        text = LudoCoinPolicyConstants.CURRENCY_DISPLAY_NAME,
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "Persistent Firebase UID virtual gameplay credits",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Welcome Bonus / Replenishment Confirmation Banners
        val activeBanner = welcomeBonusBannerMessage ?: replenishSuccessBannerMessage
        if (!activeBanner.isNullOrBlank()) {
            item {
                AnimatedVisibility(visible = true) {
                    RoyalGameCard(
                        highlightBorder = colors.goldAccent,
                        modifier = Modifier.testTag("ludo_wallet_grant_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.goldAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (welcomeBonusBannerMessage != null) Icons.Default.Stars else Icons.Default.CheckCircle,
                                    contentDescription = "Coins Credited",
                                    tint = colors.goldAccent
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (welcomeBonusBannerMessage != null) "FIRST-TIME WELCOME GRANT" else "72H AUTOMATIC REPLENISHMENT",
                                    color = colors.goldAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.7.sp
                                )
                                Text(
                                    text = activeBanner,
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = onDismissWalletBanners,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss",
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        when (walletState) {
            LudoDataState.Loading -> {
                item { RoyalLoadingIndicator("Syncing Royal Gold Coins wallet...") }
            }
            is LudoDataState.Unavailable -> {
                item {
                    PremiumEmptyState(
                        title = "Wallet Unavailable",
                        description = walletState.reason
                    )
                }
            }
            is LudoDataState.Ready -> {
                val liveWallet = walletState.data
                val displayedStatus = liveWallet.status
                val isZeroBalance = liveWallet.balance == 0L ||
                    displayedStatus == LudoCoinWalletStatus.ZERO_BALANCE_COOLDOWN ||
                    displayedStatus == LudoCoinWalletStatus.ELIGIBLE_FOR_REPLENISH

                // 1. Coin Balance Card
                item {
                    RoyalGameCard(
                        highlightBorder = if (isZeroBalance) {
                            colors.danger.copy(alpha = 0.6f)
                        } else {
                            colors.goldBorder
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (isZeroBalance) colors.danger.copy(alpha = 0.14f)
                                            else colors.goldAccent.copy(alpha = 0.16f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MonetizationOn,
                                        contentDescription = "Royal Gold Coins",
                                        tint = if (isZeroBalance) colors.danger else colors.goldAccent,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = LudoCoinPolicyConstants.CURRENCY_DISPLAY_NAME,
                                        color = colors.textSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.7.sp
                                    )
                                    Text(
                                        text = when (displayedStatus) {
                                            LudoCoinWalletStatus.UNAUTHENTICATED -> "Sign In Required"
                                            LudoCoinWalletStatus.PENDING_PART3_SYNC -> "Initializing Wallet..."
                                            else -> "%,d Coins".format(animatedBalance)
                                        },
                                        color = if (isZeroBalance) colors.danger else colors.goldAccent,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                            if (liveWallet.initialGrantClaimed == true) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = colors.onlineGreen.copy(alpha = 0.14f),
                                    border = BorderStroke(0.8.dp, colors.onlineGreen.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "SYNCED",
                                        color = colors.onlineGreen,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        when (displayedStatus) {
                            LudoCoinWalletStatus.ZERO_BALANCE_COOLDOWN -> {
                                val eligibilityText = FirebaseRoyalLudoCoinRepository.formatEligibilityDateTime(
                                    liveWallet.replenishmentEligibleAtMillis
                                )
                                GlassPanel(
                                    accentBorderColor = colors.danger.copy(alpha = 0.45f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.HourglassBottom,
                                            contentDescription = "72-Hour Replenishment Cooldown",
                                            tint = colors.goldAccent
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = "0 Balance • ${liveWallet.formatCooldownRemaining()}",
                                                color = colors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text(
                                                text = "Eligible after: $eligibilityText",
                                                color = colors.accentCyan,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "500 Royal Gold Coins will credit automatically on your next Royal Ludo entry once the 72-hour cooldown finishes. Free Play stays open now!",
                                                color = colors.textSecondary,
                                                fontSize = 11.5.sp
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                RoyalPrimaryButton(
                                    text = "PLAY FREE PLAY (0 COINS)",
                                    icon = Icons.Default.PlayArrow,
                                    onClick = {
                                        onSelectPlayTier(LudoPlayTier.FREE_PLAY)
                                        onEnterLobby(LobbyEntryTab.ONLINE_MATCHMAKING)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "ludo_wallet_free_play_btn"
                                )
                            }
                            LudoCoinWalletStatus.ELIGIBLE_FOR_REPLENISH -> {
                                GlassPanel(accentBorderColor = colors.goldBorder) {
                                    Text(
                                        text = "72-Hour Replenishment Eligible!",
                                        color = colors.goldAccent,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Your 72-hour cooldown has completed. 500 Royal Gold Coins are automatically credited when your session syncs.",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            LudoCoinWalletStatus.ACTIVE_BALANCE -> {
                                Text(
                                    text = "All Solo & Team matches cost 0 Coins to enter! Spend coins optionally in the ad-free Cosmetic Store, and earn more through match victories & Skill Bonuses.",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            LudoCoinWalletStatus.UNAUTHENTICATED -> {
                                Text(
                                    text = "Sign in to KUSHWANTA with Google or Email to claim your permanent 1,000 Royal Gold Coins welcome bonus.",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            LudoCoinWalletStatus.PENDING_PART3_SYNC -> {
                                Text(
                                    text = "Connecting your permanent Firebase UID wallet...",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Earned: %,d".format(liveWallet.totalCoinsEarned),
                                color = colors.onlineGreen,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Spent: %,d".format(liveWallet.totalCoinsSpent),
                                color = colors.goldAccent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "72h Recoveries: ${liveWallet.recoveryBonusCount}",
                                color = colors.accentCyan,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 2. 0-Coin Match Entry & Cosmetic Store Entry
                item {
                    PremiumSectionHeader(
                        title = "Free Matches & Cosmetic Store",
                        subtitle = "0 Coins entry for every match • Even 0 balance plays freely",
                        badge = "0 COINS ENTRY"
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LudoPlayTier.entries.forEach { tier ->
                            val isSelected = selectedPlayTier == tier
                            RoyalGameCard(
                                highlightBorder = if (isSelected) colors.accentCyan else colors.subtleBorder,
                                onClick = { onSelectPlayTier(tier) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tier.label,
                                            color = colors.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = tier.description,
                                            color = colors.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isSelected) colors.accentCyan.copy(alpha = 0.16f) else colors.secondaryGlass
                                    ) {
                                        Text(
                                            text = "0 COINS",
                                            color = colors.onlineGreen,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        RoyalPrimaryButton(
                            text = "ENTER MATCH LOBBY (0 COINS)",
                            icon = Icons.Default.PlayArrow,
                            onClick = { onEnterLobby(LobbyEntryTab.ONLINE_MATCHMAKING) },
                            useGoldStyle = false,
                            modifier = Modifier.fillMaxWidth()
                        )
                        RoyalSecondaryButton(
                            text = "Open Royal Cosmetic Store",
                            icon = Icons.Default.Palette,
                            onClick = onOpenCosmeticStore,
                            borderColor = colors.goldBorder,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "wallet_open_cosmetic_store_btn"
                        )
                    }
                }

                // 3. Permanent Rules & Strict Ad Policy
                item {
                    GlassPanel(accentBorderColor = colors.goldBorder) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = "Zero Ads Policy",
                                tint = colors.goldAccent
                            )
                            Text(
                                text = "Zero-Ad Economy & Fair Credits Rules",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val rules = listOf(
                            "Welcome Grant: Exactly 1,000 Royal Gold Coins awarded once per verified Firebase UID.",
                            "0-Coin Match Entry: All Solo & Team matches cost 0 Coins to join — 0-balance players are never locked out.",
                            "System Rewards & Skill Bonus: System-funded base coin rewards + up to +20 Skill Bonus coins on eligible wins (zero P2P transfers).",
                            "72-Hour Cooldown: Reaching 0 coins starts a 72-hour recovery window (+500 coins on eligibility, cancelled if balance rises above 0).",
                            "Ad-Free Cosmetic Store: Unlock optional boards, dice, tokens, profile frames/titles/badges, room themes & celebrations with zero ads."
                        )
                        rules.forEach { bullet ->
                            Row(
                                modifier = Modifier.padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = null,
                                    tint = colors.accentCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = bullet,
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }

                // 4. Coin Transaction History
                item {
                    PremiumSectionHeader(
                        title = "Coin Transaction History",
                        subtitle = "Verified grants & match entry deductions",
                        badge = "${liveWallet.transactions.size}"
                    )
                }

                if (liveWallet.transactions.isEmpty()) {
                    item {
                        PremiumEmptyState(
                            icon = Icons.Default.AccountBalanceWallet,
                            title = "No Coin Transactions Yet",
                            description = "Your 1,000 initial welcome grant, 500-coin replenishments, and Coin Play entries will appear here."
                        )
                    }
                } else {
                    items(liveWallet.transactions, key = { it.id }) { tx ->
                        val isCredit = tx.amountDelta >= 0L
                        GlassPanel(
                            accentBorderColor = if (isCredit) {
                                colors.onlineGreen.copy(alpha = 0.28f)
                            } else {
                                colors.danger.copy(alpha = 0.28f)
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = tx.type.label,
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.5.sp
                                    )
                                    Text(
                                        text = tx.note.ifBlank { tx.playTierLabel },
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                    Text(
                                        text = buildString {
                                            append("%,d -> %,d Coins".format(tx.balanceBefore, tx.balanceAfter))
                                            append(" • ")
                                            append(tx.timestampLabel)
                                            if (!tx.roomId.isNullOrBlank()) {
                                                append(" • Room ")
                                                append(tx.roomId.takeLast(6))
                                            }
                                        },
                                        color = colors.accentCyan,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = if (isCredit) "+%,d".format(tx.amountDelta) else "%,d".format(tx.amountDelta),
                                    color = if (isCredit) colors.onlineGreen else colors.danger,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
