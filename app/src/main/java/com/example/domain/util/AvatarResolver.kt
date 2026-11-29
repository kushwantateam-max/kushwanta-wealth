package com.example.domain.util

import kotlin.math.absoluteValue

data class PresetAvatarStyle(
    val id: String,
    val label: String,
    val monogramBadge: String,
    val startColorArgb: Long,
    val endColorArgb: Long,
    val accentColorArgb: Long
)

/**
 * Single source of truth for resolving profile & multiplayer avatar URIs across Profile Hub,
 * Firebase RTDB (/users, /ludoProfiles, /ludoRoomMembers), and Mind Arena UI components.
 * Ensures shareable RTDB photoUrl values are never blank and device-local file:// URIs never
 * leak to remote players.
 */
object AvatarResolver {
    const val PRESET_PREFIX = "preset:"

    val PRESETS: List<PresetAvatarStyle> = listOf(
        PresetAvatarStyle(
            id = "preset:royal_crown",
            label = "Royal Crown",
            monogramBadge = "RC",
            startColorArgb = 0xFF1A2940,
            endColorArgb = 0xFF0E1826,
            accentColorArgb = 0xFFFFD700
        ),
        PresetAvatarStyle(
            id = "preset:emerald_vault",
            label = "Emerald Vault",
            monogramBadge = "EV",
            startColorArgb = 0xFF0E332B,
            endColorArgb = 0xFF091E1A,
            accentColorArgb = 0xFF00E5A3
        ),
        PresetAvatarStyle(
            id = "preset:cyan_strategist",
            label = "Cyan Strategist",
            monogramBadge = "CS",
            startColorArgb = 0xFF0E2C3E,
            endColorArgb = 0xFF081926,
            accentColorArgb = 0xFF22D3EE
        ),
        PresetAvatarStyle(
            id = "preset:gold_sovereign",
            label = "Gold Sovereign",
            monogramBadge = "GS",
            startColorArgb = 0xFF33260F,
            endColorArgb = 0xFF1D1508,
            accentColorArgb = 0xFFF59E0B
        ),
        PresetAvatarStyle(
            id = "preset:obsidian_knight",
            label = "Obsidian Knight",
            monogramBadge = "OK",
            startColorArgb = 0xFF1E2238,
            endColorArgb = 0xFF111322,
            accentColorArgb = 0xFF818CF8
        ),
        PresetAvatarStyle(
            id = "preset:mint_phoenix",
            label = "Mint Phoenix",
            monogramBadge = "MP",
            startColorArgb = 0xFF123430,
            endColorArgb = 0xFF0A1D1B,
            accentColorArgb = 0xFF34D399
        )
    )

    fun isPresetAvatar(value: String?): Boolean =
        !value.isNullOrBlank() && value.trim().startsWith(PRESET_PREFIX)

    fun presetForUid(uid: String?): String {
        val cleanUid = uid?.trim().orEmpty()
        if (cleanUid.isBlank()) return PRESETS.first().id
        val index = (cleanUid.hashCode().absoluteValue) % PRESETS.size
        return PRESETS[index].id
    }

    fun resolvePresetStyle(presetId: String?): PresetAvatarStyle {
        val normalized = presetId?.trim().orEmpty()
        return PRESETS.firstOrNull { it.id == normalized } ?: PRESETS.first()
    }

    fun upgradeGooglePhotoUrl(raw: String?): String? {
        val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return clean
            .replace("=s96-c", "=s256-c")
            .replace("/s96-c/", "/s256-c/")
    }

    fun isRemoteHttpOrPreset(value: String?): Boolean {
        val clean = value?.trim().orEmpty()
        return clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith(PRESET_PREFIX)
    }

    /**
     * Resolves a shareable non-blank photoUrl suitable for writing to Firebase RTDB
     * (/users/{uid}, /ludoProfiles/{uid}, /ludoRoomMembers/{roomId}/{uid}).
     * Never returns blank "" or device-local file:/// / content:// URIs.
     */
    fun resolveShareableRtdbPhotoUrl(
        localPrefPhoto: String?,
        firebasePhotoUrl: String?,
        existingRtdbPhoto: String?,
        uid: String?
    ): String {
        val candidates = listOf(localPrefPhoto, firebasePhotoUrl, existingRtdbPhoto)
        for (candidate in candidates) {
            val clean = candidate?.trim()?.takeIf { it.isNotBlank() } ?: continue
            if (clean.startsWith("http://", ignoreCase = true) ||
                clean.startsWith("https://", ignoreCase = true)
            ) {
                return upgradeGooglePhotoUrl(clean) ?: clean
            }
            if (clean.startsWith(PRESET_PREFIX)) {
                return clean
            }
        }
        return presetForUid(uid)
    }

    /**
     * Resolves the local UI photoUrl (allowing local file:/// custom gallery photo for self,
     * remote Google/HTTPS URLs, or falling back to a non-blank preset identifier).
     */
    fun resolveLocalPhotoUrl(
        localPrefPhoto: String?,
        rtdbPhotoUrl: String?,
        firebasePhotoUrl: String?,
        uid: String?
    ): String {
        val local = localPrefPhoto?.trim()?.takeIf { it.isNotBlank() }
        if (local != null) {
            return upgradeGooglePhotoUrl(local) ?: local
        }
        val rtdb = rtdbPhotoUrl?.trim()?.takeIf { it.isNotBlank() }
        if (rtdb != null) {
            return upgradeGooglePhotoUrl(rtdb) ?: rtdb
        }
        val fb = firebasePhotoUrl?.trim()?.takeIf { it.isNotBlank() }
        if (fb != null) {
            return upgradeGooglePhotoUrl(fb) ?: fb
        }
        return presetForUid(uid)
    }
}
