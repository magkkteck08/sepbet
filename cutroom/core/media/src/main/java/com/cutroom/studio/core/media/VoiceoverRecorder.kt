package com.cutroom.studio.core.media

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import java.io.File

class VoiceoverRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startWallMs: Long = 0L

    val isRecording: Boolean get() = recorder != null

    fun start(): Boolean {
        if (recorder != null) return false
        return runCatching {
            val dir = File(context.cacheDir, "voiceovers").apply { mkdirs() }
            val outFile = File(dir, "VO_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(48_000)
            mr.setAudioEncodingBitRate(128_000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            currentFile = outFile
            startWallMs = System.currentTimeMillis()
            true
        }.getOrElse {
            stopAndDiscard()
            false
        }
    }

    fun stop(timelineStartMs: Long): AudioTrackClip? {
        val mr = recorder ?: return null
        val file = currentFile
        val elapsed = (System.currentTimeMillis() - startWallMs).coerceAtLeast(1_000L)
        recorder = null
        currentFile = null
        runCatching { mr.stop() }
        runCatching { mr.release() }
        if (file == null || !file.exists() || file.length() == 0L) return null
        return AudioTrackClip(
            uri = Uri.fromFile(file).toString(),
            displayName = file.name,
            startMs = timelineStartMs,
            durationMs = elapsed
        )
    }

    fun stopAndDiscard() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { currentFile?.delete() }
        currentFile = null
    }
}
