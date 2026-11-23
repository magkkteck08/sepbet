package com.cutroom.studio.core.rendering

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.cutroom.studio.core.media.ImageOverlayItem
import com.cutroom.studio.core.media.TextFontFamily
import com.cutroom.studio.core.media.TextOverlayItem
import com.cutroom.studio.core.media.TimelineClip
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportOutput(
    val displayPath: String,
    val contentUri: Uri?
)

@OptIn(UnstableApi::class)
class ExportHandle(private val transformer: Transformer) {
    private val holder = ProgressHolder()
    fun progressPercent(): Int {
        val state = transformer.getProgress(holder)
        return if (state == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress.coerceIn(0, 100) else -1
    }
    fun cancel() {
        runCatching { transformer.cancel() }
    }
}

enum class ExportResolution(val label: String, val shortEdgePx: Int, val bitrateBps: Int) {
    HD_720("720p HD", 720, 7_500_000),
    FHD_1080("1080p Full HD", 1080, 12_000_000)
}

enum class ExportAspectRatio(val label: String, val ratio: Float) {
    ORIGINAL("Original", 0f),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_1_1("1:1", 1f),
    RATIO_4_5("4:5", 4f / 5f);

    fun next(): ExportAspectRatio = entries[(ordinal + 1) % entries.size]

    fun dimensionsFor(baseSize: Int, sourceW: Int, sourceH: Int): Pair<Int, Int> {
        val (w, h) = when (this) {
            ORIGINAL -> {
                if (sourceW > 0 && sourceH > 0) {
                    if (sourceW >= sourceH) {
                        ((baseSize.toFloat() * sourceW / sourceH).toInt()) to baseSize
                    } else {
                        baseSize to ((baseSize.toFloat() * sourceH / sourceW).toInt())
                    }
                } else {
                    ((baseSize * 16) / 9) to baseSize
                }
            }
            RATIO_16_9 -> ((baseSize * 16) / 9) to baseSize
            RATIO_9_16 -> baseSize to ((baseSize * 16) / 9)
            RATIO_1_1 -> baseSize to baseSize
            RATIO_4_5 -> ((baseSize * 4) / 5) to baseSize
        }
        return (((w / 2) * 2).coerceAtLeast(360)) to (((h / 2) * 2).coerceAtLeast(360))
    }
}

@OptIn(UnstableApi::class)
private class GainAudioProcessor(private val gain: Float) : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        val g = gain.coerceIn(0f, 1.5f)
        while (inputBuffer.hasRemaining()) {
            val sample = inputBuffer.short
            val scaled = (sample * g).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            out.putShort(scaled)
        }
        out.flip()
    }
}

@OptIn(UnstableApi::class)
private class TimedCompositeOverlay(
    private val textOverlays: List<TextOverlayItem>,
    private val imageOverlays: List<ImageOverlayItem>,
    private val decodedImages: Map<String, Bitmap>,
    private val widthPx: Int,
    private val heightPx: Int
) : BitmapOverlay() {
    private var lastKey: String? = null
    private var cachedBitmap: Bitmap? = null

    private fun resolveTypeface(family: TextFontFamily, isItalic: Boolean): Typeface {
        val style = if (isItalic) Typeface.BOLD_ITALIC else Typeface.BOLD
        return when (family) {
            TextFontFamily.SANS -> Typeface.create(Typeface.SANS_SERIF, style)
            TextFontFamily.SERIF -> Typeface.create(Typeface.SERIF, style)
            TextFontFamily.MONO -> Typeface.create(Typeface.MONOSPACE, style)
            TextFontFamily.CONDENSED -> Typeface.create("sans-serif-condensed", style)
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val ms = presentationTimeUs / 1000L
        val activeTexts = textOverlays.filter { it.text.isNotBlank() && it.isVisibleAt(ms) }
        val activeImages = imageOverlays.filter { it.isVisibleAt(ms) }
        val key = activeTexts.joinToString(",") { "${it.id}:${it.rotationDeg}:${it.fontSizeSp}:${it.fontFamily.name}" } +
            "|" + activeImages.joinToString(",") { "${it.id}:${it.opacity}:${it.scale}" }

        val existing = cachedBitmap
        if (key == lastKey && existing != null && !existing.isRecycled) return existing

        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val refDim = minOf(widthPx, heightPx).toFloat()

        activeImages.forEach { item ->
            val src = decodedImages[item.id] ?: return@forEach
            val targetH = (refDim * item.scale).coerceIn(56f, refDim * 0.78f)
            val ratio = src.width.toFloat() / src.height.coerceAtLeast(1).toFloat()
            val targetW = targetH * ratio
            val cx = widthPx * item.xFraction.coerceIn(0.08f, 0.92f)
            val cy = heightPx * item.yFraction.coerceIn(0.08f, 0.92f)
            val dst = RectF(cx - targetW / 2f, cy - targetH / 2f, cx + targetW / 2f, cy + targetH / 2f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (item.opacity * 255f).toInt().coerceIn(25, 255)
            }
            canvas.save()
            val clipPath = Path().apply { addRoundRect(dst, 18f, 18f, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(src, null, dst, paint)
            canvas.restore()
        }

        activeTexts.forEach { item ->
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                color = item.style.textColor
                textSize = item.fontSizeSp * (refDim / 360f)
                typeface = resolveTypeface(item.fontFamily, item.style.isItalic)
                if (item.style.bgColor == 0) setShadowLayer(4f, 0f, 2f, 0xCC000000.toInt())
            }
            val padX = textPaint.textSize * 0.48f
            val padY = textPaint.textSize * 0.28f
            val margin = widthPx * 0.04f
            val maxTextW = (widthPx - (margin * 2f) - (padX * 2f)).toInt().coerceAtLeast(120)

            val layout = StaticLayout.Builder.obtain(item.text, 0, item.text.length, textPaint, maxTextW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.12f)
                .setIncludePad(false)
                .build()

            var actualMaxLineW = 0f
            for (lineIdx in 0 until layout.lineCount) {
                actualMaxLineW = maxOf(actualMaxLineW, layout.getLineWidth(lineIdx))
            }
            val boxW = (actualMaxLineW + padX * 2f).coerceAtMost(widthPx - margin * 2f)
            val boxH = layout.height + padY * 2f

            val rawCx = widthPx * item.xFraction.coerceIn(0.05f, 0.95f)
            val rawCy = heightPx * item.yFraction.coerceIn(0.05f, 0.95f)
            val left = (rawCx - boxW / 2f).coerceIn(margin, (widthPx - boxW - margin).coerceAtLeast(margin))
            val top = (rawCy - boxH / 2f).coerceIn(margin, (heightPx - boxH - margin).coerceAtLeast(margin))
            val cx = left + boxW / 2f
            val cy = top + boxH / 2f

            canvas.save()
            if (item.rotationDeg != 0f) canvas.rotate(item.rotationDeg, cx, cy)
            if (item.style.bgColor != 0) {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = item.style.bgColor }
                canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), textPaint.textSize * 0.35f, textPaint.textSize * 0.35f, bgPaint)
            }
            val textOriginX = left + (boxW - layout.width) / 2f
            canvas.translate(textOriginX, top + padY)
            layout.draw(canvas)
            canvas.restore()
        }

        cachedBitmap = bmp
        lastKey = key
        return bmp
    }
}

object VideoExportEngine {
    @OptIn(UnstableApi::class)
    fun export(
        context: Context,
        clips: List<TimelineClip>,
        textOverlays: List<TextOverlayItem>,
        imageOverlays: List<ImageOverlayItem>,
        resolution: ExportResolution,
        aspectRatio: ExportAspectRatio = ExportAspectRatio.ORIGINAL,
        videoVolume: Float = 1.0f,
        musicUri: String? = null,
        musicVolume: Float = 0.45f,
        onComplete: (ExportOutput) -> Unit,
        onError: (String) -> Unit
    ): ExportHandle? {
        if (clips.isEmpty()) {
            onError("Import at least one video clip first")
            return null
        }

        val first = clips.first()
        val (outW, outH) = aspectRatio.dimensionsFor(resolution.shortEdgePx, first.width, first.height)
        val cacheOut = File(context.cacheDir, "cutroom_export_${System.currentTimeMillis()}.mp4")
        val videoEffects = mutableListOf<Effect>(
            Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT)
        )

        val decodedImages = mutableMapOf<String, Bitmap>()
        if (textOverlays.isNotEmpty() || imageOverlays.isNotEmpty()) {
            imageOverlays.forEach { item ->
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(item.uri))?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()?.let { decodedImages[item.id] = it }
            }
            videoEffects.add(OverlayEffect(listOf(TimedCompositeOverlay(textOverlays, imageOverlays, decodedImages, outW, outH))))
        }

        val videoAudioEffects = if (videoVolume < 0.99f) listOf<AudioProcessor>(GainAudioProcessor(videoVolume)) else emptyList()
        val editedItems = clips.map { clip ->
            val mediaItem = MediaItem.Builder()
                .setUri(clip.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs)
                        .setEndPositionMs(clip.trimEndMs)
                        .build()
                )
                .build()
            EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(videoAudioEffects, videoEffects))
                .build()
        }

        val sequences = mutableListOf(EditedMediaItemSequence(editedItems))
        if (!musicUri.isNullOrBlank() && musicVolume > 0.01f) {
            val totalVideoMs = clips.sumOf { it.effectiveDurationMs }.coerceAtLeast(1_000L)
            val musicItem = MediaItem.Builder()
                .setUri(musicUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(0L)
                        .setEndPositionMs(totalVideoMs)
                        .build()
                )
                .build()
            val editedMusic = EditedMediaItem.Builder(musicItem)
                .setRemoveVideo(true)
                .setEffects(Effects(listOf(GainAudioProcessor(musicVolume)), emptyList()))
                .build()
            sequences.add(EditedMediaItemSequence(listOf(editedMusic)))
        }

        val composition = Composition.Builder(sequences).build()
        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(resolution.bitrateBps).build())
            .setEnableFallback(true)
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    decodedImages.values.forEach { runCatching { it.recycle() } }
                    val saved = saveToMoviesCutroom(context, cacheOut)
                    runCatching { cacheOut.delete() }
                    if (saved != null) onComplete(saved) else onError("Could not save to Movies/Cutroom")
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    decodedImages.values.forEach { runCatching { it.recycle() } }
                    runCatching { cacheOut.delete() }
                    onError("Export failed: ${exportException.localizedMessage ?: exportException.errorCodeName}")
                }
            })
            .build()

        transformer.start(composition, cacheOut.absolutePath)
        return ExportHandle(transformer)
    }

    private fun saveToMoviesCutroom(context: Context, sourceFile: File): ExportOutput? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "Cutroom_Ad_$stamp.mp4"
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Cutroom")
                }
                val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                context.contentResolver.openOutputStream(uri)?.use { out -> sourceFile.inputStream().use { it.copyTo(out) } }
                ExportOutput("Movies/Cutroom/$fileName", uri)
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Cutroom").apply { mkdirs() }
                val dest = File(dir, fileName)
                sourceFile.copyTo(dest, overwrite = true)
                ExportOutput(dest.absolutePath, Uri.fromFile(dest))
            }
        }.getOrNull()
    }
}
