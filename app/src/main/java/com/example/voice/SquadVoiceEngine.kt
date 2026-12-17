package com.example.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs
import kotlin.math.sqrt

data class VoiceUiState(
    val hasPermission: Boolean = false,
    val micEnabled: Boolean = false,
    val speakerEnabled: Boolean = true,
    val pushToTalkMode: Boolean = false,
    val pttHeld: Boolean = false,
    val loopbackTestActive: Boolean = false,
    val isSpeaking: Boolean = false,
    val inputLevel: Float = 0f,
    val statusLabel: String = "Squad Voice Ready"
)

/**
 * Real-time Squad Voice Chat engine using Android AudioRecord + AudioTrack
 * with 8-bit mu-law PCM compression over LAN UDP multicast/broadcast and local mic test loopback.
 */
class SquadVoiceEngine(private val context: Context) {

    private val _state = MutableStateFlow(VoiceUiState(hasPermission = checkPermission()))
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO)
    private var captureJob: Job? = null
    private var receiveJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var udpSocket: DatagramSocket? = null

    private var onSpeakingChanged: ((Boolean) -> Unit)? = null
    @Volatile
    private var outputVolume: Float = 0.85f

    fun checkPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun refreshPermission() {
        _state.value = _state.value.copy(hasPermission = checkPermission())
    }

    fun setSpeakingListener(listener: (Boolean) -> Unit) {
        onSpeakingChanged = listener
    }

    fun setMicEnabled(enabled: Boolean) {
        refreshPermission()
        if (enabled && !_state.value.hasPermission) {
            _state.value = _state.value.copy(
                micEnabled = false,
                statusLabel = "Microphone permission required"
            )
            return
        }
        _state.value = _state.value.copy(
            micEnabled = enabled,
            statusLabel = if (enabled) "Squad Mic Live" else "Mic Muted"
        )
        if (enabled) {
            startEngine()
        } else if (!_state.value.loopbackTestActive) {
            stopCapture()
            updateSpeaking(false, 0f)
        }
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(speakerEnabled = enabled)
    }

    fun setOutputVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        outputVolume = clamped
        try {
            audioTrack?.setVolume(clamped)
        } catch (_: Exception) {
        }
    }

    fun setPushToTalkMode(ptt: Boolean) {
        _state.value = _state.value.copy(
            pushToTalkMode = ptt,
            pttHeld = false,
            statusLabel = if (ptt) "Push-To-Talk Active" else "Open Squad Mic"
        )
    }

    fun setPttHeld(held: Boolean) {
        _state.value = _state.value.copy(pttHeld = held)
    }

    fun toggleLoopbackTest() {
        refreshPermission()
        if (!_state.value.hasPermission) {
            _state.value = _state.value.copy(statusLabel = "Grant mic permission to test voice")
            return
        }
        val next = !_state.value.loopbackTestActive
        _state.value = _state.value.copy(
            loopbackTestActive = next,
            micEnabled = next,
            statusLabel = if (next) "Voice Loopback Active (Speak now)" else "Loopback Stopped"
        )
        if (next) {
            startEngine()
        } else {
            stopAll()
        }
    }

    fun startEngine() {
        refreshPermission()
        if (!_state.value.hasPermission) return
        if (captureJob?.isActive == true) return

        val sampleRate = 16000
        val minRecBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val minPlayBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        try {
            @Suppress("MissingPermission")
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minRecBuf
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                _state.value = _state.value.copy(statusLabel = "Audio device busy")
                return
            }

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minPlayBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioRecord = recorder
            audioTrack = track
            recorder.startRecording()
            track.setVolume(outputVolume)
            track.play()

            val socket = try {
                DatagramSocket(VOICE_UDP_PORT).apply {
                    broadcast = true
                    soTimeout = 1000
                }
            } catch (_: Exception) {
                null
            }
            udpSocket = socket

            captureJob = scope.launch {
                val pcmBuffer = ShortArray(FRAME_SAMPLES)
                val encoded = ByteArray(FRAME_SAMPLES + 4)
                encoded[0] = 'A'.code.toByte()
                encoded[1] = 'P'.code.toByte()
                encoded[2] = 'X'.code.toByte()
                encoded[3] = 'V'.code.toByte()

                val broadcastAddr = try {
                    InetAddress.getByName("255.255.255.255")
                } catch (_: Exception) {
                    null
                }

                while (isActive && recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val readCount = recorder.read(pcmBuffer, 0, FRAME_SAMPLES)
                    if (readCount <= 0) continue

                    val rms = computeRms(pcmBuffer, readCount)
                    val normalized = (rms / 3500f).coerceIn(0f, 1f)
                    val cur = _state.value
                    val canTransmit = cur.micEnabled && (!cur.pushToTalkMode || cur.pttHeld)
                    val speakingNow = canTransmit && normalized > 0.08f
                    updateSpeaking(speakingNow, if (canTransmit) normalized else 0f)

                    if (canTransmit && normalized > 0.04f) {
                        if (cur.loopbackTestActive && cur.speakerEnabled) {
                            track.write(pcmBuffer, 0, readCount)
                        }
                        if (socket != null && broadcastAddr != null) {
                            for (i in 0 until readCount) {
                                encoded[4 + i] = linearToMuLaw(pcmBuffer[i])
                            }
                            try {
                                val pkt = DatagramPacket(
                                    encoded,
                                    readCount + 4,
                                    broadcastAddr,
                                    VOICE_UDP_PORT
                                )
                                socket.send(pkt)
                            } catch (_: Exception) {
                                // LAN broadcast optional when cellular/sandboxed
                            }
                        }
                    }
                }
            }

            if (socket != null) {
                receiveJob = scope.launch {
                    val rxBuf = ByteArray(FRAME_SAMPLES + 4)
                    val decoded = ShortArray(FRAME_SAMPLES)
                    val packet = DatagramPacket(rxBuf, rxBuf.size)
                    while (isActive) {
                        try {
                            socket.receive(packet)
                            if (packet.length > 4 &&
                                rxBuf[0] == 'A'.code.toByte() &&
                                rxBuf[1] == 'P'.code.toByte() &&
                                rxBuf[2] == 'X'.code.toByte() &&
                                rxBuf[3] == 'V'.code.toByte()
                            ) {
                                if (_state.value.speakerEnabled && !_state.value.loopbackTestActive) {
                                    val samples = packet.length - 4
                                    for (i in 0 until samples) {
                                        decoded[i] = muLawToLinear(rxBuf[4 + i])
                                    }
                                    track.write(decoded, 0, samples)
                                }
                            }
                        } catch (_: Exception) {
                            // Timeout or socket closed
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Voice engine fallback: ${e.message}")
            _state.value = _state.value.copy(
                micEnabled = false,
                loopbackTestActive = false,
                statusLabel = "Voice channel standby"
            )
        }
    }

    private fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        receiveJob?.cancel()
        receiveJob = null
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
        try {
            udpSocket?.close()
        } catch (_: Exception) {
        }
        udpSocket = null
    }

    fun stopAll() {
        stopCapture()
        _state.value = _state.value.copy(
            micEnabled = false,
            loopbackTestActive = false,
            pttHeld = false,
            isSpeaking = false,
            inputLevel = 0f,
            statusLabel = "Squad Voice Ready"
        )
        onSpeakingChanged?.invoke(false)
    }

    private fun updateSpeaking(speaking: Boolean, level: Float) {
        val prev = _state.value.isSpeaking
        _state.value = _state.value.copy(
            isSpeaking = speaking,
            inputLevel = level
        )
        if (prev != speaking) {
            onSpeakingChanged?.invoke(speaking)
        }
    }

    private fun computeRms(samples: ShortArray, count: Int): Float {
        var sum = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sum += s * s
        }
        return sqrt(sum / count.coerceAtLeast(1)).toFloat()
    }

    private fun linearToMuLaw(sample: Short): Byte {
        var s = sample.toInt()
        val sign = (s shr 8) and 0x80
        if (sign != 0) s = -s
        if (s > 32635) s = 32635
        s += 132
        var exponent = 7
        var expMask = 0x4000
        while (exponent > 0 && (s and expMask) == 0) {
            exponent--
            expMask = expMask shr 1
        }
        val mantissa = (s shr (exponent + 3)) and 0x0F
        return (sign or (exponent shl 4) or mantissa).inv().toByte()
    }

    private fun muLawToLinear(muLawByte: Byte): Short {
        val u = muLawByte.toInt().inv() and 0xFF
        val sign = u and 0x80
        val exponent = (u shr 4) and 0x07
        val mantissa = u and 0x0F
        var sample = ((mantissa shl 3) + 132) shl exponent
        sample -= 132
        return (if (sign != 0) -sample else sample).toShort()
    }

    private companion object {
        const val TAG = "SquadVoiceEngine"
        const val VOICE_UDP_PORT = 41234
        const val FRAME_SAMPLES = 320
    }
}
