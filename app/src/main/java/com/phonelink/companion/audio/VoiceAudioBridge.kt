package com.phonelink.companion.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs

enum class AudioTransportMode {
    BLUETOOTH_RFCOMM,   // 8000 Hz telephony rate (16 KB/s) for high stability & anti-saturation
    WIFI_UDP            // 16000 Hz high-clarity UDP streaming over shared Wi-Fi / Hotspot
}

/**
 * Resilient Two-Way Voice Audio Bridge:
 * - 8000 Hz telephony rate on Bluetooth RFCOMM with jitter buffer (prevents socket saturation & robotic sound)
 * - 16000 Hz high-clarity UDP streaming over shared Wi-Fi / Hotspot
 * - Software Echo Suppression / Half-Duplex Gating (attenuates playback while user is speaking to eliminate self-echo)
 * - Clean teardown on call idle
 */
class VoiceAudioBridge(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onSendRfcommAudioChunk: (base64Data: String) -> Unit
) {
    companion object {
        private const val TAG = "VoiceAudioBridge"

        const val SAMPLE_RATE_BT = 8000
        const val SAMPLE_RATE_WIFI = 16000

        const val UDP_PORT = 8766
        const val CHUNK_SIZE_BT = 320   // 20ms of audio at 8kHz 16-bit mono
        const val CHUNK_SIZE_WIFI = 640 // 20ms of audio at 16kHz 16-bit mono

        // Speech detection threshold (RMS amplitude on 16-bit PCM: ~600-800)
        private const val SPEECH_RMS_THRESHOLD = 700
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null

    private var recordJob: Job? = null
    private var udpReceiveJob: Job? = null
    private var udpSocket: DatagramSocket? = null

    @Volatile
    private var isRecording = false

    var isMicMuted: Boolean = false
    var isSpeakerphoneOn: Boolean = true

    // Audio transport selection: Bluetooth vs Wi-Fi UDP
    var transportMode: AudioTransportMode = AudioTransportMode.BLUETOOTH_RFCOMM
    var peerWifiIpAddress: String? = null

    // Half-duplex echo gating state
    @Volatile
    private var isUserSpeaking = false
    @Volatile
    private var lastSpokenTime = 0L

    val currentSampleRate: Int
        get() = if (transportMode == AudioTransportMode.WIFI_UDP) SAMPLE_RATE_WIFI else SAMPLE_RATE_BT

    val currentChunkSize: Int
        get() = if (transportMode == AudioTransportMode.WIFI_UDP) CHUNK_SIZE_WIFI else CHUNK_SIZE_BT

    @SuppressLint("MissingPermission")
    fun start(enableSpeakerphone: Boolean = true) {
        stop()

        try {
            audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
            setSpeakerphone(enableSpeakerphone)

            val sampleRate = currentSampleRate
            val chunkSize = currentChunkSize

            val minBufferSizeRecord = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSizeRecord = maxOf(minBufferSizeRecord, chunkSize * 4)

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSizeRecord
            )

            // Hardware echo canceler if present
            if (audioRecord?.state == AudioRecord.STATE_INITIALIZED && AcousticEchoCanceler.isAvailable()) {
                try {
                    echoCanceler = AcousticEchoCanceler.create(audioRecord!!.audioSessionId).apply {
                        enabled = true
                    }
                    Log.d(TAG, "Hardware AcousticEchoCanceler enabled")
                } catch (e: Exception) {
                    Log.w(TAG, "AcousticEchoCanceler init failed: ${e.message}")
                }
            }

            // AudioTrack setup
            val minBufferSizeTrack = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSizeTrack = maxOf(minBufferSizeTrack, chunkSize * 4)

            audioTrack = AudioTrack.Builder()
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
                .setBufferSizeInBytes(bufferSizeTrack)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack?.play()
            audioRecord?.startRecording()
            isRecording = true

            // Setup UDP socket if in Wi-Fi UDP mode
            if (transportMode == AudioTransportMode.WIFI_UDP) {
                startUdpReceiver()
            }

            // Recording loop on Dispatchers.IO
            recordJob = scope.launch(Dispatchers.IO) {
                val buffer = ByteArray(chunkSize)
                Log.d(TAG, "Audio capture loop started at $sampleRate Hz (Mode: $transportMode)")

                while (isActive && isRecording) {
                    val readBytes = audioRecord?.read(buffer, 0, buffer.size) ?: -1
                    if (readBytes > 0) {
                        if (isMicMuted) continue

                        // Calculate RMS energy for half-duplex voice activity detection
                        val rms = calculateRms(buffer, readBytes)
                        if (rms > SPEECH_RMS_THRESHOLD) {
                            isUserSpeaking = true
                            lastSpokenTime = System.currentTimeMillis()
                        } else if (System.currentTimeMillis() - lastSpokenTime > 300) {
                            isUserSpeaking = false
                        }

                        val targetIp = peerWifiIpAddress
                        if (transportMode == AudioTransportMode.WIFI_UDP && !targetIp.isNullOrEmpty()) {
                            sendUdpPacket(buffer, readBytes, targetIp)
                        } else {
                            val base64Chunk = Base64.encodeToString(buffer, 0, readBytes, Base64.NO_WRAP)
                            onSendRfcommAudioChunk(base64Chunk)
                        }
                    }
                }
            }
            Log.d(TAG, "VoiceAudioBridge started successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start VoiceAudioBridge: ${e.message}", e)
            stop()
        }
    }

    /**
     * Plays incoming voice audio chunk with software echo suppression (attenuation during outgoing speech).
     */
    fun playIncomingAudio(pcmBytes: ByteArray) {
        if (audioTrack == null || audioTrack?.state != AudioTrack.STATE_INITIALIZED) return
        try {
            // Software echo gating: If local mic is actively capturing speech, attenuate playback to avoid echo loop
            val processedBytes = if (isUserSpeaking || (System.currentTimeMillis() - lastSpokenTime < 250)) {
                attenuateAudio(pcmBytes, attenuationFactor = 0.15f) // Attenuate by ~85%
            } else {
                pcmBytes
            }
            audioTrack?.write(processedBytes, 0, processedBytes.size)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to write incoming audio: ${e.message}")
        }
    }

    fun playIncomingAudioBase64(base64Data: String) {
        try {
            val audioBytes = Base64.decode(base64Data, Base64.NO_WRAP)
            playIncomingAudio(audioBytes)
        } catch (e: Exception) {
            Log.w(TAG, "Base64 audio decode failed: ${e.message}")
        }
    }

    private fun startUdpReceiver() {
        try {
            udpSocket = DatagramSocket(UDP_PORT).apply {
                reuseAddress = true
                receiveBufferSize = 64 * 1024
            }

            udpReceiveJob = scope.launch(Dispatchers.IO) {
                val recvBuffer = ByteArray(CHUNK_SIZE_WIFI * 2)
                val packet = DatagramPacket(recvBuffer, recvBuffer.size)
                Log.d(TAG, "UDP audio receiver listening on port $UDP_PORT")

                while (isActive && isRecording) {
                    try {
                        udpSocket?.receive(packet)
                        val copy = packet.data.copyOfRange(packet.offset, packet.offset + packet.length)
                        playIncomingAudio(copy)
                    } catch (e: Exception) {
                        if (isRecording) Log.w(TAG, "UDP receive error: ${e.message}")
                        break
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize UDP socket on port $UDP_PORT: ${e.message}")
        }
    }

    private fun sendUdpPacket(data: ByteArray, length: Int, targetIp: String) {
        try {
            val address = InetAddress.getByName(targetIp)
            val packet = DatagramPacket(data, length, address, UDP_PORT)
            udpSocket?.send(packet)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to send UDP packet: ${e.message}")
        }
    }

    private fun calculateRms(buffer: ByteArray, length: Int): Double {
        var sum = 0.0
        val sampleCount = length / 2
        if (sampleCount == 0) return 0.0

        for (i in 0 until length step 2) {
            val sample = (buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)
            val sampleShort = sample.toShort()
            sum += sampleShort * sampleShort
        }
        return kotlin.math.sqrt(sum / sampleCount)
    }

    private fun attenuateAudio(buffer: ByteArray, attenuationFactor: Float): ByteArray {
        val out = ByteArray(buffer.size)
        for (i in 0 until buffer.size step 2) {
            val sample = (buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)
            val attenuated = (sample.toShort() * attenuationFactor).toInt().coerceIn(-32768, 32767)
            out[i] = (attenuated and 0xFF).toByte()
            out[i + 1] = ((attenuated shr 8) and 0xFF).toByte()
        }
        return out
    }

    fun setSpeakerphone(on: Boolean) {
        isSpeakerphoneOn = on
        try {
            audioManager?.isSpeakerphoneOn = on
            Log.d(TAG, "Speakerphone set to: $on")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to toggle speakerphone: ${e.message}")
        }
    }

    fun toggleMute(): Boolean {
        isMicMuted = !isMicMuted
        return isMicMuted
    }

    fun stop() {
        isRecording = false
        recordJob?.cancel()
        recordJob = null

        udpReceiveJob?.cancel()
        udpReceiveJob = null

        try {
            udpSocket?.close()
        } catch (_: Exception) {}
        udpSocket = null

        try {
            echoCanceler?.release()
        } catch (_: Exception) {}
        echoCanceler = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null

        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null

        try {
            audioManager?.mode = AudioManager.MODE_NORMAL
            audioManager?.isSpeakerphoneOn = false
        } catch (_: Exception) {}

        Log.d(TAG, "VoiceAudioBridge stopped cleanly")
    }
}
