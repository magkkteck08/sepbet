package com.cutroom.studio.core.recording

import android.media.MediaCodecList
import android.media.MediaFormat
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class RecordingResolution(val label: String, val shortEdge: Int, val longEdge: Int, val bitrateBps: Int) {
    HD_720("720p", 720, 1280, 10_000_000),
    FHD_1080("1080p", 1080, 1920, 16_000_000),
    QHD_1440("1440p", 1440, 2560, 24_000_000),
    UHD_4K("4K", 2160, 3840, 40_000_000)
}

enum class RecordingAudioMode(val label: String) {
    MICROPHONE("Microphone"),
    INTERNAL("Internal"),
    INTERNAL_AND_MIC("Internal + Mic"),
    MUTE("Mute")
}

enum class RecordingCodec(val label: String, val mimeType: String) {
    H264("H.264", MediaFormat.MIMETYPE_VIDEO_AVC),
    HEVC("HEVC", MediaFormat.MIMETYPE_VIDEO_HEVC)
}

data class RecordingConfig(
    val resolution: RecordingResolution = RecordingResolution.FHD_1080,
    val fps: Int = 30,
    val isLandscape: Boolean = false,
    val audioMode: RecordingAudioMode = RecordingAudioMode.MICROPHONE,
    val codec: RecordingCodec = RecordingCodec.H264
) {
    val width: Int get() = if (isLandscape) resolution.longEdge else resolution.shortEdge
    val height: Int get() = if (isLandscape) resolution.shortEdge else resolution.longEdge

    fun resolveCaptureSize(screenWidth: Int, screenHeight: Int): Pair<Int, Int> {
        val rawShort = min(screenWidth, screenHeight).coerceAtLeast(360)
        val rawLong = max(screenWidth, screenHeight).coerceAtLeast(640)
        val targetShort = min(resolution.shortEdge, rawShort)
        val scale = targetShort.toDouble() / rawShort.toDouble()
        val alignedShort = ((targetShort / 16) * 16).coerceAtLeast(368)
        val alignedLong = (((rawLong * scale).roundToInt() / 16) * 16).coerceAtLeast(640)
        return if (isLandscape) alignedLong to alignedShort else alignedShort to alignedLong
    }
}

object DeviceRecordingCapabilities {
    fun supportsHevcEncoder(): Boolean {
        return try {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any {
                it.isEncoder && it.supportedTypes.any { type -> type.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true) }
            }
        } catch (_: Throwable) {
            false
        }
    }
}
