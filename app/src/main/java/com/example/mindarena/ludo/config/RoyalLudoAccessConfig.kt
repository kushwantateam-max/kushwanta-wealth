package com.example.mindarena.ludo.config

/**
 * Centralized access-control configuration for Royal Ludo Online inside Mind Arena.
 *
 * IMPORTANT:
 * - Completely isolated from existing Mind Arena 3 free + 7 locked streak/milestone games.
 * - Currently set to [INITIAL_DEVELOPMENT_UNLOCK] = true so all authenticated users
 *   can access Royal Ludo Online freely without altering Mind Arena progression locks.
 * - Switching to a gated/locked release later requires changing only this configuration.
 */
data class RoyalLudoAccessState(
    val isUnlocked: Boolean,
    val isTemporaryDevelopmentUnlock: Boolean,
    val statusBadge: String,
    val lockReason: String? = null
)

object RoyalLudoAccessConfig {
    const val FEATURE_ID = "royal_ludo_online"

    /**
     * Master development unlock switch.
     * Set to false in the future if progression-based gating is desired.
     */
    const val INITIAL_DEVELOPMENT_UNLOCK: Boolean = true

    /**
     * Optional future unlock criteria (unused while [INITIAL_DEVELOPMENT_UNLOCK] is true).
     */
    const val FUTURE_REQUIRED_ARENA_LEVEL: Int = 3

    fun evaluateAccess(
        isAuthenticated: Boolean,
        arenaLevel: Int,
        overrideUnlock: Boolean = INITIAL_DEVELOPMENT_UNLOCK
    ): RoyalLudoAccessState {
        if (overrideUnlock) {
            return RoyalLudoAccessState(
                isUnlocked = true,
                isTemporaryDevelopmentUnlock = true,
                statusBadge = "OPEN ACCESS • LIVE",
                lockReason = null
            )
        }
        if (!isAuthenticated) {
            return RoyalLudoAccessState(
                isUnlocked = false,
                isTemporaryDevelopmentUnlock = false,
                statusBadge = "SIGN IN REQUIRED",
                lockReason = "Sign in with Google or Email to unlock Royal Ludo Online."
            )
        }
        val meetsLevel = arenaLevel >= FUTURE_REQUIRED_ARENA_LEVEL
        return RoyalLudoAccessState(
            isUnlocked = meetsLevel,
            isTemporaryDevelopmentUnlock = false,
            statusBadge = if (meetsLevel) "UNLOCKED" else "LEVEL $FUTURE_REQUIRED_ARENA_LEVEL REQUIRED",
            lockReason = if (meetsLevel) null else "Reach Arena Level $FUTURE_REQUIRED_ARENA_LEVEL to unlock Royal Ludo Online."
        )
    }
}
