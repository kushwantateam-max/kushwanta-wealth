package com.example.mindarena.ludo.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mindarena.ludo.domain.model.LobbyEntryTab
import com.example.mindarena.ludo.domain.model.LudoCoinWallet
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.navigation.LudoDestination
import com.example.mindarena.ludo.ui.components.ArenaLevelCard
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.GoldCoinDisplay
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.PremiumSectionHeader
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.WorkspacePremium
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.model.LudoCoinWalletStatus
import com.example.mindarena.ludo.domain.model.LudoPlayerCosmeticsState
import com.example.mindarena.ludo.domain.model.LudoRoyalCrownState

@Composable
fun RoyalLudoHomeScreen(
    profileState: LudoDataState<LudoProfile>,
    walletState: LudoDataState<LudoCoinWallet>,
    onlineCountState: LudoDataState<Int>,
    recoverableRoom: LudoRoom?,
    isRegisteringPlayerId: Boolean,
    registrationError: String?,
    cosmeticsState: LudoPlayerCosmeticsState = LudoPlayerCosmeticsState(),
    crownState: LudoRoyalCrownState = LudoRoyalCrownState(),
    welcomeBonusBannerMessage: String? = null,
    replenishSuccessBannerMessage: String? = null,
    onDismissWalletBanners: () -> Unit = {},
    onResumeRecoverableRoom: () -> Unit,
    onRetryRegistration: () -> Unit,
    onExitToMindArena: () -> Unit,
    onNavigate: (LudoDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val profile = (profileState as? LudoDataState.Ready)?.data
    val wallet = (walletState as? LudoDataState.Ready)?.data

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("royal_ludo_home_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Top Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onExitToMindArena,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("royal_ludo_exit_hub_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Mind Arena",
                            tint = colors.textPrimary
                        )
                    }
                    Image(
                        painter = painterResource(id = R.drawable.img_royal_ludo_icon),
                        contentDescription = "Royal Ludo Shield Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.2.dp, colors.goldAccent, RoundedCornerShape(12.dp))
                    )
                    Column {
                        Text(
                            text = "ROYAL LUDO",
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            maxLines = 1
                        )
                        Text(
                            text = "THE ROYAL WAY TO PLAY.",
                            color = colors.accentCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.7.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GoldCoinDisplay(
                        balance = wallet?.balance,
                        statusLabel = if (wallet?.balance == null) "Coins" else null,
                        onClick = { onNavigate(LudoDestination.CoinWallet) }
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable { onNavigate(LudoDestination.Profile) },
                        contentAlignment = Alignment.Center
                    ) {
                        val frameColor = RoyalLudoCosmeticCatalog.findById(cosmeticsState.equippedProfileFrameId)
                            ?.let { Color(it.primaryHex) }
                        PlayerAvatar(
                            displayName = profile?.displayName ?: "Player",
                            photoUrl = profile?.photoUrl,
                            size = 38.dp,
                            borderColor = colors.goldAccent,
                            frameHighlightColor = frameColor,
                            badgeLabel = if (crownState.crownClaimed) "CROWN" else null,
                            isOnline = profile?.isOnline
                        )
                    }
                }
            }
        }

        // 1A. Welcome Bonus or 72h Replenishment Banner (shown once per grant)
        val bannerMessage = welcomeBonusBannerMessage ?: replenishSuccessBannerMessage
        if (!bannerMessage.isNullOrBlank()) {
            item {
                RoyalGameCard(
                    highlightBorder = colors.goldAccent,
                    onClick = { onNavigate(LudoDestination.CoinWallet) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.goldAccent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stars,
                                contentDescription = "Royal Gold Coins Bonus",
                                tint = colors.goldAccent
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ROYAL GOLD COINS CREDITED",
                                color = colors.goldAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.7.sp
                            )
                            Text(
                                text = bannerMessage,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = onDismissWalletBanners,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss coin notice",
                                tint = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }

        // 1B. Recoverable Active Match Banner (Reconnect)
        if (recoverableRoom != null) {
            item {
                RoyalGameCard(highlightBorder = colors.goldAccent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE MATCH PAUSED",
                                color = colors.goldAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.7.sp
                            )
                            Text(
                                text = "Room ${recoverableRoom.roomCode} (${recoverableRoom.gameMode.title})",
                                color = colors.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tap Resume to reconnect cleanly to your seat.",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        RoyalPrimaryButton(
                            text = "Resume",
                            icon = Icons.Default.PlayArrow,
                            useGoldStyle = true,
                            onClick = onResumeRecoverableRoom
                        )
                    }
                }
            }
        }

        // 1C. Player ID Registration Status / Recovery Banner
        if (profile != null && profile.isAuthenticated && !profile.playerId.isRegistered) {
            item {
                GlassPanel(accentBorderColor = if (registrationError != null) colors.danger else colors.accentBorder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isRegisteringPlayerId) "Assigning Unique KSH ID..." else "Player ID Registration Pending",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = registrationError ?: "Securing your permanent KSH-XXXXXX ID on Firebase RTDB.",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        if (!isRegisteringPlayerId) {
                            RoyalSecondaryButton(
                                text = "Retry",
                                onClick = onRetryRegistration
                            )
                        }
                    }
                }
            }
        }

        // 2. Hero Showcase + Priority PLAY ONLINE Action
        item {
            RoyalGameCard(
                highlightBorder = colors.accentBorder,
                contentPadding = PaddingValues(0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_royal_ludo_hero),
                        contentDescription = "Royal Ludo tabletop hero artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x330B0C10),
                                        Color(0xAA0B0C10),
                                        colors.elevatedSurface
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LudoTokenColor.entries.forEach { token ->
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(token.primaryHex))
                                    .border(1.2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(14.dp),
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xCC0B0C10),
                        border = BorderStroke(0.9.dp, Color(0x7700FFCC))
                    ) {
                        val liveBadge = when (onlineCountState) {
                            is LudoDataState.Ready -> "${onlineCountState.data} Online Now"
                            is LudoDataState.Loading -> "Checking Online..."
                            is LudoDataState.Unavailable -> "Live Presence Offline"
                        }
                        Text(
                            text = liveBadge,
                            color = Color(0xFF00FFCC),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "2P & 4P MULTIPLAYER TABLE",
                            color = Color(0xFFFFD700),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "Classic 4-Token & Quick Blitz Modes",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RoyalPrimaryButton(
                        text = "PLAY ONLINE",
                        icon = Icons.Default.PlayArrow,
                        onClick = { onNavigate(LudoDestination.Lobby(LobbyEntryTab.ONLINE_MATCHMAKING)) },
                        useGoldStyle = false,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "ludo_action_play_online"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RoyalSecondaryButton(
                            text = "Create Room",
                            icon = Icons.Default.AddBox,
                            onClick = { onNavigate(LudoDestination.Lobby(LobbyEntryTab.PRIVATE_ROOM)) },
                            modifier = Modifier.weight(1f),
                            testTag = "ludo_action_create_room"
                        )
                        RoyalSecondaryButton(
                            text = "Join Room",
                            icon = Icons.Default.MeetingRoom,
                            onClick = { onNavigate(LudoDestination.Lobby(LobbyEntryTab.JOIN_ROOM)) },
                            modifier = Modifier.weight(1f),
                            testTag = "ludo_action_join_room"
                        )
                    }
                }
            }
        }

        // 3. Arena Progress & Gaming Summary Strip
        item {
            ArenaLevelCard(
                level = profile?.arenaLevel ?: 1,
                title = profile?.arenaTitle ?: "Rookie",
                xp = profile?.xp ?: 0L,
                nextLevelXp = profile?.nextLevelXp ?: 150L,
                progressRatio = profile?.xpProgressRatio ?: 0f,
                rank = profile?.arenaRank
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LudoStatMiniCard(
                    label = "Matches",
                    value = (profile?.statistics?.matchesPlayed ?: 0).toString(),
                    accent = colors.accentCyan,
                    modifier = Modifier.weight(1f)
                )
                LudoStatMiniCard(
                    label = "Total Wins",
                    value = (profile?.statistics?.matchesWon ?: 0).toString(),
                    accent = colors.goldAccent,
                    modifier = Modifier.weight(1f)
                )
                LudoStatMiniCard(
                    label = "Online Now",
                    value = when (onlineCountState) {
                        is LudoDataState.Ready -> onlineCountState.data.toString()
                        else -> "—"
                    },
                    accent = colors.onlineGreen,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3B. Royal Crown 7-Day Streak Milestone Card (Read-only streak progress -> Claim in Profile)
        item {
            val clampedDays = crownState.currentAppStreakDays.coerceAtLeast(0).coerceAtMost(crownState.requiredStreakDays)
            RoyalGameCard(
                highlightBorder = if (crownState.crownClaimed || crownState.crownEligible) colors.goldAccent else colors.subtleBorder,
                onClick = { onNavigate(LudoDestination.Profile) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.goldAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WorkspacePremium,
                                contentDescription = "Royal Crown 7-Day Streak",
                                tint = colors.goldAccent
                            )
                        }
                        Column {
                            Text(
                                text = when {
                                    crownState.crownClaimed -> "ROYAL CROWN CLAIMED • CROWN SOVEREIGN"
                                    crownState.crownEligible -> "7-DAY STREAK COMPLETE • CLAIM ROYAL CROWN"
                                    else -> "ROYAL CROWN STREAK ($clampedDays / ${crownState.requiredStreakDays} DAYS)"
                                },
                                color = colors.goldAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = when {
                                    crownState.crownClaimed -> "Permanent exclusive Royal Crown badge & title unlocked."
                                    crownState.crownEligible -> "Tap to open Passport & claim your exclusive Royal Crown!"
                                    else -> "Maintain your 7-day KUSHWANTA streak to unlock Crown Sovereign."
                                },
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (crownState.crownClaimed) colors.onlineGreen.copy(alpha = 0.16f) else colors.secondaryGlass
                    ) {
                        Text(
                            text = if (crownState.crownClaimed) "UNLOCKED" else "$clampedDays/7",
                            color = if (crownState.crownClaimed) colors.onlineGreen else colors.goldAccent,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // 4. Remaining Main Actions Grid (All primary actions reachable!)
        item {
            PremiumSectionHeader(
                title = "Royal Arena Hub",
                subtitle = "Navigate rooms, cosmetic store, friends, stats, rules & settings",
                badge = "8 HUB TOOLS"
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LudoActionTile(
                        title = "Friends",
                        subtitle = "Player ID & Invites",
                        icon = Icons.Default.Group,
                        accent = colors.accentCyan,
                        onClick = { onNavigate(LudoDestination.Friends) },
                        modifier = Modifier.weight(1f),
                        testTag = "ludo_action_friends"
                    )
                    LudoActionTile(
                        title = "Leaderboard",
                        subtitle = "Global Arena Rank",
                        icon = Icons.Default.EmojiEvents,
                        accent = colors.goldAccent,
                        onClick = { onNavigate(LudoDestination.Leaderboard) },
                        modifier = Modifier.weight(1f),
                        testTag = "ludo_action_leaderboard"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LudoActionTile(
                        title = "My Profile",
                        subtitle = profile?.playerId?.displayCode ?: "KSH ID",
                        icon = Icons.Default.Person,
                        accent = colors.goldAccent,
                        onClick = { onNavigate(LudoDestination.Profile) },
                        modifier = Modifier.weight(1f),
                        testTag = "ludo_action_profile"
                    )
                    LudoActionTile(
                        title = "Game History",
                        subtitle = "Past Match Logs",
                        icon = Icons.Default.History,
                        accent = colors.accentCyan,
                        onClick = { onNavigate(LudoDestination.History) },
                        modifier = Modifier.weight(1f),
                        testTag = "ludo_action_history"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LudoActionTile(
                        title = "Game Rules",
                        subtitle = "Solo, Team & Rewards",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        accent = colors.accentCyan,
                        onClick = { onNavigate(LudoDestination.Rules) },
                        modifier = Modifier.weight(1f),
                        testTag = "ludo_action_rules"
                    )
                    LudoActionTile(
                        title = "Cosmetic Store",
                        subtitle = "Boards, Dice & Frames",
                        icon = Icons.Default.Palette,
                        accent = colors.goldAccent,
                        onClick = { onNavigate(LudoDestination.CosmeticStore) },
                        modifier = Modifier.weight(1f),
                        testTag = "ludo_action_cosmetic_store"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LudoActionTile(
                        title = "Settings",
                        subtitle = "Audio, Haptics, Color",
                        icon = Icons.Default.Settings,
                        accent = colors.textSecondary,
                        onClick = { onNavigate(LudoDestination.Settings) },
                        modifier = Modifier.weight(1f),
                        testTag = "ludo_action_settings"
                    )
                    LudoActionTile(
                        title = "Coin Wallet",
                        subtitle = wallet?.balance?.let { "%,d Coins".format(it) } ?: "0-Coin Match Entry",
                        icon = Icons.Default.AccountBalanceWallet,
                        accent = colors.goldAccent,
                        onClick = { onNavigate(LudoDestination.CoinWallet) },
                        modifier = Modifier.weight(1f),
                        testTag = "ludo_action_wallet"
                    )
                }
            }
        }

        // 5. Royal Gold Coins Quick Card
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.goldAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = "Royal Gold Coins Wallet",
                                tint = colors.goldAccent
                            )
                        }
                        Column {
                            Text(
                                text = "Royal Gold Coins Wallet",
                                color = colors.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            val walletSummary = when {
                                wallet?.status == LudoCoinWalletStatus.ZERO_BALANCE_COOLDOWN ->
                                    "0 Coins • ${wallet.formatCooldownRemaining()} • Free Play open"
                                wallet?.balance != null ->
                                    "%,d Royal Gold Coins • Free Play open • Ad-Free".format(wallet.balance)
                                else -> "1,000 welcome grant • 500 replenishment every 72h at 0"
                            }
                            Text(
                                text = walletSummary,
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = "View wallet",
                        tint = colors.goldAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun LudoStatMiniCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    GlassPanel(
        modifier = modifier,
        accentBorderColor = accent.copy(alpha = 0.32f),
        contentPadding = PaddingValues(12.dp)
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = accent,
            fontSize = 18.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )
    }
}

@Composable
private fun LudoActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    RoyalGameCard(
        modifier = modifier
            .heightIn(min = 88.dp)
            .testTag(testTag),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .border(0.9.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
