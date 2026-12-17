package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MatchRoom
import com.example.data.model.PlayerProfile
import com.example.data.model.SkinCatalog
import com.example.data.model.WeaponCatalog
import com.example.security.AntiCheatReport
import com.example.ui.components.CharacterPreview3D
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmberGold
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.GunmetalVariant
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.TacticalEmerald
import com.example.ui.viewmodel.UiState
import com.example.voice.VoiceUiState

@Composable
fun LobbyScreen(
    profileState: UiState<PlayerProfile>,
    openMatchesState: UiState<List<MatchRoom>>,
    selectedMode: String,
    selectedMap: String,
    voiceState: VoiceUiState,
    antiCheatReport: AntiCheatReport,
    isLaunchingMatch: Boolean,
    onSelectMode: (String) -> Unit,
    onSelectMap: (String) -> Unit,
    onEditCallsign: (String) -> Unit,
    onOpenSkins: () -> Unit,
    onOpenShield: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleVoiceTest: () -> Unit,
    onDropInNewMatch: (PlayerProfile) -> Unit,
    onJoinMatch: (PlayerProfile, MatchRoom) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    val profile = (profileState as? UiState.Success)?.data
    val equippedSkin = SkinCatalog.byId(profile?.equippedSkinId ?: "blaze")
    val equippedWeapon = WeaponCatalog.byId(profile?.equippedWeaponId ?: "ak47")

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = GunmetalSurface,
            title = { Text("SIGN OUT ACCOUNT?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "Your skins, BP coins, rank, and match stats stay safely saved to your Google account. Sign out only if you want to switch accounts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger, contentColor = Color.White)
                ) {
                    Text("SIGN OUT")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) { Text("STAY SIGNED IN") }
            }
        )
    }

    if (showRenameDialog && profile != null) {
        var callsignInput by remember { mutableStateOf(profile.callsign) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = GunmetalSurface,
            title = { Text("EDIT CALLSIGN", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = callsignInput,
                    onValueChange = { if (it.length <= 24) callsignInput = it },
                    label = { Text("Callsign (2-24 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditCallsign(callsignInput)
                        showRenameDialog = false
                    },
                    enabled = callsignInput.trim().length in 2..24
                ) {
                    Text("SAVE")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("CANCEL") }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // 1. Hero Lobby Art Header with Live 3D Operator Showcase & Top Telemetry
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(330.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_lobby_backdrop),
                    contentDescription = "Battle Royale Drop Zone",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    ObsidianBg.copy(alpha = 0.55f),
                                    ObsidianBg.copy(alpha = 0.35f),
                                    ObsidianBg
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top status bar: Callsign, BP, Anti-Cheat Shield, Sign Out
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = GunmetalSurface.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.clickable(enabled = profile != null) { showRenameDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(TacticalEmerald)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                val rp = profile?.rankPoints ?: 1000
                                val (rankLabel, rankColor) = when {
                                    rp >= 2900 -> "GRANDMASTER" to EmberGold
                                    rp >= 2300 -> "HEROIC" to CrimsonDanger
                                    rp >= 1800 -> "DIAMOND" to ElectricCyan
                                    rp >= 1400 -> "GOLD" to EmberGold
                                    rp >= 1100 -> "SILVER" to Color.White
                                    else -> "BRONZE" to SolarOrange
                                }
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = profile?.callsign ?: "LOADING...",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            color = rankColor.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, rankColor.copy(alpha = 0.7f)),
                                            modifier = Modifier.testTag("lobby_rank_badge")
                                        ) {
                                            Text(
                                                text = rankLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = rankColor,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "RP $rp • ${profile?.bpCoins ?: 0} BP • AUTO-SAVED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmberGold
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit callsign",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = GunmetalSurface.copy(alpha = 0.88f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, TacticalEmerald.copy(alpha = 0.5f)),
                                modifier = Modifier.clickable { onOpenShield() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = "Anti-Cheat Shield",
                                        tint = TacticalEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${antiCheatReport.trustScore}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TacticalEmerald
                                    )
                                }
                            }
                            Surface(
                                color = GunmetalSurface.copy(alpha = 0.88f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SlateBorder)
                            ) {
                                IconButton(
                                    onClick = onOpenSettings,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("lobby_settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Settings,
                                        contentDescription = "Settings",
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
                                    onClick = { showSignOutDialog = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("lobby_sign_out_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = "Sign out",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Compact Free Fire Advance Brand Strip
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, EmberGold.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_art),
                                contentDescription = "Free Fire Advance Icon",
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = "FREE FIRE ADVANCE",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmberGold
                            )
                        }
                    }

                    // Bottom hero card overlay: Live 3D Articulated Operator + Loadout Summary
                    Surface(
                        color = GunmetalSurface.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.2.dp, Color(equippedSkin.primaryColorHex).copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSkins() }
                            .testTag("lobby_hero_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 116.dp, height = 136.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.radialGradient(
                                            listOf(
                                                Color(equippedSkin.primaryColorHex).copy(alpha = 0.28f),
                                                ObsidianBg.copy(alpha = 0.92f)
                                            )
                                        )
                                    )
                            ) {
                                CharacterPreview3D(
                                    skin = equippedSkin,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Text(
                                    text = "FULL HD • 3D",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${equippedSkin.rarity} • ${equippedSkin.title.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(equippedSkin.primaryColorHex)
                                )
                                Text(
                                    text = equippedSkin.name.uppercase(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "Primary: ${equippedWeapon.name} (${equippedWeapon.category})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "WINS ${profile?.wins ?: 0}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmberGold
                                    )
                                    Text(
                                        text = "KILLS ${profile?.totalKills ?: 0}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.Checkroom,
                                contentDescription = "Customize Skins",
                                tint = ElectricCyan,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. Mode & Map Selector + Squad Voice Mic Check
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "BATTLE ROYALE MODE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                val modes = listOf(
                    Triple("SQUAD_BR", "BERMUDA • 30P", "30-Player BR + Gloo Walls"),
                    Triple("SOLO_BR", "SOLO RANKED", "30-Combatant Booyah Drop"),
                    Triple("CLASH_4V4", "CLASH SQUAD", "Fast Tactical Arena")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(modes) { (id, title, sub) ->
                        val active = selectedMode == id
                        Surface(
                            color = if (active) SolarOrange.copy(alpha = 0.2f) else GunmetalSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, if (active) SolarOrange else SlateBorder),
                            modifier = Modifier.clickable { onSelectMode(id) }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) SolarOrange else Color.White
                                )
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Map & Squad Mic Check Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val maps = listOf("Bermuda Ridge", "Neon Peak")
                    maps.forEach { map ->
                        val active = selectedMap == map
                        Surface(
                            color = if (active) ElectricCyan.copy(alpha = 0.14f) else GunmetalSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (active) ElectricCyan else SlateBorder),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectMap(map) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = null,
                                    tint = if (active) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = map,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) ElectricCyan else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Squad Voice Check Card
                Surface(
                    color = GunmetalVariant,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (voiceState.loopbackTestActive) TacticalEmerald else SlateBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleVoiceTest() }
                        .testTag("lobby_voice_test_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (voiceState.loopbackTestActive) Icons.Filled.Mic else Icons.Filled.MicOff,
                            contentDescription = "Test Squad Voice Mic",
                            tint = if (voiceState.loopbackTestActive) TacticalEmerald else ElectricCyan
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SQUAD VOICE CHAT • ${if (voiceState.loopbackTestActive) "LIVE TEST" else "TAP TO TEST MIC"}",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                            Text(
                                text = voiceState.statusLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (voiceState.loopbackTestActive) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = "Audio active",
                                tint = TacticalEmerald
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Primary DROP IN CTA
                Button(
                    onClick = { if (profile != null) onDropInNewMatch(profile) },
                    enabled = profile != null && !isLaunchingMatch,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SolarOrange,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("drop_in_button")
                ) {
                    if (isLaunchingMatch) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.White,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("VERIFYING APEX SHIELD & LAUNCHING...", style = MaterialTheme.typography.labelLarge)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("BOOYAH DROP • START 3D MATCH", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }

        // 3. Live Multiplayer Lobbies Section
        item {
            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Groups,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "LIVE MULTIPLAYER ROOMS",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                }
                Text(
                    text = "REAL-TIME SYNC",
                    style = MaterialTheme.typography.labelSmall,
                    color = TacticalEmerald
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        when (openMatchesState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ElectricCyan)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(
                        text = openMatchesState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
            is UiState.Success -> {
                val matches = openMatchesState.data
                if (matches.isEmpty()) {
                    item {
                        Surface(
                            color = GunmetalSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    tint = EmberGold
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "No open rooms yet — tap BOOYAH DROP above to host a live 30-player match!",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(matches, key = { it.id }) { room ->
                        Surface(
                            color = GunmetalSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 5.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${room.mapName} • ${room.roomCode}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Filled.VerifiedUser,
                                            contentDescription = "Anti-cheat protected room",
                                            tint = TacticalEmerald,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = "${room.mode} • ${room.playerCount}/${room.maxPlayers} Players",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan
                                    )
                                }
                                Button(
                                    onClick = { if (profile != null) onJoinMatch(profile, room) },
                                    enabled = profile != null && !isLaunchingMatch,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("JOIN", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
