package com.example

import com.example.settings.GameSettings
import com.example.settings.GraphicsQuality
import org.junit.Assert.assertEquals
import org.junit.Test

class GameSettingsTest {

    @Test
    fun `effective volumes scale with master and respect muteAllAudio`() {
        val unmuted = GameSettings(
            masterVolume = 0.5f,
            sfxVolume = 0.8f,
            voiceVolume = 0.6f,
            muteAllAudio = false
        )
        assertEquals(0.40f, unmuted.effectiveSfxVolume(), 0.001f)
        assertEquals(0.30f, unmuted.effectiveVoiceVolume(), 0.001f)

        val muted = unmuted.copy(muteAllAudio = true)
        assertEquals(0f, muted.effectiveSfxVolume(), 0.001f)
        assertEquals(0f, muted.effectiveVoiceVolume(), 0.001f)
    }

    @Test
    fun `graphicsQuality fromName falls back to HIGH for unknown values`() {
        assertEquals(GraphicsQuality.LOW, GraphicsQuality.fromName("LOW"))
        assertEquals(GraphicsQuality.MEDIUM, GraphicsQuality.fromName("MEDIUM"))
        assertEquals(GraphicsQuality.ULTRA, GraphicsQuality.fromName("ULTRA"))
        assertEquals(GraphicsQuality.HIGH, GraphicsQuality.fromName("INVALID"))
        assertEquals(GraphicsQuality.HIGH, GraphicsQuality.fromName(null))
    }

    @Test
    fun `default graphics quality enables Full HD and MSAA`() {
        val defaults = GameSettings()
        assertEquals(GraphicsQuality.HIGH, defaults.graphicsQuality)
        assertEquals("FULL HD", defaults.graphicsQuality.label)
        assertEquals(1.0f, defaults.graphicsQuality.renderScale, 0.001f)
        assertEquals(true, defaults.graphicsQuality.msaaPreferred)
    }
}
