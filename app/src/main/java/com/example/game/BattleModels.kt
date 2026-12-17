package com.example.game

import com.example.data.model.CharacterSkin
import com.example.data.model.WeaponCatalog
import com.example.data.model.WeaponSpec

enum class GamePhase {
    SKY_DROP,
    COMBAT,
    VICTORY,
    ELIMINATED
}

data class MapBuilding(
    val id: String,
    val x: Float,
    val z: Float,
    val width: Float,
    val depth: Float,
    val height: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val roofR: Float,
    val roofG: Float,
    val roofB: Float,
    val isTree: Boolean = false
)

data class ZonePoi(
    val name: String,
    val x: Float,
    val z: Float
)

enum class LootType {
    MEDKIT,
    ARMOR_VEST,
    AMMO_PACK,
    WEAPON_CRATE,
    GLOO_WALL,
    MUSHROOM,
    FRAG_GRENADE,
    AIRDROP_CHEST
}

data class LootItem(
    val id: Int,
    val type: LootType,
    val weaponId: String = "ak47",
    var x: Float,
    var y: Float,
    var z: Float,
    var collected: Boolean = false,
    var isFallingAirdrop: Boolean = false
)

data class GlooWallBarrier(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val yawDeg: Float,
    var hp: Int = 350,
    val maxHp: Int = 350
)

data class FragGrenade(
    val id: Int,
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var fuseSeconds: Float = 2.0f,
    val ownerIsPlayer: Boolean = true
)

data class ExplosionEffect(
    val x: Float,
    val y: Float,
    val z: Float,
    var radius: Float = 0.6f,
    var lifeSeconds: Float = 0.45f
)

data class DamagePopup(
    val id: Long,
    val amount: Int,
    val isHeadshot: Boolean,
    val ageSeconds: Float = 0f
)

data class BotOpponent(
    val id: String,
    val callsign: String,
    val skin: CharacterSkin,
    var x: Float,
    var y: Float,
    var z: Float,
    var yaw: Float,
    var hp: Int = 140,
    var armor: Int = 35,
    var alive: Boolean = true,
    var walkPhase: Float = 0f,
    var weapon: WeaponSpec = WeaponCatalog.all.first(),
    var nextFireAtMs: Long = 0L,
    var patrolTargetX: Float = 0f,
    var patrolTargetZ: Float = 0f
)

data class RemotePlayerEntity(
    val userId: String,
    val callsign: String,
    val skin: CharacterSkin,
    val weaponId: String,
    var x: Float,
    var y: Float,
    var z: Float,
    var targetX: Float,
    var targetY: Float,
    var targetZ: Float,
    var yaw: Float,
    var hp: Int,
    var armor: Int,
    var alive: Boolean,
    var voiceActive: Boolean,
    var walkPhase: Float = 0f
)

data class BulletTracer(
    val startX: Float,
    val startY: Float,
    val startZ: Float,
    val endX: Float,
    val endY: Float,
    val endZ: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    var lifeSeconds: Float = 0.14f
)

data class KillFeedEntry(
    val id: Long,
    val killer: String,
    val weapon: String,
    val victim: String,
    val isPlayerInvolved: Boolean
)

data class MinimapBlip(
    val x: Float,
    val z: Float,
    val isTeammateOrHuman: Boolean,
    val isLoot: Boolean = false,
    val isAirdrop: Boolean = false
)

data class BattleHudState(
    val phase: GamePhase = GamePhase.SKY_DROP,
    val hp: Int = 200,
    val maxHp: Int = 200,
    val ep: Int = 50,
    val maxEp: Int = 200,
    val armor: Int = 40,
    val armorLevel: Int = 1,
    val medkits: Int = 2,
    val glooWalls: Int = 2,
    val fragGrenades: Int = 1,
    val primaryWeapon: WeaponSpec = WeaponCatalog.all[0],
    val secondaryWeapon: WeaponSpec = WeaponCatalog.all[1],
    val activeSlot: Int = 0,
    val ammoInMag: Int = 30,
    val reserveAmmo: Int = 120,
    val isReloading: Boolean = false,
    val isAds: Boolean = false,
    val isCrouching: Boolean = false,
    val isParachuteOpen: Boolean = false,
    val ejectedFromPlane: Boolean = false,
    val isDashing: Boolean = false,
    val dashCooldownProgress: Float = 1f,
    val isCrosshairOnTarget: Boolean = false,
    val mapName: String = "Bermuda Ridge",
    val currentPoi: String = "Bermuda Sky",
    val altitudeMeters: Int = 82,
    val playerX: Float = 0f,
    val playerZ: Float = 0f,
    val playerYaw: Float = 0f,
    val zoneRadius: Float = 140f,
    val outsideZone: Boolean = false,
    val kills: Int = 0,
    val damageDealt: Int = 0,
    val aliveCount: Int = 30,
    val totalCount: Int = 30,
    val placement: Int = 1,
    val elapsedSeconds: Int = 0,
    val hitMarkerAlpha: Float = 0f,
    val tookDamageAlpha: Float = 0f,
    val nearbyLootHint: String? = null,
    val statusBanner: String? = "EJECT FROM DROPSHIP OR GLIDE TO ZONE",
    val streakBanner: String? = null,
    val damagePopups: List<DamagePopup> = emptyList(),
    val killFeed: List<KillFeedEntry> = emptyList(),
    val minimapBlips: List<MinimapBlip> = emptyList(),
    val pois: List<ZonePoi> = emptyList(),
    val antiCheatBlockedCount: Int = 0,
    val fps: Int = 60
)
