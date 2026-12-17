package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.settings.GameSettings
import com.example.settings.GraphicsQuality
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmberGold
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.GunmetalVariant
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.TacticalEmerald
import kotlin.math.roundToInt

private enum class SettingsTab(val label: String, val icon: ImageVector) {
    AUDIO("AUDIO", Icons.AutoMirrored.Filled.VolumeUp),
    GRAPHICS("GRAPHICS", Icons.Filled.HighQuality),
    CONTROLS("CONTROLS", Icons.Filled.Gamepad)
}

@Composable
fun GameSettingsDialog(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onResetDefaults: () -> Unit,
    onTestSfx: () -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by rememberSaveable { mutableStateOf(SettingsTab.AUDIO) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler { onDismiss() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = GunmetalSurface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.5.dp, ElectricCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .testTag("settings_modal")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = null,
                                tint = SolarOrange,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "TACTICAL SETTINGS",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = "Audio, 3D Graphics & Touch HUD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("settings_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close Settings",
                                tint = Color.White
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Category Tabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SettingsTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Surface(
                                color = if (selected) SolarOrange.copy(alpha = 0.22f) else GunmetalVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (selected) SolarOrange else SlateBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable { activeTab = tab }
                                    .testTag("settings_tab_${tab.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) SolarOrange else Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) SolarOrange else Color.White
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Scrollable Tab Content
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (activeTab) {
                            SettingsTab.AUDIO -> AudioSettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings,
                                onTestSfx = onTestSfx
                            )
                            SettingsTab.GRAPHICS -> GraphicsSettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                            SettingsTab.CONTROLS -> ControlsSettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Footer Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onResetDefaults,
                            border = BorderStroke(1.dp, SlateBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = null,
                                tint = EmberGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "RESET",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmberGold
                            )
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SolarOrange,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("settings_done_button")
                        ) {
                            Text("DONE", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioSettingsSection(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onTestSfx: () -> Unit
) {
    SettingsToggleRow(
        title = "Mute All Game Audio",
        subtitle = "Silences combat weapons, hits, and squad voice output",
        checked = settings.muteAllAudio,
        testTag = "toggle_mute_all",
        accentColor = CrimsonDanger,
        onCheckedChange = { muted -> onUpdateSettings { it.copy(muteAllAudio = muted) } }
    )

    SettingsSliderRow(
        title = "Master Volume",
        valueText = "${(settings.masterVolume * 100).roundToInt()}%",
        value = settings.masterVolume,
        valueRange = 0f..1f,
        enabled = !settings.muteAllAudio,
        accentColor = SolarOrange,
        testTag = "slider_master_volume",
        onValueChange = { v -> onUpdateSettings { it.copy(masterVolume = v) } }
    )

    SettingsSliderRow(
        title = "Combat SFX Volume",
        valueText = "${(settings.sfxVolume * 100).roundToInt()}%",
        value = settings.sfxVolume,
        valueRange = 0f..1f,
        enabled = !settings.muteAllAudio,
        accentColor = EmberGold,
        testTag = "slider_sfx_volume",
        onValueChange = { v -> onUpdateSettings { it.copy(sfxVolume = v) } }
    )

    SettingsSliderRow(
        title = "Squad Voice Chat Volume",
        valueText = "${(settings.voiceVolume * 100).roundToInt()}%",
        value = settings.voiceVolume,
        valueRange = 0f..1f,
        enabled = !settings.muteAllAudio,
        accentColor = TacticalEmerald,
        testTag = "slider_voice_volume",
        onValueChange = { v -> onUpdateSettings { it.copy(voiceVolume = v) } }
    )

    OutlinedButton(
        onClick = onTestSfx,
        enabled = !settings.muteAllAudio,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("test_sfx_button")
    ) {
        Icon(
            imageVector = Icons.Filled.GraphicEq,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "TEST WEAPON SFX",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricCyan
        )
    }
}

@Composable
private fun GraphicsSettingsSection(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    Surface(
        color = GunmetalVariant,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "3D GRAPHICS QUALITY",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            Text(
                text = "Controls draw distance, atmospheric fog, and lighting intensity",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GraphicsQuality.entries.forEach { preset ->
                    val active = settings.graphicsQuality == preset
                    Surface(
                        color = if (active) ElectricCyan.copy(alpha = 0.22f) else ObsidianBg.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (active) ElectricCyan else SlateBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { onUpdateSettings { it.copy(graphicsQuality = preset) } }
                            .testTag("graphics_preset_${preset.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (active) ElectricCyan else Color.White
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Draw Distance: ${settings.graphicsQuality.farPlane.toInt()}m • Fog End: ${settings.graphicsQuality.fogEnd.toInt()}m • ${if (settings.graphicsQuality.msaaPreferred) "MSAA Anti-Aliasing ON" else "Performance"}",
                style = MaterialTheme.typography.labelSmall,
                color = EmberGold
            )
        }
    }

    SettingsToggleRow(
        title = "Show Live FPS Counter",
        subtitle = "Displays real-time 3D frame rate badge in top HUD",
        checked = settings.showFpsCounter,
        testTag = "toggle_show_fps",
        accentColor = TacticalEmerald,
        onCheckedChange = { show -> onUpdateSettings { it.copy(showFpsCounter = show) } }
    )
}

@Composable
private fun ControlsSettingsSection(
    settings: GameSettings,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit
) {
    SettingsSliderRow(
        title = "Camera Aim Sensitivity",
        valueText = "${(settings.aimSensitivity * 100).roundToInt()}%",
        value = settings.aimSensitivity,
        valueRange = 0.4f..2.0f,
        enabled = true,
        accentColor = SolarOrange,
        testTag = "slider_aim_sensitivity",
        onValueChange = { v -> onUpdateSettings { it.copy(aimSensitivity = v) } }
    )

    SettingsSliderRow(
        title = "ADS Scope Sensitivity",
        valueText = "${(settings.adsSensitivity * 100).roundToInt()}%",
        value = settings.adsSensitivity,
        valueRange = 0.2f..1.5f,
        enabled = true,
        accentColor = ElectricCyan,
        testTag = "slider_ads_sensitivity",
        onValueChange = { v -> onUpdateSettings { it.copy(adsSensitivity = v) } }
    )

    SettingsSliderRow(
        title = "Move Joystick Size",
        valueText = "${(settings.joystickSizeScale * 100).roundToInt()}%",
        value = settings.joystickSizeScale,
        valueRange = 0.75f..1.35f,
        enabled = true,
        accentColor = EmberGold,
        testTag = "slider_joystick_scale",
        onValueChange = { v -> onUpdateSettings { it.copy(joystickSizeScale = v) } }
    )

    SettingsSliderRow(
        title = "Fire Button Size",
        valueText = "${(settings.fireButtonSizeScale * 100).roundToInt()}%",
        value = settings.fireButtonSizeScale,
        valueRange = 0.75f..1.40f,
        enabled = true,
        accentColor = SolarOrange,
        testTag = "slider_fire_scale",
        onValueChange = { v -> onUpdateSettings { it.copy(fireButtonSizeScale = v) } }
    )

    SettingsSliderRow(
        title = "HUD Controls Opacity",
        valueText = "${(settings.hudOpacity * 100).roundToInt()}%",
        value = settings.hudOpacity,
        valueRange = 0.45f..1.0f,
        enabled = true,
        accentColor = ElectricCyan,
        testTag = "slider_hud_opacity",
        onValueChange = { v -> onUpdateSettings { it.copy(hudOpacity = v) } }
    )

    SettingsToggleRow(
        title = "Left-Handed HUD Layout",
        subtitle = "Swaps movement thumbstick to right and fire controls to left",
        checked = settings.leftHandedLayout,
        testTag = "toggle_left_handed",
        accentColor = ElectricCyan,
        onCheckedChange = { lh -> onUpdateSettings { it.copy(leftHandedLayout = lh) } }
    )

    SettingsToggleRow(
        title = "Invert Y-Axis Look",
        subtitle = "Reverses vertical camera aim swipe direction",
        checked = settings.invertYAxis,
        testTag = "toggle_invert_y",
        accentColor = EmberGold,
        onCheckedChange = { inv -> onUpdateSettings { it.copy(invertYAxis = inv) } }
    )
}

@Composable
private fun SettingsSliderRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    accentColor: Color,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Surface(
        color = GunmetalVariant,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (enabled) Color.White else Color.White.copy(alpha = 0.45f)
                )
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (enabled) accentColor else accentColor.copy(alpha = 0.45f)
                )
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = SlateBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag)
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        color = GunmetalVariant,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (checked) accentColor.copy(alpha = 0.65f) else SlateBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianBg,
                    checkedTrackColor = accentColor,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = SlateBorder
                ),
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}
