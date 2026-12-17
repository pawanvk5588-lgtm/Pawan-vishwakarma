package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.MatchComm
import com.example.data.model.MatchPlayerState
import com.example.data.model.MatchRoom
import com.example.data.model.PlayerProfile
import com.example.data.model.SecurityEvent
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

fun configureFirestorePersistence(db: FirebaseFirestore) {
    try {
        val settings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(
                PersistentCacheSettings.newBuilder()
                    .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                    .build()
            )
            .build()
        db.firestoreSettings = settings
    } catch (_: IllegalStateException) {
        // Firestore instance was already started; existing settings remain active.
    }
}

class ApexRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    init {
        configureFirestorePersistence(db)
    }

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeProfile(userId: String): Flow<PlayerProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile observation" }
        val docRef = db.collection("players").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            PlayerProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfileInitialized(
        userId: String,
        rawDisplayName: String?,
        localSeed: PlayerProfile? = null
    ): Result<Unit> {
        val docPath = "players/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = db.collection("players").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val defaultCallsign = (rawDisplayName?.trim()?.take(18) ?: "Striker")
                    .ifBlank { "Striker" }
                    .let { if (it.length < 2) "Striker01" else it }
                val safeCallsign = localSeed?.callsign?.trim()?.take(24)
                    ?.takeIf { it.length in 2..24 } ?: defaultCallsign
                val unlocked = (localSeed?.unlockedSkins ?: listOf("blaze", "frost"))
                    .ifEmpty { listOf("blaze", "frost") }
                    .distinct()
                    .take(10)
                val equippedSkin = localSeed?.equippedSkinId?.takeIf { it in unlocked } ?: "blaze"
                val equippedWeapon = localSeed?.equippedWeaponId?.ifBlank { "ak47" } ?: "ak47"
                val matches = (localSeed?.matchesPlayed ?: 0L).coerceIn(0L, 1_000_000L)
                val wins = (localSeed?.wins ?: 0L).coerceIn(0L, matches)

                val payload = mapOf(
                    "userId" to uid,
                    "callsign" to safeCallsign,
                    "equippedSkinId" to equippedSkin,
                    "unlockedSkins" to unlocked,
                    "equippedWeaponId" to equippedWeapon,
                    "bpCoins" to (localSeed?.bpCoins ?: 1500L).coerceIn(0L, 10_000_000L),
                    "rankPoints" to (localSeed?.rankPoints ?: 1000L).coerceIn(0L, 1_000_000L),
                    "matchesPlayed" to matches,
                    "wins" to wins,
                    "totalKills" to (localSeed?.totalKills ?: 0L).coerceIn(0L, 5_000_000L),
                    "trustScore" to (localSeed?.trustScore ?: 100L).coerceIn(0L, 100L),
                    "antiCheatStatus" to (localSeed?.antiCheatStatus ?: "VERIFIED"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncMergedProfileToCloud(profile: PlayerProfile): Result<Unit> {
        val docPath = "players/${profile.userId}"
        return try {
            val uid = requireUserId()
            check(uid == profile.userId) { "Signed-in user mismatch" }
            val matches = profile.matchesPlayed.coerceIn(0L, 1_000_000L)
            val wins = profile.wins.coerceIn(0L, matches)
            val unlocked = profile.unlockedSkins.ifEmpty { listOf("blaze", "frost") }.distinct().take(10)
            db.collection("players").document(uid).update(
                mapOf(
                    "callsign" to profile.callsign.trim().take(24).let { if (it.length < 2) "Striker" else it },
                    "equippedSkinId" to profile.equippedSkinId,
                    "unlockedSkins" to unlocked,
                    "equippedWeaponId" to profile.equippedWeaponId,
                    "bpCoins" to profile.bpCoins.coerceIn(0L, 10_000_000L),
                    "rankPoints" to profile.rankPoints.coerceIn(0L, 1_000_000L),
                    "matchesPlayed" to matches,
                    "wins" to wins,
                    "totalKills" to profile.totalKills.coerceIn(0L, 5_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCallsign(userId: String, callsign: String): Result<Unit> {
        val docPath = "players/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val clean = callsign.trim().take(24)
            require(clean.length in 2..24) { "Callsign must be 2 to 24 characters" }
            db.collection("players").document(uid).update(
                mapOf(
                    "callsign" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun equipSkin(userId: String, skinId: String): Result<Unit> {
        val docPath = "players/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("players").document(uid).update(
                mapOf(
                    "equippedSkinId" to skinId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unlockAndEquipSkin(
        userId: String,
        skinId: String,
        currentUnlocked: List<String>,
        currentBp: Long,
        costBp: Long
    ): Result<Unit> {
        val docPath = "players/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(currentBp >= costBp) { "Insufficient BP Coins" }
            val updatedSkins = (currentUnlocked + skinId).distinct().take(10)
            db.collection("players").document(uid).update(
                mapOf(
                    "unlockedSkins" to updatedSkins,
                    "equippedSkinId" to skinId,
                    "bpCoins" to (currentBp - costBp).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun equipWeapon(userId: String, weaponId: String): Result<Unit> {
        val docPath = "players/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("players").document(uid).update(
                mapOf(
                    "equippedWeaponId" to weaponId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordMatchResult(
        userId: String,
        kills: Int,
        won: Boolean,
        bpEarned: Long,
        rpDelta: Long,
        fallbackBaseline: PlayerProfile? = null
    ): Result<Unit> {
        val docPath = "players/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("players").document(uid)
            try {
                db.runTransaction { tx ->
                    val snap = tx.get(docRef)
                    val matches = (snap.getLong("matchesPlayed") ?: 0L) + 1L
                    val wins = (snap.getLong("wins") ?: 0L) + if (won) 1L else 0L
                    val totalKills = (snap.getLong("totalKills") ?: 0L) + kills.toLong().coerceAtLeast(0L)
                    val bp = ((snap.getLong("bpCoins") ?: 0L) + bpEarned).coerceIn(0L, 10_000_000L)
                    val rp = ((snap.getLong("rankPoints") ?: 1000L) + rpDelta).coerceIn(0L, 1_000_000L)
                    tx.update(
                        docRef,
                        mapOf(
                            "matchesPlayed" to matches,
                            "wins" to wins.coerceAtMost(matches),
                            "totalKills" to totalKills,
                            "bpCoins" to bp,
                            "rankPoints" to rp,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()
            } catch (txError: Exception) {
                if (txError is CancellationException) throw txError
                val base = fallbackBaseline ?: throw txError
                val matches = (base.matchesPlayed + 1L).coerceIn(1L, 1_000_000L)
                val wins = (base.wins + if (won) 1L else 0L).coerceIn(0L, matches)
                val totalKills = (base.totalKills + kills.toLong().coerceAtLeast(0L)).coerceIn(0L, 5_000_000L)
                val bp = (base.bpCoins + bpEarned).coerceIn(0L, 10_000_000L)
                val rp = (base.rankPoints + rpDelta).coerceIn(0L, 1_000_000L)
                // Offline-queued update: Firestore persists this write locally and syncs once online.
                docRef.update(
                    mapOf(
                        "matchesPlayed" to matches,
                        "wins" to wins,
                        "totalKills" to totalKills,
                        "bpCoins" to bp,
                        "rankPoints" to rp,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeSecurityEvents(userId: String): Flow<List<SecurityEvent>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "players/$uid/security_events"
        emitAll(
            db.collection("players").document(uid).collection("security_events")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SecurityEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: com.google.firebase.Timestamp(0, 0) }
                        .take(25)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun logSecurityEvent(
        userId: String,
        eventType: String,
        severity: String,
        details: String,
        trustScore: Long,
        trustDelta: Long
    ): Result<Unit> {
        val eventId = "evt_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "players/$userId/security_events/$eventId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeDetails = details.take(240).ifBlank { "Routine check completed" }
            val safeDelta = trustDelta.coerceIn(-50L, 20L)
            val status = when {
                trustScore >= 85L -> "VERIFIED"
                trustScore >= 55L -> "CAUTION"
                else -> "FLAGGED"
            }
            val batch = db.batch()
            val eventRef = db.collection("players").document(uid)
                .collection("security_events").document(eventId)
            batch.set(
                eventRef,
                mapOf(
                    "userId" to uid,
                    "eventType" to eventType,
                    "severity" to severity,
                    "details" to safeDetails,
                    "trustDelta" to safeDelta,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val playerRef = db.collection("players").document(uid)
            batch.update(
                playerRef,
                mapOf(
                    "trustScore" to trustScore.coerceIn(0L, 100L),
                    "antiCheatStatus" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeOpenMatches(): Flow<List<MatchRoom>> = flow {
        val uid = requireUserId()
        val path = "matches"
        emitAll(
            db.collection("matches")
                .whereEqualTo("status", "waiting")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MatchRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: com.google.firebase.Timestamp(0, 0) }
                        .take(20)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMatchPlayers(matchId: String): Flow<List<MatchPlayerState>> = flow {
        val uid = requireUserId()
        val path = "matches/$matchId/players"
        emitAll(
            db.collection("matches").document(matchId).collection("players")
                .whereEqualTo("matchId", matchId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MatchPlayerState::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMatchComms(matchId: String): Flow<List<MatchComm>> = flow {
        val uid = requireUserId()
        val path = "matches/$matchId/comms"
        emitAll(
            db.collection("matches").document(matchId).collection("comms")
                .whereEqualTo("matchId", matchId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MatchComm::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: com.google.firebase.Timestamp(0, 0) }
                        .take(15)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createMatch(
        hostId: String,
        callsign: String,
        skinId: String,
        weaponId: String,
        mode: String,
        mapName: String
    ): Result<MatchRoom> {
        val matchId = "match_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "matches/$matchId"
        return try {
            val uid = requireUserId()
            check(uid == hostId)
            val roomCode = "APX${(100..999).random()}"
            val maxPlayers = when (mode) {
                "CLASH_4V4" -> 8L
                "SOLO_BR" -> 16L
                else -> 16L
            }
            val matchRef = db.collection("matches").document(matchId)
            val playerRef = matchRef.collection("players").document(uid)
            val batch = db.batch()
            batch.set(
                matchRef,
                mapOf(
                    "hostId" to uid,
                    "roomCode" to roomCode,
                    "mode" to mode,
                    "mapName" to mapName,
                    "status" to "waiting",
                    "maxPlayers" to maxPlayers,
                    "playerCount" to 1L,
                    "memberUids" to listOf(uid),
                    "zoneRadius" to 140.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                playerRef,
                mapOf(
                    "matchId" to matchId,
                    "userId" to uid,
                    "callsign" to callsign.take(24).ifBlank { "Striker" },
                    "skinId" to skinId,
                    "weaponId" to weaponId,
                    "x" to 0.0,
                    "y" to 92.0,
                    "z" to 0.0,
                    "yaw" to 0.0,
                    "hp" to 100L,
                    "armor" to 0L,
                    "kills" to 0L,
                    "alive" to true,
                    "voiceActive" to false,
                    "voiceMuted" to false,
                    "seq" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(
                MatchRoom(
                    id = matchId,
                    hostId = uid,
                    roomCode = roomCode,
                    mode = mode,
                    mapName = mapName,
                    status = "waiting",
                    maxPlayers = maxPlayers,
                    playerCount = 1L,
                    memberUids = listOf(uid),
                    zoneRadius = 140.0
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinMatch(
        matchRoom: MatchRoom,
        userId: String,
        callsign: String,
        skinId: String,
        weaponId: String
    ): Result<MatchRoom> {
        val matchId = matchRoom.id
        val path = "matches/$matchId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val matchRef = db.collection("matches").document(matchId)
            val playerRef = matchRef.collection("players").document(uid)
            val updatedMembers = (matchRoom.memberUids + uid).distinct()
            val batch = db.batch()
            batch.update(
                matchRef,
                mapOf(
                    "memberUids" to updatedMembers,
                    "playerCount" to updatedMembers.size.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                playerRef,
                mapOf(
                    "matchId" to matchId,
                    "userId" to uid,
                    "callsign" to callsign.take(24).ifBlank { "Striker" },
                    "skinId" to skinId,
                    "weaponId" to weaponId,
                    "x" to 6.0,
                    "y" to 92.0,
                    "z" to -6.0,
                    "yaw" to 0.0,
                    "hp" to 100L,
                    "armor" to 0L,
                    "kills" to 0L,
                    "alive" to true,
                    "voiceActive" to false,
                    "voiceMuted" to false,
                    "seq" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(
                matchRoom.copy(
                    memberUids = updatedMembers,
                    playerCount = updatedMembers.size.toLong()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMatchState(
        matchId: String,
        status: String,
        zoneRadius: Double,
        winnerId: String? = null
    ): Result<Unit> {
        val path = "matches/$matchId"
        return try {
            requireUserId()
            val payload = mutableMapOf<String, Any>(
                "status" to status,
                "zoneRadius" to zoneRadius.coerceIn(0.0, 350.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (winnerId != null) {
                payload["winnerId"] = winnerId
            }
            db.collection("matches").document(matchId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun finishMatch(matchId: String, winnerId: String): Result<Unit> {
        val path = "matches/$matchId"
        return try {
            requireUserId()
            db.collection("matches").document(matchId).update(
                mapOf(
                    "status" to "finished",
                    "winnerId" to winnerId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun publishMatchPlayerState(
        matchId: String,
        userId: String,
        weaponId: String,
        x: Double,
        y: Double,
        z: Double,
        yaw: Double,
        hp: Int,
        armor: Int,
        kills: Int,
        alive: Boolean,
        voiceActive: Boolean,
        voiceMuted: Boolean,
        seq: Long
    ): Result<Unit> {
        val path = "matches/$matchId/players/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("matches").document(matchId)
                .collection("players").document(uid)
                .update(
                    mapOf(
                        "weaponId" to weaponId,
                        "x" to x.coerceIn(-290.0, 290.0),
                        "y" to y.coerceIn(-5.0, 240.0),
                        "z" to z.coerceIn(-290.0, 290.0),
                        "yaw" to ((yaw % 360.0) + 360.0) % 360.0,
                        "hp" to hp.coerceIn(0, 100).toLong(),
                        "armor" to armor.coerceIn(0, 100).toLong(),
                        "kills" to kills.coerceIn(0, 50).toLong(),
                        "alive" to alive,
                        "voiceActive" to voiceActive,
                        "voiceMuted" to voiceMuted,
                        "seq" to seq.coerceAtLeast(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendCommCallout(
        matchId: String,
        userId: String,
        callsign: String,
        calloutType: String,
        message: String
    ): Result<Unit> {
        val commId = "comm_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "matches/$matchId/comms/$commId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("matches").document(matchId)
                .collection("comms").document(commId)
                .set(
                    mapOf(
                        "matchId" to matchId,
                        "userId" to uid,
                        "callsign" to callsign.take(24).ifBlank { "Striker" },
                        "calloutType" to calloutType,
                        "message" to message.take(140),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
