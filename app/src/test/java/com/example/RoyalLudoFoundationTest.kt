package com.example

import com.example.mindarena.ludo.config.RoyalLudoAccessConfig
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.model.LudoCoinPolicyConstants
import com.example.mindarena.ludo.domain.model.LudoCoinWallet
import com.example.mindarena.ludo.domain.model.LudoCoinWalletStatus
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoPlayerId
import com.example.mindarena.ludo.domain.model.LudoRegistrationStatus
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RoyalLudoFoundationTest {

    @Test
    fun accessConfig_temporarilyUnlockedByDefault_withoutPart1PlaceholderCopy() {
        val state = RoyalLudoAccessConfig.evaluateAccess(
            isAuthenticated = false,
            arenaLevel = 1
        )
        assertTrue(RoyalLudoAccessConfig.INITIAL_DEVELOPMENT_UNLOCK)
        assertTrue(state.isUnlocked)
        assertTrue(state.isTemporaryDevelopmentUnlock)
        assertEquals("OPEN ACCESS • LIVE", state.statusBadge)
        assertFalse(state.statusBadge.contains("PART 1", ignoreCase = true))

        val lockedWhenOverridden = RoyalLudoAccessConfig.evaluateAccess(
            isAuthenticated = true,
            arenaLevel = 1,
            overrideUnlock = false
        )
        assertFalse(lockedWhenOverridden.isUnlocked)
    }

    @Test
    fun playerId_validatesStrictSixDigitKshFormat_andDoesNotFakeLocalRegistration() {
        assertTrue(LudoPlayerId.isValidFormat("KSH-123456"))
        assertTrue(LudoPlayerId.isValidFormat("ksh-000999"))
        assertFalse(LudoPlayerId.isValidFormat("KSH-12345"))
        assertFalse(LudoPlayerId.isValidFormat("KSH-1234567"))
        assertFalse(LudoPlayerId.isValidFormat("USR-123456"))

        val pending = LudoPlayerId(rawCode = null, status = LudoRegistrationStatus.PENDING_PART2_REGISTRATION)
        assertFalse(pending.isRegistered)
        assertTrue(pending.displayCode.contains("Pending"))
    }

    @Test
    fun coinPolicyConstants_enforceZeroAdsAndNonMonetaryRules() {
        assertEquals(1_000L, LudoCoinPolicyConstants.INITIAL_WELCOME_COINS)
        assertEquals(500L, LudoCoinPolicyConstants.ZERO_BALANCE_REPLENISH_COINS)
        assertEquals(72L, LudoCoinPolicyConstants.REPLENISH_COOLDOWN_HOURS)
        assertFalse(LudoCoinPolicyConstants.ALLOW_IN_APP_PURCHASE)
        assertFalse(LudoCoinPolicyConstants.ALLOW_PEER_TRANSFERS)
        assertFalse(LudoCoinPolicyConstants.ALLOW_REWARDED_ADS_FOR_COINS)
        assertFalse(LudoCoinPolicyConstants.ALLOW_REAL_MONEY_PRIZES)

        val emptyWallet = LudoCoinWallet(
            balance = 0L,
            status = LudoCoinWalletStatus.ZERO_BALANCE_COOLDOWN,
            initialGrantClaimed = true,
            cooldownRemainingMillis = LudoCoinPolicyConstants.REPLENISH_COOLDOWN_MILLIS
        )
        assertFalse(LudoCoinPolicyConstants.ALLOW_MATCH_ENTRY_FEES)
        assertEquals(0L, LudoCoinPolicyConstants.CLASSIC_ENTRY_COST)
        assertEquals(0L, LudoCoinPolicyConstants.QUICK_ENTRY_COST)
        assertTrue(emptyWallet.canJoinCoinPlay(LudoGameMode.CLASSIC))
        assertTrue(emptyWallet.canJoinCoinPlay(LudoGameMode.QUICK))
        assertFalse(emptyWallet.canAffordCoins(120L))
    }

    @Test
    fun engine_buildTableSlots_createsHonestOpenSeatsWithoutFakeBots() {
        val slots4P = RoyalLudoEngine.buildTableSlots(
            hostProfile = null,
            hostColor = LudoTokenColor.BLUE,
            capacity = LudoMatchCapacity.FOUR_PLAYER,
            hostReady = true
        )
        assertEquals(4, slots4P.size)
        assertTrue(slots4P.first().isHost)
        assertFalse(slots4P.first().isEmptySlot)
        assertEquals(3, slots4P.count { it.isEmptySlot })

        val slots2P = RoyalLudoEngine.buildTableSlots(
            hostProfile = null,
            hostColor = LudoTokenColor.BLUE,
            capacity = LudoMatchCapacity.TWO_PLAYER,
            hostReady = false
        )
        assertEquals(2, slots2P.size)
        assertEquals(LudoTokenColor.GREEN, slots2P[1].tokenColor)
    }

    @Test
    fun engine_officialRules_returnsCompleteOfficialSections() {
        val rules = RoyalLudoEngine.officialRules()
        assertEquals(4, rules.size)
        assertTrue(rules.any { it.title.contains("Setup", ignoreCase = true) })
        assertTrue(rules.any { it.title.contains("Safe Zones", ignoreCase = true) })
        assertTrue(rules.any { it.title.contains("Home Stretch", ignoreCase = true) })
        assertTrue(rules.any { it.title.contains("Coins", ignoreCase = true) })
    }

    @Test
    fun productionAudit_noPart1RepositoryStubsRemainInMainSource() {
        val mainLudoDir = listOf(
            File("src/main/java/com/example/mindarena/ludo"),
            File("app/src/main/java/com/example/mindarena/ludo")
        ).firstOrNull { it.exists() }
            ?: return

        val kotlinFiles = mainLudoDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(kotlinFiles.isNotEmpty())
        assertTrue(kotlinFiles.none { it.name.contains("Part1RoyalLudo") })
        kotlinFiles.forEach { file ->
            val content = file.readText()
            assertFalse(
                "Found Part1RoyalLudo reference in ${file.path}",
                content.contains("Part1RoyalLudo")
            )
            assertFalse(
                "Found preview/Part1 placeholder string in ${file.path}",
                content.contains("Arena Challenger (UI Preview)") ||
                    content.contains("RL-PREVIEW") ||
                    content.contains("OPEN ACCESS • PART 1")
            )
        }
    }
}
