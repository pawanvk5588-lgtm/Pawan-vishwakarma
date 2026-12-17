package com.example.ui.screens

import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.KeyboardDoubleArrowDown
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Paragliding
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.data.model.MatchComm
import com.example.data.model.MatchRoom
import com.example.game.BattleHudState
import com.example.game.BattleRenderer3D
import com.example.game.BattleSimulation
import com.example.game.GamePhase
import com.example.game.MultisampleConfigChooser
import com.example.settings.GameSettings
import com.example.ui.components.GameSettingsDialog
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmberGold
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.TacticalEmerald
import com.example.voice.VoiceUiState
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun BattleArenaScreen(
    matchRoom: MatchRoom,
    simulation: BattleSimulation,
    hudState: BattleHudState,
    voiceState: VoiceUiState,
    gameSettings: GameSettings,
    comms: List<MatchComm>,
    onHudTick: (BattleHudState) -> Unit,
    onToggleMic: () -> Unit,
    onTogglePttMode: () -> Unit,
    onPttHoldChange: (Boolean) -> Unit,
    onSendCallout: (String, String) -> Unit,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onResetSettings: () -> Unit,
    onTestSfx: () -> Unit,
    onExitMatch: () -> Unit
) {
    var showSettings by remember { mutableStateOf(false) }

    BackHandler {
        if (showSettings) {
            showSettings = false
        } else {
            onExitMatch()
        }
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestSettings by rememberUpdatedState(gameSettings)
    val latestIsAds by rememberUpdatedState(hudState.isAds)

    val renderer = remember(simulation) {
        BattleRenderer3D(simulation, onHudTick)
    }
    SideEffect {
        renderer.graphicsQuality = gameSettings.graphicsQuality
    }

    val glView = remember(simulation) {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            setEGLConfigChooser(
                MultisampleConfigChooser(
                    translucent = false,
                    maxSamples = if (gameSettings.graphicsQuality.msaaPreferred) 2 else 0
                )
            )
            preserveEGLContextOnPause = true
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.onPause()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        // 1. Live 60FPS OpenGL ES 3D Viewport
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Camera Aim Touch-Drag Layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(simulation) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val s = latestSettings
                        val baseSensitivity = if (latestIsAds) {
                            0.18f * s.adsSensitivity
                        } else {
                            0.24f * s.aimSensitivity
                        }
                        val ySign = if (s.invertYAxis) 1f else -1f
                        simulation.rotateCamera(
                            deltaYaw = dragAmount.x * baseSensitivity,
                            deltaPitch = dragAmount.y * baseSensitivity * 0.75f * ySign
                        )
                    }
                }
        )

        // 3. Damage / Outside-Zone Crimson Edge Overlay
        if (hudState.tookDamageAlpha > 0.02f || hudState.outsideZone) {
            val edgeAlpha = maxOf(
                hudState.tookDamageAlpha * 0.45f,
                if (hudState.outsideZone) 0.25f else 0f
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(14.dp, CrimsonDanger.copy(alpha = edgeAlpha))
            )
        }

        // 4. Center Crosshair (Red Lock-On), Hit Marker & Floating Damage Popups
        if (hudState.phase == GamePhase.COMBAT) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(48.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val onTarget = hudState.isCrosshairOnTarget
                    val gap = if (hudState.isAds) 4.5f else if (onTarget) 6.5f else 9f
                    val arm = if (hudState.isAds) 10f else 14f
                    val c = if (onTarget) CrimsonDanger else Color.White.copy(alpha = 0.90f)
                    val stroke = if (onTarget) 3.2f else 2.5f
                    drawLine(c, Offset(cx - gap - arm, cy), Offset(cx - gap, cy), strokeWidth = stroke)
                    drawLine(c, Offset(cx + gap, cy), Offset(cx + gap + arm, cy), strokeWidth = stroke)
                    drawLine(c, Offset(cx, cy - gap - arm), Offset(cx, cy - gap), strokeWidth = stroke)
                    drawLine(c, Offset(cx, cy + gap), Offset(cx, cy + gap + arm), strokeWidth = stroke)
                    drawCircle(
                        color = if (onTarget) CrimsonDanger else SolarOrange,
                        radius = if (onTarget) 3.4f else 2.5f,
                        center = Offset(cx, cy)
                    )

                    if (hudState.hitMarkerAlpha > 0.05f) {
                        val hm = CrimsonDanger.copy(alpha = hudState.hitMarkerAlpha)
                        drawLine(hm, Offset(cx - 13f, cy - 13f), Offset(cx - 4f, cy - 4f), strokeWidth = 3.8f)
                        drawLine(hm, Offset(cx + 4f, cy - 4f), Offset(cx + 13f, cy - 13f), strokeWidth = 3.8f)
                        drawLine(hm, Offset(cx - 13f, cy + 13f), Offset(cx - 4f, cy + 4f), strokeWidth = 3.8f)
                        drawLine(hm, Offset(cx + 4f, cy + 4f), Offset(cx + 13f, cy + 13f), strokeWidth = 3.8f)
                    }
                }

                // Floating Free Fire-style Damage Numbers (Red Headshot / White-Gold Body)
                hudState.damagePopups.forEach { popup ->
                    val progress = (popup.ageSeconds / 0.85f).coerceIn(0f, 1f)
                    val alpha = (1f - progress * progress).coerceIn(0f, 1f)
                    val xShift = ((popup.id % 3L).toInt() - 1) * 22
                    val yRise = (-34f - progress * 54f).toInt()
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .offset(x = xShift.dp, y = yRise.dp)
                            .alpha(alpha)
                    ) {
                        if (popup.isHeadshot) {
                            Text(
                                text = "HEADSHOT!",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmberGold
                            )
                        }
                        Text(
                            text = "-${popup.amount}",
                            style = if (popup.isHeadshot) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (popup.isHeadshot) CrimsonDanger else Color.White
                        )
                    }
                }
            }
        }

        // 5. Tactical HUD Overlay (Safe Area Padded)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(12.dp)
        ) {
            // Top Left: Minimap Radar + Safe Zone Info
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TacticalMinimap(hudState = hudState)
                Surface(
                    color = GunmetalSurface.copy(alpha = 0.84f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, EmberGold.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "LOC: ${hudState.currentPoi.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = EmberGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    color = GunmetalSurface.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (hudState.outsideZone) CrimsonDanger else ElectricCyan.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = if (hudState.outsideZone) "OUTSIDE SAFE ZONE!" else "ZONE ${hudState.zoneRadius.toInt()}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hudState.outsideZone) CrimsonDanger else ElectricCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (hudState.killFeed.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        hudState.killFeed.take(3).forEach { entry ->
                            Surface(
                                color = ObsidianBg.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "${entry.killer} [${entry.weapon}] ${entry.victim}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.isPlayerInvolved) EmberGold else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Top Center: Alive / Kills / Anti-Cheat Shield / Status Banner
            Column(
                modifier = Modifier.align(Alignment.TopCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudCounterPill("ALIVE", "${hudState.aliveCount}/${hudState.totalCount}", SolarOrange)
                    HudCounterPill("KILLS", "${hudState.kills}", EmberGold)
                    if (gameSettings.showFpsCounter) {
                        val fpsColor = when {
                            hudState.fps >= 45 -> TacticalEmerald
                            hudState.fps >= 28 -> EmberGold
                            else -> CrimsonDanger
                        }
                        HudCounterPill(gameSettings.graphicsQuality.label, "${hudState.fps} FPS", fpsColor)
                    }
                    Surface(
                        color = GunmetalSurface.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TacticalEmerald.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Shield, "Anti-Cheat Active", tint = TacticalEmerald, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("SHIELD", style = MaterialTheme.typography.labelSmall, color = TacticalEmerald)
                        }
                    }
                }

                TacticalCompassPill(playerYaw = hudState.playerYaw)

                if (hudState.phase == GamePhase.SKY_DROP) {
                    val dropStage = when {
                        !hudState.ejectedFromPlane -> "ON DROPSHIP • TAP EJECT"
                        hudState.isParachuteOpen -> "GLIDING"
                        else -> "FREE FALL"
                    }
                    Surface(
                        color = ElectricCyan.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ElectricCyan)
                    ) {
                        Text(
                            text = "ALT ${hudState.altitudeMeters}m • $dropStage",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                hudState.streakBanner?.let { streak ->
                    Surface(
                        color = CrimsonDanger.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, EmberGold)
                    ) {
                        Text(
                            text = streak,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmberGold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                        )
                    }
                }

                hudState.statusBanner?.let { banner ->
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, EmberGold.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.labelLarge,
                            color = EmberGold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                comms.firstOrNull()?.let { latest ->
                    Surface(
                        color = GunmetalSurface.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "${latest.callsign}: ${latest.message}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Top Right: Squad Voice Chat Controls + Exit Match
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = GunmetalSurface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (voiceState.micEnabled) TacticalEmerald else SlateBorder
                        ),
                        modifier = Modifier.testTag("arena_voice_toggle")
                    ) {
                        Row(
                            modifier = Modifier
                                .clickable { onToggleMic() }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (voiceState.micEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                                contentDescription = "Toggle Squad Voice",
                                tint = if (voiceState.micEnabled) TacticalEmerald else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (voiceState.micEnabled) {
                                    if (voiceState.pushToTalkMode) "PTT" else "MIC ON"
                                } else "MUTE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (voiceState.micEnabled) TacticalEmerald else Color.White
                            )
                            if (voiceState.isSpeaking) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = "Speaking",
                                    tint = TacticalEmerald,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        color = GunmetalSurface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("arena_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "In-Game Settings",
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        color = GunmetalSurface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        IconButton(
                            onClick = onExitMatch,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("exit_match_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = "Leave match",
                                tint = CrimsonDanger,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Quick Radio Callouts + PTT toggle
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    QuickRadioChip("PTT") { onTogglePttMode() }
                    QuickRadioChip("ENEMY!") { onSendCallout("ENEMY", "Enemy spotted near zone!") }
                    QuickRadioChip("HEAL") { onSendCallout("MEDKIT", "Need medkit / cover!") }
                }

                if (voiceState.micEnabled && voiceState.pushToTalkMode) {
                    Surface(
                        color = if (voiceState.pttHeld) TacticalEmerald else ElectricCyan.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TacticalEmerald),
                        modifier = Modifier.pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown()
                                onPttHoldChange(true)
                                while (true) {
                                    val evt = awaitPointerEvent()
                                    if (evt.changes.none { it.pressed }) break
                                }
                                onPttHoldChange(false)
                            }
                        }
                    ) {
                        Text(
                            text = if (voiceState.pttHeld) "TRANSMITTING..." else "HOLD TO TALK",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (voiceState.pttHeld) ObsidianBg else Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            val moveClusterAlign = if (gameSettings.leftHandedLayout) Alignment.BottomEnd else Alignment.BottomStart
            val combatClusterAlign = if (gameSettings.leftHandedLayout) Alignment.BottomStart else Alignment.BottomEnd
            val hudAlpha = gameSettings.hudOpacity.coerceIn(0.45f, 1.0f)

            // Movement Thumbstick + Medkit + Gloo Wall + Frag Grenade
            Row(
                modifier = Modifier
                    .align(moveClusterAlign)
                    .alpha(hudAlpha),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VirtualThumbstick(
                    sizeScale = gameSettings.joystickSizeScale,
                    onMove = { mx, my ->
                        simulation.inputMoveX = mx
                        simulation.inputMoveY = my
                    }
                )
                if (hudState.phase == GamePhase.COMBAT) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TacticalCircleAction(
                                icon = Icons.Filled.Shield,
                                label = "GLOO x${hudState.glooWalls}",
                                tint = if (hudState.glooWalls > 0) ElectricCyan else Color.White.copy(alpha = 0.35f),
                                onClick = { simulation.deployGlooWall() },
                                testTag = "gloo_wall_button"
                            )
                            TacticalCircleAction(
                                icon = Icons.Filled.LocalFireDepartment,
                                label = "FRAG x${hudState.fragGrenades}",
                                tint = if (hudState.fragGrenades > 0) SolarOrange else Color.White.copy(alpha = 0.35f),
                                onClick = { simulation.throwFragGrenade() },
                                testTag = "frag_grenade_button"
                            )
                        }
                        Surface(
                            color = GunmetalSurface.copy(alpha = 0.86f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, TacticalEmerald),
                            modifier = Modifier
                                .size(54.dp)
                                .clickable { simulation.useMedkit() }
                                .testTag("medkit_button")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Healing,
                                    contentDescription = "Use Medkit",
                                    tint = TacticalEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "x${hudState.medkits}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Center: HP / Armor Bars & Active Weapon + Ammo
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(220.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                hudState.nearbyLootHint?.let { hint ->
                    Surface(
                        color = TacticalEmerald.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, TacticalEmerald)
                    ) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalEmerald,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                if (hudState.phase == GamePhase.COMBAT) {
                    Surface(
                        color = GunmetalSurface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { simulation.swapWeapon() }
                            .testTag("weapon_swap_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = hudState.primaryWeapon.takeIf { hudState.activeSlot == 0 }?.name
                                        ?: hudState.secondaryWeapon.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmberGold
                                )
                                Text(
                                    text = if (hudState.isReloading) "RELOADING..." else "${hudState.ammoInMag} / ${hudState.reserveAmmo}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = "Swap weapon",
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Free Fire EP + HP + Vest Armor Progress Bars
                Surface(
                    color = GunmetalSurface.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "EP ${hudState.ep}/${hudState.maxEp}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmberGold
                            )
                            Text(
                                text = "VEST LV.${hudState.armorLevel} (${hudState.armor})",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (hudState.ep / hudState.maxEp.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f) },
                            color = EmberGold,
                            trackColor = SlateBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                        )
                        LinearProgressIndicator(
                            progress = { (hudState.armor / 100f).coerceIn(0f, 1f) },
                            color = ElectricCyan,
                            trackColor = SlateBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.5.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "HP ${hudState.hp}/${hudState.maxHp}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            if (hudState.isDashing) {
                                Text(
                                    text = "AURA ACTIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmberGold
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (hudState.hp / hudState.maxHp.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f) },
                            color = if (hudState.hp > 70) TacticalEmerald else CrimsonDanger,
                            trackColor = SlateBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                        )
                    }
                }
            }

            // Combat Action Cluster: Fire, ADS Scope, Jump / Deploy Chute, Reload
            Row(
                modifier = Modifier
                    .align(combatClusterAlign)
                    .alpha(hudAlpha),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = if (gameSettings.leftHandedLayout) Alignment.Start else Alignment.End
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hudState.phase == GamePhase.COMBAT) {
                            TacticalCircleAction(
                                icon = Icons.Filled.Bolt,
                                label = if (hudState.dashCooldownProgress >= 0.99f) "AURA" else "${(hudState.dashCooldownProgress * 100).toInt()}%",
                                tint = if (hudState.isDashing) SolarOrange else if (hudState.dashCooldownProgress >= 0.99f) EmberGold else Color.White.copy(alpha = 0.45f),
                                onClick = { simulation.triggerDash() },
                                testTag = "dash_button"
                            )
                            TacticalCircleAction(
                                icon = Icons.Filled.KeyboardDoubleArrowDown,
                                label = "CRCH",
                                tint = if (hudState.isCrouching) EmberGold else Color.White,
                                onClick = { simulation.toggleCrouch() },
                                testTag = "crouch_button"
                            )
                            TacticalCircleAction(
                                icon = Icons.Filled.Refresh,
                                label = "RLD",
                                tint = Color.White,
                                onClick = { simulation.startReload() },
                                testTag = "reload_button"
                            )
                            TacticalCircleAction(
                                icon = Icons.Filled.CenterFocusStrong,
                                label = "ADS",
                                tint = if (hudState.isAds) SolarOrange else ElectricCyan,
                                onClick = { simulation.toggleAds() },
                                testTag = "ads_button"
                            )
                        }
                        TacticalCircleAction(
                            icon = if (hudState.phase == GamePhase.SKY_DROP) Icons.Filled.Paragliding else Icons.Filled.ArrowUpward,
                            label = if (hudState.phase == GamePhase.SKY_DROP) "DROP" else "JMP",
                            tint = EmberGold,
                            onClick = { simulation.jumpOrDeployChute() },
                            testTag = "jump_button"
                        )
                    }

                    if (hudState.phase == GamePhase.COMBAT) {
                        val fireSize = (78f * gameSettings.fireButtonSizeScale).dp
                        // Hold-to-Fire Trigger Button
                        Surface(
                            color = SolarOrange.copy(alpha = 0.90f),
                            shape = CircleShape,
                            border = BorderStroke(2.dp, EmberGold),
                            modifier = Modifier
                                .size(fireSize)
                                .pointerInput(simulation) {
                                    awaitEachGesture {
                                        awaitFirstDown()
                                        simulation.inputFiring = true
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            if (event.changes.none { it.pressed }) break
                                        }
                                        simulation.inputFiring = false
                                    }
                                }
                                .testTag("fire_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.GpsFixed,
                                    contentDescription = "Fire Weapon",
                                    tint = Color.White,
                                    modifier = Modifier.size((34f * gameSettings.fireButtonSizeScale).dp)
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = { simulation.jumpOrDeployChute() },
                            colors = ButtonDefaults.buttonColors(containerColor = SolarOrange, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(54.dp)
                        ) {
                            Icon(Icons.Filled.Paragliding, null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (hudState.isParachuteOpen) "GLIDING" else "EJECT / CHUTE",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // 6. Victory ("BOOYAH!") or Eliminated Post-Match Overlay
        if (hudState.phase == GamePhase.VICTORY || hudState.phase == GamePhase.ELIMINATED) {
            val won = hudState.phase == GamePhase.VICTORY
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg.copy(alpha = 0.84f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = GunmetalSurface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(2.dp, if (won) EmberGold else CrimsonDanger),
                    modifier = Modifier
                        .padding(24.dp)
                        .fillMaxWidth(0.88f)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (won) Icons.Filled.EmojiEvents else Icons.Filled.Shield,
                            contentDescription = null,
                            tint = if (won) EmberGold else CrimsonDanger,
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (won) "BOOYAH! VICTORY ROYALE" else "ELIMINATED • #${hudState.placement}",
                            style = MaterialTheme.typography.headlineLarge,
                            color = if (won) EmberGold else Color.White,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            ResultStat("KILLS", "${hudState.kills}")
                            ResultStat("DAMAGE", "${hudState.damageDealt}")
                            ResultStat("TIME", "${hudState.elapsedSeconds}s")
                            ResultStat("BP EARNED", "+${120 + hudState.kills * 65 + if (won) 450 else 0}")
                        }
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = onExitMatch,
                            colors = ButtonDefaults.buttonColors(containerColor = SolarOrange, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text("RETURN TO LOBBY", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        if (showSettings) {
            GameSettingsDialog(
                settings = gameSettings,
                onUpdateSettings = onUpdateSettings,
                onResetDefaults = onResetSettings,
                onTestSfx = onTestSfx,
                onDismiss = { showSettings = false }
            )
        }
    }
}

@Composable
private fun HudCounterPill(label: String, value: String, accent: Color) {
    Surface(
        color = GunmetalSurface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(5.dp))
            Text(value, style = MaterialTheme.typography.labelLarge, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun QuickRadioChip(text: String, onClick: () -> Unit) {
    Surface(
        color = GunmetalSurface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun TacticalCompassPill(playerYaw: Float) {
    val deg = ((playerYaw % 360f) + 360f) % 360f
    val cardinal = when {
        deg < 22.5f || deg >= 337.5f -> "N"
        deg < 67.5f -> "NE"
        deg < 112.5f -> "E"
        deg < 157.5f -> "SE"
        deg < 202.5f -> "S"
        deg < 247.5f -> "SW"
        deg < 292.5f -> "W"
        else -> "NW"
    }
    Surface(
        color = ObsidianBg.copy(alpha = 0.72f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Text(
            text = "$cardinal • ${deg.toInt()}°",
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun TacticalCircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Surface(
        color = GunmetalSurface.copy(alpha = 0.85f),
        shape = CircleShape,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.65f)),
        modifier = Modifier
            .size(54.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clickable { onClick() }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ResultStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = EmberGold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TacticalMinimap(hudState: BattleHudState) {
    Surface(
        color = ObsidianBg.copy(alpha = 0.78f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.size(96.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val worldScale = (size.minDimension / 2f) / 150f

            // Island circle
            drawCircle(
                color = Color(0xFF1E3A2F),
                radius = 140f * worldScale,
                center = center
            )

            // Safe zone ring
            drawCircle(
                color = ElectricCyan,
                radius = (hudState.zoneRadius * worldScale).coerceAtLeast(4f),
                center = center,
                style = Stroke(width = 2.5f)
            )

            // Loot, Airdrop & Opponent blips
            hudState.minimapBlips.forEach { blip ->
                val bx = center.x + blip.x * worldScale
                val by = center.y + blip.z * worldScale
                when {
                    blip.isAirdrop -> {
                        drawCircle(color = EmberGold, radius = 5.2f, center = Offset(bx, by))
                        drawCircle(color = CrimsonDanger, radius = 2.6f, center = Offset(bx, by))
                    }
                    blip.isLoot -> {
                        drawCircle(color = EmberGold.copy(alpha = 0.7f), radius = 1.8f, center = Offset(bx, by))
                    }
                    blip.isTeammateOrHuman -> {
                        drawCircle(color = TacticalEmerald, radius = 3.2f, center = Offset(bx, by))
                    }
                    else -> {
                        drawCircle(color = CrimsonDanger, radius = 3.0f, center = Offset(bx, by))
                    }
                }
            }

            // Local Player
            val px = center.x + hudState.playerX * worldScale
            val py = center.y + hudState.playerZ * worldScale
            drawCircle(color = Color.White, radius = 4.2f, center = Offset(px, py))
            val yawRad = Math.toRadians(hudState.playerYaw.toDouble()).toFloat()
            drawLine(
                color = SolarOrange,
                start = Offset(px, py),
                end = Offset(px + sin(yawRad) * 9f, py - cos(yawRad) * 9f),
                strokeWidth = 2.5f
            )
        }
    }
}

@Composable
private fun VirtualThumbstick(
    sizeScale: Float = 1.0f,
    onMove: (Float, Float) -> Unit
) {
    var knobX by remember { mutableFloatStateOf(0f) }
    var knobY by remember { mutableFloatStateOf(0f) }
    val clampedScale = sizeScale.coerceIn(0.75f, 1.35f)
    val baseSize = (116f * clampedScale).dp
    val knobRadiusDp = (24f * clampedScale).dp

    Box(
        modifier = Modifier
            .size(baseSize)
            .clip(CircleShape)
            .background(GunmetalSurface.copy(alpha = 0.55f))
            .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .pointerInput(clampedScale) {
                val maxRadius = size.width * 0.36f
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    fun updateFromPos(pos: Offset) {
                        val dx = pos.x - center.x
                        val dy = pos.y - center.y
                        val dist = hypot(dx, dy).coerceAtLeast(0.001f)
                        val clamped = dist.coerceAtMost(maxRadius)
                        knobX = (dx / dist) * clamped
                        knobY = (dy / dist) * clamped
                        onMove(knobX / maxRadius, -knobY / maxRadius)
                    }
                    updateFromPos(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        updateFromPos(change.position)
                    }
                    knobX = 0f
                    knobY = 0f
                    onMove(0f, 0f)
                }
            }
            .testTag("virtual_thumbstick"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f + knobX, size.height / 2f + knobY)
            val rPx = knobRadiusDp.toPx()
            drawCircle(
                color = SolarOrange.copy(alpha = 0.85f),
                radius = rPx,
                center = c
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.6f),
                radius = rPx,
                center = c,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}
