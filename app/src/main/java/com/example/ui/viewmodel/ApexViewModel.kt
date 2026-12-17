package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.CombatAudioEngine
import com.example.data.firebase.ApexRepository
import com.example.data.local.LocalProfileStore
import com.example.data.local.ProfileSyncMerger
import com.example.data.model.CharacterSkin
import com.example.data.model.MatchComm
import com.example.data.model.MatchPlayerState
import com.example.data.model.MatchRoom
import com.example.data.model.PlayerProfile
import com.example.data.model.SecurityEvent
import com.example.data.model.SkinCatalog
import com.example.data.model.WeaponCatalog
import com.example.data.model.WeaponSpec
import com.example.game.BattleHudState
import com.example.game.BattleSimulation
import com.example.game.GamePhase
import com.example.security.AntiCheatEngine
import com.example.security.AntiCheatReport
import com.example.settings.GameSettings
import com.example.settings.GameSettingsRepository
import com.example.voice.SquadVoiceEngine
import com.example.voice.VoiceUiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class ApexViewModel(
    private val repository: ApexRepository,
    private val localProfileStore: LocalProfileStore,
    private val currentUserId: String,
    private val initialDisplayName: String?,
    private val initialEmail: String? = null,
    private val antiCheatEngine: AntiCheatEngine,
    val voiceEngine: SquadVoiceEngine,
    private val settingsRepository: GameSettingsRepository,
    private val combatAudioEngine: CombatAudioEngine
) : ViewModel() {

    private val cloudProfileResultFlow = repository.observeProfile(currentUserId)
        .map<PlayerProfile?, Result<PlayerProfile?>> { Result.success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing player profile", rootError)
            emit(Result.failure(rootError))
        }
        .onStart { emit(Result.success(null)) }

    val profileState: StateFlow<UiState<PlayerProfile>> = combine(
        cloudProfileResultFlow,
        localProfileStore.observeProfile(currentUserId)
    ) { remoteResult, (localProfile, hasPendingSync) ->
        val remoteProfile = remoteResult.getOrNull()
        val merged = ProfileSyncMerger.merge(
            local = localProfile,
            remote = remoteProfile,
            hasPendingLocalChanges = hasPendingSync,
            fallbackUid = currentUserId
        )
        when {
            merged != null -> UiState.Success(merged)
            remoteResult.isFailure -> UiState.Success(
                ProfileSyncMerger.sanitizeProfile(
                    PlayerProfile(
                        id = currentUserId,
                        userId = currentUserId,
                        callsign = initialDisplayName?.trim()?.take(18)?.ifBlank { "Striker" } ?: "Striker"
                    ),
                    fallbackUid = currentUserId
                )
            )
            else -> UiState.Success(
                ProfileSyncMerger.sanitizeProfile(
                    PlayerProfile(
                        id = currentUserId,
                        userId = currentUserId,
                        callsign = initialDisplayName?.trim()?.take(18)?.ifBlank { "Striker" } ?: "Striker"
                    ),
                    fallbackUid = currentUserId
                )
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    val onboardingCompleted: StateFlow<Boolean?> = combine(
        localProfileStore.observeOnboardingCompleted(currentUserId),
        profileState
    ) { doneLocal, pState ->
        val matches = (pState as? UiState.Success)?.data?.matchesPlayed ?: 0L
        doneLocal || matches > 0L
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null
    )

    val openMatchesState: StateFlow<UiState<List<MatchRoom>>> = repository.observeOpenMatches()
        .map<List<MatchRoom>, UiState<List<MatchRoom>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing matches", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load open matches"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val securityEventsState: StateFlow<UiState<List<SecurityEvent>>> = repository.observeSecurityEvents(currentUserId)
        .map<List<SecurityEvent>, UiState<List<SecurityEvent>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing security events", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load security audit log"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val voiceState: StateFlow<VoiceUiState> = voiceEngine.state

    val gameSettings: StateFlow<GameSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = GameSettings()
        )

    private val _antiCheatReport = MutableStateFlow(antiCheatEngine.runFullScan())
    val antiCheatReport: StateFlow<AntiCheatReport> = _antiCheatReport.asStateFlow()

    private val _selectedMode = MutableStateFlow("SQUAD_BR")
    val selectedMode: StateFlow<String> = _selectedMode.asStateFlow()

    private val _selectedMap = MutableStateFlow("Bermuda Ridge")
    val selectedMap: StateFlow<String> = _selectedMap.asStateFlow()

    private val _activeMatch = MutableStateFlow<MatchRoom?>(null)
    val activeMatch: StateFlow<MatchRoom?> = _activeMatch.asStateFlow()

    private val _activeSimulation = MutableStateFlow<BattleSimulation?>(null)
    val activeSimulation: StateFlow<BattleSimulation?> = _activeSimulation.asStateFlow()

    private val _hudState = MutableStateFlow(BattleHudState())
    val hudState: StateFlow<BattleHudState> = _hudState.asStateFlow()

    private val _remotePlayers = MutableStateFlow<List<MatchPlayerState>>(emptyList())
    val remotePlayers: StateFlow<List<MatchPlayerState>> = _remotePlayers.asStateFlow()

    private val _matchComms = MutableStateFlow<List<MatchComm>>(emptyList())
    val matchComms: StateFlow<List<MatchComm>> = _matchComms.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isLaunchingMatch = MutableStateFlow(false)
    val isLaunchingMatch: StateFlow<Boolean> = _isLaunchingMatch.asStateFlow()

    private var matchSyncJob: Job? = null
    private var matchPlayersJob: Job? = null
    private var matchCommsJob: Job? = null
    private var resultRecordedForCurrentMatch = false
    private var seqCounter = 1L

    init {
        viewModelScope.launch {
            localProfileStore.saveLastAccountMeta(currentUserId, initialEmail)
            val cached = localProfileStore.getCachedProfile(currentUserId)
            if (cached == null) {
                localProfileStore.saveProfile(
                    ProfileSyncMerger.sanitizeProfile(
                        PlayerProfile(
                            id = currentUserId,
                            userId = currentUserId,
                            callsign = initialDisplayName?.trim()?.take(18)?.ifBlank { "Striker" } ?: "Striker"
                        ),
                        fallbackUid = currentUserId
                    ),
                    markPendingSync = true
                )
            }
            val initResult = repository.ensureProfileInitialized(
                userId = currentUserId,
                rawDisplayName = initialDisplayName,
                localSeed = cached
            )
            if (initResult.isSuccess) {
                runAntiCheatScan(logToCloud = true)
            } else {
                runAntiCheatScan(logToCloud = false)
            }
        }
        viewModelScope.launch {
            repository.observeProfile(currentUserId)
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.w(TAG, "Cloud profile sync paused: ${e.message}")
                }
                .collect { remote ->
                    if (remote != null) {
                        val local = localProfileStore.getCachedProfile(currentUserId)
                        val pending = localProfileStore.hasPendingSync(currentUserId)
                        if (pending && local != null) {
                            val merged = ProfileSyncMerger.merge(
                                local = local,
                                remote = remote,
                                hasPendingLocalChanges = true,
                                fallbackUid = currentUserId
                            ) ?: remote
                            val syncRes = repository.syncMergedProfileToCloud(merged)
                            localProfileStore.saveProfile(
                                merged,
                                markPendingSync = syncRes.isFailure
                            )
                        } else {
                            localProfileStore.saveProfile(remote, markPendingSync = false)
                        }
                    }
                }
        }
        viewModelScope.launch {
            gameSettings.collect { settings ->
                combatAudioEngine.volume = settings.effectiveSfxVolume()
                voiceEngine.setOutputVolume(settings.effectiveVoiceVolume())
            }
        }
        voiceEngine.setSpeakingListener { isSpeaking ->
            val match = _activeMatch.value
            val sim = _activeSimulation.value
            if (match != null && sim != null) {
                viewModelScope.launch {
                    seqCounter++
                    repository.publishMatchPlayerState(
                        matchId = match.id,
                        userId = currentUserId,
                        weaponId = sim.activeWeapon().id,
                        x = sim.playerX.toDouble(),
                        y = sim.playerY.toDouble(),
                        z = sim.playerZ.toDouble(),
                        yaw = sim.playerYaw.toDouble(),
                        hp = if (sim.hp > 0) ((sim.hp + 1) / 2).coerceIn(1, 100) else 0,
                        armor = sim.armor,
                        kills = sim.kills,
                        alive = sim.hp > 0,
                        voiceActive = isSpeaking,
                        voiceMuted = !voiceEngine.state.value.micEnabled,
                        seq = seqCounter
                    )
                }
            }
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun updateGameSettings(transform: (GameSettings) -> GameSettings) {
        val updated = transform(gameSettings.value)
        combatAudioEngine.volume = updated.effectiveSfxVolume()
        voiceEngine.setOutputVolume(updated.effectiveVoiceVolume())
        viewModelScope.launch {
            settingsRepository.saveSettings(updated)
        }
    }

    fun resetGameSettings() {
        val defaults = GameSettings()
        combatAudioEngine.volume = defaults.effectiveSfxVolume()
        voiceEngine.setOutputVolume(defaults.effectiveVoiceVolume())
        viewModelScope.launch {
            settingsRepository.resetDefaults()
        }
    }

    fun testCombatSfx() {
        combatAudioEngine.playGunshot()
    }

    fun selectMode(mode: String) {
        _selectedMode.value = mode
    }

    fun selectMap(mapName: String) {
        _selectedMap.value = mapName
    }

    private fun currentBaselineProfile(): PlayerProfile {
        return (profileState.value as? UiState.Success)?.data
            ?: ProfileSyncMerger.sanitizeProfile(
                PlayerProfile(
                    id = currentUserId,
                    userId = currentUserId,
                    callsign = initialDisplayName?.trim()?.take(18)?.ifBlank { "Striker" } ?: "Striker"
                ),
                fallbackUid = currentUserId
            )
    }

    fun completeOnboarding(nickname: String, experienceTier: String) {
        viewModelScope.launch {
            val clean = nickname.trim().take(24).let { if (it.length < 2) "Striker" else it }
            val current = currentBaselineProfile()
            val res = repository.updateCallsign(currentUserId, clean)
            localProfileStore.saveProfile(
                current.copy(callsign = clean),
                markPendingSync = res.isFailure
            )
            localProfileStore.markOnboardingCompleted(currentUserId, experienceTier)
            _bannerMessage.value = "Welcome $clean ($experienceTier)!"
        }
    }

    fun updateCallsign(newCallsign: String) {
        viewModelScope.launch {
            val clean = newCallsign.trim().take(24)
            if (clean.length !in 2..24) {
                _bannerMessage.value = "Callsign must be 2 to 24 characters"
                return@launch
            }
            val current = currentBaselineProfile()
            val res = repository.updateCallsign(currentUserId, clean)
            localProfileStore.saveProfile(
                current.copy(callsign = clean),
                markPendingSync = res.isFailure
            )
            _bannerMessage.value = if (res.isSuccess) "Callsign saved" else "Callsign saved locally (will sync online)"
        }
    }

    fun onSkinAction(skin: CharacterSkin, profile: PlayerProfile) {
        viewModelScope.launch {
            if (skin.id in profile.unlockedSkins) {
                val res = repository.equipSkin(currentUserId, skin.id)
                localProfileStore.saveProfile(
                    profile.copy(equippedSkinId = skin.id),
                    markPendingSync = res.isFailure
                )
                _bannerMessage.value = if (res.isSuccess) "${skin.name} equipped!" else "${skin.name} saved locally"
            } else {
                if (profile.bpCoins < skin.unlockCostBp) {
                    _bannerMessage.value = "Need ${skin.unlockCostBp} BP Coins to unlock ${skin.name}"
                    return@launch
                }
                val res = repository.unlockAndEquipSkin(
                    userId = currentUserId,
                    skinId = skin.id,
                    currentUnlocked = profile.unlockedSkins,
                    currentBp = profile.bpCoins,
                    costBp = skin.unlockCostBp
                )
                val updatedSkins = (profile.unlockedSkins + skin.id).distinct().take(10)
                localProfileStore.saveProfile(
                    profile.copy(
                        unlockedSkins = updatedSkins,
                        equippedSkinId = skin.id,
                        bpCoins = (profile.bpCoins - skin.unlockCostBp).coerceAtLeast(0L)
                    ),
                    markPendingSync = res.isFailure
                )
                _bannerMessage.value = if (res.isSuccess) "Unlocked & equipped ${skin.name}!" else "Unlocked ${skin.name} (saved locally)"
            }
        }
    }

    fun equipWeapon(weapon: WeaponSpec) {
        viewModelScope.launch {
            val current = currentBaselineProfile()
            val res = repository.equipWeapon(currentUserId, weapon.id)
            localProfileStore.saveProfile(
                current.copy(equippedWeaponId = weapon.id),
                markPendingSync = res.isFailure
            )
            _bannerMessage.value = if (res.isSuccess) "${weapon.name} set as primary loadout" else "${weapon.name} saved locally"
        }
    }

    fun runAntiCheatScan(logToCloud: Boolean = true) {
        val report = antiCheatEngine.runFullScan()
        _antiCheatReport.value = report
        if (logToCloud) {
            viewModelScope.launch {
                val failed = report.checks.firstOrNull { !it.passed }
                repository.logSecurityEvent(
                    userId = currentUserId,
                    eventType = "INTEGRITY_SCAN",
                    severity = if (failed == null) "CLEAR" else "WARNING",
                    details = failed?.detail ?: "All 5 Apex Shield checks passed (${report.integrityHash.take(10)})",
                    trustScore = report.trustScore.toLong(),
                    trustDelta = if (failed == null) 0L else -10L
                )
            }
        }
    }

    fun dropIntoMatch(profile: PlayerProfile, existingMatch: MatchRoom? = null) {
        if (_isLaunchingMatch.value) return
        _isLaunchingMatch.value = true
        resultRecordedForCurrentMatch = false
        seqCounter = 1L

        viewModelScope.launch {
            val report = antiCheatEngine.runFullScan()
            _antiCheatReport.value = report
            if (report.trustScore < 40) {
                _bannerMessage.value = "Apex Shield blocked matchmaking due to integrity violation"
                _isLaunchingMatch.value = false
                return@launch
            }

            val matchResult = if (existingMatch != null) {
                if (currentUserId in existingMatch.memberUids) {
                    Result.success(existingMatch)
                } else {
                    repository.joinMatch(
                        matchRoom = existingMatch,
                        userId = currentUserId,
                        callsign = profile.callsign,
                        skinId = profile.equippedSkinId,
                        weaponId = profile.equippedWeaponId
                    )
                }
            } else {
                repository.createMatch(
                    hostId = currentUserId,
                    callsign = profile.callsign,
                    skinId = profile.equippedSkinId,
                    weaponId = profile.equippedWeaponId,
                    mode = _selectedMode.value,
                    mapName = _selectedMap.value
                )
            }

            matchResult.fold(
                onSuccess = { room ->
                    val skin = SkinCatalog.byId(profile.equippedSkinId)
                    val weapon = WeaponCatalog.byId(profile.equippedWeaponId)
                    val sim = BattleSimulation(
                        localUserId = currentUserId,
                        localCallsign = profile.callsign,
                        localSkin = skin,
                        initialWeapon = weapon,
                        antiCheatEngine = antiCheatEngine,
                        audioEngine = combatAudioEngine,
                        mapName = room.mapName
                    )
                    _activeMatch.value = room
                    _activeSimulation.value = sim
                    _hudState.value = sim.snapshotHudState()
                    startMatchSyncLoops(room, sim)
                    if (room.hostId == currentUserId) {
                        repository.updateMatchState(room.id, "active", 140.0)
                    }
                    if (voiceEngine.state.value.hasPermission && voiceEngine.state.value.micEnabled) {
                        voiceEngine.startEngine()
                    }
                },
                onFailure = { err ->
                    _bannerMessage.value = err.message ?: "Unable to join battle royale match"
                }
            )
            _isLaunchingMatch.value = false
        }
    }

    private fun startMatchSyncLoops(room: MatchRoom, sim: BattleSimulation) {
        matchPlayersJob?.cancel()
        matchCommsJob?.cancel()
        matchSyncJob?.cancel()

        matchPlayersJob = viewModelScope.launch {
            repository.observeMatchPlayers(room.id)
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.w(TAG, "Match players stream ended: ${e.message}")
                }
                .collect { players ->
                    _remotePlayers.value = players
                    sim.syncRemotePlayers(players)
                }
        }

        matchCommsJob = viewModelScope.launch {
            repository.observeMatchComms(room.id)
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.w(TAG, "Match comms stream ended: ${e.message}")
                }
                .collect { comms ->
                    _matchComms.value = comms
                }
        }

        matchSyncJob = viewModelScope.launch {
            while (isActive && _activeMatch.value != null) {
                delay(450L)
                seqCounter++
                val hud = sim.snapshotHudState()
                repository.publishMatchPlayerState(
                    matchId = room.id,
                    userId = currentUserId,
                    weaponId = hud.primaryWeapon.id,
                    x = hud.playerX.toDouble(),
                    y = sim.playerY.toDouble(),
                    z = hud.playerZ.toDouble(),
                    yaw = hud.playerYaw.toDouble(),
                    hp = if (hud.hp > 0) ((hud.hp + 1) / 2).coerceIn(1, 100) else 0,
                    armor = hud.armor,
                    kills = hud.kills,
                    alive = hud.hp > 0,
                    voiceActive = voiceEngine.state.value.isSpeaking,
                    voiceMuted = !voiceEngine.state.value.micEnabled,
                    seq = seqCounter
                )

                if ((hud.phase == GamePhase.VICTORY || hud.phase == GamePhase.ELIMINATED) && !resultRecordedForCurrentMatch) {
                    resultRecordedForCurrentMatch = true
                    val won = hud.phase == GamePhase.VICTORY
                    val bpEarned = 120L + (hud.kills * 65L) + if (won) 450L else 0L
                    val rpDelta = if (won) 45L + (hud.kills * 5L) else (hud.kills * 4L) - 5L
                    persistMatchStats(hud.kills, won, bpEarned, rpDelta)
                    if (won) {
                        repository.finishMatch(room.id, currentUserId)
                    }
                    runAntiCheatScan(logToCloud = true)
                }
            }
        }
    }

    private suspend fun persistMatchStats(kills: Int, won: Boolean, bpEarned: Long, rpDelta: Long) {
        val base = currentBaselineProfile()
        val res = repository.recordMatchResult(
            userId = currentUserId,
            kills = kills,
            won = won,
            bpEarned = bpEarned,
            rpDelta = rpDelta,
            fallbackBaseline = base
        )
        val newMatches = (base.matchesPlayed + 1L).coerceIn(1L, 1_000_000L)
        val newWins = (base.wins + if (won) 1L else 0L).coerceIn(0L, newMatches)
        localProfileStore.saveProfile(
            base.copy(
                matchesPlayed = newMatches,
                wins = newWins,
                totalKills = (base.totalKills + kills.toLong().coerceAtLeast(0L)).coerceIn(0L, 5_000_000L),
                bpCoins = (base.bpCoins + bpEarned).coerceIn(0L, 10_000_000L),
                rankPoints = (base.rankPoints + rpDelta).coerceIn(0L, 1_000_000L)
            ),
            markPendingSync = res.isFailure
        )
    }

    fun onHudTick(hud: BattleHudState) {
        _hudState.value = hud
    }

    fun sendQuickCallout(calloutType: String, message: String, callsign: String) {
        val room = _activeMatch.value ?: return
        viewModelScope.launch {
            repository.sendCommCallout(room.id, currentUserId, callsign, calloutType, message)
        }
    }

    fun leaveMatch() {
        val room = _activeMatch.value
        val sim = _activeSimulation.value
        matchSyncJob?.cancel()
        matchPlayersJob?.cancel()
        matchCommsJob?.cancel()
        voiceEngine.stopAll()

        if (room != null && sim != null && !resultRecordedForCurrentMatch) {
            resultRecordedForCurrentMatch = true
            val bpEarned = 60L + (sim.kills * 45L)
            val kills = sim.kills
            viewModelScope.launch {
                persistMatchStats(kills = kills, won = false, bpEarned = bpEarned, rpDelta = kills * 3L)
            }
        }
        _activeSimulation.value = null
        _activeMatch.value = null
        _remotePlayers.value = emptyList()
        _matchComms.value = emptyList()
    }

    override fun onCleared() {
        super.onCleared()
        matchSyncJob?.cancel()
        matchPlayersJob?.cancel()
        matchCommsJob?.cancel()
        voiceEngine.stopAll()
    }

    private companion object {
        const val TAG = "ApexVM"
    }
}
