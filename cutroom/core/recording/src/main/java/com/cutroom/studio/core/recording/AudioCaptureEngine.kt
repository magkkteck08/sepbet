package com.cutroom.studio.core.recording

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.media.projection.MediaProjection
import android.os.Build
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.tanh

internal class AudioCaptureEngine(
    private val mode: RecordingAudioMode,
    private val projection: MediaProjection
) {
    companion object {
        const val SAMPLE_RATE = 48_000
        const val CHANNEL_COUNT = 2
        const val SAMPLES_PER_FRAME = 1024
        const val FRAME_BYTES = SAMPLES_PER_FRAME * CHANNEL_COUNT * 2
        private const val HPF_ALPHA = 0.989f
        private const val HOLD_SAMPLES = 12_000
        private const val INTERNAL_RING_SIZE = 32_768
    }

    private var micRecord: AudioRecord? = null
    private var internalRecord: AudioRecord? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    private val micBuf = ShortArray(SAMPLES_PER_FRAME)
    private val internalBuf = ShortArray(SAMPLES_PER_FRAME * 2)
    private val mixBuf = ShortArray(SAMPLES_PER_FRAME * 2)

    private val internalRing = ShortArray(INTERNAL_RING_SIZE)
    private var ringReadPos = 0
    private var ringWritePos = 0
    private var ringCount = 0
    private val ringLock = Any()
    private val internalThreadRunning = AtomicBoolean(false)
    private var internalReaderThread: Thread? = null

    private var prevRawMic = 0f
    private var prevFilteredMic = 0f
    private var gateGain = 0.08f
    private var musicDuckGain = 0.45f
    private var holdRemaining = 0

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (mode == RecordingAudioMode.MUTE) return false

        val wantInternal = (mode == RecordingAudioMode.INTERNAL || mode == RecordingAudioMode.INTERNAL_AND_MIC) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val wantMic = mode == RecordingAudioMode.MICROPHONE || mode == RecordingAudioMode.INTERNAL_AND_MIC || !wantInternal

        if (wantInternal && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(FRAME_BYTES * 2)
            val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .build()
            runCatching {
                val intRec = AudioRecord.Builder()
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(minBuf * 2)
                    .setAudioPlaybackCaptureConfig(captureConfig)
                    .build()
                if (intRec.state == AudioRecord.STATE_INITIALIZED) {
                    intRec.startRecording()
                    internalRecord = intRec
                } else {
                    intRec.release()
                }
            }
        }

        if (wantMic) {
            val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(SAMPLES_PER_FRAME * 4)
            runCatching {
                val rec = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    if (NoiseSuppressor.isAvailable()) {
                        noiseSuppressor = NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true }
                    }
                    rec.startRecording()
                    micRecord = rec
                } else {
                    rec.release()
                }
            }
        }

        if (internalRecord != null && micRecord != null) {
            internalThreadRunning.set(true)
            internalReaderThread = Thread({ readInternalLoop() }, "CutroomIntReader").apply { start() }
        }

        return micRecord != null || internalRecord != null
    }

    private fun readInternalLoop() {
        val rec = internalRecord ?: return
        val temp = ShortArray(SAMPLES_PER_FRAME * 2)
        while (internalThreadRunning.get()) {
            val read = rec.read(temp, 0, temp.size)
            if (read > 0) {
                synchronized(ringLock) {
                    for (i in 0 until read) {
                        internalRing[ringWritePos] = temp[i]
                        ringWritePos = (ringWritePos + 1) % INTERNAL_RING_SIZE
                        if (ringCount < INTERNAL_RING_SIZE) {
                            ringCount++
                        } else {
                            ringReadPos = (ringReadPos + 1) % INTERNAL_RING_SIZE
                        }
                    }
                }
            }
        }
    }

    private fun popInternalFromRing(dst: ShortArray, count: Int): Int {
        synchronized(ringLock) {
            val available = minOf(count, ringCount)
            for (i in 0 until available) {
                dst[i] = internalRing[ringReadPos]
                ringReadPos = (ringReadPos + 1) % INTERNAL_RING_SIZE
            }
            ringCount -= available
            for (i in available until count) dst[i] = 0
            return available
        }
    }

    fun readFrame(outBytes: ByteArray): Int {
        val intRec = internalRecord
        val mRec = micRecord
        if (intRec == null && mRec == null) return 0

        val intRead: Int
        val micRead: Int
        if (intRec != null && mRec != null) {
            micRead = mRec.read(micBuf, 0, micBuf.size)
            intRead = popInternalFromRing(internalBuf, SAMPLES_PER_FRAME * 2)
        } else if (intRec != null) {
            intRead = intRec.read(internalBuf, 0, internalBuf.size)
            micRead = 0
        } else {
            intRead = 0
            micRead = mRec!!.read(micBuf, 0, micBuf.size)
        }
        if (intRead <= 0 && micRead <= 0) return 0

        val frames = SAMPLES_PER_FRAME
        for (i in 0 until frames) {
            val intL = if (intRead > i * 2) internalBuf[i * 2].toFloat() else 0f
            val intR = if (intRead > i * 2 + 1) internalBuf[i * 2 + 1].toFloat() else 0f

            var cleanMic = 0f
            if (mRec != null) {
                val raw = if (micRead > i) micBuf[i].toFloat() else 0f
                val hpf = HPF_ALPHA * (prevFilteredMic + raw - prevRawMic)
                prevRawMic = raw
                prevFilteredMic = hpf

                if (abs(hpf) > 220f) {
                    holdRemaining = HOLD_SAMPLES
                } else if (holdRemaining > 0) {
                    holdRemaining--
                }

                val voiceActive = holdRemaining > 0
                val targetGate = if (voiceActive) 1.0f else 0.08f
                val gateCoeff = if (voiceActive) 0.004f else 0.0006f
                gateGain += (targetGate - gateGain) * gateCoeff

                val targetDuck = if (voiceActive) 0.16f else 0.45f
                val duckCoeff = if (voiceActive) 0.005f else 0.0004f
                musicDuckGain += (targetDuck - musicDuckGain) * duckCoeff

                cleanMic = hpf * gateGain * 1.65f
            }

            val outL: Short
            val outR: Short
            if (intRec != null && mRec != null) {
                outL = softLimit(intL * musicDuckGain + cleanMic * 1.6f)
                outR = softLimit(intR * musicDuckGain + cleanMic * 1.6f)
            } else if (intRec != null) {
                outL = intL.toInt().coerceIn(-32767, 32767).toShort()
                outR = intR.toInt().coerceIn(-32767, 32767).toShort()
            } else {
                val v = softLimit(cleanMic)
                outL = v
                outR = v
            }
            mixBuf[i * 2] = outL
            mixBuf[i * 2 + 1] = outR
        }

        val bb = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
        bb.asShortBuffer().put(mixBuf, 0, frames * 2)
        return frames * 4
    }

    private fun softLimit(sample: Float): Short {
        val norm = (sample / 32768.0).coerceIn(-4.0, 4.0)
        return (tanh(norm) * 32000.0).toInt().toShort()
    }

    fun release() {
        internalThreadRunning.set(false)
        runCatching { internalReaderThread?.join(500) }; internalReaderThread = null
        runCatching { noiseSuppressor?.release() }; noiseSuppressor = null
        runCatching { micRecord?.stop(); micRecord?.release() }; micRecord = null
        runCatching { internalRecord?.stop(); internalRecord?.release() }; internalRecord = null
    }
}
