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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.data.model.CharacterSkin
import com.example.data.model.PlayerProfile
import com.example.data.model.SkinCatalog
import com.example.data.model.WeaponCatalog
import com.example.data.model.WeaponSpec
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmberGold
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.TacticalEmerald
import com.example.ui.viewmodel.UiState

@Composable
fun SkinsVaultScreen(
    profileState: UiState<PlayerProfile>,
    onSkinAction: (CharacterSkin, PlayerProfile) -> Unit,
    onEquipWeapon: (WeaponSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data ?: PlayerProfile()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "CHARACTER VAULT",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Custom 3D armor shaders & visor trails",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = GunmetalSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmberGold.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MonetizationOn,
                            contentDescription = "BP Coins",
                            tint = EmberGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${profile.bpCoins} BP",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmberGold
                        )
                    }
                }
            }
        }

        items(SkinCatalog.all, key = { it.id }) { skin ->
            val unlocked = skin.id in profile.unlockedSkins
            val equipped = skin.id == profile.equippedSkinId
            val accent = Color(skin.primaryColorHex)

            Surface(
                color = GunmetalSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    width = if (equipped) 2.dp else 1.dp,
                    color = if (equipped) accent else SlateBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("skin_card_${skin.id}")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Image(
                            painter = painterResource(id = skin.portraitRes),
                            contentDescription = skin.name,
                            modifier = Modifier
                                .size(width = 96.dp, height = 124.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Surface(
                            color = ObsidianBg.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                        ) {
                            Text(
                                text = skin.rarity,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = skin.name.uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = skin.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = skin.perkDescription,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { onSkinAction(skin, profile) },
                            enabled = !equipped,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = when {
                                    equipped -> TacticalEmerald.copy(alpha = 0.25f)
                                    unlocked -> SolarOrange
                                    else -> EmberGold
                                },
                                contentColor = if (equipped) TacticalEmerald else if (unlocked) Color.White else ObsidianBg
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            when {
                                equipped -> {
                                    Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("EQUIPPED IN 3D", style = MaterialTheme.typography.labelLarge)
                                }
                                unlocked -> {
                                    Text("EQUIP SKIN", style = MaterialTheme.typography.labelLarge)
                                }
                                else -> {
                                    Icon(Icons.Filled.Lock, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("UNLOCK • ${skin.unlockCostBp} BP", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = ElectricCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "DROP LOADOUT ARMORY",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(WeaponCatalog.all, key = { it.id }) { weapon ->
                    val equipped = weapon.id == profile.equippedWeaponId
                    val fireRateRatio = (120f / weapon.fireIntervalMs.coerceAtLeast(60L)).coerceIn(0.15f, 1f)
                    val dmgRatio = (weapon.damage / 90f).coerceIn(0.15f, 1f)
                    val rangeRatio = (weapon.rangeMeters / 240f).coerceIn(0.15f, 1f)

                    Surface(
                        color = if (equipped) ElectricCyan.copy(alpha = 0.14f) else GunmetalSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.2.dp, if (equipped) ElectricCyan else SlateBorder),
                        modifier = Modifier
                            .width(214.dp)
                            .clickable { onEquipWeapon(weapon) }
                            .testTag("weapon_card_${weapon.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = weapon.category.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (equipped) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = weapon.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            WeaponStatBar("DAMAGE", "${weapon.damage}", dmgRatio, SolarOrange)
                            Spacer(modifier = Modifier.height(4.dp))
                            WeaponStatBar("FIRE RATE", "${(1000f / weapon.fireIntervalMs).toInt()}/s", fireRateRatio, EmberGold)
                            Spacer(modifier = Modifier.height(4.dp))
                            WeaponStatBar("RANGE", "${weapon.rangeMeters.toInt()}m", rangeRatio, ElectricCyan)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (equipped) "EQUIPPED" else "TAP TO EQUIP",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (equipped) TacticalEmerald else SolarOrange
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeaponStatBar(
    label: String,
    value: String,
    progress: Float,
    color: Color
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelSmall, color = color)
        }
        Spacer(modifier = Modifier.height(2.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = color,
            trackColor = SlateBorder,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
        )
    }
}
