package com.example.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.gameSettingsDataStore by preferencesDataStore(name = "apex_drop_settings")

enum class GraphicsQuality(
    val label: String,
    val farPlane: Float,
    val fogStart: Float,
    val fogEnd: Float,
    val lightingBoost: Float,
    val showTracers: Boolean,
    val terrainStepSkip: Int,
    val renderScale: Float = 1.0f,
    val msaaPreferred: Boolean = true
) {
    LOW(
        label = "SMOOTH",
        farPlane = 240f,
        fogStart = 40f,
        fogEnd = 165f,
        lightingBoost = 0.96f,
        showTracers = true,
        terrainStepSkip = 2,
        renderScale = 0.80f,
        msaaPreferred = false
    ),
    MEDIUM(
        label = "HD 900p",
        farPlane = 310f,
        fogStart = 50f,
        fogEnd = 220f,
        lightingBoost = 1.02f,
        showTracers = true,
        terrainStepSkip = 1,
        renderScale = 0.92f,
        msaaPreferred = false
    ),
    HIGH(
        label = "FULL HD",
        farPlane = 400f,
        fogStart = 65f,
        fogEnd = 290f,
        lightingBoost = 1.08f,
        showTracers = true,
        terrainStepSkip = 1,
        renderScale = 1.0f,
        msaaPreferred = true
    ),
    ULTRA(
        label = "MAX FHD",
        farPlane = 470f,
        fogStart = 80f,
        fogEnd = 360f,
        lightingBoost = 1.14f,
        showTracers = true,
        terrainStepSkip = 1,
        renderScale = 1.0f,
        msaaPreferred = true
    );

    companion object {
        fun fromName(raw: String?): GraphicsQuality =
            entries.firstOrNull { it.name == raw } ?: HIGH
    }
}

data class GameSettings(
    // Audio
    val masterVolume: Float = 0.85f,
    val sfxVolume: Float = 0.90f,
    val voiceVolume: Float = 0.85f,
    val muteAllAudio: Boolean = false,
    // Graphics
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val showFpsCounter: Boolean = true,
    // Touch Controls
    val aimSensitivity: Float = 1.0f,
    val adsSensitivity: Float = 0.65f,
    val joystickSizeScale: Float = 1.0f,
    val fireButtonSizeScale: Float = 1.0f,
    val hudOpacity: Float = 0.88f,
    val leftHandedLayout: Boolean = false,
    val invertYAxis: Boolean = false
) {
    fun effectiveSfxVolume(): Float =
        if (muteAllAudio) 0f else (masterVolume * sfxVolume).coerceIn(0f, 1f)

    fun effectiveVoiceVolume(): Float =
        if (muteAllAudio) 0f else (masterVolume * voiceVolume).coerceIn(0f, 1f)
}

class GameSettingsRepository(private val context: Context) {

    private object Keys {
        val MASTER_VOLUME = floatPreferencesKey("master_volume")
        val SFX_VOLUME = floatPreferencesKey("sfx_volume")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val MUTE_ALL = booleanPreferencesKey("mute_all")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val SHOW_FPS = booleanPreferencesKey("show_fps")
        val AIM_SENSITIVITY = floatPreferencesKey("aim_sensitivity")
        val ADS_SENSITIVITY = floatPreferencesKey("ads_sensitivity")
        val JOYSTICK_SCALE = floatPreferencesKey("joystick_scale")
        val FIRE_BUTTON_SCALE = floatPreferencesKey("fire_button_scale")
        val HUD_OPACITY = floatPreferencesKey("hud_opacity")
        val LEFT_HANDED = booleanPreferencesKey("left_handed")
        val INVERT_Y = booleanPreferencesKey("invert_y")
    }

    val settingsFlow: Flow<GameSettings> = context.gameSettingsDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            GameSettings(
                masterVolume = (prefs[Keys.MASTER_VOLUME] ?: 0.85f).coerceIn(0f, 1f),
                sfxVolume = (prefs[Keys.SFX_VOLUME] ?: 0.90f).coerceIn(0f, 1f),
                voiceVolume = (prefs[Keys.VOICE_VOLUME] ?: 0.85f).coerceIn(0f, 1f),
                muteAllAudio = prefs[Keys.MUTE_ALL] ?: false,
                graphicsQuality = GraphicsQuality.fromName(prefs[Keys.GRAPHICS_QUALITY]),
                showFpsCounter = prefs[Keys.SHOW_FPS] ?: true,
                aimSensitivity = (prefs[Keys.AIM_SENSITIVITY] ?: 1.0f).coerceIn(0.4f, 2.0f),
                adsSensitivity = (prefs[Keys.ADS_SENSITIVITY] ?: 0.65f).coerceIn(0.2f, 1.5f),
                joystickSizeScale = (prefs[Keys.JOYSTICK_SCALE] ?: 1.0f).coerceIn(0.75f, 1.35f),
                fireButtonSizeScale = (prefs[Keys.FIRE_BUTTON_SCALE] ?: 1.0f).coerceIn(0.75f, 1.40f),
                hudOpacity = (prefs[Keys.HUD_OPACITY] ?: 0.88f).coerceIn(0.45f, 1.0f),
                leftHandedLayout = prefs[Keys.LEFT_HANDED] ?: false,
                invertYAxis = prefs[Keys.INVERT_Y] ?: false
            )
        }

    suspend fun saveSettings(settings: GameSettings) {
        context.gameSettingsDataStore.edit { prefs ->
            prefs[Keys.MASTER_VOLUME] = settings.masterVolume.coerceIn(0f, 1f)
            prefs[Keys.SFX_VOLUME] = settings.sfxVolume.coerceIn(0f, 1f)
            prefs[Keys.VOICE_VOLUME] = settings.voiceVolume.coerceIn(0f, 1f)
            prefs[Keys.MUTE_ALL] = settings.muteAllAudio
            prefs[Keys.GRAPHICS_QUALITY] = settings.graphicsQuality.name
            prefs[Keys.SHOW_FPS] = settings.showFpsCounter
            prefs[Keys.AIM_SENSITIVITY] = settings.aimSensitivity.coerceIn(0.4f, 2.0f)
            prefs[Keys.ADS_SENSITIVITY] = settings.adsSensitivity.coerceIn(0.2f, 1.5f)
            prefs[Keys.JOYSTICK_SCALE] = settings.joystickSizeScale.coerceIn(0.75f, 1.35f)
            prefs[Keys.FIRE_BUTTON_SCALE] = settings.fireButtonSizeScale.coerceIn(0.75f, 1.40f)
            prefs[Keys.HUD_OPACITY] = settings.hudOpacity.coerceIn(0.45f, 1.0f)
            prefs[Keys.LEFT_HANDED] = settings.leftHandedLayout
            prefs[Keys.INVERT_Y] = settings.invertYAxis
        }
    }

    suspend fun resetDefaults() {
        saveSettings(GameSettings())
    }
}
