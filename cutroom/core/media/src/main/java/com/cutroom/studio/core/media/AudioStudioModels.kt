package com.cutroom.studio.core.media

import java.util.UUID

enum class AudioTrackSlot(val code: String, val label: String) {
    ORIGINAL("A1", "Original"),
    MUSIC("A2", "Music"),
    VOICEOVER("A3", "Voiceover")
}

data class AudioTrackClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val displayName: String,
    val startMs: Long = 0L,
    val durationMs: Long = 5_000L
) {
    val endMs: Long get() = startMs + durationMs
    fun isActiveAt(playheadMs: Long): Boolean = playheadMs in startMs..endMs
}

data class AudioMixState(
    val originalVolume: Float = 1.0f,
    val originalMuted: Boolean = false,
    val musicClip: AudioTrackClip? = null,
    val musicVolume: Float = 0.65f,
    val musicMuted: Boolean = false,
    val voiceoverClip: AudioTrackClip? = null,
    val voiceoverVolume: Float = 1.0f,
    val voiceoverMuted: Boolean = false,
    val duckingEnabled: Boolean = true
) {
    fun volumeOf(slot: AudioTrackSlot): Float = when (slot) {
        AudioTrackSlot.ORIGINAL -> originalVolume
        AudioTrackSlot.MUSIC -> musicVolume
        AudioTrackSlot.VOICEOVER -> voiceoverVolume
    }

    fun isMuted(slot: AudioTrackSlot): Boolean = when (slot) {
        AudioTrackSlot.ORIGINAL -> originalMuted
        AudioTrackSlot.MUSIC -> musicMuted
        AudioTrackSlot.VOICEOVER -> voiceoverMuted
    }

    fun withVolume(slot: AudioTrackSlot, value: Float): AudioMixState {
        val v = value.coerceIn(0f, 1f)
        return when (slot) {
            AudioTrackSlot.ORIGINAL -> copy(originalVolume = v, originalMuted = false)
            AudioTrackSlot.MUSIC -> copy(musicVolume = v, musicMuted = false)
            AudioTrackSlot.VOICEOVER -> copy(voiceoverVolume = v, voiceoverMuted = false)
        }
    }

    fun toggleMute(slot: AudioTrackSlot): AudioMixState = when (slot) {
        AudioTrackSlot.ORIGINAL -> copy(originalMuted = !originalMuted)
        AudioTrackSlot.MUSIC -> copy(musicMuted = !musicMuted)
        AudioTrackSlot.VOICEOVER -> copy(voiceoverMuted = !voiceoverMuted)
    }
}

data class EffectiveAudioGains(
    val originalGain: Float,
    val musicGain: Float,
    val voiceoverGain: Float
)

object AudioMixEngine {
    fun computeGains(state: AudioMixState, playheadMs: Long): EffectiveAudioGains {
        val voActive = state.voiceoverClip != null && !state.voiceoverMuted && state.voiceoverClip.isActiveAt(playheadMs)
        val duckFactor = if (state.duckingEnabled && voActive) 0.25f else 1.0f
        val orig = if (state.originalMuted) 0f else state.originalVolume.coerceIn(0f, 1f)
        val music = if (state.musicMuted || state.musicClip == null) 0f else (state.musicVolume * duckFactor).coerceIn(0f, 1f)
        val vo = if (state.voiceoverMuted || state.voiceoverClip == null) 0f else state.voiceoverVolume.coerceIn(0f, 1f)
        return EffectiveAudioGains(orig, music, vo)
    }
}
