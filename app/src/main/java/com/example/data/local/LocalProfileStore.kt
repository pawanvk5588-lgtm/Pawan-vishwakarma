package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.PlayerProfile
import com.example.data.model.SkinCatalog
import com.example.data.model.WeaponCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.profileDataStore by preferencesDataStore(name = "apex_drop_profiles")

/**
 * Pure-Kotlin profile merger that reconciles local DataStore snapshots and
 * Firestore cloud snapshots while enforcing schema & security-rule invariants.
 */
object ProfileSyncMerger {

    fun sanitizeProfile(profile: PlayerProfile, fallbackUid: String): PlayerProfile {
        val uid = profile.userId.ifBlank { fallbackUid }
        val validSkinIds = SkinCatalog.all.map { it.id }.toSet()
        val validWeaponIds = WeaponCatalog.all.map { it.id }.toSet()

        val unlocked = (profile.unlockedSkins.filter { it in validSkinIds } + listOf("blaze", "frost"))
            .distinct()
            .take(10)
        val equippedSkin = if (profile.equippedSkinId in validSkinIds && profile.equippedSkinId in unlocked) {
            profile.equippedSkinId
        } else {
            unlocked.firstOrNull() ?: "blaze"
        }
        val equippedWeapon = if (profile.equippedWeaponId in validWeaponIds) {
            profile.equippedWeaponId
        } else {
            "ak47"
        }
        val matches = profile.matchesPlayed.coerceIn(0L, 1_000_000L)
        val wins = profile.wins.coerceIn(0L, matches)
        val callsign = profile.callsign.trim().take(24).let {
            if (it.length < 2) "Striker" else it
        }

        return profile.copy(
            id = uid,
            userId = uid,
            callsign = callsign,
            equippedSkinId = equippedSkin,
            unlockedSkins = unlocked,
            equippedWeaponId = equippedWeapon,
            bpCoins = profile.bpCoins.coerceIn(0L, 10_000_000L),
            rankPoints = profile.rankPoints.coerceIn(0L, 1_000_000L),
            matchesPlayed = matches,
            wins = wins,
            totalKills = profile.totalKills.coerceIn(0L, 5_000_000L),
            trustScore = profile.trustScore.coerceIn(0L, 100L),
            antiCheatStatus = when (profile.antiCheatStatus) {
                "VERIFIED", "CAUTION", "FLAGGED" -> profile.antiCheatStatus
                else -> "VERIFIED"
            }
        )
    }

    fun merge(
        local: PlayerProfile?,
        remote: PlayerProfile?,
        hasPendingLocalChanges: Boolean,
        fallbackUid: String
    ): PlayerProfile? {
        if (remote == null && local == null) return null
        if (remote == null) return local?.let { sanitizeProfile(it, fallbackUid) }
        if (local == null) return sanitizeProfile(remote, fallbackUid)

        val cleanRemote = sanitizeProfile(remote, fallbackUid)
        val cleanLocal = sanitizeProfile(local, fallbackUid)

        // If local recorded offline match progress or unlocks that haven't reached cloud yet,
        // keep the higher progression counters and union of unlocked skins.
        return if (hasPendingLocalChanges || cleanLocal.matchesPlayed > cleanRemote.matchesPlayed) {
            val mergedMatches = maxOf(cleanRemote.matchesPlayed, cleanLocal.matchesPlayed)
            val mergedWins = maxOf(cleanRemote.wins, cleanLocal.wins).coerceAtMost(mergedMatches)
            val mergedKills = maxOf(cleanRemote.totalKills, cleanLocal.totalKills)
            val mergedUnlocked = (cleanRemote.unlockedSkins + cleanLocal.unlockedSkins).distinct().take(10)
            val mergedSkin = if (cleanLocal.equippedSkinId in mergedUnlocked) {
                cleanLocal.equippedSkinId
            } else {
                cleanRemote.equippedSkinId
            }
            sanitizeProfile(
                cleanRemote.copy(
                    callsign = if (hasPendingLocalChanges) cleanLocal.callsign else cleanRemote.callsign,
                    equippedSkinId = mergedSkin,
                    unlockedSkins = mergedUnlocked,
                    equippedWeaponId = if (hasPendingLocalChanges) cleanLocal.equippedWeaponId else cleanRemote.equippedWeaponId,
                    bpCoins = if (hasPendingLocalChanges) maxOf(cleanRemote.bpCoins, cleanLocal.bpCoins) else cleanRemote.bpCoins,
                    rankPoints = if (hasPendingLocalChanges) maxOf(cleanRemote.rankPoints, cleanLocal.rankPoints) else cleanRemote.rankPoints,
                    matchesPlayed = mergedMatches,
                    wins = mergedWins,
                    totalKills = mergedKills
                ),
                fallbackUid
            )
        } else {
            cleanRemote
        }
    }
}

/**
 * Local DataStore cache for player profiles scoped per Google UID.
 * Guarantees instant load on relaunch, zero progress reset when offline,
 * and automatic reconciliation with Firestore.
 */
class LocalProfileStore(private val context: Context) {

    private object GlobalKeys {
        val LAST_UID = stringPreferencesKey("last_signed_in_uid")
        val LAST_EMAIL = stringPreferencesKey("last_signed_in_email")
    }

    private fun keyCallsign(uid: String) = stringPreferencesKey("p_${uid}_callsign")
    private fun keySkin(uid: String) = stringPreferencesKey("p_${uid}_skin")
    private fun keyUnlockedSkins(uid: String) = stringSetPreferencesKey("p_${uid}_unlocked_skins")
    private fun keyWeapon(uid: String) = stringPreferencesKey("p_${uid}_weapon")
    private fun keyBp(uid: String) = longPreferencesKey("p_${uid}_bp")
    private fun keyRp(uid: String) = longPreferencesKey("p_${uid}_rp")
    private fun keyMatches(uid: String) = longPreferencesKey("p_${uid}_matches")
    private fun keyWins(uid: String) = longPreferencesKey("p_${uid}_wins")
    private fun keyKills(uid: String) = longPreferencesKey("p_${uid}_kills")
    private fun keyTrust(uid: String) = longPreferencesKey("p_${uid}_trust")
    private fun keyAntiCheat(uid: String) = stringPreferencesKey("p_${uid}_anticheat")
    private fun keyPendingSync(uid: String) = booleanPreferencesKey("p_${uid}_pending_sync")
    private fun keyHasSnapshot(uid: String) = booleanPreferencesKey("p_${uid}_has_snapshot")
    private fun keyOnboardingCompleted(uid: String) = booleanPreferencesKey("p_${uid}_onboarding_done")
    private fun keyExperienceTier(uid: String) = stringPreferencesKey("p_${uid}_experience_tier")

    fun observeProfile(uid: String): Flow<Pair<PlayerProfile?, Boolean>> =
        context.profileDataStore.data
            .catch { emit(emptyPreferences()) }
            .map { prefs ->
                val hasSnapshot = prefs[keyHasSnapshot(uid)] ?: false
                if (!hasSnapshot) {
                    null to false
                } else {
                    val profile = ProfileSyncMerger.sanitizeProfile(
                        PlayerProfile(
                            id = uid,
                            userId = uid,
                            callsign = prefs[keyCallsign(uid)] ?: "Striker",
                            equippedSkinId = prefs[keySkin(uid)] ?: "blaze",
                            unlockedSkins = prefs[keyUnlockedSkins(uid)]?.toList()
                                ?: listOf("blaze", "frost"),
                            equippedWeaponId = prefs[keyWeapon(uid)] ?: "ak47",
                            bpCoins = prefs[keyBp(uid)] ?: 1500L,
                            rankPoints = prefs[keyRp(uid)] ?: 1000L,
                            matchesPlayed = prefs[keyMatches(uid)] ?: 0L,
                            wins = prefs[keyWins(uid)] ?: 0L,
                            totalKills = prefs[keyKills(uid)] ?: 0L,
                            trustScore = prefs[keyTrust(uid)] ?: 100L,
                            antiCheatStatus = prefs[keyAntiCheat(uid)] ?: "VERIFIED"
                        ),
                        fallbackUid = uid
                    )
                    val pendingSync = prefs[keyPendingSync(uid)] ?: false
                    profile to pendingSync
                }
            }

    suspend fun getCachedProfile(uid: String): PlayerProfile? =
        observeProfile(uid).first().first

    suspend fun hasPendingSync(uid: String): Boolean =
        observeProfile(uid).first().second

    suspend fun saveLastAccountMeta(uid: String, email: String?) {
        context.profileDataStore.edit { prefs ->
            prefs[GlobalKeys.LAST_UID] = uid
            if (!email.isNullOrBlank()) {
                prefs[GlobalKeys.LAST_EMAIL] = email
            }
        }
    }

    suspend fun getLastEmail(): String? =
        context.profileDataStore.data
            .catch { emit(emptyPreferences()) }
            .map { it[GlobalKeys.LAST_EMAIL] }
            .first()

    suspend fun saveProfile(
        profile: PlayerProfile,
        markPendingSync: Boolean = false
    ) {
        val uid = profile.userId
        if (uid.isBlank()) return
        val clean = ProfileSyncMerger.sanitizeProfile(profile, uid)
        context.profileDataStore.edit { prefs ->
            prefs[keyHasSnapshot(uid)] = true
            prefs[keyCallsign(uid)] = clean.callsign
            prefs[keySkin(uid)] = clean.equippedSkinId
            prefs[keyUnlockedSkins(uid)] = clean.unlockedSkins.toSet()
            prefs[keyWeapon(uid)] = clean.equippedWeaponId
            prefs[keyBp(uid)] = clean.bpCoins
            prefs[keyRp(uid)] = clean.rankPoints
            prefs[keyMatches(uid)] = clean.matchesPlayed
            prefs[keyWins(uid)] = clean.wins
            prefs[keyKills(uid)] = clean.totalKills
            prefs[keyTrust(uid)] = clean.trustScore
            prefs[keyAntiCheat(uid)] = clean.antiCheatStatus
            prefs[keyPendingSync(uid)] = markPendingSync
            prefs[GlobalKeys.LAST_UID] = uid
        }
    }

    suspend fun clearPendingSync(uid: String) {
        context.profileDataStore.edit { prefs ->
            prefs[keyPendingSync(uid)] = false
        }
    }

    fun observeOnboardingCompleted(uid: String): Flow<Boolean> =
        context.profileDataStore.data
            .catch { emit(emptyPreferences()) }
            .map { prefs -> prefs[keyOnboardingCompleted(uid)] ?: false }

    suspend fun markOnboardingCompleted(uid: String, experienceTier: String) {
        if (uid.isBlank()) return
        context.profileDataStore.edit { prefs ->
            prefs[keyOnboardingCompleted(uid)] = true
            prefs[keyExperienceTier(uid)] = experienceTier
        }
    }
}
