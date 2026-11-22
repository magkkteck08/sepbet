package com.cutroom.studio.core.recording

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.projection.MediaProjection
import android.view.Surface
import java.io.FileDescriptor
import java.util.concurrent.atomic.AtomicBoolean

internal class MediaMuxerRecorder(
    private val config: RecordingConfig,
    private val width: Int,
    private val height: Int,
    private val outputFd: FileDescriptor,
    private val projection: MediaProjection
) {
    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var audioCapture: AudioCaptureEngine? = null
    private var muxer: MediaMuxer? = null

    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var hasAudio = false
    private var muxerStarted = false
    private var sawVideoKeyframe = false
    private val muxerLock = Any()

    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private var pauseStartUs = 0L
    private var totalPausedUs = 0L
    private var lastVideoPtsUs = 0L

    private var videoThread: Thread? = null
    private var audioThread: Thread? = null

    lateinit var inputSurface: Surface
        private set

    fun prepare() {
        val useHevc = config.codec == RecordingCodec.HEVC && DeviceRecordingCapabilities.supportsHevcEncoder()
        val videoMime = if (useHevc) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
        val vFormat = MediaFormat.createVideoFormat(videoMime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, config.resolution.bitrateBps)
            setInteger(MediaFormat.KEY_FRAME_RATE, config.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val vCodec = MediaCodec.createEncoderByType(videoMime)
        vCodec.configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = vCodec.createInputSurface()
        videoEncoder = vCodec

        if (config.audioMode != RecordingAudioMode.MUTE) {
            val capture = AudioCaptureEngine(config.audioMode, projection)
            if (capture.start()) {
                audioCapture = capture
                val aFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AudioCaptureEngine.SAMPLE_RATE, AudioCaptureEngine.CHANNEL_COUNT).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, AudioCaptureEngine.FRAME_BYTES * 2)
                }
                val aCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                aCodec.configure(aFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                audioEncoder = aCodec
                hasAudio = true
            }
        }

        muxer = MediaMuxer(outputFd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    fun start() {
        running.set(true)
        videoEncoder?.start()
        audioEncoder?.start()

        videoThread = Thread({ drainVideoLoop() }, "CutroomVideoEnc").apply { start() }
        if (hasAudio) {
            audioThread = Thread({ runAudioLoop() }, "CutroomAudioEnc").apply { start() }
        }
    }

    fun pause() {
        if (paused.compareAndSet(false, true)) {
            pauseStartUs = System.nanoTime() / 1000L
        }
    }

    fun resume() {
        if (paused.compareAndSet(true, false)) {
            totalPausedUs += (System.nanoTime() / 1000L) - pauseStartUs
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { videoEncoder?.signalEndOfInputStream() }
        runCatching { videoThread?.join(2500) }
        runCatching { audioThread?.join(2500) }

        audioCapture?.release()
        audioCapture = null

        runCatching { videoEncoder?.stop(); videoEncoder?.release() }
        videoEncoder = null
        runCatching { audioEncoder?.stop(); audioEncoder?.release() }
        audioEncoder = null
        runCatching { inputSurface.release() }

        synchronized(muxerLock) {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            muxer = null
            muxerStarted = false
        }
    }

    private fun tryStartMuxerLocked() {
        if (muxerStarted) return
        val ready = videoTrackIndex >= 0 && (!hasAudio || audioTrackIndex >= 0)
        if (ready) {
            muxer?.start()
            muxerStarted = true
        }
    }

    private fun drainVideoLoop() {
        val codec = videoEncoder ?: return
        val info = MediaCodec.BufferInfo()
        var basePtsUs = -1L

        while (running.get()) {
            val idx = codec.dequeueOutputBuffer(info, 10_000L)
            if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                synchronized(muxerLock) {
                    videoTrackIndex = muxer?.addTrack(codec.outputFormat) ?: -1
                    tryStartMuxerLocked()
                }
            } else if (idx >= 0) {
                val buf = codec.getOutputBuffer(idx)
                if (buf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && !paused.get()) {
                    synchronized(muxerLock) {
                        if (muxerStarted) {
                            if (!sawVideoKeyframe && (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0) {
                                sawVideoKeyframe = true
                            }
                            if (sawVideoKeyframe) {
                                if (basePtsUs < 0L) basePtsUs = info.presentationTimeUs
                                val adjustedPts = (info.presentationTimeUs - basePtsUs - totalPausedUs).coerceAtLeast(lastVideoPtsUs + 1)
                                lastVideoPtsUs = adjustedPts
                                info.presentationTimeUs = adjustedPts
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                muxer?.writeSampleData(videoTrackIndex, buf, info)
                            }
                        }
                    }
                }
                codec.releaseOutputBuffer(idx, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }

    private fun runAudioLoop() {
        val codec = audioEncoder ?: return
        val capture = audioCapture ?: return
        val pcm = ByteArray(AudioCaptureEngine.FRAME_BYTES)
        val info = MediaCodec.BufferInfo()
        var totalSamples = 0L

        while (running.get()) {
            val bytesRead = capture.readFrame(pcm)
            if (bytesRead > 0 && !paused.get()) {
                val inIdx = codec.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val inBuf = codec.getInputBuffer(inIdx)
                    inBuf?.clear()
                    inBuf?.put(pcm, 0, bytesRead)
                    val ptsUs = (totalSamples * 1_000_000L) / AudioCaptureEngine.SAMPLE_RATE
                    totalSamples += bytesRead / (AudioCaptureEngine.CHANNEL_COUNT * 2)
                    codec.queueInputBuffer(inIdx, 0, bytesRead, ptsUs, 0)
                }
            }

            var outIdx = codec.dequeueOutputBuffer(info, 5_000L)
            while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    synchronized(muxerLock) {
                        audioTrackIndex = muxer?.addTrack(codec.outputFormat) ?: -1
                        tryStartMuxerLocked()
                    }
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                        synchronized(muxerLock) {
                            if (muxerStarted) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                muxer?.writeSampleData(audioTrackIndex, outBuf, info)
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                }
                outIdx = codec.dequeueOutputBuffer(info, 0L)
            }
        }
    }
}
