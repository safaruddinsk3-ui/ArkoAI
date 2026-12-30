package com.arko.assistant.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Full-duplex PCM audio engine tailored for Gemini Live API:
 * - Capture: 16 kHz, 16-bit signed mono PCM with hardware AEC & NoiseSuppressor
 * - Playback: 24 kHz, 16-bit signed mono PCM with instantaneous barge-in flush
 */
class AudioStreamEngine {

    companion object {
        private const val TAG = "AudioStreamEngine"
        const val INPUT_SAMPLE_RATE = 16_000
        const val OUTPUT_SAMPLE_RATE = 24_000
        private const val FRAME_BYTES_40MS = 1_280 // 16000 * 2 bytes * 0.04s
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _inputAmplitude = MutableStateFlow(0f)
    val inputAmplitude: StateFlow<Float> = _inputAmplitude.asStateFlow()

    private val _outputAmplitude = MutableStateFlow(0f)
    val outputAmplitude: StateFlow<Float> = _outputAmplitude.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var captureJob: Job? = null

    private var audioTrack: AudioTrack? = null
    private var playbackChannel: Channel<ByteArray>? = null
    private var playbackJob: Job? = null
    private val playbackLock = Any()

    @Volatile
    private var isCaptureMuted = false

    fun setMuted(muted: Boolean) {
        isCaptureMuted = muted
        if (muted) {
            _inputAmplitude.value = 0f
        }
    }

    @SuppressLint("MissingPermission")
    fun startCapture(onAudioFrame: suspend (ByteArray) -> Unit): Boolean {
        stopCapture()

        val minBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_BYTES_40MS * 4)

        val record = buildAudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, minBuf)
            ?: buildAudioRecord(MediaRecorder.AudioSource.MIC, minBuf)
            ?: return false

        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            }
        }.onFailure {
            Log.w(TAG, "Audio effects unavailable on this device: ${it.message}")
        }

        audioRecord = record
        return try {
            record.startRecording()
            captureJob = scope.launch {
                val buffer = ByteArray(FRAME_BYTES_40MS)
                while (isActive) {
                    val bytesRead = record.read(buffer, 0, buffer.size)
                    if (bytesRead > 0) {
                        if (!isCaptureMuted) {
                            val chunk = buffer.copyOf(bytesRead)
                            _inputAmplitude.value = computeNormalizedRms(chunk, bytesRead)
                            onAudioFrame(chunk)
                        } else {
                            _inputAmplitude.value = 0f
                        }
                    } else if (bytesRead < 0) {
                        Log.w(TAG, "AudioRecord read error code=$bytesRead")
                    }
                }
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start recording", t)
            stopCapture()
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildAudioRecord(audioSource: Int, minBuf: Int): AudioRecord? {
        val candidate = try {
            AudioRecord.Builder()
                .setAudioSource(audioSource)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(INPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .build()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to construct AudioRecord for source=$audioSource", t)
            return null
        }
        return if (candidate.state == AudioRecord.STATE_INITIALIZED) {
            candidate
        } else {
            Log.w(TAG, "AudioRecord uninitialized for source=$audioSource")
            candidate.release()
            null
        }
    }

    fun startPlayback() {
        stopPlayback()

        val minBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            Log.e(TAG, "AudioTrack failed to initialize")
            runCatching { track.release() }
            return
        }

        val channel = Channel<ByteArray>(capacity = Channel.UNLIMITED)
        synchronized(playbackLock) {
            audioTrack = track
            playbackChannel = channel
            track.play()
        }

        playbackJob = scope.launch {
            try {
                for (pcmBytes in channel) {
                    if (!isActive) break
                    if (pcmBytes.isEmpty()) continue
                    _outputAmplitude.value = computeNormalizedRms(pcmBytes, pcmBytes.size)
                    val written = synchronized(playbackLock) {
                        val activeTrack = audioTrack
                        if (activeTrack != null && activeTrack.state == AudioTrack.STATE_INITIALIZED) {
                            activeTrack.write(pcmBytes, 0, pcmBytes.size, AudioTrack.WRITE_BLOCKING)
                        } else {
                            0
                        }
                    }
                    if (written < 0) {
                        Log.w(TAG, "AudioTrack write returned $written")
                    }
                    if (channel.isEmpty) {
                        _outputAmplitude.value = 0f
                    }
                }
            } finally {
                _outputAmplitude.value = 0f
            }
        }
    }

    fun enqueueAudioOutput(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        playbackChannel?.trySend(pcmBytes)
    }

    fun interruptPlayback() {
        val channel = playbackChannel
        if (channel != null) {
            while (channel.tryReceive().isSuccess) {
                // Drain queued audio chunks immediately on barge-in
            }
        }
        synchronized(playbackLock) {
            val track = audioTrack ?: return
            runCatching {
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    track.pause()
                    track.flush()
                    track.play()
                }
            }
        }
        _outputAmplitude.value = 0f
    }

    fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        runCatching {
            echoCanceler?.release()
            noiseSuppressor?.release()
        }
        echoCanceler = null
        noiseSuppressor = null
        runCatching {
            audioRecord?.stop()
        }
        runCatching {
            audioRecord?.release()
        }
        audioRecord = null
        _inputAmplitude.value = 0f
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        playbackChannel?.close()
        playbackChannel = null
        synchronized(playbackLock) {
            runCatching {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.stop()
            }
            runCatching {
                audioTrack?.release()
            }
            audioTrack = null
        }
        _outputAmplitude.value = 0f
    }

    fun releaseAll() {
        stopCapture()
        stopPlayback()
    }

    private fun computeNormalizedRms(pcm: ByteArray, length: Int): Float {
        val sampleCount = length / 2
        if (sampleCount <= 0) return 0f
        var sumSquares = 0.0
        var i = 0
        while (i + 1 < length) {
            val low = pcm[i].toInt() and 0xFF
            val high = pcm[i + 1].toInt()
            val sample = ((high shl 8) or low).toShort().toDouble()
            sumSquares += sample * sample
            i += 2
        }
        val rms = sqrt(sumSquares / sampleCount)
        return min(1f, (rms / 8500.0).toFloat())
    }
}
