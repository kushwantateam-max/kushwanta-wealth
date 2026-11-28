package com.example.mindarena.ludo.ui.extras

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.model.LudoCoinWallet
import com.example.mindarena.ludo.domain.model.LudoCosmeticCategory
import com.example.mindarena.ludo.domain.model.LudoCosmeticItem
import com.example.mindarena.ludo.domain.model.LudoPlayerCosmeticsState
import com.example.mindarena.ludo.domain.model.LudoProfileCosmeticSlot
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.GoldCoinDisplay
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

/**
 * Ad-free Royal Ludo Cosmetic Store supporting all 6 cosmetic categories:
 * Board Skins, Dice Skins, Token Skins, Profile Customization, Room Customization, and Celebration Effects.
 */
@Composable
fun RoyalLudoCosmeticStoreScreen(
    wallet: LudoCoinWallet?,
    arenaLevel: Int,
    cosmeticsState: LudoPlayerCosmeticsState,
    selectedCategory: LudoCosmeticCategory,
    isPurchasing: Boolean,
    onSelectCategory: (LudoCosmeticCategory) -> Unit,
    onRequestPurchase: (LudoCosmeticItem) -> Unit,
    onEquipItem: (LudoCosmeticItem) -> Unit,
    onUnequipProfileSlot: (LudoProfileCosmeticSlot) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val balance = wallet?.balance ?: 0L
    val items = RoyalLudoCosmeticCatalog.itemsForCategory(selectedCategory)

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
                    modifier = Modifier.testTag("cosmetic_store_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }
                Column {
                    Text(
                        text = "ROYAL COSMETIC STORE",
                        color = colors.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "Optional themes • 0 ads • Matches always 0 Coins",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            GoldCoinDisplay(balance = wallet?.balance)
        }

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LudoCosmeticCategory.entries, key = { it.id }) { category ->
                val isSelected = category == selectedCategory
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectCategory(category) },
                    label = {
                        Text(
                            text = category.shortTitle,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.goldAccent.copy(alpha = 0.18f),
                        selectedLabelColor = colors.goldAccent,
                        containerColor = colors.secondaryGlass,
                        labelColor = colors.textSecondary
                    ),
                    modifier = Modifier.testTag("cosmetic_tab_${category.id.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassPanel(accentBorderColor = colors.accentBorder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = colors.accentCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedCategory.title,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (balance == 0L) {
                                    "0 Coins right now — play free Solo or Team matches for rewards, or wait for your 72h 500-Coin recovery bonus."
                                } else {
                                    "One-time unlock per Firebase UID. Preview price and remaining balance before confirming."
                                },
                                color = colors.textSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            items(items, key = { it.cosmeticId }) { item ->
                val isOwned = cosmeticsState.isOwned(item.cosmeticId, item)
                val isEquipped = cosmeticsState.isEquipped(item)
                val meetsLevel = arenaLevel >= item.requiredArenaLevel
                val canAfford = balance >= item.priceCoins

                CosmeticStoreItemCard(
                    item = item,
                    isOwned = isOwned,
                    isEquipped = isEquipped,
                    meetsLevel = meetsLevel,
                    canAfford = canAfford,
                    isPurchasing = isPurchasing,
                    onBuyClick = { onRequestPurchase(item) },
                    onEquipClick = { onEquipItem(item) },
                    onUnequipClick = {
                        if (item.profileSlot != LudoProfileCosmeticSlot.NONE) {
                            onUnequipProfileSlot(item.profileSlot)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun CosmeticStoreItemCard(
    item: LudoCosmeticItem,
    isOwned: Boolean,
    isEquipped: Boolean,
    meetsLevel: Boolean,
    canAfford: Boolean,
    isPurchasing: Boolean,
    onBuyClick: () -> Unit,
    onEquipClick: () -> Unit,
    onUnequipClick: () -> Unit
) {
    val colors = RoyalLudoTheme.colors
    val primaryPreview = Color(item.primaryHex)
    val secondaryPreview = Color(item.secondaryHex)
    val borderHighlight = when {
        isEquipped -> colors.accentCyan
        isOwned -> colors.goldBorder
        else -> colors.subtleBorder
    }

    RoyalGameCard(
        highlightBorder = borderHighlight,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cosmetic_item_${item.cosmeticId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Visual swatch preview for Board, Dice, Token, Profile, Room, or Celebration
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(primaryPreview, secondaryPreview)))
                    .border(1.5.dp, secondaryPreview.copy(alpha = 0.85f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(secondaryPreview.copy(alpha = 0.25f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isEquipped) Icons.Default.CheckCircle else Icons.Default.AutoAwesome,
                        contentDescription = item.name,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.name,
                        color = colors.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    item.badgeLabel?.let { badge ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.secondaryGlass,
                            border = BorderStroke(0.8.dp, colors.subtleBorder)
                        ) {
                            Text(
                                text = badge,
                                color = colors.goldAccent,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.description,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val statusText = when {
                        isEquipped -> "EQUIPPED"
                        isOwned -> "OWNED"
                        !meetsLevel -> "LVL ${item.requiredArenaLevel} REQUIRED"
                        item.priceCoins == 0L -> "FREE"
                        else -> "%,d COINS".format(item.priceCoins)
                    }
                    val statusColor = when {
                        isEquipped -> colors.accentCyan
                        isOwned -> colors.onlineGreen
                        !meetsLevel || !canAfford -> colors.danger
                        else -> colors.goldAccent
                    }
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            when {
                isEquipped && item.category == LudoCosmeticCategory.PROFILE_CUSTOMIZATION -> {
                    RoyalSecondaryButton(
                        text = "Unequip",
                        onClick = onUnequipClick,
                        testTag = "unequip_${item.cosmeticId}"
                    )
                }
                isEquipped -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accentCyan.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.accentCyan)
                    ) {
                        Text(
                            text = "Active",
                            color = colors.accentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
                isOwned -> {
                    RoyalSecondaryButton(
                        text = "Equip",
                        onClick = onEquipClick,
                        borderColor = colors.accentCyan,
                        testTag = "equip_${item.cosmeticId}"
                    )
                }
                !meetsLevel -> {
                    RoyalSecondaryButton(
                        text = "Locked",
                        icon = Icons.Default.Lock,
                        enabled = false,
                        onClick = {}
                    )
                }
                else -> {
                    RoyalPrimaryButton(
                        text = if (item.priceCoins == 0L) "Claim" else "Buy",
                        icon = Icons.Default.ShoppingBag,
                        enabled = !isPurchasing && canAfford,
                        useGoldStyle = true,
                        onClick = onBuyClick,
                        testTag = "buy_${item.cosmeticId}"
                    )
                }
            }
        }
    }
}
