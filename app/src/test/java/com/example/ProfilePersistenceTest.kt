package com.example

import com.example.data.local.ProfileSyncMerger
import com.example.data.model.PlayerProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilePersistenceTest {

    @Test
    fun mergeReturnsNullWhenBothLocalAndRemoteMissing() {
        val merged = ProfileSyncMerger.merge(
            local = null,
            remote = null,
            hasPendingLocalChanges = false,
            fallbackUid = "uid_123"
        )
        assertNull(merged)
    }

    @Test
    fun mergePreservesLocalProfileWhileCloudConnects() {
        val local = PlayerProfile(
            userId = "uid_123",
            callsign = "BermudaKing",
            equippedSkinId = "phantom",
            unlockedSkins = listOf("blaze", "frost", "phantom"),
            equippedWeaponId = "awm",
            bpCoins = 3250L,
            rankPoints = 1890L,
            matchesPlayed = 9L,
            wins = 4L,
            totalKills = 42L
        )
        val merged = ProfileSyncMerger.merge(
            local = local,
            remote = null,
            hasPendingLocalChanges = true,
            fallbackUid = "uid_123"
        )
        assertNotNull(merged)
        assertEquals("BermudaKing", merged?.callsign)
        assertEquals("phantom", merged?.equippedSkinId)
        assertEquals("awm", merged?.equippedWeaponId)
        assertEquals(3250L, merged?.bpCoins)
        assertEquals(1890L, merged?.rankPoints)
        assertEquals(9L, merged?.matchesPlayed)
        assertEquals(4L, merged?.wins)
        assertEquals(42L, merged?.totalKills)
    }

    @Test
    fun mergeReconcilesPendingOfflineMatchesWithCloud() {
        val remote = PlayerProfile(
            userId = "uid_123",
            callsign = "Striker",
            equippedSkinId = "blaze",
            unlockedSkins = listOf("blaze", "frost"),
            equippedWeaponId = "ak47",
            bpCoins = 1500L,
            rankPoints = 1000L,
            matchesPlayed = 2L,
            wins = 1L,
            totalKills = 8L
        )
        val local = PlayerProfile(
            userId = "uid_123",
            callsign = "BooyahPro",
            equippedSkinId = "viper",
            unlockedSkins = listOf("blaze", "frost", "viper"),
            equippedWeaponId = "mp5",
            bpCoins = 2100L,
            rankPoints = 1140L,
            matchesPlayed = 4L,
            wins = 2L,
            totalKills = 19L
        )
        val merged = ProfileSyncMerger.merge(
            local = local,
            remote = remote,
            hasPendingLocalChanges = true,
            fallbackUid = "uid_123"
        )!!
        assertEquals("BooyahPro", merged.callsign)
        assertEquals("viper", merged.equippedSkinId)
        assertEquals("mp5", merged.equippedWeaponId)
        assertTrue(merged.unlockedSkins.containsAll(listOf("blaze", "frost", "viper")))
        assertEquals(4L, merged.matchesPlayed)
        assertEquals(2L, merged.wins)
        assertEquals(19L, merged.totalKills)
        assertEquals(2100L, merged.bpCoins)
        assertEquals(1140L, merged.rankPoints)
    }

    @Test
    fun sanitizeEnforcesRuleBoundsAndDefaultSkins() {
        val raw = PlayerProfile(
            userId = "",
            callsign = "A",
            equippedSkinId = "invalid_skin",
            unlockedSkins = emptyList(),
            equippedWeaponId = "invalid_weapon",
            bpCoins = -50L,
            rankPoints = 2_000_000L,
            matchesPlayed = 3L,
            wins = 10L
        )
        val clean = ProfileSyncMerger.sanitizeProfile(raw, fallbackUid = "uid_999")
        assertEquals("uid_999", clean.userId)
        assertEquals("Striker", clean.callsign)
        assertEquals("blaze", clean.equippedSkinId)
        assertTrue(clean.unlockedSkins.containsAll(listOf("blaze", "frost")))
        assertEquals("ak47", clean.equippedWeaponId)
        assertEquals(0L, clean.bpCoins)
        assertEquals(1_000_000L, clean.rankPoints)
        assertEquals(3L, clean.wins)
    }
}
