package com.cutroom.studio

import com.cutroom.studio.core.media.AudioMixEngine
import com.cutroom.studio.core.media.AudioMixState
import com.cutroom.studio.core.media.AudioTrackClip
import com.cutroom.studio.core.media.AudioTrackSlot
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioMixEngineTest {
    @Test
    fun autoDuckingDipsMusicWhenVoiceoverIsActive() {
        val music = AudioTrackClip(uri = "content://music.mp3", displayName = "beat.mp3", startMs = 0L, durationMs = 30_000L)
        val vo = AudioTrackClip(uri = "file://vo.m4a", displayName = "vo.m4a", startMs = 2_000L, durationMs = 4_000L)
        val state = AudioMixState(musicClip = music, musicVolume = 0.8f, voiceoverClip = vo, duckingEnabled = true)

        val beforeVo = AudioMixEngine.computeGains(state, 1_000L)
        assertEquals(0.8f, beforeVo.musicGain, 0.001f)

        val duringVo = AudioMixEngine.computeGains(state, 3_500L)
        assertEquals(0.2f, duringVo.musicGain, 0.001f)
        assertEquals(1.0f, duringVo.voiceoverGain, 0.001f)

        val mutedState = state.toggleMute(AudioTrackSlot.ORIGINAL)
        assertEquals(0f, AudioMixEngine.computeGains(mutedState, 3_500L).originalGain, 0.001f)
    }
}
