package com.example.mindarena.ludo.domain.engine

import com.example.mindarena.ludo.domain.model.LudoCosmeticCategory
import com.example.mindarena.ludo.domain.model.LudoCosmeticItem
import com.example.mindarena.ludo.domain.model.LudoProfileCosmeticSlot

/**
 * Pure-Kotlin authoritative catalog for all 6 Royal Ludo Cosmetic Store categories
 * plus styling palettes used cleanly by Jetpack Compose screens.
 */
object RoyalLudoCosmeticCatalog {

    const val DEFAULT_BOARD_ID = "board_classic_royal"
    const val DEFAULT_DICE_ID = "dice_classic_ivory"
    const val DEFAULT_TOKEN_ID = "token_classic_gem"
    const val DEFAULT_ROOM_ID = "room_default_arena"
    const val DEFAULT_CELEBRATION_ID = "celebration_classic_confetti"
    const val ROYAL_CROWN_TITLE_ID = "title_crown_sovereign"
    const val ROYAL_CROWN_BADGE_ID = "badge_royal_crown_7d"

    val ALL_ITEMS: List<LudoCosmeticItem> = listOf(
        // 1. Board Skins
        LudoCosmeticItem(
            cosmeticId = DEFAULT_BOARD_ID,
            name = "Classic Royal Board",
            description = "Signature Kushwanta obsidian & royal emerald tournament board.",
            category = LudoCosmeticCategory.BOARD_SKIN,
            priceCoins = 0L,
            primaryHex = 0xFF0E1726,
            secondaryHex = 0xFF00FFCC,
            isDefaultFree = true,
            badgeLabel = "DEFAULT"
        ),
        LudoCosmeticItem(
            cosmeticId = "board_royal_gold",
            name = "Royal Gold Board",
            description = "24K sovereign gold filigree borders with obsidian velvet lanes.",
            category = LudoCosmeticCategory.BOARD_SKIN,
            priceCoins = 350L,
            primaryHex = 0xFF1A1407,
            secondaryHex = 0xFFFFD700,
            badgeLabel = "LUXURY"
        ),
        LudoCosmeticItem(
            cosmeticId = "board_electric_cyan",
            name = "Electric Cyan Board",
            description = "High-contrast cyber-arena grid illuminated with glowing cyan tracks.",
            category = LudoCosmeticCategory.BOARD_SKIN,
            priceCoins = 300L,
            primaryHex = 0xFF071A24,
            secondaryHex = 0xFF00E5FF,
            badgeLabel = "CYBER"
        ),
        LudoCosmeticItem(
            cosmeticId = "board_premium_obsidian",
            name = "Premium Obsidian Board",
            description = "Deep midnight basalt surface with brushed platinum star safe tiles.",
            category = LudoCosmeticCategory.BOARD_SKIN,
            priceCoins = 450L,
            primaryHex = 0xFF07090F,
            secondaryHex = 0xFFB8C6DB,
            badgeLabel = "ELITE"
        ),

        // 2. Dice Skins
        LudoCosmeticItem(
            cosmeticId = DEFAULT_DICE_ID,
            name = "Classic Ivory Dice",
            description = "Balanced royal tournament die with crisp dark pips.",
            category = LudoCosmeticCategory.DICE_SKIN,
            priceCoins = 0L,
            primaryHex = 0xFFFDF8E8,
            secondaryHex = 0xFF0B0C10,
            isDefaultFree = true,
            badgeLabel = "DEFAULT"
        ),
        LudoCosmeticItem(
            cosmeticId = "dice_royal_gold",
            name = "Royal Gold Dice",
            description = "Brushed imperial gold finish with obsidian diamond pips.",
            category = LudoCosmeticCategory.DICE_SKIN,
            priceCoins = 200L,
            primaryHex = 0xFFFFD700,
            secondaryHex = 0xFF1F1600,
            badgeLabel = "GOLD"
        ),
        LudoCosmeticItem(
            cosmeticId = "dice_neon_cyan",
            name = "Neon Cyan Dice",
            description = "Translucent cyan energy core with glowing neon pips.",
            category = LudoCosmeticCategory.DICE_SKIN,
            priceCoins = 180L,
            primaryHex = 0xFF082D38,
            secondaryHex = 0xFF00FFCC,
            badgeLabel = "NEON"
        ),
        LudoCosmeticItem(
            cosmeticId = "dice_metallic",
            name = "Metallic Titanium Dice",
            description = "Machined chrome alloy cube with precision steel pips.",
            category = LudoCosmeticCategory.DICE_SKIN,
            priceCoins = 250L,
            primaryHex = 0xFFCBD5E1,
            secondaryHex = 0xFF0F172A,
            badgeLabel = "METALLIC"
        ),

        // 3. Token Skins
        LudoCosmeticItem(
            cosmeticId = DEFAULT_TOKEN_ID,
            name = "Classic Royal Gems",
            description = "Faceted crystal tokens with sharp high-contrast rims.",
            category = LudoCosmeticCategory.TOKEN_SKIN,
            priceCoins = 0L,
            primaryHex = 0xFF00FFCC,
            secondaryHex = 0xFFFFFFFF,
            isDefaultFree = true,
            badgeLabel = "DEFAULT"
        ),
        LudoCosmeticItem(
            cosmeticId = "token_imperial_crown",
            name = "Imperial Crown Pawns",
            description = "Double-ringed gilded crown pawns with luminous core.",
            category = LudoCosmeticCategory.TOKEN_SKIN,
            priceCoins = 220L,
            primaryHex = 0xFFFFD700,
            secondaryHex = 0xFF332100,
            badgeLabel = "ROYAL"
        ),
        LudoCosmeticItem(
            cosmeticId = "token_cyber_pulse",
            name = "Cyber Pulse Orbs",
            description = "Dual-halo futuristic plasma tokens for rapid visual clarity.",
            category = LudoCosmeticCategory.TOKEN_SKIN,
            priceCoins = 240L,
            primaryHex = 0xFF00E5FF,
            secondaryHex = 0xFF0A192F,
            badgeLabel = "PULSE"
        ),

        // 4. Profile Customization (Frames, Titles, Badges, Effects)
        LudoCosmeticItem(
            cosmeticId = "frame_gold_crest",
            name = "Royal Gold Halo Frame",
            description = "Gilded tournament portrait ring for Lobby, Profile & Leaderboard.",
            category = LudoCosmeticCategory.PROFILE_CUSTOMIZATION,
            profileSlot = LudoProfileCosmeticSlot.FRAME,
            priceCoins = 180L,
            primaryHex = 0xFFFFD700,
            secondaryHex = 0xFFFF9F1C,
            badgeLabel = "FRAME"
        ),
        LudoCosmeticItem(
            cosmeticId = "frame_cyan_nexus",
            name = "Electric Cyan Halo Frame",
            description = "Glowing neon-cyan frame surrounding your Google/KUSHWANTA avatar.",
            category = LudoCosmeticCategory.PROFILE_CUSTOMIZATION,
            profileSlot = LudoProfileCosmeticSlot.FRAME,
            priceCoins = 160L,
            primaryHex = 0xFF00FFCC,
            secondaryHex = 0xFF00B8D4,
            badgeLabel = "FRAME"
        ),
        LudoCosmeticItem(
            cosmeticId = "title_royal_tactician",
            name = "Royal Tactician Title",
            description = "Displays 'Royal Tactician' badge beneath your Passport identity.",
            category = LudoCosmeticCategory.PROFILE_CUSTOMIZATION,
            profileSlot = LudoProfileCosmeticSlot.TITLE,
            priceCoins = 120L,
            primaryHex = 0xFF00FFCC,
            secondaryHex = 0xFF102A43,
            badgeLabel = "TITLE"
        ),
        LudoCosmeticItem(
            cosmeticId = "title_grand_strategist",
            name = "Grand Strategist Title",
            description = "Prestigious gold title unlocked for master table commanders.",
            category = LudoCosmeticCategory.PROFILE_CUSTOMIZATION,
            profileSlot = LudoProfileCosmeticSlot.TITLE,
            priceCoins = 200L,
            primaryHex = 0xFFFFD700,
            secondaryHex = 0xFF2D1E00,
            badgeLabel = "TITLE"
        ),
        LudoCosmeticItem(
            cosmeticId = "badge_golden_dice",
            name = "Golden Dice Crest",
            description = "Signature emblem shown beside your player tag in Royal Ludo.",
            category = LudoCosmeticCategory.PROFILE_CUSTOMIZATION,
            profileSlot = LudoProfileCosmeticSlot.BADGE,
            priceCoins = 140L,
            primaryHex = 0xFFFFD700,
            secondaryHex = 0xFF141824,
            badgeLabel = "BADGE"
        ),
        LudoCosmeticItem(
            cosmeticId = "effect_imperial_shimmer",
            name = "Imperial Shimmer Aura",
            description = "Subtle golden card border shimmer across Passport and Result spotlight.",
            category = LudoCosmeticCategory.PROFILE_CUSTOMIZATION,
            profileSlot = LudoProfileCosmeticSlot.EFFECT,
            priceCoins = 190L,
            primaryHex = 0xFFFFD700,
            secondaryHex = 0xFF00FFCC,
            badgeLabel = "EFFECT"
        ),

        // 5. Room Customization (Room Themes / Lobby Themes / Room Decorations)
        LudoCosmeticItem(
            cosmeticId = DEFAULT_ROOM_ID,
            name = "Classic Arena Lounge",
            description = "Clean midnight glassmorphism lobby & room banner.",
            category = LudoCosmeticCategory.ROOM_CUSTOMIZATION,
            priceCoins = 0L,
            primaryHex = 0xFF0F1624,
            secondaryHex = 0xFF00FFCC,
            isDefaultFree = true,
            badgeLabel = "DEFAULT"
        ),
        LudoCosmeticItem(
            cosmeticId = "room_royal_velvet",
            name = "Royal Gold Velvet Hall",
            description = "Warm imperial gold room accent border & VIP header styling.",
            category = LudoCosmeticCategory.ROOM_CUSTOMIZATION,
            priceCoins = 280L,
            primaryHex = 0xFF211808,
            secondaryHex = 0xFFFFD700,
            badgeLabel = "VIP ROOM"
        ),
        LudoCosmeticItem(
            cosmeticId = "room_cyber_deck",
            name = "Electric Cyan Cyber Deck",
            description = "Neon emerald-cyan glowing room lounge and table frame.",
            category = LudoCosmeticCategory.ROOM_CUSTOMIZATION,
            priceCoins = 240L,
            primaryHex = 0xFF081F26,
            secondaryHex = 0xFF00E5FF,
            badgeLabel = "CYBER"
        ),

        // 6. Celebration Effects
        LudoCosmeticItem(
            cosmeticId = DEFAULT_CELEBRATION_ID,
            name = "Classic Champion Glow",
            description = "Crisp tournament champion spotlight on the results summary.",
            category = LudoCosmeticCategory.CELEBRATION_EFFECT,
            priceCoins = 0L,
            primaryHex = 0xFFFFD700,
            secondaryHex = 0xFF00FFCC,
            isDefaultFree = true,
            badgeLabel = "DEFAULT"
        ),
        LudoCosmeticItem(
            cosmeticId = "celebration_gold_shower",
            name = "Royal Gold Shower",
            description = "Radiant gold laurel halo and victory glow on Match Results.",
            category = LudoCosmeticCategory.CELEBRATION_EFFECT,
            priceCoins = 220L,
            primaryHex = 0xFFFFD700,
            secondaryHex = 0xFFFFA000,
            badgeLabel = "VICTORY"
        ),
        LudoCosmeticItem(
            cosmeticId = "celebration_cyan_nova",
            name = "Electric Cyan Nova",
            description = "High-energy cyan star burst framing your victory summary.",
            category = LudoCosmeticCategory.CELEBRATION_EFFECT,
            priceCoins = 220L,
            primaryHex = 0xFF00FFCC,
            secondaryHex = 0xFF38BDF8,
            badgeLabel = "VICTORY"
        )
    )

    fun findById(cosmeticId: String?): LudoCosmeticItem? {
        if (cosmeticId.isNullOrBlank()) return null
        return ALL_ITEMS.firstOrNull { it.cosmeticId == cosmeticId }
    }

    fun itemsForCategory(category: LudoCosmeticCategory): List<LudoCosmeticItem> =
        ALL_ITEMS.filter { it.category == category }

    fun boardSkinOrDefault(cosmeticId: String?): LudoCosmeticItem =
        findById(cosmeticId)?.takeIf { it.category == LudoCosmeticCategory.BOARD_SKIN }
            ?: findById(DEFAULT_BOARD_ID)!!

    fun diceSkinOrDefault(cosmeticId: String?): LudoCosmeticItem =
        findById(cosmeticId)?.takeIf { it.category == LudoCosmeticCategory.DICE_SKIN }
            ?: findById(DEFAULT_DICE_ID)!!

    fun tokenSkinOrDefault(cosmeticId: String?): LudoCosmeticItem =
        findById(cosmeticId)?.takeIf { it.category == LudoCosmeticCategory.TOKEN_SKIN }
            ?: findById(DEFAULT_TOKEN_ID)!!

    fun roomThemeOrDefault(cosmeticId: String?): LudoCosmeticItem =
        findById(cosmeticId)?.takeIf { it.category == LudoCosmeticCategory.ROOM_CUSTOMIZATION }
            ?: findById(DEFAULT_ROOM_ID)!!

    fun celebrationEffectOrDefault(cosmeticId: String?): LudoCosmeticItem =
        findById(cosmeticId)?.takeIf { it.category == LudoCosmeticCategory.CELEBRATION_EFFECT }
            ?: findById(DEFAULT_CELEBRATION_ID)!!

    fun titleTextForId(titleId: String?): String? = when (titleId) {
        ROYAL_CROWN_TITLE_ID -> "Crown Sovereign"
        else -> findById(titleId)?.name?.removeSuffix(" Title")
    }
}
