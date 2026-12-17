package com.example.data.model

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "Striker",
    val equippedSkinId: String = "blaze",
    val unlockedSkins: List<String> = listOf("blaze", "frost"),
    val equippedWeaponId: String = "ak47",
    val bpCoins: Long = 1500L,
    val rankPoints: Long = 1000L,
    val matchesPlayed: Long = 0L,
    val wins: Long = 0L,
    val totalKills: Long = 0L,
    val trustScore: Long = 100L,
    val antiCheatStatus: String = "VERIFIED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecurityEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val eventType: String = "INTEGRITY_SCAN",
    val severity: String = "CLEAR",
    val details: String = "",
    val trustDelta: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchRoom(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val roomCode: String = "",
    val mode: String = "SQUAD_BR",
    val mapName: String = "Bermuda Ridge",
    val status: String = "waiting",
    val maxPlayers: Long = 16L,
    val playerCount: Long = 1L,
    val memberUids: List<String> = emptyList(),
    val zoneRadius: Double = 140.0,
    val winnerId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchPlayerState(
    @DocumentId val id: String = "",
    val matchId: String = "",
    val userId: String = "",
    val callsign: String = "Striker",
    val skinId: String = "blaze",
    val weaponId: String = "ak47",
    val x: Double = 0.0,
    val y: Double = 0.0,
    val z: Double = 0.0,
    val yaw: Double = 0.0,
    val hp: Long = 100L,
    val armor: Long = 0L,
    val kills: Long = 0L,
    val alive: Boolean = true,
    val voiceActive: Boolean = false,
    val voiceMuted: Boolean = false,
    val seq: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchComm(
    @DocumentId val id: String = "",
    val matchId: String = "",
    val userId: String = "",
    val callsign: String = "",
    val calloutType: String = "PING",
    val message: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class CharacterSkin(
    val id: String,
    val name: String,
    val title: String,
    val rarity: String,
    val perkDescription: String,
    val unlockCostBp: Long,
    @DrawableRes val portraitRes: Int,
    val primaryColorHex: Long,
    val accentColorHex: Long,
    val visorRgb: FloatArray,
    val armorRgb: FloatArray,
    val trimRgb: FloatArray,
    val skinToneRgb: FloatArray = floatArrayOf(0.84f, 0.66f, 0.53f),
    val hairRgb: FloatArray = floatArrayOf(0.12f, 0.09f, 0.08f),
    val hairStyle: Int = 0
) {
    override fun equals(other: Any?): Boolean = other is CharacterSkin && id == other.id
    override fun hashCode(): Int = id.hashCode()
}

data class WeaponSpec(
    val id: String,
    val name: String,
    val category: String,
    val damage: Int,
    val fireIntervalMs: Long,
    val magSize: Int,
    val rangeMeters: Float,
    val spread: Float,
    val zoomFov: Float,
    val muzzleColorRgb: FloatArray
) {
    override fun equals(other: Any?): Boolean = other is WeaponSpec && id == other.id
    override fun hashCode(): Int = id.hashCode()
}

object SkinCatalog {
    val all: List<CharacterSkin> = listOf(
        CharacterSkin(
            id = "blaze",
            name = "Blaze Striker",
            title = "Vanguard Assault",
            rarity = "EPIC",
            perkDescription = "Solar core armor with blazing orange tracer visibility.",
            unlockCostBp = 0L,
            portraitRes = R.drawable.img_skin_blaze,
            primaryColorHex = 0xFFFF5722,
            accentColorHex = 0xFFFFB300,
            visorRgb = floatArrayOf(1.0f, 0.36f, 0.12f),
            armorRgb = floatArrayOf(0.14f, 0.16f, 0.21f),
            trimRgb = floatArrayOf(1.0f, 0.38f, 0.14f),
            skinToneRgb = floatArrayOf(0.85f, 0.65f, 0.50f),
            hairRgb = floatArrayOf(0.14f, 0.09f, 0.07f),
            hairStyle = 0
        ),
        CharacterSkin(
            id = "frost",
            name = "Frost Recon",
            title = "Arctic Ghost",
            rarity = "EPIC",
            perkDescription = "Thermal-masked stealth weave with neon cyan holo-goggles.",
            unlockCostBp = 0L,
            portraitRes = R.drawable.img_skin_frost,
            primaryColorHex = 0xFF00E5FF,
            accentColorHex = 0xFFE0F7FA,
            visorRgb = floatArrayOf(0.0f, 0.90f, 1.0f),
            armorRgb = floatArrayOf(0.24f, 0.34f, 0.44f),
            trimRgb = floatArrayOf(0.0f, 0.85f, 1.0f),
            skinToneRgb = floatArrayOf(0.92f, 0.76f, 0.66f),
            hairRgb = floatArrayOf(0.82f, 0.90f, 0.96f),
            hairStyle = 1
        ),
        CharacterSkin(
            id = "phantom",
            name = "Phantom Gold",
            title = "Apex Mercenary",
            rarity = "LEGENDARY",
            perkDescription = "Carbon-gold exo-rig with emerald holographic tactical mask.",
            unlockCostBp = 800L,
            portraitRes = R.drawable.img_skin_phantom,
            primaryColorHex = 0xFFFFB300,
            accentColorHex = 0xFF00E676,
            visorRgb = floatArrayOf(0.05f, 0.95f, 0.50f),
            armorRgb = floatArrayOf(0.16f, 0.16f, 0.20f),
            trimRgb = floatArrayOf(1.0f, 0.72f, 0.10f),
            skinToneRgb = floatArrayOf(0.58f, 0.40f, 0.30f),
            hairRgb = floatArrayOf(0.08f, 0.08f, 0.10f),
            hairStyle = 2
        ),
        CharacterSkin(
            id = "viper",
            name = "Neon Viper",
            title = "Toxic Flanker",
            rarity = "RARE",
            perkDescription = "High-contrast crimson & venom stealth plating for close quarters.",
            unlockCostBp = 500L,
            portraitRes = R.drawable.img_skin_blaze,
            primaryColorHex = 0xFFFF3B5C,
            accentColorHex = 0xFF00E676,
            visorRgb = floatArrayOf(0.1f, 0.98f, 0.45f),
            armorRgb = floatArrayOf(0.26f, 0.11f, 0.18f),
            trimRgb = floatArrayOf(1.0f, 0.22f, 0.36f),
            skinToneRgb = floatArrayOf(0.88f, 0.70f, 0.58f),
            hairRgb = floatArrayOf(0.62f, 0.10f, 0.22f),
            hairStyle = 1
        ),
        CharacterSkin(
            id = "vanguard",
            name = "Solar Vanguard",
            title = "Drop Commander",
            rarity = "LEGENDARY",
            perkDescription = "Titanium white & solar amber orbital drop plating.",
            unlockCostBp = 1200L,
            portraitRes = R.drawable.img_skin_phantom,
            primaryColorHex = 0xFFFFD54F,
            accentColorHex = 0xFFFF5722,
            visorRgb = floatArrayOf(1.0f, 0.82f, 0.2f),
            armorRgb = floatArrayOf(0.78f, 0.80f, 0.85f),
            trimRgb = floatArrayOf(1.0f, 0.55f, 0.1f),
            skinToneRgb = floatArrayOf(0.76f, 0.56f, 0.43f),
            hairRgb = floatArrayOf(0.24f, 0.16f, 0.10f),
            hairStyle = 0
        )
    )

    fun byId(id: String): CharacterSkin = all.firstOrNull { it.id == id } ?: all.first()
}

object WeaponCatalog {
    val all: List<WeaponSpec> = listOf(
        WeaponSpec(
            id = "ak47",
            name = "AK-47 Storm",
            category = "Assault Rifle",
            damage = 28,
            fireIntervalMs = 135L,
            magSize = 30,
            rangeMeters = 135f,
            spread = 0.018f,
            zoomFov = 42f,
            muzzleColorRgb = floatArrayOf(1.0f, 0.65f, 0.15f)
        ),
        WeaponSpec(
            id = "mp5",
            name = "MP5 Blitz",
            category = "SMG",
            damage = 19,
            fireIntervalMs = 85L,
            magSize = 36,
            rangeMeters = 85f,
            spread = 0.026f,
            zoomFov = 48f,
            muzzleColorRgb = floatArrayOf(0.1f, 0.9f, 1.0f)
        ),
        WeaponSpec(
            id = "awm",
            name = "AWM Dragon",
            category = "Sniper",
            damage = 88,
            fireIntervalMs = 850L,
            magSize = 5,
            rangeMeters = 240f,
            spread = 0.002f,
            zoomFov = 22f,
            muzzleColorRgb = floatArrayOf(1.0f, 0.35f, 0.1f)
        ),
        WeaponSpec(
            id = "m1014",
            name = "M1014 Breacher",
            category = "Shotgun",
            damage = 64,
            fireIntervalMs = 520L,
            magSize = 6,
            rangeMeters = 36f,
            spread = 0.065f,
            zoomFov = 54f,
            muzzleColorRgb = floatArrayOf(1.0f, 0.85f, 0.25f)
        )
    )

    fun byId(id: String): WeaponSpec = all.firstOrNull { it.id == id } ?: all.first()
}
