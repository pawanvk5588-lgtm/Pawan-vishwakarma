package com.example

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.CombatAudioEngine
import com.example.auth.AuthScreen
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.data.firebase.ApexRepository
import com.example.data.firebase.configureFirestorePersistence
import com.example.data.local.LocalProfileStore
import com.example.security.AntiCheatEngine
import com.example.settings.GameSettingsRepository
import com.example.ui.components.GameSettingsDialog
import com.example.ui.screens.ActionLoadingScreen
import com.example.ui.screens.AntiCheatShieldScreen
import com.example.ui.screens.BattleArenaScreen
import com.example.ui.screens.BrandSplashScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.PostLoginOnboardingScreen
import com.example.ui.screens.SkinsVaultScreen
import com.example.ui.theme.ApexDropTheme
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SolarOrange
import com.example.ui.viewmodel.ApexViewModel
import com.example.voice.SquadVoiceEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ApexDropTheme {
                ApexDropApp()
            }
        }
    }
}

@Composable
fun ApexDropApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var launchStage by rememberSaveable { mutableIntStateOf(0) } // 0 = Brand Splash, 1 = Action Loading, 2 = Ready
    var loadProgress by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    LaunchedEffect(launchStage) {
        when (launchStage) {
            0 -> {
                delay(850L)
                launchStage = 1
            }
            1 -> {
                if (Firebase.auth.currentUser == null) {
                    attemptAutoSignIn(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                        onUnauthenticated = {},
                        scope = scope
                    )
                }
                val steps = 25
                for (step in 1..steps) {
                    loadProgress = step / steps.toFloat()
                    delay(55L)
                }
                launchStage = 2
            }
        }
    }

    when (launchStage) {
        0 -> BrandSplashScreen()
        1 -> ActionLoadingScreen(progress = loadProgress)
        else -> {
            val user = currentUser
            if (user == null) {
                AuthScreen(
                    runInitialAutoSignIn = false,
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                )
            } else {
                val uid = user.uid
                key(uid) {
                    AuthenticatedApexContent(
                        currentUserId = uid,
                        displayName = user.displayName,
                        userEmail = user.email
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedApexContent(
    currentUserId: String,
    displayName: String?,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ApexViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                configureFirestorePersistence(db)
                ApexViewModel(
                    repository = ApexRepository(db),
                    localProfileStore = LocalProfileStore(app.applicationContext),
                    currentUserId = currentUserId,
                    initialDisplayName = displayName,
                    initialEmail = userEmail,
                    antiCheatEngine = AntiCheatEngine(app.applicationContext),
                    voiceEngine = SquadVoiceEngine(app.applicationContext),
                    settingsRepository = GameSettingsRepository(app.applicationContext),
                    combatAudioEngine = CombatAudioEngine()
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val openMatchesState by viewModel.openMatchesState.collectAsStateWithLifecycle()
    val securityEventsState by viewModel.securityEventsState.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val selectedMap by viewModel.selectedMap.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val antiCheatReport by viewModel.antiCheatReport.collectAsStateWithLifecycle()
    val activeMatch by viewModel.activeMatch.collectAsStateWithLifecycle()
    val activeSimulation by viewModel.activeSimulation.collectAsStateWithLifecycle()
    val hudState by viewModel.hudState.collectAsStateWithLifecycle()
    val matchComms by viewModel.matchComms.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val isLaunchingMatch by viewModel.isLaunchingMatch.collectAsStateWithLifecycle()
    val gameSettings by viewModel.gameSettings.collectAsStateWithLifecycle()
    val onboardingCompleted by viewModel.onboardingCompleted.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showLobbySettings by rememberSaveable { mutableStateOf(false) }
    var pendingVoiceAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.voiceEngine.refreshPermission()
        if (granted) {
            pendingVoiceAction?.invoke()
        }
        pendingVoiceAction = null
    }

    fun withMicPermission(action: () -> Unit) {
        if (viewModel.voiceEngine.checkPermission()) {
            action()
        } else {
            pendingVoiceAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val match = activeMatch
    val sim = activeSimulation

    when {
        onboardingCompleted == null -> {
            Box(modifier = Modifier.fillMaxSize())
        }
        onboardingCompleted == false -> {
            val defaultName = (profileState as? com.example.ui.viewmodel.UiState.Success)?.data?.callsign
                ?: displayName
                ?: ""
            PostLoginOnboardingScreen(
                currentUserId = currentUserId,
                initialNickname = defaultName,
                onCompleteOnboarding = viewModel::completeOnboarding
            )
        }
        match != null && sim != null -> {
        BattleArenaScreen(
            matchRoom = match,
            simulation = sim,
            hudState = hudState,
            voiceState = voiceState,
            gameSettings = gameSettings,
            comms = matchComms,
            onHudTick = viewModel::onHudTick,
            onToggleMic = {
                withMicPermission {
                    viewModel.voiceEngine.setMicEnabled(!voiceState.micEnabled)
                }
            },
            onTogglePttMode = {
                viewModel.voiceEngine.setPushToTalkMode(!voiceState.pushToTalkMode)
            },
            onPttHoldChange = viewModel.voiceEngine::setPttHeld,
            onSendCallout = { type, msg ->
                val callsign = (profileState as? com.example.ui.viewmodel.UiState.Success)?.data?.callsign ?: "Striker"
                viewModel.sendQuickCallout(type, msg, callsign)
            },
            onUpdateSettings = viewModel::updateGameSettings,
            onResetSettings = viewModel::resetGameSettings,
            onTestSfx = viewModel::testCombatSfx,
            onExitMatch = viewModel::leaveMatch
        )
        }
        else -> {
        if (selectedTab != 0) {
            BackHandler { selectedTab = 0 }
        }

        Scaffold(
            containerColor = ObsidianBg,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar(
                    containerColor = GunmetalSurface
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Filled.SportsEsports, contentDescription = "Play") },
                        label = { Text("PLAY", style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SolarOrange,
                            selectedTextColor = SolarOrange,
                            indicatorColor = SolarOrange.copy(alpha = 0.18f),
                            unselectedIconColor = Color.White.copy(alpha = 0.65f),
                            unselectedTextColor = Color.White.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier.testTag("nav_play")
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Filled.Checkroom, contentDescription = "Skins") },
                        label = { Text("SKINS", style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SolarOrange,
                            selectedTextColor = SolarOrange,
                            indicatorColor = SolarOrange.copy(alpha = 0.18f),
                            unselectedIconColor = Color.White.copy(alpha = 0.65f),
                            unselectedTextColor = Color.White.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier.testTag("nav_skins")
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Filled.Shield, contentDescription = "Shield") },
                        label = { Text("SHIELD", style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SolarOrange,
                            selectedTextColor = SolarOrange,
                            indicatorColor = SolarOrange.copy(alpha = 0.18f),
                            unselectedIconColor = Color.White.copy(alpha = 0.65f),
                            unselectedTextColor = Color.White.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier.testTag("nav_shield")
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> LobbyScreen(
                        profileState = profileState,
                        openMatchesState = openMatchesState,
                        selectedMode = selectedMode,
                        selectedMap = selectedMap,
                        voiceState = voiceState,
                        antiCheatReport = antiCheatReport,
                        isLaunchingMatch = isLaunchingMatch,
                        onSelectMode = viewModel::selectMode,
                        onSelectMap = viewModel::selectMap,
                        onEditCallsign = viewModel::updateCallsign,
                        onOpenSkins = { selectedTab = 1 },
                        onOpenShield = { selectedTab = 2 },
                        onOpenSettings = { showLobbySettings = true },
                        onToggleVoiceTest = {
                            withMicPermission {
                                viewModel.voiceEngine.toggleLoopbackTest()
                            }
                        },
                        onDropInNewMatch = { profile -> viewModel.dropIntoMatch(profile, null) },
                        onJoinMatch = { profile, room -> viewModel.dropIntoMatch(profile, room) },
                        onSignOut = { signOut(credentialManager, scope) }
                    )
                    1 -> SkinsVaultScreen(
                        profileState = profileState,
                        onSkinAction = viewModel::onSkinAction,
                        onEquipWeapon = viewModel::equipWeapon
                    )
                    else -> AntiCheatShieldScreen(
                        report = antiCheatReport,
                        eventsState = securityEventsState,
                        onRunScan = { viewModel.runAntiCheatScan(logToCloud = true) }
                    )
                }
            }
        }
        if (showLobbySettings) {
            GameSettingsDialog(
                settings = gameSettings,
                onUpdateSettings = viewModel::updateGameSettings,
                onResetDefaults = viewModel::resetGameSettings,
                onTestSfx = viewModel::testCombatSfx,
                onDismiss = { showLobbySettings = false }
            )
        }
        }
    }
}
