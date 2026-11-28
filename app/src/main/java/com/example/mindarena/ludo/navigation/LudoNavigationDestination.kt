package com.example.mindarena.ludo.navigation

import com.example.mindarena.ludo.domain.model.LobbyEntryTab

/**
 * Type-safe navigation destinations and unique route IDs for Royal Ludo Online.
 */
sealed interface LudoDestination {
    val routeId: String
    val title: String

    data object Home : LudoDestination {
        override val routeId: String = "royal_ludo_home"
        override val title: String = "Royal Ludo"
    }

    data class Lobby(
        val entryTab: LobbyEntryTab = LobbyEntryTab.ONLINE_MATCHMAKING
    ) : LudoDestination {
        override val routeId: String = "royal_ludo_lobby_${entryTab.name.lowercase()}"
        override val title: String = entryTab.title
    }

    data object Board : LudoDestination {
        override val routeId: String = "royal_ludo_board"
        override val title: String = "Royal Ludo Board"
    }

    data object Friends : LudoDestination {
        override val routeId: String = "royal_ludo_friends"
        override val title: String = "Friends & Invites"
    }

    data object Leaderboard : LudoDestination {
        override val routeId: String = "royal_ludo_leaderboard"
        override val title: String = "Arena Leaderboard"
    }

    data object Profile : LudoDestination {
        override val routeId: String = "royal_ludo_profile"
        override val title: String = "Player Profile"
    }

    data object CoinWallet : LudoDestination {
        override val routeId: String = "royal_ludo_coin_wallet"
        override val title: String = "Royal Gold Coins"
    }

    data object History : LudoDestination {
        override val routeId: String = "royal_ludo_history"
        override val title: String = "Game History"
    }

    data object Rules : LudoDestination {
        override val routeId: String = "royal_ludo_rules"
        override val title: String = "Official Rules"
    }

    data object Settings : LudoDestination {
        override val routeId: String = "royal_ludo_settings"
        override val title: String = "Ludo Settings"
    }

    data object Results : LudoDestination {
        override val routeId: String = "royal_ludo_results"
        override val title: String = "Match Result"
    }

    data object CosmeticStore : LudoDestination {
        override val routeId: String = "royal_ludo_cosmetic_store"
        override val title: String = "Cosmetic Store"
    }
}

enum class LudoBottomTab(
    val label: String,
    val destination: LudoDestination
) {
    HOME("Home", LudoDestination.Home),
    FRIENDS("Friends", LudoDestination.Friends),
    WALLET("Coins", LudoDestination.CoinWallet),
    PROFILE("Profile", LudoDestination.Profile)
}
