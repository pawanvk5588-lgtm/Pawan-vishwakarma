package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight synthesized PCM SFX generator for gunshots, headshot pings,
 * Gloo Wall shield deployment, explosions, loot pickups, and reloads,
 * scaled in real time by Master & SFX audio volume settings.
 */
class CombatAudioEngine {

    private val scope = CoroutineScope(Dispatchers.IO)

    @Volatile
    var volume: Float = 0.76f

    private val gunshotPcm = buildGunshotPcm()
    private val hitPcm = buildToneBurstPcm(freqStart = 1280f, freqEnd = 1640f, durationMs = 65)
    private val headshotPcm = buildToneBurstPcm(freqStart = 1980f, freqEnd = 2640f, durationMs = 110)
    private val lootPcm = buildToneBurstPcm(freqStart = 640f, freqEnd = 980f, durationMs = 95)
    private val reloadPcm = buildToneBurstPcm(freqStart = 320f, freqEnd = 220f, durationMs = 70)
    private val glooPcm = buildToneBurstPcm(freqStart = 420f, freqEnd = 1480f, durationMs = 140)
    private val explosionPcm = buildExplosionPcm()

    fun playGunshot() = playBuffer(gunshotPcm)
    fun playHitMarker() = playBuffer(hitPcm)
    fun playHeadshotPing() = playBuffer(headshotPcm)
    fun playLootPickup() = playBuffer(lootPcm)
    fun playReloadClick() = playBuffer(reloadPcm)
    fun playGlooDeploy() = playBuffer(glooPcm)
    fun playExplosion() = playBuffer(explosionPcm)

    private fun playBuffer(samples: ShortArray) {
        val vol = volume.coerceIn(0f, 1f)
        if (vol <= 0.01f) return
        scope.launch {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(samples, 0, samples.size)
                track.setVolume(vol)
                track.play()
                kotlinx.coroutines.delay((samples.size * 1000L / SAMPLE_RATE) + 30L)
                track.stop()
                track.release()
            } catch (_: Exception) {
                // Non-fatal if device audio focus is unavailable
            }
        }
    }

    private fun buildGunshotPcm(): ShortArray {
        val count = (SAMPLE_RATE * 0.085f).toInt()
        val rng = Random(1337)
        return ShortArray(count) { i ->
            val t = i.toFloat() / SAMPLE_RATE
            val env = exp(-t * 48f)
            val punch = sin(2.0 * PI * 145.0 * t * exp(-t * 10.0)).toFloat()
            val crack = (rng.nextFloat() * 2f - 1f) * 0.75f
            val mixed = ((punch * 0.65f + crack * 0.55f) * env).coerceIn(-1f, 1f)
            (mixed * 26000f).toInt().toShort()
        }
    }

    private fun buildExplosionPcm(): ShortArray {
        val count = (SAMPLE_RATE * 0.28f).toInt()
        val rng = Random(8080)
        return ShortArray(count) { i ->
            val t = i.toFloat() / SAMPLE_RATE
            val env = exp(-t * 11f)
            val boom = sin(2.0 * PI * 68.0 * t * exp(-t * 4.5)).toFloat()
            val rumble = (rng.nextFloat() * 2f - 1f) * 0.85f
            val mixed = ((boom * 0.7f + rumble * 0.65f) * env).coerceIn(-1f, 1f)
            (mixed * 29000f).toInt().toShort()
        }
    }

    private fun buildToneBurstPcm(freqStart: Float, freqEnd: Float, durationMs: Int): ShortArray {
        val count = (SAMPLE_RATE * durationMs / 1000f).toInt().coerceAtLeast(1)
        return ShortArray(count) { i ->
            val progress = i.toFloat() / count
            val t = i.toFloat() / SAMPLE_RATE
            val freq = freqStart + (freqEnd - freqStart) * progress
            val env = (1f - progress) * (1f - progress)
            val sample = sin(2.0 * PI * freq * t).toFloat() * env
            (sample * 20000f).toInt().toShort()
        }
    }

    private companion object {
        const val SAMPLE_RATE = 22050
    }
}
