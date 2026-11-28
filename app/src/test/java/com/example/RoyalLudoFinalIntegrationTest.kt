package com.example

import com.example.mindarena.ludo.domain.engine.CosmeticPurchaseMutationResult
import com.example.mindarena.ludo.domain.engine.LudoEngineResult
import com.example.mindarena.ludo.domain.engine.LudoEngineState
import com.example.mindarena.ludo.domain.engine.LudoEngineStatus
import com.example.mindarena.ludo.domain.engine.RoyalLudoArenaConfig
import com.example.mindarena.ludo.domain.engine.RoyalLudoCoinConfig
import com.example.mindarena.ludo.domain.engine.RoyalLudoCoinEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.engine.RoyalLudoCrownEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoMatchRewardConfig
import com.example.mindarena.ludo.domain.engine.RoyalLudoProgressionEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoRewardEngine
import com.example.mindarena.ludo.domain.model.LudoCoinTransactionType
import com.example.mindarena.ludo.domain.model.LudoCoinWalletStatus
import com.example.mindarena.ludo.domain.model.LudoCosmeticCategory
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoLeaderboardCategory
import com.example.mindarena.ludo.domain.model.LudoLeaderboardPreviewEntry
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoPlayerCosmeticsState
import com.example.mindarena.ludo.domain.model.LudoRoomMember
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.ui.extras.sortLeaderboardEntries
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoyalLudoFinalIntegrationTest {

    // =========================================================================
    // 1. COSMETIC STORE & COIN ECONOMY INTEGRATION
    // =========================================================================

    @Test
    fun `cosmetic store covers all 6 categories and supports idempotent purchase without double debit`() {
        val allCategories = LudoCosmeticCategory.entries.toSet()
        val coveredCategories = RoyalLudoCosmeticCatalog.ALL_ITEMS.map { it.category }.toSet()
        assertEquals(allCategories, coveredCategories)

        val now = 1_750_000_000_000L
        val init = RoyalLudoCoinEngine.syncOnEntry(null, "uid-store", now)
        assertEquals(1_000L, init.wallet.balance)

        val goldBoard = RoyalLudoCosmeticCatalog.findById("board_royal_gold")!! // 350 coins
        val firstPurchase = RoyalLudoCoinEngine.purchaseCosmetic(
            existing = init.wallet,
            uid = "uid-store",
            item = goldBoard,
            ownedCosmeticIds = emptySet(),
            arenaLevel = 1,
            nowMillis = now + 5_000L
        ) as CosmeticPurchaseMutationResult.Applied

        assertFalse(firstPurchase.alreadyOwned)
        assertEquals(650L, firstPurchase.wallet.balance)
        assertEquals(350L, firstPurchase.wallet.totalCoinsSpent)
        assertEquals(LudoCoinTransactionType.COSMETIC_PURCHASE, firstPurchase.transaction?.type)
        assertEquals(-350L, firstPurchase.transaction?.amount)
        assertEquals("cosmetic_board_royal_gold_uid-store", firstPurchase.transaction?.idempotencyKey)

        // Retry with same idempotency key does NOT double-debit
        val retry = RoyalLudoCoinEngine.purchaseCosmetic(
            existing = firstPurchase.wallet,
            uid = "uid-store",
            item = goldBoard,
            ownedCosmeticIds = setOf(goldBoard.cosmeticId),
            arenaLevel = 1,
            nowMillis = now + 6_000L,
            existingIdempotencyKeys = setOf(firstPurchase.transaction!!.idempotencyKey)
        ) as CosmeticPurchaseMutationResult.Applied

        assertTrue(retry.alreadyOwned)
        assertNull(retry.transaction)
        assertEquals(650L, retry.wallet.balance)
        assertEquals(350L, retry.wallet.totalCoinsSpent)
    }

    @Test
    fun `positive match reward cancels active 72h zero-balance recovery cycle cleanly`() {
        val t0 = 1_750_000_000_000L
        val zeroWallet = RoyalLudoCoinEngine.syncOnEntry(null, "uid-rec", t0).wallet.copy(
            balance = 0L,
            zeroBalanceSince = t0,
            replenishmentEligibleAt = t0 + RoyalLudoCoinConfig.REPLENISH_COOLDOWN_MILLIS
        )

        val credited = RoyalLudoCoinEngine.creditMatchRewards(
            existing = zeroWallet,
            uid = "uid-rec",
            matchId = "match_recovery_cancel",
            baseRewardCoins = 100L,
            skillBonusCoins = 15L,
            matchFormatLabel = "2P Solo",
            nowMillis = t0 + 10_000L
        )
        assertEquals(115L, credited.wallet.balance)
        assertNull(credited.wallet.zeroBalanceSince)
        assertNull(credited.wallet.replenishmentEligibleAt)
        assertEquals(2, credited.transactions.size)

        // Duplicate reward credit for same matchId & uid is ignored
        val existingKeys = credited.transactions.map { it.idempotencyKey }.toSet()
        val replay = RoyalLudoCoinEngine.creditMatchRewards(
            existing = credited.wallet,
            uid = "uid-rec",
            matchId = "match_recovery_cancel",
            baseRewardCoins = 100L,
            skillBonusCoins = 15L,
            matchFormatLabel = "2P Solo",
            nowMillis = t0 + 12_000L,
            existingIdempotencyKeys = existingKeys
        )
        assertTrue(replay.alreadyProcessed)
        assertEquals(0L, replay.totalCredited)
        assertEquals(115L, replay.wallet.balance)
    }

    // =========================================================================
    // 2. SECTION 6 & 7: SYSTEM-FUNDED BASE REWARDS, SKILL BONUS & TEAM MODE
    // =========================================================================

    @Test
    fun `section 6 and 7 - solo 2P, solo 4P, team 1v1 and team 2v2 reward and skill bonus rules`() {
        // 2P Solo: 1st = 100 + skill(<=20), 2nd = 0 + 0 skill bonus
        val state2p = LudoEngineState(
            roomId = "r_2p",
            gameMode = LudoGameMode.CLASSIC,
            turnOrderUids = listOf("u1", "u2"),
            seatColors = mapOf("u1" to LudoTokenColor.RED, "u2" to LudoTokenColor.YELLOW),
            currentTurnUid = "u1",
            tokens = mapOf("u1" to listOf(56, 56, 56, 56), "u2" to listOf(20, 12, -1, -1)),
            status = LudoEngineStatus.COMPLETED,
            winnerUid = "u1",
            placements = listOf("u1", "u2"),
            matchFormat = LudoMatchFormat.SOLO_2P,
            capturesByUid = mapOf("u1" to 3, "u2" to 2),
            finishedTokensByUid = mapOf("u1" to 4, "u2" to 0),
            safeMovesByUid = mapOf("u1" to 6, "u2" to 5),
            validMovesByUid = mapOf("u1" to 12, "u2" to 9)
        )
        val res2p = RoyalLudoRewardEngine.evaluateMatchRewards("m_2p", state2p, isCompletedMatch = true)
        val u1Reward = res2p.perPlayerRewards["u1"]!!
        val u2Reward = res2p.perPlayerRewards["u2"]!!
        assertEquals(100L, u1Reward.baseRewardCoins)
        assertTrue(u1Reward.skillBonusCoins in 1L..RoyalLudoMatchRewardConfig.MAXIMUM_SKILL_BONUS_PER_PLAYER)
        assertEquals(RoyalLudoArenaConfig.SOLO_2P_WIN_XP, u1Reward.xpReward)
        assertEquals(0L, u2Reward.baseRewardCoins)
        assertEquals(0L, u2Reward.skillBonusCoins) // Loser receives ZERO skill bonus
        assertEquals(RoyalLudoArenaConfig.MATCH_COMPLETION_XP, u2Reward.xpReward)

        // 4P Solo: 1st = 150, 2nd = 75, 3rd/4th = 0 (and 0 skill bonus for 3rd/4th)
        val state4p = LudoEngineState(
            roomId = "r_4p",
            gameMode = LudoGameMode.CLASSIC,
            turnOrderUids = listOf("p1", "p2", "p3", "p4"),
            seatColors = mapOf(
                "p1" to LudoTokenColor.RED,
                "p2" to LudoTokenColor.GREEN,
                "p3" to LudoTokenColor.YELLOW,
                "p4" to LudoTokenColor.BLUE
            ),
            currentTurnUid = "p1",
            tokens = mapOf(
                "p1" to listOf(56, 56, 56, 56),
                "p2" to listOf(56, 56, 56, 50),
                "p3" to listOf(30, 10, -1, -1),
                "p4" to listOf(-1, -1, -1, -1)
            ),
            status = LudoEngineStatus.COMPLETED,
            winnerUid = "p1",
            placements = listOf("p1", "p2", "p3", "p4"),
            matchFormat = LudoMatchFormat.SOLO_4P,
            capturesByUid = mapOf("p1" to 2, "p2" to 2, "p3" to 3, "p4" to 0),
            finishedTokensByUid = mapOf("p1" to 4, "p2" to 3, "p3" to 0, "p4" to 0),
            safeMovesByUid = mapOf("p1" to 5, "p2" to 4, "p3" to 2, "p4" to 0),
            validMovesByUid = mapOf("p1" to 10, "p2" to 8, "p3" to 6, "p4" to 0)
        )
        val res4p = RoyalLudoRewardEngine.evaluateMatchRewards("m_4p", state4p, isCompletedMatch = true)
        assertEquals(150L, res4p.perPlayerRewards["p1"]!!.baseRewardCoins)
        assertEquals(50L, res4p.perPlayerRewards["p1"]!!.xpReward)
        assertEquals(75L, res4p.perPlayerRewards["p2"]!!.baseRewardCoins)
        assertTrue(res4p.perPlayerRewards["p2"]!!.skillBonusCoins in 1L..20L)
        assertEquals(25L, res4p.perPlayerRewards["p2"]!!.xpReward)
        assertEquals(0L, res4p.perPlayerRewards["p3"]!!.baseRewardCoins)
        assertEquals(0L, res4p.perPlayerRewards["p3"]!!.skillBonusCoins)
        assertEquals(10L, res4p.perPlayerRewards["p3"]!!.xpReward)
        assertEquals(0L, res4p.perPlayerRewards["p4"]!!.totalCoinReward)

        // 2v2 Team: Winning team splits 200 (100 each + independent skill bonus <= 20), Losing team gets 0
        val state2v2 = LudoEngineState(
            roomId = "r_2v2",
            gameMode = LudoGameMode.CLASSIC,
            turnOrderUids = listOf("a1", "b1", "a2", "b2"),
            seatColors = mapOf(
                "a1" to LudoTokenColor.RED,
                "b1" to LudoTokenColor.GREEN,
                "a2" to LudoTokenColor.YELLOW,
                "b2" to LudoTokenColor.BLUE
            ),
            currentTurnUid = "a1",
            tokens = mapOf(
                "a1" to listOf(56, 56, 56, 56),
                "a2" to listOf(56, 56, 56, 56),
                "b1" to listOf(40, 20, -1, -1),
                "b2" to listOf(10, -1, -1, -1)
            ),
            status = LudoEngineStatus.COMPLETED,
            winnerUid = "a1",
            winningTeamId = LudoMatchFormat.TEAM_ALPHA,
            placements = listOf("a1", "a2", "b1", "b2"),
            matchFormat = LudoMatchFormat.TEAM_2V2,
            teamAssignments = mapOf(
                "a1" to LudoMatchFormat.TEAM_ALPHA,
                "a2" to LudoMatchFormat.TEAM_ALPHA,
                "b1" to LudoMatchFormat.TEAM_BETA,
                "b2" to LudoMatchFormat.TEAM_BETA
            ),
            capturesByUid = mapOf("a1" to 2, "a2" to 1, "b1" to 2, "b2" to 0),
            finishedTokensByUid = mapOf("a1" to 4, "a2" to 4, "b1" to 0, "b2" to 0),
            safeMovesByUid = mapOf("a1" to 4, "a2" to 2, "b1" to 3, "b2" to 1),
            validMovesByUid = mapOf("a1" to 9, "a2" to 7, "b1" to 5, "b2" to 2)
        )
        val res2v2 = RoyalLudoRewardEngine.evaluateMatchRewards("m_2v2", state2v2, isCompletedMatch = true)
        assertEquals(100L, res2v2.perPlayerRewards["a1"]!!.baseRewardCoins)
        assertEquals(100L, res2v2.perPlayerRewards["a2"]!!.baseRewardCoins)
        assertTrue(res2v2.perPlayerRewards["a1"]!!.skillBonusCoins in 1L..20L)
        assertTrue(res2v2.perPlayerRewards["a2"]!!.skillBonusCoins in 1L..20L)
        assertEquals(40L, res2v2.perPlayerRewards["a1"]!!.xpReward)
        assertEquals(40L, res2v2.perPlayerRewards["a2"]!!.xpReward)
        assertEquals(0L, res2v2.perPlayerRewards["b1"]!!.totalCoinReward)
        assertEquals(0L, res2v2.perPlayerRewards["b2"]!!.totalCoinReward)
        assertEquals(10L, res2v2.perPlayerRewards["b1"]!!.xpReward)

        // Abandoned / incomplete match grants 0 coins & 0 XP to everyone
        val abandoned = RoyalLudoRewardEngine.evaluateMatchRewards("m_abort", state2v2, isCompletedMatch = false)
        abandoned.perPlayerRewards.values.forEach { reward ->
            assertEquals(0L, reward.baseRewardCoins)
            assertEquals(0L, reward.skillBonusCoins)
            assertEquals(0L, reward.totalCoinReward)
            assertEquals(0L, reward.xpReward)
        }
    }

    @Test
    fun `team 2v2 engine prevents friendly teammate capture on shared outer square`() {
        // RED starts at global 0, YELLOW starts at global 26.
        // If RED is at progress 28 -> global 28. YELLOW is at progress 2 -> global 28 (unprotected outer cell!).
        val a1 = LudoRoomMember("a1", "Red", null, "KSH-000001", LudoTokenColor.RED, 0, true, true, true, teamId = LudoMatchFormat.TEAM_ALPHA)
        val b1 = LudoRoomMember("b1", "Green", null, "KSH-000002", LudoTokenColor.GREEN, 1, false, true, true, teamId = LudoMatchFormat.TEAM_BETA)
        val a2 = LudoRoomMember("a2", "Yellow", null, "KSH-000003", LudoTokenColor.YELLOW, 2, false, true, true, teamId = LudoMatchFormat.TEAM_ALPHA)
        val b2 = LudoRoomMember("b2", "Blue", null, "KSH-000004", LudoTokenColor.BLUE, 3, false, true, true, teamId = LudoMatchFormat.TEAM_BETA)

        val baseState = RoyalLudoEngine.createInitialState(
            roomId = "team_safe_test",
            gameMode = LudoGameMode.QUICK,
            members = listOf(a1, b1, a2, b2),
            matchFormat = LudoMatchFormat.TEAM_2V2
        ).copy(
            currentTurnUid = "a1",
            diceValue = 2,
            diceRolled = true,
            tokens = mapOf(
                "a1" to listOf(26),
                "b1" to listOf(-1),
                "a2" to listOf(2),
                "b2" to listOf(-1)
            )
        )

        val moveResult = RoyalLudoEngine.applyMove(
            state = baseState,
            actorUid = "a1",
            tokenIndex = 0,
            actionId = "act_team_move"
        ) as LudoEngineResult.Accepted

        assertTrue(moveResult.captured.isEmpty())
        assertEquals(2, moveResult.state.tokens["a2"]!!.first()) // Teammate NOT captured!
    }

    // =========================================================================
    // 3. SECTION 11: ROYAL CROWN 7-DAY STREAK INTEGRATION
    // =========================================================================

    @Test
    fun `royal crown unlocks at 7 days, claims once cleanly, and blocks duplicate claim`() {
        val now = 1_750_000_000_000L
        val sixDays = RoyalLudoCrownEngine.evaluateEligibility(null, "uid-c", appStreakDays = 6, nowMillis = now)
        assertFalse(sixDays.crownEligible)
        assertFalse(sixDays.crownClaimed)

        val (failedClaim, _) = RoyalLudoCrownEngine.claimCrown(sixDays, "uid-c", appStreakDays = 6, nowMillis = now)
        assertFalse(failedClaim)

        val sevenDays = RoyalLudoCrownEngine.evaluateEligibility(sixDays, "uid-c", appStreakDays = 7, nowMillis = now + 100L)
        assertTrue(sevenDays.crownEligible)
        assertFalse(sevenDays.crownClaimed)
        assertNotNull(sevenDays.crownUnlockedAt)

        val (firstClaimOk, claimedState) = RoyalLudoCrownEngine.claimCrown(sevenDays, "uid-c", appStreakDays = 7, nowMillis = now + 200L)
        assertTrue(firstClaimOk)
        assertTrue(claimedState.crownClaimed)
        assertEquals(RoyalLudoCrownEngine.CROWN_REWARD_ID, claimedState.crownRewardId)

        // Duplicate claim attempt must return false
        val (secondClaimOk, afterSecond) = RoyalLudoCrownEngine.claimCrown(claimedState, "uid-c", appStreakDays = 10, nowMillis = now + 500L)
        assertFalse(secondClaimOk)
        assertTrue(afterSecond.crownClaimed)
        assertEquals(claimedState.crownClaimedAt, afterSecond.crownClaimedAt)
    }

    // =========================================================================
    // 4. LEADERBOARD 5-TAB SORTING & PROFILE COSMETIC STATE
    // =========================================================================

    @Test
    fun `leaderboard 5 categories sort and re-rank accurately`() {
        val entries = listOf(
            LudoLeaderboardPreviewEntry("u1", 1, "Alpha", null, level = 3, xp = 320L, isOnline = true, isCurrentUser = false, soloWins = 2, teamWins = 10, bestWinStreak = 3),
            LudoLeaderboardPreviewEntry("u2", 2, "Beta", null, level = 5, xp = 750L, isOnline = false, isCurrentUser = false, soloWins = 9, teamWins = 1, bestWinStreak = 4),
            LudoLeaderboardPreviewEntry("u3", 3, "Gamma", null, level = 2, xp = 180L, isOnline = true, isCurrentUser = true, soloWins = 4, teamWins = 4, bestWinStreak = 8)
        )

        val byXp = sortLeaderboardEntries(entries, LudoLeaderboardCategory.XP)
        assertEquals(listOf("u2", "u1", "u3"), byXp.map { it.uid })
        assertEquals(listOf(1, 2, 3), byXp.map { it.rank })

        val byLevel = sortLeaderboardEntries(entries, LudoLeaderboardCategory.LEVEL)
        assertEquals(listOf("u2", "u1", "u3"), byLevel.map { it.uid })

        val bySoloWins = sortLeaderboardEntries(entries, LudoLeaderboardCategory.SOLO_WINS)
        assertEquals(listOf("u2", "u3", "u1"), bySoloWins.map { it.uid })

        val byTeamWins = sortLeaderboardEntries(entries, LudoLeaderboardCategory.TEAM_WINS)
        assertEquals(listOf("u1", "u3", "u2"), byTeamWins.map { it.uid })

        val byBestStreak = sortLeaderboardEntries(entries, LudoLeaderboardCategory.BEST_WIN_STREAK)
        assertEquals(listOf("u3", "u2", "u1"), byBestStreak.map { it.uid })
    }

    @Test
    fun `cosmetics state tracks equipped slots across all categories accurately`() {
        val boardGold = RoyalLudoCosmeticCatalog.findById("board_royal_gold")!!
        val frameGold = RoyalLudoCosmeticCatalog.findById("frame_gold_crest")!!
        val titleTac = RoyalLudoCosmeticCatalog.findById("title_royal_tactician")!!
        val state = LudoPlayerCosmeticsState(
            ownedIds = setOf(boardGold.cosmeticId, frameGold.cosmeticId, titleTac.cosmeticId),
            equippedBoardSkinId = boardGold.cosmeticId,
            equippedProfileFrameId = frameGold.cosmeticId,
            equippedProfileTitleId = titleTac.cosmeticId
        )
        assertTrue(state.isOwned(boardGold.cosmeticId, boardGold))
        assertTrue(state.isEquipped(boardGold))
        assertTrue(state.isEquipped(frameGold))
        assertTrue(state.isEquipped(titleTac))
        assertEquals("Royal Tactician", RoyalLudoCosmeticCatalog.titleTextForId(titleTac.cosmeticId))
        assertEquals("Crown Sovereign", RoyalLudoCosmeticCatalog.titleTextForId(RoyalLudoCosmeticCatalog.ROYAL_CROWN_TITLE_ID))
    }

    // =========================================================================
    // 5. STATIC SECURITY & AD-FREE POLICY VERIFICATION
    // =========================================================================

    @Test
    fun `zero ads inside Cosmetic Store and Admin Monitoring screens and database rules exist`() {
        val storeFile = File("src/main/java/com/example/mindarena/ludo/ui/extras/RoyalLudoCosmeticStoreScreen.kt")
        val adminFile = File("src/main/java/com/example/mindarena/ludo/ui/extras/RoyalLudoAdminScreen.kt")
        assertTrue(storeFile.exists())
        assertTrue(adminFile.exists())

        val forbidden = listOf("BannerAdSlot", "showInterstitialAd", "showRewardedAd", "AdView(", "UnityAds")
        listOf(storeFile, adminFile).forEach { file ->
            val src = file.readText()
            forbidden.forEach { token ->
                assertFalse("Forbidden ad symbol '$token' found in ${file.name}", src.contains(token))
            }
        }

        val rulesFile = File("../database.rules.json").let { if (it.exists()) it else File("database.rules.json") }
        assertTrue("Expected database.rules.json to exist", rulesFile.exists())
        val rulesText = rulesFile.readText()
        assertTrue(rulesText.contains("ludoAdmins"))
        assertTrue(rulesText.contains("ludoOwnedCosmetics"))
        assertTrue(rulesText.contains("ludoMatches"))
    }
}
