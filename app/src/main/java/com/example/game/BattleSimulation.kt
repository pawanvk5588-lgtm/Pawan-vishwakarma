package com.example.game

import com.example.audio.CombatAudioEngine
import com.example.data.model.CharacterSkin
import com.example.data.model.MatchPlayerState
import com.example.data.model.SkinCatalog
import com.example.data.model.WeaponCatalog
import com.example.data.model.WeaponSpec
import com.example.security.AntiCheatEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class BattleSimulation(
    val localUserId: String,
    val localCallsign: String,
    val localSkin: CharacterSkin,
    initialWeapon: WeaponSpec,
    private val antiCheatEngine: AntiCheatEngine? = null,
    private val audioEngine: CombatAudioEngine? = null,
    val mapName: String = "Bermuda Ridge"
) {
    companion object {
        const val ISLAND_HALF_SIZE = 145f
        const val INITIAL_ZONE_RADIUS = 140f
        const val MIN_ZONE_RADIUS = 16f
        const val MAX_HP = 200
        const val MAX_EP = 200

        val POIS: List<ZonePoi> = listOf(
            ZonePoi("Clock Tower", 10f, -14f),
            ZonePoi("Peak", 48f, -46f),
            ZonePoi("Factory", -42f, 22f),
            ZonePoi("Bimasakti", 46f, 34f),
            ZonePoi("Pochinok", -18f, -52f),
            ZonePoi("Shipyard", -8f, 68f)
        )

        fun getTerrainHeight(x: Float, z: Float): Float {
            val dist = hypot(x, z)
            if (dist > 142f) return -3.2f
            val shoreBlend = ((142f - dist) / 28f).coerceIn(0f, 1f)
            val hills = sin(x * 0.042f) * cos(z * 0.038f) * 4.2f +
                sin((x + z) * 0.024f) * 3.1f +
                cos(x * 0.085f - z * 0.07f) * 1.1f
            val centralPeak = max(0f, 1f - hypot(x - 10f, z + 14f) / 38f) * 7.5f
            return (-2.8f + shoreBlend * (3.2f + max(-0.4f, hills) + centralPeak))
        }
    }

    val buildings: List<MapBuilding> = buildMapGeometry()
    val lootItems: MutableList<LootItem> = mutableListOf()
    val glooWalls: MutableList<GlooWallBarrier> = mutableListOf()
    val grenades: MutableList<FragGrenade> = mutableListOf()
    val explosions: MutableList<ExplosionEffect> = mutableListOf()
    val bots: MutableList<BotOpponent> = mutableListOf()
    val remotePlayers: MutableMap<String, RemotePlayerEntity> = mutableMapOf()
    val tracers: MutableList<BulletTracer> = mutableListOf()
    private val damagePopups: MutableList<DamagePopup> = mutableListOf()
    private val killFeed: MutableList<KillFeedEntry> = mutableListOf()
    private var killFeedSeq = 0L
    private var popupSeq = 0L
    private var glooSeq = 0
    private var grenadeSeq = 0

    var phase: GamePhase = GamePhase.SKY_DROP
        private set

    // Local Player 3D Transform & Free Fire Vitals (200 HP + 200 EP)
    var playerX = -95f
        private set
    var playerY = 82f
        private set
    var playerZ = -40f
        private set
    var playerVelY = 0f
        private set
    var playerYaw = 55f
        private set
    var playerPitch = -14f
        private set
    var playerWalkPhase = 0f
        private set

    var hp = MAX_HP
        private set
    var ep = 50
        private set
    var armor = 40
        private set
    var armorLevel = 1
        private set
    var medkits = 2
        private set
    var glooWallsCount = 2
        private set
    var fragGrenadesCount = 1
        private set

    private var primaryWeapon: WeaponSpec = initialWeapon
    private var secondaryWeapon: WeaponSpec =
        WeaponCatalog.all.firstOrNull { it.id != initialWeapon.id } ?: WeaponCatalog.all[1]
    private var activeSlot = 0
    private var magAmmo = intArrayOf(primaryWeapon.magSize, secondaryWeapon.magSize)
    private var reserveAmmo = intArrayOf(120, 90)

    var isReloading = false
        private set
    private var reloadEndsAtMs = 0L
    var isAds = false
        private set
    var isCrouching = false
        private set
    var isParachuteOpen = false
        private set
    var ejectedFromPlane = false
        private set
    private var dashEndsAtMs = 0L
    private var dashReadyAtMs = 0L
    var isDashing = false
        private set

    var zoneRadius = INITIAL_ZONE_RADIUS
        private set
    private var nextZoneDamageAtMs = 0L
    private var epRegenAccumSec = 0f
    private var auraRegenAccumSec = 0f
    private var airdropSpawned = false

    var kills = 0
        private set
    var damageDealt = 0
        private set
    var totalParticipants = 30
        private set

    private var matchStartMs = System.currentTimeMillis()
    private var lastShotMs = 0L
    private var lastKillAtMs = 0L
    private var killStreakCount = 0
    private var firstBloodDone = false
    var muzzleFlashTimer = 0f
        private set
    private var hitMarkerAlpha = 0f
    private var tookDamageAlpha = 0f
    private var statusBanner: String? = "TAP EJECT TO DROP OVER BERMUDA"
    private var bannerClearAtMs = System.currentTimeMillis() + 5000L
    private var streakBanner: String? = null
    private var streakClearAtMs = 0L

    @Volatile var inputMoveX = 0f
    @Volatile var inputMoveY = 0f
    @Volatile var inputFiring = false

    init {
        spawnLoot()
        spawnBots()
    }

    fun activeWeapon(): WeaponSpec = if (activeSlot == 0) primaryWeapon else secondaryWeapon

    private fun buildMapGeometry(): List<MapBuilding> {
        val list = mutableListOf<MapBuilding>()
        // Clock Tower
        list += MapBuilding("clocktower", 10f, -14f, 9f, 9f, 18f, 0.42f, 0.44f, 0.50f, 0.90f, 0.35f, 0.16f)
        // Factory
        list += MapBuilding("ref_a", -42f, 22f, 14f, 10f, 7.5f, 0.30f, 0.34f, 0.42f, 0.12f, 0.65f, 0.80f)
        list += MapBuilding("ref_b", -26f, 32f, 8f, 12f, 6.0f, 0.72f, 0.28f, 0.20f, 0.85f, 0.40f, 0.25f)
        // Bimasakti Strip
        list += MapBuilding("bunk_a", 46f, 34f, 12f, 12f, 5.2f, 0.36f, 0.39f, 0.44f, 0.50f, 0.54f, 0.60f)
        list += MapBuilding("bunk_b", 60f, 18f, 7f, 11f, 8.5f, 0.26f, 0.30f, 0.38f, 0.95f, 0.68f, 0.15f)
        // Pochinok & Peak
        list += MapBuilding("hangar", -18f, -52f, 18f, 11f, 7.2f, 0.28f, 0.33f, 0.40f, 0.18f, 0.72f, 0.85f)
        list += MapBuilding("watchtower", 48f, -46f, 6f, 6f, 14f, 0.45f, 0.40f, 0.34f, 0.92f, 0.42f, 0.18f)
        // Tactical Supply Cover Drums
        val crateCoords = listOf(
            -10f to 6f, 22f to 10f, -24f to -14f, 32f to -22f,
            -58f to -18f, 12f to 48f, -8f to 68f, 72f to -8f
        )
        crateCoords.forEachIndexed { idx, (cx, cz) ->
            val orange = idx % 2 == 0
            list += MapBuilding(
                id = "crate_$idx",
                x = cx,
                z = cz,
                width = 4.2f,
                depth = 4.2f,
                height = 2.8f,
                r = if (orange) 0.85f else 0.16f,
                g = if (orange) 0.34f else 0.58f,
                b = if (orange) 0.16f else 0.72f,
                roofR = 0.25f,
                roofG = 0.28f,
                roofB = 0.34f
            )
        }
        // Organic Trees around Island
        val rng = Random(4242)
        for (i in 0 until 28) {
            val angle = (i / 28f) * (2f * PI.toFloat())
            val rad = 32f + rng.nextFloat() * 78f
            val tx = cos(angle) * rad
            val tz = sin(angle) * rad
            list += MapBuilding(
                id = "tree_$i",
                x = tx,
                z = tz,
                width = 2.6f,
                depth = 2.6f,
                height = 7.5f + rng.nextFloat() * 3f,
                r = 0.35f,
                g = 0.24f,
                b = 0.16f,
                roofR = 0.12f,
                roofG = 0.52f,
                roofB = 0.24f,
                isTree = true
            )
        }
        return list
    }

    private fun spawnLoot() {
        val rng = Random(9001)
        val types = listOf(
            LootType.WEAPON_CRATE,
            LootType.MEDKIT,
            LootType.ARMOR_VEST,
            LootType.AMMO_PACK,
            LootType.GLOO_WALL,
            LootType.MUSHROOM,
            LootType.FRAG_GRENADE
        )
        for (i in 0 until 44) {
            val angle = rng.nextFloat() * 2f * PI.toFloat()
            val rad = 8f + rng.nextFloat() * 102f
            val lx = cos(angle) * rad
            val lz = sin(angle) * rad
            val ly = getTerrainHeight(lx, lz) + 0.6f
            val type = types[i % types.size]
            val wId = WeaponCatalog.all[i % WeaponCatalog.all.size].id
            lootItems += LootItem(i, type, wId, lx, ly, lz)
        }
    }

    private fun spawnBots() {
        val names = listOf(
            "Viper-X", "Kobra99", "GhostOps", "NovaBlaze", "RogueZero",
            "Falcon7", "ShadowBot", "TitanRim", "CyberFox", "VoltStrike",
            "ApexWolf", "Storm9", "EchoVex", "BlitzAI", "Specter",
            "Raider47", "MambaFF", "SniperKai", "Raptor9", "BlazeRio",
            "KaelOps", "ZedRush", "AlokBot", "ChronoX", "Skyler77",
            "CobraZ", "WukongAI", "KellyRun", "Hayato9"
        )
        val rng = Random(7777)
        names.forEachIndexed { idx, name ->
            val angle = (idx / names.size.toFloat()) * 2f * PI.toFloat()
            val rad = 24f + rng.nextFloat() * 82f
            val bx = cos(angle) * rad
            val bz = sin(angle) * rad
            val by = getTerrainHeight(bx, bz)
            bots += BotOpponent(
                id = "bot_$idx",
                callsign = name,
                skin = SkinCatalog.all[idx % SkinCatalog.all.size],
                x = bx,
                y = by,
                z = bz,
                yaw = rng.nextFloat() * 360f,
                hp = 140,
                weapon = WeaponCatalog.all[idx % WeaponCatalog.all.size],
                patrolTargetX = bx * 0.5f,
                patrolTargetZ = bz * 0.5f
            )
        }
        totalParticipants = 1 + bots.size
    }

    @Synchronized
    fun syncRemotePlayers(remoteStates: List<MatchPlayerState>) {
        val seenIds = mutableSetOf<String>()
        for (state in remoteStates) {
            if (state.userId == localUserId) continue
            seenIds += state.userId
            val existing = remotePlayers[state.userId]
            if (existing == null) {
                remotePlayers[state.userId] = RemotePlayerEntity(
                    userId = state.userId,
                    callsign = state.callsign,
                    skin = SkinCatalog.byId(state.skinId),
                    weaponId = state.weaponId,
                    x = state.x.toFloat(),
                    y = state.y.toFloat(),
                    z = state.z.toFloat(),
                    targetX = state.x.toFloat(),
                    targetY = state.y.toFloat(),
                    targetZ = state.z.toFloat(),
                    yaw = state.yaw.toFloat(),
                    hp = (state.hp.toInt() * 2).coerceIn(0, MAX_HP),
                    armor = state.armor.toInt(),
                    alive = state.alive,
                    voiceActive = state.voiceActive
                )
            } else {
                existing.targetX = state.x.toFloat()
                existing.targetY = state.y.toFloat()
                existing.targetZ = state.z.toFloat()
                existing.yaw = state.yaw.toFloat()
                existing.hp = (state.hp.toInt() * 2).coerceIn(0, MAX_HP)
                existing.armor = state.armor.toInt()
                existing.alive = state.alive
                existing.voiceActive = state.voiceActive
            }
        }
        remotePlayers.keys.retainAll(seenIds)
        totalParticipants = 1 + bots.size + remotePlayers.size
    }

    @Synchronized
    fun rotateCamera(deltaYaw: Float, deltaPitch: Float) {
        playerYaw = (playerYaw + deltaYaw) % 360f
        if (playerYaw < 0f) playerYaw += 360f
        playerPitch = (playerPitch + deltaPitch).coerceIn(-55f, 45f)
    }

    @Synchronized
    fun jumpOrDeployChute() {
        when (phase) {
            GamePhase.SKY_DROP -> {
                if (!ejectedFromPlane) {
                    ejectedFromPlane = true
                    statusBanner = "FREE FALL! DEPLOY PARACHUTE TO LAND"
                    bannerClearAtMs = System.currentTimeMillis() + 3000L
                } else if (!isParachuteOpen) {
                    isParachuteOpen = true
                    statusBanner = "PARACHUTE DEPLOYED"
                    bannerClearAtMs = System.currentTimeMillis() + 2000L
                }
            }
            GamePhase.COMBAT -> {
                val ground = getTerrainHeight(playerX, playerZ)
                if (playerY <= ground + 0.15f) {
                    playerVelY = 7.4f
                }
            }
            else -> {}
        }
    }

    @Synchronized
    fun toggleAds() {
        if (phase == GamePhase.COMBAT) {
            isAds = !isAds
        }
    }

    @Synchronized
    fun toggleCrouch() {
        if (phase == GamePhase.COMBAT) {
            isCrouching = !isCrouching
        }
    }

    @Synchronized
    fun triggerDash() {
        if (phase != GamePhase.COMBAT) return
        val now = System.currentTimeMillis()
        if (now < dashReadyAtMs) return
        isCrouching = false
        dashEndsAtMs = now + 4000L
        dashReadyAtMs = now + 9000L
        isDashing = true
        statusBanner = "SOLAR AURA: SPEED + HEAL!"
        bannerClearAtMs = now + 1500L
    }

    @Synchronized
    fun deployGlooWall() {
        if (phase != GamePhase.COMBAT || glooWallsCount <= 0) return
        glooWallsCount--
        glooSeq++
        val yawRad = Math.toRadians(playerYaw.toDouble()).toFloat()
        val gx = (playerX + sin(yawRad) * 3.1f).coerceIn(-ISLAND_HALF_SIZE, ISLAND_HALF_SIZE)
        val gz = (playerZ - cos(yawRad) * 3.1f).coerceIn(-ISLAND_HALF_SIZE, ISLAND_HALF_SIZE)
        val gy = getTerrainHeight(gx, gz)
        glooWalls += GlooWallBarrier(
            id = glooSeq,
            x = gx,
            y = gy,
            z = gz,
            yawDeg = playerYaw,
            hp = 350,
            maxHp = 350
        )
        audioEngine?.playGlooDeploy()
        statusBanner = "GLOO WALL DEPLOYED!"
        bannerClearAtMs = System.currentTimeMillis() + 1200L
    }

    @Synchronized
    fun throwFragGrenade() {
        if (phase != GamePhase.COMBAT || fragGrenadesCount <= 0) return
        fragGrenadesCount--
        grenadeSeq++
        val yawRad = Math.toRadians(playerYaw.toDouble()).toFloat()
        val pitchRad = Math.toRadians((playerPitch + 18f).coerceIn(-15f, 55f).toDouble()).toFloat()
        val speed = 19.5f
        val vx = sin(yawRad) * cos(pitchRad) * speed
        val vy = sin(pitchRad) * speed + 3.0f
        val vz = -cos(yawRad) * cos(pitchRad) * speed
        grenades += FragGrenade(
            id = grenadeSeq,
            x = playerX + sin(yawRad) * 0.7f,
            y = playerY + 1.45f,
            z = playerZ - cos(yawRad) * 0.7f,
            vx = vx,
            vy = vy,
            vz = vz,
            fuseSeconds = 1.9f,
            ownerIsPlayer = true
        )
        statusBanner = "FRAG GRENADE OUT!"
        bannerClearAtMs = System.currentTimeMillis() + 1200L
    }

    @Synchronized
    fun swapWeapon() {
        if (phase != GamePhase.COMBAT) return
        activeSlot = if (activeSlot == 0) 1 else 0
        isReloading = false
        isAds = false
        statusBanner = "EQUIPPED ${activeWeapon().name.uppercase()}"
        bannerClearAtMs = System.currentTimeMillis() + 1800L
    }

    @Synchronized
    fun startReload() {
        if (phase != GamePhase.COMBAT || isReloading) return
        val maxMag = activeWeapon().magSize
        if (magAmmo[activeSlot] >= maxMag || reserveAmmo[activeSlot] <= 0) return
        isReloading = true
        reloadEndsAtMs = System.currentTimeMillis() + 1350L
        audioEngine?.playReloadClick()
    }

    @Synchronized
    fun useMedkit() {
        if (phase != GamePhase.COMBAT || medkits <= 0 || hp >= MAX_HP) return
        medkits--
        hp = (hp + 75).coerceAtMost(MAX_HP)
        statusBanner = "MEDKIT APPLIED (+75 HP)"
        bannerClearAtMs = System.currentTimeMillis() + 1800L
    }

    @Synchronized
    fun step(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        val now = System.currentTimeMillis()

        if (bannerClearAtMs in 1..now) {
            statusBanner = null
            bannerClearAtMs = 0L
        }
        if (streakClearAtMs in 1..now) {
            streakBanner = null
            streakClearAtMs = 0L
        }
        muzzleFlashTimer = max(0f, muzzleFlashTimer - dt)
        hitMarkerAlpha = max(0f, hitMarkerAlpha - dt * 3.5f)
        tookDamageAlpha = max(0f, tookDamageAlpha - dt * 2.2f)

        val tracerIter = tracers.iterator()
        while (tracerIter.hasNext()) {
            val t = tracerIter.next()
            t.lifeSeconds -= dt
            if (t.lifeSeconds <= 0f) tracerIter.remove()
        }

        for (i in damagePopups.indices.reversed()) {
            val p = damagePopups[i]
            val nextAge = p.ageSeconds + dt
            if (nextAge >= 0.85f) {
                damagePopups.removeAt(i)
            } else {
                damagePopups[i] = p.copy(ageSeconds = nextAge)
            }
        }

        val expIter = explosions.iterator()
        while (expIter.hasNext()) {
            val e = expIter.next()
            e.lifeSeconds -= dt
            e.radius += dt * 16f
            if (e.lifeSeconds <= 0f) expIter.remove()
        }

        for (remote in remotePlayers.values) {
            val prevX = remote.x
            val prevZ = remote.z
            remote.x += (remote.targetX - remote.x) * (dt * 8f).coerceAtMost(1f)
            remote.y += (remote.targetY - remote.y) * (dt * 8f).coerceAtMost(1f)
            remote.z += (remote.targetZ - remote.z) * (dt * 8f).coerceAtMost(1f)
            val moved = hypot(remote.x - prevX, remote.z - prevZ)
            if (moved > 0.02f) remote.walkPhase += moved * 2.2f
        }

        if (phase == GamePhase.VICTORY || phase == GamePhase.ELIMINATED) {
            return
        }

        if (isReloading && now >= reloadEndsAtMs) {
            val needed = activeWeapon().magSize - magAmmo[activeSlot]
            val load = min(needed, reserveAmmo[activeSlot])
            magAmmo[activeSlot] += load
            reserveAmmo[activeSlot] -= load
            isReloading = false
        }

        // 1. Player Movement & Sky Drop
        updateLocalPlayerMovement(dt, now)

        // 2. EP -> HP Auto Conversion & Solar Aura Regen
        if (phase == GamePhase.COMBAT && hp > 0) {
            if (ep > 0 && hp < MAX_HP) {
                epRegenAccumSec += dt
                if (epRegenAccumSec >= 0.5f) {
                    epRegenAccumSec -= 0.5f
                    val convert = min(3, min(ep, MAX_HP - hp))
                    ep -= convert
                    hp += convert
                }
            }
            if (isDashing && hp < MAX_HP) {
                auraRegenAccumSec += dt
                if (auraRegenAccumSec >= 0.5f) {
                    auraRegenAccumSec -= 0.5f
                    hp = (hp + 2).coerceAtMost(MAX_HP)
                }
            }
        }

        // 3. Airdrop Supply Crate Spawn & Descent
        val elapsedSec = (now - matchStartMs) / 1000L
        if (phase == GamePhase.COMBAT && !airdropSpawned && elapsedSec >= 18L) {
            airdropSpawned = true
            val ax = (Random.nextFloat() - 0.5f) * zoneRadius * 0.7f
            val az = (Random.nextFloat() - 0.5f) * zoneRadius * 0.7f
            lootItems += LootItem(
                id = 999,
                type = LootType.AIRDROP_CHEST,
                weaponId = "awm",
                x = ax,
                y = getTerrainHeight(ax, az) + 34f,
                z = az,
                isFallingAirdrop = true
            )
            statusBanner = "AIRDROP INCOMING! CHECK MAP"
            bannerClearAtMs = now + 2800L
        }
        for (loot in lootItems) {
            if (!loot.collected && loot.isFallingAirdrop) {
                val targetY = getTerrainHeight(loot.x, loot.z) + 0.65f
                loot.y = max(targetY, loot.y - 6.5f * dt)
                if (loot.y <= targetY + 0.05f) {
                    loot.y = targetY
                    loot.isFallingAirdrop = false
                }
            }
        }

        // 4. Shrinking Safe Zone
        zoneRadius = max(MIN_ZONE_RADIUS, zoneRadius - dt * 1.15f)
        if (phase == GamePhase.COMBAT) {
            val distFromCenter = hypot(playerX, playerZ)
            if (distFromCenter > zoneRadius && now >= nextZoneDamageAtMs) {
                nextZoneDamageAtMs = now + 1000L
                applyDamageToPlayer(8, "Safe Zone Storm")
            }
        }

        // 5. Frag Grenade Physics & Explosions
        updateGrenades(dt, now)

        // 6. Weapon Firing
        if (phase == GamePhase.COMBAT && inputFiring && !isReloading) {
            tryFirePlayerWeapon(now)
        }

        // 7. Loot Pickups
        if (phase == GamePhase.COMBAT) {
            checkLootPickups(now)
        }

        // 8. Bot AI & Skirmishes
        updateBots(dt, now)

        // 9. Check Victory (BOOYAH!)
        val aliveCount = computeAliveCount()
        if (phase == GamePhase.COMBAT && hp > 0 && aliveCount <= 1) {
            phase = GamePhase.VICTORY
            statusBanner = "BOOYAH! VICTORY ROYALE"
            streakBanner = "BOOYAH!"
        }
    }

    private fun updateGrenades(dt: Float, now: Long) {
        val iter = grenades.iterator()
        while (iter.hasNext()) {
            val g = iter.next()
            g.vy -= 22f * dt
            g.x = (g.x + g.vx * dt).coerceIn(-ISLAND_HALF_SIZE, ISLAND_HALF_SIZE)
            g.y += g.vy * dt
            g.z = (g.z + g.vz * dt).coerceIn(-ISLAND_HALF_SIZE, ISLAND_HALF_SIZE)
            val ground = getTerrainHeight(g.x, g.z) + 0.16f
            if (g.y < ground) {
                g.y = ground
                g.vy = abs(g.vy) * 0.35f
                g.vx *= 0.55f
                g.vz *= 0.55f
            }
            g.fuseSeconds -= dt
            if (g.fuseSeconds <= 0f) {
                iter.remove()
                detonateGrenade(g, now)
            }
        }
    }

    private fun detonateGrenade(g: FragGrenade, now: Long) {
        explosions += ExplosionEffect(g.x, g.y + 0.4f, g.z)
        audioEngine?.playExplosion()
        val blastRadius = 9.0f

        for (bot in bots) {
            if (!bot.alive) continue
            val d = hypot(bot.x - g.x, bot.z - g.z)
            if (d < blastRadius) {
                val dmg = ((1f - d / blastRadius) * 145f).toInt().coerceAtLeast(25)
                applyDamageToBot(bot, dmg, localCallsign, "Frag Grenade", isPlayer = g.ownerIsPlayer)
                if (g.ownerIsPlayer) {
                    damageDealt += dmg
                    hitMarkerAlpha = 1f
                    pushDamagePopup(dmg, isHeadshot = false)
                }
            }
        }

        val wallIter = glooWalls.iterator()
        while (wallIter.hasNext()) {
            val w = wallIter.next()
            val d = hypot(w.x - g.x, w.z - g.z)
            if (d < blastRadius) {
                w.hp -= 220
                if (w.hp <= 0) wallIter.remove()
            }
        }
    }

    private fun updateLocalPlayerMovement(dt: Float, now: Long) {
        val yawRad = Math.toRadians(playerYaw.toDouble()).toFloat()
        val forwardX = sin(yawRad)
        val forwardZ = -cos(yawRad)
        val rightX = cos(yawRad)
        val rightZ = sin(yawRad)

        if (phase == GamePhase.SKY_DROP) {
            if (!ejectedFromPlane) {
                playerX += 16f * dt
                playerZ += 6.5f * dt
                if (playerX > 15f) {
                    ejectedFromPlane = true
                    statusBanner = "AUTO-EJECTED! STEER TO LANDING ZONE"
                    bannerClearAtMs = now + 2600L
                }
            } else {
                val glideSpeed = if (isParachuteOpen) 16f else 24f
                val fallSpeed = if (isParachuteOpen) 9.5f else 24f
                val rawDx = (forwardX * inputMoveY + rightX * inputMoveX) * glideSpeed * dt
                val rawDz = (forwardZ * inputMoveY + rightZ * inputMoveX) * glideSpeed * dt
                val clamped = antiCheatEngine?.validateMovement(rawDx, rawDz, dt, isSkyDiving = true)?.first ?: (rawDx to rawDz)
                playerX = (playerX + clamped.first).coerceIn(-ISLAND_HALF_SIZE, ISLAND_HALF_SIZE)
                playerZ = (playerZ + clamped.second).coerceIn(-ISLAND_HALF_SIZE, ISLAND_HALF_SIZE)
                playerY -= fallSpeed * dt

                val ground = getTerrainHeight(playerX, playerZ)
                if (!isParachuteOpen && playerY - ground < 26f) {
                    isParachuteOpen = true
                }
                if (playerY <= ground + 0.2f) {
                    playerY = ground
                    isParachuteOpen = false
                    phase = GamePhase.COMBAT
                    statusBanner = "TOUCHDOWN! ELIMINATE ALL RIVALS"
                    bannerClearAtMs = now + 3000L
                }
            }
            return
        }

        // Ground Combat Movement
        isDashing = now < dashEndsAtMs
        val baseSpeed = when {
            isDashing -> 13.0f
            isAds -> 5.2f
            isCrouching -> 4.6f
            hypot(inputMoveX, inputMoveY) > 0.72f -> 9.8f
            else -> 7.2f
        }
        val rawDx = (forwardX * inputMoveY + rightX * inputMoveX) * baseSpeed * dt
        val rawDz = (forwardZ * inputMoveY + rightZ * inputMoveX) * baseSpeed * dt
        val clamped = antiCheatEngine?.validateMovement(rawDx, rawDz, dt, isSkyDiving = false)?.first ?: (rawDx to rawDz)

        val nextX = (playerX + clamped.first).coerceIn(-ISLAND_HALF_SIZE, ISLAND_HALF_SIZE)
        val nextZ = (playerZ + clamped.second).coerceIn(-ISLAND_HALF_SIZE, ISLAND_HALF_SIZE)

        if (!collidesWithBuilding(nextX, playerZ, 0.75f)) {
            playerX = nextX
        }
        if (!collidesWithBuilding(playerX, nextZ, 0.75f)) {
            playerZ = nextZ
        }

        val moved = hypot(clamped.first, clamped.second)
        if (moved > 0.01f) {
            playerWalkPhase += moved * 2.1f
        }

        val ground = getTerrainHeight(playerX, playerZ)
        playerVelY -= 20f * dt
        playerY += playerVelY * dt
        if (playerY <= ground) {
            playerY = ground
            playerVelY = 0f
        }
    }

    private fun tryFirePlayerWeapon(now: Long) {
        val weapon = activeWeapon()
        if (magAmmo[activeSlot] <= 0) {
            startReload()
            return
        }
        val fireAllowed = antiCheatEngine?.validateFireInterval(lastShotMs, now, weapon.fireIntervalMs)
            ?: (now - lastShotMs >= weapon.fireIntervalMs)
        if (!fireAllowed) {
            return
        }
        lastShotMs = now
        magAmmo[activeSlot]--
        muzzleFlashTimer = 0.06f
        audioEngine?.playGunshot()

        val yawRad = Math.toRadians(playerYaw.toDouble()).toFloat()
        val pitchRad = Math.toRadians(playerPitch.toDouble()).toFloat()
        val spreadScale = if (isAds) weapon.spread * 0.35f else weapon.spread
        val originX = playerX + cos(yawRad) * 0.35f
        val originY = playerY + if (isCrouching) 1.05f else 1.48f
        val originZ = playerZ + sin(yawRad) * 0.35f

        val pelletCount = if (weapon.id == "m1014") 4 else 1
        var anyHeadshot = false
        var anyHit = false
        var totalShotDmg = 0

        for (p in 0 until pelletCount) {
            val spreadYaw = (Random.nextFloat() - 0.5f) * spreadScale
            val spreadPitch = (Random.nextFloat() - 0.5f) * spreadScale
            val dirX = sin(yawRad + spreadYaw) * cos(pitchRad + spreadPitch)
            val dirY = sin(pitchRad + spreadPitch)
            val dirZ = -cos(yawRad + spreadYaw) * cos(pitchRad + spreadPitch)

            var maxDist = weapon.rangeMeters
            for (b in buildings) {
                val hitDist = rayIntersectsAabb(
                    originX, originY, originZ, dirX, dirY, dirZ,
                    b.x - b.width * 0.5f, getTerrainHeight(b.x, b.z) - 1f, b.z - b.depth * 0.5f,
                    b.x + b.width * 0.5f, getTerrainHeight(b.x, b.z) + b.height, b.z + b.depth * 0.5f
                )
                if (hitDist != null && hitDist < maxDist) maxDist = hitDist
            }

            var hitGloo: GlooWallBarrier? = null
            for (w in glooWalls) {
                val hitDist = rayIntersectsAabb(
                    originX, originY, originZ, dirX, dirY, dirZ,
                    w.x - 1.6f, w.y - 0.2f, w.z - 1.6f,
                    w.x + 1.6f, w.y + 2.5f, w.z + 1.6f
                )
                if (hitDist != null && hitDist < maxDist) {
                    maxDist = hitDist
                    hitGloo = w
                }
            }

            var bestBot: BotOpponent? = null
            var bestBotDist = maxDist
            var isHeadshot = false

            for (bot in bots) {
                if (!bot.alive) continue
                val t = rayHitsCharacter(
                    originX, originY, originZ, dirX, dirY, dirZ,
                    bot.x, bot.y, bot.z, 0.95f, 2.05f
                )
                if (t != null && t < bestBotDist) {
                    bestBotDist = t
                    bestBot = bot
                    val hitY = originY + dirY * t
                    isHeadshot = hitY > bot.y + 1.42f
                }
            }

            if (bestBot != null) {
                maxDist = bestBotDist
                val baseDmg = if (pelletCount > 1) (weapon.damage / 3).coerceAtLeast(14) else weapon.damage
                val dmg = if (isHeadshot) (baseDmg * 1.65f).toInt() else baseDmg
                applyDamageToBot(bestBot, dmg, localCallsign, weapon.name, isPlayer = true)
                anyHit = true
                if (isHeadshot) anyHeadshot = true
                totalShotDmg += dmg
            } else if (hitGloo != null) {
                hitGloo.hp -= weapon.damage
                if (hitGloo.hp <= 0) {
                    glooWalls.remove(hitGloo)
                }
            }

            tracers += BulletTracer(
                startX = originX,
                startY = originY,
                startZ = originZ,
                endX = originX + dirX * maxDist,
                endY = originY + dirY * maxDist,
                endZ = originZ + dirZ * maxDist,
                r = weapon.muzzleColorRgb[0],
                g = weapon.muzzleColorRgb[1],
                b = weapon.muzzleColorRgb[2]
            )
        }

        if (anyHit) {
            hitMarkerAlpha = 1f
            damageDealt += totalShotDmg
            pushDamagePopup(totalShotDmg, anyHeadshot)
            if (anyHeadshot) {
                audioEngine?.playHeadshotPing()
            } else {
                audioEngine?.playHitMarker()
            }
        }

        playerPitch = (playerPitch + 0.48f).coerceIn(-55f, 45f)
        if (magAmmo[activeSlot] == 0) {
            startReload()
        }
    }

    private fun pushDamagePopup(amount: Int, isHeadshot: Boolean) {
        popupSeq++
        damagePopups += DamagePopup(id = popupSeq, amount = amount, isHeadshot = isHeadshot)
        if (damagePopups.size > 5) {
            damagePopups.removeAt(0)
        }
    }

    private fun applyDamageToBot(
        bot: BotOpponent,
        rawDamage: Int,
        killerName: String,
        weaponName: String,
        isPlayer: Boolean
    ) {
        val armorAbsorb = min(bot.armor, rawDamage / 3)
        bot.armor -= armorAbsorb
        bot.hp = (bot.hp - (rawDamage - armorAbsorb)).coerceAtLeast(0)
        if (bot.hp <= 0 && bot.alive) {
            bot.alive = false
            val now = System.currentTimeMillis()
            if (!firstBloodDone) {
                firstBloodDone = true
                streakBanner = "FIRST BLOOD!"
                streakClearAtMs = now + 2200L
            }
            if (isPlayer) {
                kills++
                if (now - lastKillAtMs < 9000L) {
                    killStreakCount++
                } else {
                    killStreakCount = 1
                }
                lastKillAtMs = now
                streakBanner = when {
                    killStreakCount >= 4 -> "QUADRA KILL!"
                    killStreakCount == 3 -> "TRIPLE KILL!"
                    killStreakCount == 2 -> "DOUBLE KILL!"
                    kills == 1 && firstBloodDone -> "FIRST BLOOD!"
                    else -> "ELIMINATED!"
                }
                streakClearAtMs = now + 2200L
                statusBanner = "ELIMINATED ${bot.callsign.uppercase()}!"
                bannerClearAtMs = now + 2000L
            }
            pushKillFeed(killerName, weaponName, bot.callsign, isPlayer)
            val dropType = when ((killFeedSeq % 3L).toInt()) {
                0 -> LootType.GLOO_WALL
                1 -> LootType.MEDKIT
                else -> LootType.ARMOR_VEST
            }
            lootItems += LootItem(
                id = 500 + killFeedSeq.toInt(),
                type = dropType,
                x = bot.x,
                y = bot.y + 0.65f,
                z = bot.z
            )
        }
    }

    private fun applyDamageToPlayer(rawDamage: Int, sourceName: String) {
        if (phase != GamePhase.COMBAT || hp <= 0) return
        val armorAbsorb = min(armor, rawDamage / 3)
        armor -= armorAbsorb
        if (armor <= 0) armorLevel = 0
        hp = (hp - (rawDamage - armorAbsorb)).coerceAtLeast(0)
        tookDamageAlpha = 0.85f
        if (hp <= 0) {
            phase = GamePhase.ELIMINATED
            statusBanner = "ELIMINATED BY ${sourceName.uppercase()}"
            pushKillFeed(sourceName, "Rifle", localCallsign, true)
        }
    }

    private fun checkLootPickups(now: Long) {
        for (loot in lootItems) {
            if (loot.collected || loot.isFallingAirdrop) continue
            val d = hypot(loot.x - playerX, loot.z - playerZ)
            if (d < 2.7f) {
                loot.collected = true
                when (loot.type) {
                    LootType.MEDKIT -> {
                        medkits = (medkits + 1).coerceAtMost(6)
                        statusBanner = "+1 MEDKIT"
                    }
                    LootType.ARMOR_VEST -> {
                        armor = (armor + 50).coerceAtMost(100)
                        armorLevel = max(armorLevel, if (armor >= 80) 3 else 2)
                        statusBanner = "VEST LV.$armorLevel (+50 ARMOR)"
                    }
                    LootType.AMMO_PACK -> {
                        reserveAmmo[activeSlot] += 45
                        statusBanner = "+45 AMMO"
                    }
                    LootType.GLOO_WALL -> {
                        glooWallsCount = (glooWallsCount + 2).coerceAtMost(6)
                        statusBanner = "+2 GLOO WALLS"
                    }
                    LootType.MUSHROOM -> {
                        ep = (ep + 50).coerceAtMost(MAX_EP)
                        statusBanner = "MUSHROOM (+50 EP)"
                    }
                    LootType.FRAG_GRENADE -> {
                        fragGrenadesCount = (fragGrenadesCount + 1).coerceAtMost(4)
                        statusBanner = "+1 FRAG GRENADE"
                    }
                    LootType.WEAPON_CRATE -> {
                        val newSpec = WeaponCatalog.byId(loot.weaponId)
                        if (activeSlot == 0) primaryWeapon = newSpec else secondaryWeapon = newSpec
                        magAmmo[activeSlot] = newSpec.magSize
                        reserveAmmo[activeSlot] += newSpec.magSize * 3
                        statusBanner = "LOOTED ${newSpec.name.uppercase()}"
                    }
                    LootType.AIRDROP_CHEST -> {
                        val awm = WeaponCatalog.byId("awm")
                        if (activeSlot == 0) primaryWeapon = awm else secondaryWeapon = awm
                        magAmmo[activeSlot] = awm.magSize
                        reserveAmmo[activeSlot] += 25
                        armor = 100
                        armorLevel = 3
                        glooWallsCount = (glooWallsCount + 3).coerceAtMost(6)
                        fragGrenadesCount = (fragGrenadesCount + 2).coerceAtMost(4)
                        statusBanner = "AIRDROP LOOTED! LV.3 VEST + AWM"
                    }
                }
                audioEngine?.playLootPickup()
                bannerClearAtMs = now + 1800L
            }
        }
    }

    private fun updateBots(dt: Float, now: Long) {
        for (bot in bots) {
            if (!bot.alive) continue

            val botZoneDist = hypot(bot.x, bot.z)
            if (botZoneDist > zoneRadius + 6f) {
                bot.hp = (bot.hp - (6f * dt).toInt().coerceAtLeast(1)).coerceAtLeast(0)
                if (bot.hp <= 0) {
                    bot.alive = false
                    pushKillFeed("Safe Zone", "Storm", bot.callsign, false)
                    continue
                }
            }

            val distToPlayer = if (phase == GamePhase.COMBAT) {
                hypot(playerX - bot.x, playerZ - bot.z)
            } else 999f

            var targetX = bot.patrolTargetX
            var targetZ = bot.patrolTargetZ
            var engageTarget = false
            var engagePlayer = false
            var targetBot: BotOpponent? = null

            if (distToPlayer < 48f) {
                targetX = playerX
                targetZ = playerZ
                engageTarget = true
                engagePlayer = true
            } else {
                var bestD = 42f
                for (other in bots) {
                    if (other.id == bot.id || !other.alive) continue
                    val d = hypot(other.x - bot.x, other.z - bot.z)
                    if (d < bestD) {
                        bestD = d
                        targetBot = other
                    }
                }
                if (targetBot != null) {
                    targetX = targetBot.x
                    targetZ = targetBot.z
                    engageTarget = true
                }
            }

            if (botZoneDist > zoneRadius * 0.8f) {
                bot.patrolTargetX = (Random.nextFloat() - 0.5f) * zoneRadius * 0.7f
                bot.patrolTargetZ = (Random.nextFloat() - 0.5f) * zoneRadius * 0.7f
            } else if (!engageTarget && hypot(bot.patrolTargetX - bot.x, bot.patrolTargetZ - bot.z) < 4f) {
                val angle = Random.nextFloat() * 2f * PI.toFloat()
                val rad = Random.nextFloat() * zoneRadius * 0.75f
                bot.patrolTargetX = cos(angle) * rad
                bot.patrolTargetZ = sin(angle) * rad
            }

            val dx = targetX - bot.x
            val dz = targetZ - bot.z
            val dist = hypot(dx, dz)
            if (dist > 0.1f) {
                val desiredYaw = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), -dz.toDouble())).toFloat()
                bot.yaw = desiredYaw
                val stopDist = if (engageTarget) 14f else 1.5f
                if (dist > stopDist) {
                    val speed = if (engageTarget) 4.8f else 3.6f
                    val stepX = (dx / dist) * speed * dt
                    val stepZ = (dz / dist) * speed * dt
                    val nx = (bot.x + stepX).coerceIn(-ISLAND_HALF_SIZE, ISLAND_HALF_SIZE)
                    val nz = (bot.z + stepZ).coerceIn(-ISLAND_HALF_SIZE, ISLAND_HALF_SIZE)
                    if (!collidesWithBuilding(nx, nz, 0.7f)) {
                        bot.x = nx
                        bot.z = nz
                        bot.walkPhase += speed * dt * 2.0f
                    }
                }
                bot.y = getTerrainHeight(bot.x, bot.z)
            }

            if (engageTarget && dist < 44f && now >= bot.nextFireAtMs) {
                bot.nextFireAtMs = now + 750L + Random.nextLong(650L)
                tracers += BulletTracer(
                    startX = bot.x,
                    startY = bot.y + 1.4f,
                    startZ = bot.z,
                    endX = targetX,
                    endY = getTerrainHeight(targetX, targetZ) + 1.3f,
                    endZ = targetZ,
                    r = 1.0f,
                    g = 0.25f,
                    b = 0.35f
                )
                if (engagePlayer) {
                    val blockingGloo = findGlooWallBetween(bot.x, bot.y + 1.3f, bot.z, playerX, playerY + 1.3f, playerZ)
                    if (blockingGloo != null) {
                        blockingGloo.hp -= 18
                        if (blockingGloo.hp <= 0) glooWalls.remove(blockingGloo)
                    } else if (!hasBuildingBetween(bot.x, bot.y + 1.3f, bot.z, playerX, playerY + 1.3f, playerZ)) {
                        val hitChance = (0.48f - dist * 0.006f).coerceIn(0.12f, 0.45f)
                        if (Random.nextFloat() < hitChance) {
                            applyDamageToPlayer(12 + Random.nextInt(10), bot.callsign)
                        }
                    }
                } else if (targetBot != null && Random.nextFloat() < 0.45f) {
                    applyDamageToBot(targetBot, 28, bot.callsign, bot.weapon.name, isPlayer = false)
                }
            }
        }
    }

    private fun pushKillFeed(killer: String, weapon: String, victim: String, playerInvolved: Boolean) {
        killFeedSeq++
        killFeed.add(0, KillFeedEntry(killFeedSeq, killer, weapon, victim, playerInvolved))
        if (killFeed.size > 4) {
            killFeed.removeAt(killFeed.lastIndex)
        }
    }

    private fun collidesWithBuilding(x: Float, z: Float, radius: Float): Boolean {
        for (b in buildings) {
            val halfW = b.width * 0.5f + radius
            val halfD = b.depth * 0.5f + radius
            if (abs(x - b.x) < halfW && abs(z - b.z) < halfD) {
                return true
            }
        }
        for (w in glooWalls) {
            if (abs(x - w.x) < 1.55f + radius && abs(z - w.z) < 1.55f + radius) {
                return true
            }
        }
        return false
    }

    private fun findGlooWallBetween(x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float): GlooWallBarrier? {
        val dx = x2 - x1; val dy = y2 - y1; val dz = z2 - z1
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 0.1f) return null
        val rx = dx / len; val ry = dy / len; val rz = dz / len
        for (w in glooWalls) {
            val t = rayIntersectsAabb(
                x1, y1, z1, rx, ry, rz,
                w.x - 1.6f, w.y - 0.2f, w.z - 1.6f,
                w.x + 1.6f, w.y + 2.5f, w.z + 1.6f
            )
            if (t != null && t < len) return w
        }
        return null
    }

    private fun hasBuildingBetween(x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float): Boolean {
        val dx = x2 - x1; val dy = y2 - y1; val dz = z2 - z1
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 0.1f) return false
        val rx = dx / len; val ry = dy / len; val rz = dz / len
        for (b in buildings) {
            if (b.isTree) continue
            val t = rayIntersectsAabb(
                x1, y1, z1, rx, ry, rz,
                b.x - b.width * 0.5f, getTerrainHeight(b.x, b.z) - 1f, b.z - b.depth * 0.5f,
                b.x + b.width * 0.5f, getTerrainHeight(b.x, b.z) + b.height, b.z + b.depth * 0.5f
            )
            if (t != null && t < len) return true
        }
        return false
    }

    private fun computeCrosshairOnTarget(): Boolean {
        if (phase != GamePhase.COMBAT) return false
        val yawRad = Math.toRadians(playerYaw.toDouble()).toFloat()
        val pitchRad = Math.toRadians(playerPitch.toDouble()).toFloat()
        val dirX = sin(yawRad) * cos(pitchRad)
        val dirY = sin(pitchRad)
        val dirZ = -cos(yawRad) * cos(pitchRad)
        val originX = playerX + cos(yawRad) * 0.35f
        val originY = playerY + if (isCrouching) 1.05f else 1.48f
        val originZ = playerZ + sin(yawRad) * 0.35f
        val range = activeWeapon().rangeMeters
        for (bot in bots) {
            if (!bot.alive) continue
            val t = rayHitsCharacter(
                originX, originY, originZ, dirX, dirY, dirZ,
                bot.x, bot.y, bot.z, 0.95f, 2.05f
            )
            if (t != null && t <= range) return true
        }
        return false
    }

    private fun computeCurrentPoi(): String {
        if (phase == GamePhase.SKY_DROP && !ejectedFromPlane) return "Dropship Route"
        var bestPoi = "Island Ridge"
        var bestDist = 42f
        for (poi in POIS) {
            val d = hypot(poi.x - playerX, poi.z - playerZ)
            if (d < bestDist) {
                bestDist = d
                bestPoi = poi.name
            }
        }
        return bestPoi
    }

    private fun rayHitsCharacter(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        cx: Float, cy: Float, cz: Float,
        radius: Float, height: Float
    ): Float? {
        return rayIntersectsAabb(
            ox, oy, oz, dx, dy, dz,
            cx - radius, cy, cz - radius,
            cx + radius, cy + height, cz + radius
        )
    }

    private fun rayIntersectsAabb(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float
    ): Float? {
        var tmin = 0.0f
        var tmax = 9999f

        fun slab(o: Float, d: Float, minB: Float, maxB: Float): Boolean {
            if (abs(d) < 1e-6f) return o in minB..maxB
            var t1 = (minB - o) / d
            var t2 = (maxB - o) / d
            if (t1 > t2) {
                val tmp = t1; t1 = t2; t2 = tmp
            }
            tmin = max(tmin, t1)
            tmax = min(tmax, t2)
            return tmin <= tmax
        }

        if (!slab(ox, dx, minX, maxX)) return null
        if (!slab(oy, dy, minY, maxY)) return null
        if (!slab(oz, dz, minZ, maxZ)) return null
        return if (tmin >= 0f) tmin else null
    }

    private fun computeAliveCount(): Int {
        val playerAlive = if (hp > 0) 1 else 0
        val botsAlive = bots.count { it.alive }
        val humansAlive = remotePlayers.values.count { it.alive }
        return playerAlive + botsAlive + humansAlive
    }

    @Synchronized
    fun snapshotHudState(): BattleHudState {
        val aliveCount = computeAliveCount()
        val blips = mutableListOf<MinimapBlip>()
        for (bot in bots) {
            if (bot.alive) blips += MinimapBlip(bot.x, bot.z, isTeammateOrHuman = false)
        }
        for (human in remotePlayers.values) {
            if (human.alive) blips += MinimapBlip(human.x, human.z, isTeammateOrHuman = true)
        }
        for (loot in lootItems) {
            if (!loot.collected) {
                blips += MinimapBlip(
                    x = loot.x,
                    z = loot.z,
                    isTeammateOrHuman = false,
                    isLoot = loot.type != LootType.AIRDROP_CHEST,
                    isAirdrop = loot.type == LootType.AIRDROP_CHEST
                )
            }
        }
        val now = System.currentTimeMillis()
        val elapsedSec = ((now - matchStartMs) / 1000L).toInt().coerceAtLeast(0)
        val ground = getTerrainHeight(playerX, playerZ)
        val alt = (playerY - ground).toInt().coerceAtLeast(0)
        val dashProgress = if (now >= dashReadyAtMs) {
            1f
        } else {
            (1f - ((dashReadyAtMs - now) / 9000f)).coerceIn(0f, 1f)
        }
        val nearestLoot = lootItems.firstOrNull {
            !it.collected && !it.isFallingAirdrop && hypot(it.x - playerX, it.z - playerZ) < 6.5f
        }
        val lootHint = when (nearestLoot?.type) {
            LootType.MEDKIT -> "MEDKIT NEARBY"
            LootType.ARMOR_VEST -> "ARMOR VEST NEARBY"
            LootType.AMMO_PACK -> "AMMO PACK NEARBY"
            LootType.WEAPON_CRATE -> "WEAPON CRATE NEARBY"
            LootType.GLOO_WALL -> "GLOO WALL NEARBY"
            LootType.MUSHROOM -> "EP MUSHROOM NEARBY"
            LootType.FRAG_GRENADE -> "FRAG GRENADE NEARBY"
            LootType.AIRDROP_CHEST -> "AIRDROP SUPPLY NEARBY!"
            null -> null
        }

        return BattleHudState(
            phase = phase,
            hp = hp,
            maxHp = MAX_HP,
            ep = ep,
            maxEp = MAX_EP,
            armor = armor,
            armorLevel = armorLevel,
            medkits = medkits,
            glooWalls = glooWallsCount,
            fragGrenades = fragGrenadesCount,
            primaryWeapon = primaryWeapon,
            secondaryWeapon = secondaryWeapon,
            activeSlot = activeSlot,
            ammoInMag = magAmmo[activeSlot],
            reserveAmmo = reserveAmmo[activeSlot],
            isReloading = isReloading,
            isAds = isAds,
            isCrouching = isCrouching,
            isParachuteOpen = isParachuteOpen,
            ejectedFromPlane = ejectedFromPlane,
            isDashing = now < dashEndsAtMs,
            dashCooldownProgress = dashProgress,
            isCrosshairOnTarget = computeCrosshairOnTarget(),
            mapName = mapName,
            currentPoi = computeCurrentPoi(),
            altitudeMeters = alt,
            playerX = playerX,
            playerZ = playerZ,
            playerYaw = playerYaw,
            zoneRadius = zoneRadius,
            outsideZone = hypot(playerX, playerZ) > zoneRadius,
            kills = kills,
            damageDealt = damageDealt,
            aliveCount = aliveCount,
            totalCount = totalParticipants,
            placement = if (phase == GamePhase.VICTORY) 1 else aliveCount.coerceAtLeast(1),
            elapsedSeconds = elapsedSec,
            hitMarkerAlpha = hitMarkerAlpha,
            tookDamageAlpha = tookDamageAlpha,
            nearbyLootHint = lootHint,
            statusBanner = statusBanner,
            streakBanner = streakBanner,
            damagePopups = damagePopups.toList(),
            killFeed = killFeed.toList(),
            minimapBlips = blips,
            pois = POIS,
            antiCheatBlockedCount = antiCheatEngine?.runFullScan()?.blockedCount ?: 0
        )
    }
}
