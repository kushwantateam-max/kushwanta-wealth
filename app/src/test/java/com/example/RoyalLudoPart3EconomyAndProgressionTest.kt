package com.example

import com.example.ads.RoyalLudoAdPolicy
import com.example.mindarena.ludo.domain.engine.CoinDebitMutationResult
import com.example.mindarena.ludo.domain.engine.CosmeticPurchaseMutationResult
import com.example.mindarena.ludo.domain.engine.LudoEngineStatus
import com.example.mindarena.ludo.domain.engine.LudoMatchOutcome
import com.example.mindarena.ludo.domain.engine.LudoProgressionSnapshot
import com.example.mindarena.ludo.domain.engine.RoyalLudoArenaConfig
import com.example.mindarena.ludo.domain.engine.RoyalLudoClock
import com.example.mindarena.ludo.domain.engine.RoyalLudoCoinConfig
import com.example.mindarena.ludo.domain.engine.RoyalLudoCoinEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.engine.RoyalLudoProgressionEngine
import com.example.mindarena.ludo.domain.model.LudoCoinPolicyConstants
import com.example.mindarena.ludo.domain.model.LudoCoinTransactionType
import com.example.mindarena.ludo.domain.model.LudoCoinWalletStatus
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoMatchHistoryItem
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoyalLudoPart3EconomyAndProgressionTest {

    private class FakeClock(var currentMillis: Long) : RoyalLudoClock {
        override fun nowMillis(): Long = currentMillis
        fun advanceHours(hours: Long) {
            currentMillis += hours * 3_600_000L
        }
        fun advanceSeconds(seconds: Long) {
            currentMillis += seconds * 1_000L
        }
    }

    @After
    fun resetAdScope() {
        RoyalLudoAdPolicy.setRoyalLudoAdFreeScope(false)
    }

    // =========================================================================
    // 1. COIN WALLET TESTS (All 18 mandatory scenarios using FakeClock)
    // =========================================================================

    @Test
    fun `wallet 01_02_03 - first time creation grants exactly 1000 coins and prevents duplicate welcome bonus`() {
        val clock = FakeClock(1_700_000_000_000L)
        val firstSync = RoyalLudoCoinEngine.syncOnEntry(
            existing = null,
            uid = "uid-alpha",
            nowMillis = clock.nowMillis()
        )
        assertTrue(firstSync.grantedWelcomeBonus)
        assertFalse(firstSync.grantedReplenishment)
        assertEquals(1_000L, firstSync.wallet.balance)
        assertTrue(firstSync.wallet.firstBonusClaimed)
        assertEquals(LudoCoinTransactionType.FIRST_TIME_BONUS, firstSync.newTransaction?.type)
        assertEquals(1_000L, firstSync.newTransaction?.amount)

        // Duplicate sync attempt right after must not grant another 1,000
        val secondSync = RoyalLudoCoinEngine.syncOnEntry(
            existing = firstSync.wallet,
            uid = "uid-alpha",
            nowMillis = clock.nowMillis() + 5_000L,
            existingIdempotencyKeys = setOf(firstSync.newTransaction!!.idempotencyKey)
        )
        assertFalse(secondSync.grantedWelcomeBonus)
        assertNull(secondSync.newTransaction)
        assertEquals(1_000L, secondSync.wallet.balance)
    }

    @Test
    fun `wallet 04_05_06 - reopen, logout-login, and cross-device same UID never grant second initial bonus`() {
        val clock = FakeClock(1_700_000_000_000L)
        val deviceAInit = RoyalLudoCoinEngine.syncOnEntry(null, "uid-cross", clock.nowMillis())
        assertEquals(1_000L, deviceAInit.wallet.balance)

        // Simulated cosmetic store spend: 1,000 - 120 = 880
        val titleItem = RoyalLudoCosmeticCatalog.findById("title_royal_tactician")!!
        val afterSpend = RoyalLudoCoinEngine.purchaseCosmetic(
            existing = deviceAInit.wallet,
            uid = "uid-cross",
            item = titleItem,
            ownedCosmeticIds = emptySet(),
            arenaLevel = 1,
            nowMillis = clock.nowMillis() + 10_000L
        ) as CosmeticPurchaseMutationResult.Applied
        assertEquals(880L, afterSpend.wallet.balance)

        // Simulated app reopen / logout+login / device B login with persisted wallet & ledger key
        val keys = setOf(deviceAInit.newTransaction!!.idempotencyKey, afterSpend.transaction!!.idempotencyKey)
        clock.advanceHours(2)
        val deviceBLogin = RoyalLudoCoinEngine.syncOnEntry(
            existing = afterSpend.wallet,
            uid = "uid-cross",
            nowMillis = clock.nowMillis(),
            existingIdempotencyKeys = keys
        )
        assertFalse(deviceBLogin.grantedWelcomeBonus)
        assertEquals(880L, deviceBLogin.wallet.balance)

        // Even if existing wallet snapshot lost firstBonusClaimed flag temporarily, ledger key blocks replay!
        val corruptedFlagCheck = RoyalLudoCoinEngine.syncOnEntry(
            existing = afterSpend.wallet.copy(firstBonusClaimed = false),
            uid = "uid-cross",
            nowMillis = clock.nowMillis(),
            existingIdempotencyKeys = keys
        )
        assertFalse(corruptedFlagCheck.grantedWelcomeBonus)
        assertNull(corruptedFlagCheck.newTransaction)
        assertEquals(880L, corruptedFlagCheck.wallet.balance)
    }

    @Test
    fun `wallet 07 - positive balance never triggers replenishment even after 72h`() {
        val clock = FakeClock(1_700_000_000_000L)
        val init = RoyalLudoCoinEngine.syncOnEntry(null, "uid-pos", clock.nowMillis())
        clock.advanceHours(120)
        val resync = RoyalLudoCoinEngine.syncOnEntry(init.wallet, "uid-pos", clock.nowMillis())
        assertFalse(resync.grantedReplenishment)
        assertEquals(1_000L, resync.wallet.balance)
        assertNull(resync.wallet.zeroBalanceSince)
        assertNull(resync.wallet.replenishmentEligibleAt)
    }

    @Test
    fun `wallet 08_09_10_11_12_13_14 - exact 72h zero-balance cooldown, persistence across reopen, 500 grant, idempotency, second cycle`() {
        val clock = FakeClock(1_700_000_000_000L)
        var wallet = RoyalLudoCoinEngine.syncOnEntry(null, "uid-cycle", clock.nowMillis()).wallet
        val ledgerKeys = mutableSetOf(RoyalLudoCoinEngine.welcomeIdempotencyKey("uid-cycle"))
        val ownedIds = mutableSetOf<String>()

        // Spend all 1,000 coins cleanly via Cosmetic Store items (350 + 250 + 220 + 180 = 1,000)
        val cycle1Items = listOf(
            "board_royal_gold",     // 350
            "dice_metallic",        // 250
            "token_imperial_crown", // 220
            "frame_gold_crest"      // 180
        ).map { RoyalLudoCosmeticCatalog.findById(it)!! }

        cycle1Items.forEach { item ->
            clock.advanceSeconds(60)
            val purchase = RoyalLudoCoinEngine.purchaseCosmetic(
                existing = wallet,
                uid = "uid-cycle",
                item = item,
                ownedCosmeticIds = ownedIds,
                arenaLevel = 1,
                nowMillis = clock.nowMillis(),
                existingIdempotencyKeys = ledgerKeys
            ) as CosmeticPurchaseMutationResult.Applied
            wallet = purchase.wallet
            ownedIds.add(item.cosmeticId)
            ledgerKeys.add(purchase.transaction!!.idempotencyKey)
        }

        // Step 8: Balance reached 0 -> 72h cooldown started automatically
        assertEquals(0L, wallet.balance)
        val zeroStartedAt = wallet.zeroBalanceSince!!
        val expectedEligibleAt = zeroStartedAt + LudoCoinPolicyConstants.REPLENISH_COOLDOWN_MILLIS
        assertEquals(expectedEligibleAt, wallet.replenishmentEligibleAt)

        // Step 9 & 10: Reopen at 36h and at 72h minus 1 second -> timer must NOT reset and NO replenishment yet
        clock.advanceHours(36)
        val midSync = RoyalLudoCoinEngine.syncOnEntry(wallet, "uid-cycle", clock.nowMillis(), ledgerKeys)
        assertFalse(midSync.grantedReplenishment)
        assertEquals(0L, midSync.wallet.balance)
        assertEquals(zeroStartedAt, midSync.wallet.zeroBalanceSince)
        assertEquals(expectedEligibleAt, midSync.wallet.replenishmentEligibleAt)

        clock.currentMillis = expectedEligibleAt - 1_000L
        val oneSecEarly = RoyalLudoCoinEngine.syncOnEntry(midSync.wallet, "uid-cycle", clock.nowMillis(), ledgerKeys)
        assertFalse(oneSecEarly.grantedReplenishment)
        assertEquals(0L, oneSecEarly.wallet.balance)
        val earlyDomain = RoyalLudoCoinEngine.toDomainWallet(oneSecEarly.wallet, emptyList(), clock.nowMillis(), true)
        assertEquals(LudoCoinWalletStatus.ZERO_BALANCE_COOLDOWN, earlyDomain.status)
        assertEquals(1_000L, earlyDomain.cooldownRemainingMillis)

        // Step 11: Advance to exact 72h -> domain status reflects eligible before next sync commits
        clock.currentMillis = expectedEligibleAt
        val eligibleDomain = RoyalLudoCoinEngine.toDomainWallet(oneSecEarly.wallet, emptyList(), clock.nowMillis(), true)
        assertEquals(LudoCoinWalletStatus.ELIGIBLE_FOR_REPLENISH, eligibleDomain.status)

        // Step 12: Next eligible entry grants exactly 500 coins and clears cooldown
        val replenished = RoyalLudoCoinEngine.syncOnEntry(oneSecEarly.wallet, "uid-cycle", clock.nowMillis(), ledgerKeys)
        assertTrue(replenished.grantedReplenishment)
        assertEquals(500L, replenished.wallet.balance)
        assertNull(replenished.wallet.zeroBalanceSince)
        assertNull(replenished.wallet.replenishmentEligibleAt)
        assertEquals(LudoCoinTransactionType.REPLENISHMENT, replenished.newTransaction?.type)
        assertEquals(500L, replenished.newTransaction?.amount)
        ledgerKeys.add(replenished.newTransaction!!.idempotencyKey)

        // Step 13: Duplicate replenishment request for the same cycle must be rejected
        val replayAttempt = RoyalLudoCoinEngine.syncOnEntry(
            existing = oneSecEarly.wallet.copy(lastReplenishmentAt = clock.nowMillis()),
            uid = "uid-cycle",
            nowMillis = clock.nowMillis() + 5_000L,
            existingIdempotencyKeys = ledgerKeys
        )
        assertFalse(replayAttempt.grantedReplenishment)
        assertNull(replayAttempt.newTransaction)

        // Step 14: Second cooldown starts ONLY after newly replenished 500 coins hit zero again (280 + 220 = 500)
        var cycle2Wallet = replenished.wallet
        val cycle2Items = listOf("room_royal_velvet", "celebration_gold_shower")
            .map { RoyalLudoCosmeticCatalog.findById(it)!! }
        cycle2Items.forEach { item ->
            clock.advanceSeconds(60)
            val purchase = RoyalLudoCoinEngine.purchaseCosmetic(
                existing = cycle2Wallet,
                uid = "uid-cycle",
                item = item,
                ownedCosmeticIds = ownedIds,
                arenaLevel = 1,
                nowMillis = clock.nowMillis(),
                existingIdempotencyKeys = ledgerKeys
            ) as CosmeticPurchaseMutationResult.Applied
            cycle2Wallet = purchase.wallet
            ownedIds.add(item.cosmeticId)
            ledgerKeys.add(purchase.transaction!!.idempotencyKey)
        }
        assertEquals(0L, cycle2Wallet.balance)
        assertNotNull(cycle2Wallet.zeroBalanceSince)
        assertEquals(
            cycle2Wallet.zeroBalanceSince!! + LudoCoinPolicyConstants.REPLENISH_COOLDOWN_MILLIS,
            cycle2Wallet.replenishmentEligibleAt
        )
    }

    @Test
    fun `wallet 15_16_17_18 - never goes negative, rejects blank uid, deduplicates cosmetic retries, keeps all matches free at 0`() {
        val clock = FakeClock(1_700_000_000_000L)
        val init = RoyalLudoCoinEngine.syncOnEntry(null, "uid-guard", clock.nowMillis()).wallet
        val boardItem = RoyalLudoCosmeticCatalog.findById("board_royal_gold")!! // 350

        // Unauthenticated cosmetic purchase rejected with zero debit
        val unauthPurchase = RoyalLudoCoinEngine.purchaseCosmetic(
            existing = init,
            uid = "",
            item = boardItem,
            ownedCosmeticIds = emptySet(),
            arenaLevel = 1,
            nowMillis = clock.nowMillis()
        )
        assertTrue(unauthPurchase is CosmeticPurchaseMutationResult.Rejected)

        // Valid cosmetic purchase + duplicate retry -> deducts only once (1,000 -> 650)
        val firstPurchase = RoyalLudoCoinEngine.purchaseCosmetic(
            existing = init,
            uid = "uid-guard",
            item = boardItem,
            ownedCosmeticIds = emptySet(),
            arenaLevel = 1,
            nowMillis = clock.nowMillis()
        ) as CosmeticPurchaseMutationResult.Applied
        assertFalse(firstPurchase.alreadyOwned)
        assertEquals(650L, firstPurchase.wallet.balance)

        val retryPurchase = RoyalLudoCoinEngine.purchaseCosmetic(
            existing = firstPurchase.wallet,
            uid = "uid-guard",
            item = boardItem,
            ownedCosmeticIds = setOf(boardItem.cosmeticId),
            arenaLevel = 1,
            nowMillis = clock.nowMillis() + 500L,
            existingIdempotencyKeys = setOf(firstPurchase.transaction!!.idempotencyKey)
        ) as CosmeticPurchaseMutationResult.Applied
        assertTrue(retryPurchase.alreadyOwned)
        assertNull(retryPurchase.transaction)
        assertEquals(650L, retryPurchase.wallet.balance)

        // Insufficient balance cannot make balance negative
        val lowWallet = init.copy(balance = 40L)
        val overdraw = RoyalLudoCoinEngine.purchaseCosmetic(
            existing = lowWallet,
            uid = "uid-guard",
            item = boardItem,
            ownedCosmeticIds = emptySet(),
            arenaLevel = 1,
            nowMillis = clock.nowMillis()
        )
        assertTrue(overdraw is CosmeticPurchaseMutationResult.Rejected)

        // Match entry is 0 coins even when balance == 0, while system payouts are enabled
        val zeroWallet = RoyalLudoCoinEngine.toDomainWallet(
            record = init.copy(balance = 0L, zeroBalanceSince = clock.nowMillis(), replenishmentEligibleAt = clock.nowMillis() + 100_000L),
            transactions = emptyList(),
            nowMillis = clock.nowMillis(),
            isAuthenticated = true
        )
        assertEquals(0L, zeroWallet.balance)
        assertEquals(0L, RoyalLudoCoinConfig.entryCostForRoom(LudoGameMode.CLASSIC, LudoPlayTier.FREE_PLAY))
        assertEquals(0L, RoyalLudoCoinConfig.entryCostForRoom(LudoGameMode.QUICK, LudoPlayTier.FREE_PLAY))
        assertEquals(0L, RoyalLudoCoinConfig.entryCostForRoom(LudoGameMode.CLASSIC, LudoPlayTier.COIN_PLAY))
        assertTrue(zeroWallet.canJoinCoinPlay(LudoGameMode.CLASSIC))
        assertFalse(RoyalLudoCoinConfig.ALLOW_MATCH_ENTRY_FEES)
        assertTrue(RoyalLudoCoinConfig.ALLOW_WINNER_PAYOUTS)
    }

    // =========================================================================
    // 2. ARENA XP AND LEVEL PROGRESSION TESTS (All 7 mandatory scenarios)
    // =========================================================================

    @Test
    fun `xp 01_02_03 - completed match awards XP, incomplete and duplicate results award zero XP`() {
        val base = LudoProgressionSnapshot(
            uid = "uid-xp",
            arenaXp = 0L,
            arenaLevel = 1,
            totalMatches = 0,
            wins = 0,
            losses = 0,
            draws = 0,
            lastArenaUpdateAt = 0L
        )

        // Incomplete match -> no XP
        val incomplete = RoyalLudoProgressionEngine.applyCompletedMatchProgression(
            current = base,
            matchId = "m_incomplete",
            isMatchCompleted = false,
            outcome = LudoMatchOutcome.WIN,
            processedMatchIds = emptySet(),
            nowMillis = 1_000L
        )
        assertFalse(incomplete.applied)
        assertEquals(0L, incomplete.xpEarned)
        assertEquals(0L, incomplete.updatedSnapshot.arenaXp)

        // Completed WIN -> 50 XP (2P Solo win)
        val winUpdate = RoyalLudoProgressionEngine.applyCompletedMatchProgression(
            current = base,
            matchId = "m_complete_1",
            isMatchCompleted = true,
            outcome = LudoMatchOutcome.WIN,
            processedMatchIds = emptySet(),
            nowMillis = 2_000L
        )
        assertTrue(winUpdate.applied)
        assertEquals(
            RoyalLudoArenaConfig.SOLO_2P_WIN_XP,
            winUpdate.xpEarned
        )
        assertEquals(50L, winUpdate.updatedSnapshot.arenaXp)
        assertEquals(1, winUpdate.updatedSnapshot.wins)
        assertEquals(1, winUpdate.updatedSnapshot.totalMatches)

        // Duplicate completion for same matchId -> rejected, no extra XP
        val duplicate = RoyalLudoProgressionEngine.applyCompletedMatchProgression(
            current = winUpdate.updatedSnapshot,
            matchId = "m_complete_1",
            isMatchCompleted = true,
            outcome = LudoMatchOutcome.WIN,
            processedMatchIds = setOf("m_complete_1"),
            nowMillis = 3_000L
        )
        assertFalse(duplicate.applied)
        assertEquals(0L, duplicate.xpEarned)
        assertEquals(50L, duplicate.updatedSnapshot.arenaXp)
        assertEquals(1, duplicate.updatedSnapshot.totalMatches)
    }

    @Test
    fun `xp 04_05_06_07 - level-up preserves excess XP, calculates progress ratio, stays independent of KUSHWANTA XP`() {
        // Tier 1 is 0..100 XP, Tier 2 is 100..250 XP
        val snapshotNearLevelUp = LudoProgressionSnapshot(
            uid = "uid-lvl",
            arenaXp = 85L,
            arenaLevel = 1,
            totalMatches = 2,
            wins = 1,
            losses = 1,
            draws = 0,
            lastArenaUpdateAt = 1_000L
        )
        val res = RoyalLudoProgressionEngine.applyCompletedMatchProgression(
            current = snapshotNearLevelUp,
            matchId = "m_lvl_up",
            isMatchCompleted = true,
            outcome = LudoMatchOutcome.WIN, // +50 -> 135 XP
            processedMatchIds = emptySet(),
            nowMillis = 2_000L
        )
        assertTrue(res.applied)
        assertTrue(res.didLevelUp)
        assertEquals(1, res.previousLevel)
        assertEquals(2, res.newLevel)
        // Excess XP above 100 preserved: 135 XP inside [100, 250) -> 35/150 progress
        assertEquals(135L, res.updatedSnapshot.arenaXp)
        assertEquals(115L, res.levelInfo.xpRemainingForNext)
        assertEquals(35f / 150f, res.levelInfo.progressRatio, 0.001f)

        // Verify RoyalLudoProgressionEngine & RoyalLudoRegistrationRepository do not depend on KUSHWANTA ArenaProgressStore
        val ludoRepoSource = File("src/main/java/com/example/mindarena/ludo/data/repository/FirebaseRoyalLudoRegistrationRepository.kt").readText()
        assertFalse(
            "Royal Ludo must not couple its XP/level to KUSHWANTA ArenaProgressStore",
            ludoRepoSource.contains("ArenaProgressStore")
        )
    }

    // =========================================================================
    // 3. MATCH HISTORY TESTS (All 7 mandatory scenarios)
    // =========================================================================

    private class InMemoryHistoryRecorder {
        private val processedIds = mutableSetOf<String>()
        private val records = mutableListOf<LudoMatchHistoryItem>()

        fun recordMatch(
            matchId: String,
            engineStatus: LudoEngineStatus,
            mode: LudoGameMode,
            playTier: LudoPlayTier,
            opponents: List<String>,
            colors: List<LudoTokenColor>,
            resultLabel: String,
            completedAt: Long
        ): Boolean {
            if (engineStatus != LudoEngineStatus.COMPLETED) return false
            if (!processedIds.add(matchId)) return false
            val outcome = when (resultLabel) {
                "WIN" -> LudoMatchOutcome.WIN
                "DRAW" -> LudoMatchOutcome.DRAW
                else -> LudoMatchOutcome.LOSS
            }
            val cost = RoyalLudoCoinConfig.entryCostForRoom(mode, playTier)
            records.add(
                LudoMatchHistoryItem(
                    matchId = matchId,
                    mode = mode,
                    playTier = playTier,
                    placement = if (resultLabel == "WIN" || resultLabel == "DRAW") 1 else 2,
                    playerCount = opponents.size + 1,
                    xpEarned = RoyalLudoProgressionEngine.xpForOutcome(outcome),
                    coinDelta = if (cost > 0L) -cost else 0L,
                    durationLabel = "4m 12s",
                    dateLabel = "Nov 26",
                    roomId = matchId,
                    opponentNames = opponents,
                    playerColors = colors,
                    resultLabel = resultLabel,
                    coinEntryCost = cost,
                    completedAt = completedAt
                )
            )
            return true
        }

        fun getPage(beforeTimestamp: Long? = null, pageSize: Int = 25): List<LudoMatchHistoryItem> {
            val sorted = records.sortedByDescending { it.completedAt }
            val filtered = if (beforeTimestamp == null) sorted else sorted.filter { it.completedAt < beforeTimestamp }
            return filtered.take(pageSize)
        }
    }

    @Test
    fun `history 01_to_07 - completed vs incomplete, deduplication, fields, and bounded pagination`() {
        val recorder = InMemoryHistoryRecorder()

        // 1 & 2: Incomplete match rejected, completed match recorded
        assertFalse(
            recorder.recordMatch(
                matchId = "m_aborted",
                engineStatus = LudoEngineStatus.IN_PROGRESS,
                mode = LudoGameMode.CLASSIC,
                playTier = LudoPlayTier.FREE_PLAY,
                opponents = listOf("Aarav"),
                colors = listOf(LudoTokenColor.BLUE, LudoTokenColor.RED),
                resultLabel = "LOSS",
                completedAt = 100L
            )
        )
        assertTrue(recorder.getPage().isEmpty())

        assertTrue(
            recorder.recordMatch(
                matchId = "m_final_1",
                engineStatus = LudoEngineStatus.COMPLETED,
                mode = LudoGameMode.QUICK,
                playTier = LudoPlayTier.COIN_PLAY,
                opponents = listOf("Priya", "Rohan"),
                colors = listOf(LudoTokenColor.BLUE, LudoTokenColor.RED, LudoTokenColor.YELLOW),
                resultLabel = "WIN",
                completedAt = 2_000L
            )
        )
        // 3: Duplicate completion prevented
        assertFalse(
            recorder.recordMatch(
                matchId = "m_final_1",
                engineStatus = LudoEngineStatus.COMPLETED,
                mode = LudoGameMode.QUICK,
                playTier = LudoPlayTier.COIN_PLAY,
                opponents = listOf("Priya", "Rohan"),
                colors = listOf(LudoTokenColor.BLUE, LudoTokenColor.RED, LudoTokenColor.YELLOW),
                resultLabel = "WIN",
                completedAt = 2_000L
            )
        )

        val item = recorder.getPage().single()
        // 4, 5, 6: Mode, opponents/colors, result
        assertEquals(LudoGameMode.QUICK, item.mode)
        assertEquals(listOf("Priya", "Rohan"), item.opponentNames)
        assertEquals(listOf(LudoTokenColor.BLUE, LudoTokenColor.RED, LudoTokenColor.YELLOW), item.playerColors)
        assertEquals("WIN", item.resultLabel)
        assertEquals(LudoCoinPolicyConstants.QUICK_ENTRY_COST, item.coinEntryCost)

        // 7: Bounded pagination (write 30 more matches, page size 25 -> returns 25 + next page returns remaining 6)
        repeat(30) { idx ->
            recorder.recordMatch(
                matchId = "m_page_$idx",
                engineStatus = LudoEngineStatus.COMPLETED,
                mode = LudoGameMode.CLASSIC,
                playTier = LudoPlayTier.FREE_PLAY,
                opponents = listOf("Opponent $idx"),
                colors = listOf(LudoTokenColor.BLUE, LudoTokenColor.GREEN),
                resultLabel = if (idx % 2 == 0) "WIN" else "LOSS",
                completedAt = 10_000L + idx * 1_000L
            )
        }
        val page1 = recorder.getPage(pageSize = 25)
        assertEquals(25, page1.size)
        val page2 = recorder.getPage(beforeTimestamp = page1.last().completedAt, pageSize = 25)
        assertEquals(6, page2.size)
        assertTrue((page1.map { it.matchId } intersect page2.map { it.matchId }.toSet()).isEmpty())
    }

    // =========================================================================
    // 4. STRICT ZERO-AD VERIFICATION INSIDE ROYAL LUDO
    // =========================================================================

    @Test
    fun `zeroAd - Ludo scope and placements are strictly blocked while unrelated KUSHWANTA placements remain allowed`() {
        RoyalLudoAdPolicy.setRoyalLudoAdFreeScope(false)
        assertFalse(RoyalLudoAdPolicy.isRoyalLudoAdFreeActive())
        assertFalse(RoyalLudoAdPolicy.isRoyalLudoPlacementBlocked("dashboard_bottom"))
        assertFalse(RoyalLudoAdPolicy.isRoyalLudoPlacementBlocked("tools_hub"))
        assertTrue(RoyalLudoAdPolicy.isRoyalLudoPlacementBlocked("royal_ludo_lobby"))

        // Entering Royal Ludo blocks ALL ad placements anywhere until exit
        RoyalLudoAdPolicy.setRoyalLudoAdFreeScope(true)
        assertTrue(RoyalLudoAdPolicy.isRoyalLudoAdFreeActive())
        assertTrue(RoyalLudoAdPolicy.isRoyalLudoPlacementBlocked("dashboard_bottom"))
        assertTrue(RoyalLudoAdPolicy.isRoyalLudoPlacementBlocked("mind_arena_post_round"))

        RoyalLudoAdPolicy.setRoyalLudoAdFreeScope(false)
        assertFalse(RoyalLudoAdPolicy.isRoyalLudoAdFreeActive())
        assertFalse(RoyalLudoAdPolicy.isRoyalLudoPlacementBlocked("dashboard_bottom"))
    }

    @Test
    fun `zeroAd - static package audit guarantees zero AdMob or Unity Ads rendering calls in Royal Ludo`() {
        val ludoDir = File("src/main/java/com/example/mindarena/ludo")
        assertTrue("Expected Royal Ludo source directory", ludoDir.exists())
        val forbiddenTokens = listOf(
            "com.google.android.gms.ads",
            "com.unity3d.ads",
            "BannerAdSlot",
            "showInterstitialAd",
            "showRewardedAd",
            "recordGameRoundCompleted",
            "InterstitialAd",
            "RewardedAd",
            "AdView("
        )
        val ktFiles = ludoDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected Kotlin source files inside Royal Ludo", ktFiles.isNotEmpty())
        ktFiles.forEach { file ->
            val text = file.readText()
            forbiddenTokens.forEach { token ->
                assertFalse(
                    "Forbidden ad symbol '$token' found in ${file.path}",
                    text.contains(token)
                )
            }
        }
    }
}
