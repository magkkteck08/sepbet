package com.cutroom.studio.feature.editor

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Build
import android.view.Gravity
import android.view.TextureView
import android.widget.FrameLayout
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.VideoSize
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.cutroom.studio.core.design.CutroomColors
import com.cutroom.studio.core.design.CutroomIcons
import com.cutroom.studio.core.design.CutroomOptionChip
import com.cutroom.studio.core.media.ImageOverlayItem
import com.cutroom.studio.core.media.MediaMetadataHelper
import com.cutroom.studio.core.media.OverlayAnimation
import com.cutroom.studio.core.media.OverlayEngine
import com.cutroom.studio.core.media.OverlayPosition
import com.cutroom.studio.core.media.PipVideoOverlayItem
import com.cutroom.studio.core.media.TimecodeFormatter
import com.cutroom.studio.core.media.TimelineClip
import com.cutroom.studio.core.media.TimelineEditorEngine
import com.cutroom.studio.core.media.TimelineHistory
import com.cutroom.studio.core.rendering.ColourControl
import com.cutroom.studio.core.rendering.ColourEffectBuilder
import com.cutroom.studio.core.rendering.ColourGradeState
import com.cutroom.studio.core.rendering.ColourPresets
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

enum class StudioTool(val label: String, val icon: ImageVector) {
    TRIM("Trim", CutroomIcons.Trim),
    SPLIT("Split", CutroomIcons.Split),
    AUDIO("Audio", CutroomIcons.Audio),
    TEXT("Text", CutroomIcons.Text),
    IMAGES("Images", CutroomIcons.Image),
    COLOUR("Colour", CutroomIcons.Colour),
    TRANSITIONS("Transitions", CutroomIcons.Transitions),
    EFFECTS("Effects", CutroomIcons.Effects)
}

private data class RemainingTrackSpec(val code: String, val name: String)

private val RemainingTracks = listOf(
    RemainingTrackSpec("TXT", "Titles"),
    RemainingTrackSpec("A1", "Original Audio"),
    RemainingTrackSpec("A2", "Music"),
    RemainingTrackSpec("A3", "Voiceover / SFX")
)

private fun OverlayPosition.toAlignment(): Alignment = when (this) {
    OverlayPosition.TOP_LEFT -> Alignment.TopStart
    OverlayPosition.TOP_RIGHT -> Alignment.TopEnd
    OverlayPosition.BOTTOM_LEFT -> Alignment.BottomStart
    OverlayPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
    OverlayPosition.CENTER -> Alignment.Center
}

@OptIn(UnstableApi::class)
@Composable
fun StudioScreen(
    projectName: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var videoClips by remember { mutableStateOf<List<TimelineClip>>(emptyList()) }
    var imageOverlays by remember { mutableStateOf<List<ImageOverlayItem>>(emptyList()) }
    var pipOverlay by remember { mutableStateOf<PipVideoOverlayItem?>(null) }
    var selectedImageId by remember { mutableStateOf<String?>(null) }
    val history = remember { TimelineHistory<List<TimelineClip>>() }
    var historyVersion by remember { mutableIntStateOf(0) }
    var selectedClipIndex by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var activeTool by remember { mutableStateOf<StudioTool?>(null) }
    var aspectRatio by remember { mutableStateOf("16:9") }
    var colourGrade by remember { mutableStateOf(ColourGradeState()) }
    var activeColourControl by remember { mutableStateOf(ColourControl.BRIGHTNESS) }
    var videoAspectRatio by remember { mutableStateOf(16f / 9f) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    val pipPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
        }
    }

    fun commitEdit(next: List<TimelineClip>, message: String, nextSelected: Int = selectedClipIndex) {
        if (next == videoClips) {
            statusBanner = "Move playhead inside clip first"
            return
        }
        history.record(videoClips)
        historyVersion++
        videoClips = next
        selectedClipIndex = if (next.isEmpty()) 0 else nextSelected.coerceIn(0, next.lastIndex)
        statusBanner = message
    }

    DisposableEffect(exoPlayer, pipPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (pipOverlay != null) {
                    if (playing) pipPlayer.play() else pipPlayer.pause()
                }
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                } else if (state == Player.STATE_ENDED) {
                    isPlaying = false
                    pipPlayer.pause()
                }
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspectRatio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                }
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                selectedClipIndex = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            pipPlayer.release()
        }
    }

    LaunchedEffect(videoClips) {
        if (videoClips.isEmpty()) {
            exoPlayer.clearMediaItems()
            positionMs = 0L
            durationMs = 0L
        } else {
            val items = videoClips.map { clip ->
                MediaItem.Builder()
                    .setUri(clip.uri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.trimStartMs)
                            .setEndPositionMs(clip.trimEndMs)
                            .build()
                    )
                    .build()
            }
            val targetIdx = selectedClipIndex.coerceIn(0, items.lastIndex)
            exoPlayer.setMediaItems(items, targetIdx, 0L)
            exoPlayer.prepare()
            positionMs = 0L
            durationMs = videoClips[targetIdx].effectiveDurationMs
        }
    }



    LaunchedEffect(pipOverlay?.uri) {
        val currentPip = pipOverlay
        if (currentPip == null) {
            pipPlayer.clearMediaItems()
        } else {
            pipPlayer.setMediaItem(MediaItem.fromUri(currentPip.uri))
            pipPlayer.prepare()
            if (isPlaying) pipPlayer.play()
        }
    }

    LaunchedEffect(isPlaying, videoClips.size) {
        while (isPlaying) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            if (d > 0L) durationMs = d
            delay(60L)
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val imported = uris.map { uri ->
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                TimelineClip.fromImported(MediaMetadataHelper.inspect(context, uri))
            }
            commitEdit(videoClips + imported, "Imported ${imported.size} clip(s)", videoClips.size)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val meta = MediaMetadataHelper.inspect(context, uri)
            val item = ImageOverlayItem(
                uri = uri.toString(),
                displayName = meta.displayName,
                startMs = positionMs,
                durationMs = 4_000L
            )
            imageOverlays = imageOverlays + item
            selectedImageId = item.id
            statusBanner = "Added image overlay: ${meta.displayName}"
        }
    }

    val pipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val meta = MediaMetadataHelper.inspect(context, uri)
            pipOverlay = PipVideoOverlayItem(
                uri = uri.toString(),
                displayName = meta.displayName,
                startMs = positionMs,
                durationMs = meta.durationMs
            )
            statusBanner = "Added V2 PiP: ${meta.displayName}"
        }
    }

    fun openMediaPicker() { mediaPickerLauncher.launch(arrayOf("video/*")) }

    fun updateSelectedImage(transform: (ImageOverlayItem) -> ImageOverlayItem, msg: String) {
        val targetId = selectedImageId ?: imageOverlays.lastOrNull()?.id
        if (targetId == null) {
            statusBanner = "Add an image overlay first"
            return
        }
        imageOverlays = imageOverlays.map { if (it.id == targetId) transform(it) else it }
        statusBanner = msg
    }

    fun handleToolAction(tool: StudioTool, action: String) {
        if (tool == StudioTool.IMAGES) {
            when (action) {
                "Add Image" -> imagePickerLauncher.launch(arrayOf("image/*"))
                "Add PiP (V2)" -> pipPickerLauncher.launch(arrayOf("video/*"))
                "Position" -> {
                    if (selectedImageId != null || imageOverlays.isNotEmpty()) {
                        updateSelectedImage({ it.copy(position = it.position.next()) }, "Moved image overlay")
                    } else if (pipOverlay != null) {
                        pipOverlay = pipOverlay!!.copy(position = pipOverlay!!.position.next())
                        statusBanner = "Moved PiP to ${pipOverlay!!.position.label}"
                    } else statusBanner = "Add an image or PiP first"
                }
                "Scale" -> {
                    if (selectedImageId != null || imageOverlays.isNotEmpty()) {
                        updateSelectedImage({ it.copy(scale = OverlayEngine.cycleScale(it.scale)) }, "Resized image overlay")
                    } else if (pipOverlay != null) {
                        pipOverlay = pipOverlay!!.copy(scale = OverlayEngine.cycleScale(pipOverlay!!.scale))
                        statusBanner = "Resized PiP"
                    } else statusBanner = "Add an image or PiP first"
                }
                "Fade" -> updateSelectedImage({ it.copy(animation = if (it.animation == OverlayAnimation.FADE) OverlayAnimation.NONE else OverlayAnimation.FADE) }, "Toggled Fade animation")
                "Subtle Zoom" -> updateSelectedImage({ it.copy(animation = if (it.animation == OverlayAnimation.SUBTLE_ZOOM) OverlayAnimation.NONE else OverlayAnimation.SUBTLE_ZOOM) }, "Toggled Subtle Zoom")
                "Duration +2s" -> updateSelectedImage({ it.copy(durationMs = it.durationMs + 2_000L) }, "Extended overlay +2s")
                "Remove" -> {
                    val targetId = selectedImageId ?: imageOverlays.lastOrNull()?.id
                    if (targetId != null) {
                        imageOverlays = imageOverlays.filterNot { it.id == targetId }
                        selectedImageId = imageOverlays.lastOrNull()?.id
                        statusBanner = "Removed image overlay"
                    } else if (pipOverlay != null) {
                        pipOverlay = null
                        statusBanner = "Removed V2 PiP"
                    }
                }
            }
            return
        }
        if (videoClips.isEmpty()) {
            statusBanner = "Import a video clip first"
            return
        }
        val idx = selectedClipIndex.coerceIn(0, videoClips.lastIndex)
        when (tool) {
            StudioTool.TRIM -> when (action) {
                "Trim Start" -> commitEdit(TimelineEditorEngine.trimStartToPlayhead(videoClips, idx, positionMs), "Trimmed start at ${TimecodeFormatter.formatMs(positionMs)}")
                "Trim End" -> commitEdit(TimelineEditorEngine.trimEndToPlayhead(videoClips, idx, positionMs), "Trimmed end at ${TimecodeFormatter.formatMs(positionMs)}")
                "Duplicate" -> commitEdit(TimelineEditorEngine.duplicateClip(videoClips, idx), "Duplicated clip", idx + 1)
                "Delete" -> commitEdit(TimelineEditorEngine.deleteClip(videoClips, idx), "Deleted clip", (idx - 1).coerceAtLeast(0))
            }
            StudioTool.SPLIT -> when (action) {
                "Split at Playhead" -> commitEdit(TimelineEditorEngine.splitAtPlayhead(videoClips, idx, positionMs), "Split clip at ${TimecodeFormatter.formatMs(positionMs)}", idx)
                "Move Left" -> commitEdit(TimelineEditorEngine.moveClip(videoClips, idx, idx - 1), "Moved clip left", (idx - 1).coerceAtLeast(0))
                "Move Right" -> commitEdit(TimelineEditorEngine.moveClip(videoClips, idx, idx + 1), "Moved clip right", (idx + 1).coerceAtMost(videoClips.lastIndex))
            }
            else -> statusBanner = "$action wires in upcoming phase"
        }
    }

    val canUndo = historyVersion >= 0 && history.canUndo
    val canRedo = historyVersion >= 0 && history.canRedo

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CutroomColors.CharcoalBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CutroomColors.CharcoalSurface)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = CutroomIcons.Back, contentDescription = "Back", tint = CutroomColors.TextPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = projectName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = canUndo) {
                        history.undo(videoClips)?.let { prev ->
                            videoClips = prev
                            selectedClipIndex = if (prev.isEmpty()) 0 else selectedClipIndex.coerceIn(0, prev.lastIndex)
                            historyVersion++
                            statusBanner = "Undone"
                        }
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = CutroomIcons.Undo, contentDescription = "Undo", tint = if (canUndo) CutroomColors.TextPrimary else CutroomColors.TextMuted.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = canRedo) {
                        history.redo(videoClips)?.let { next ->
                            videoClips = next
                            selectedClipIndex = if (next.isEmpty()) 0 else selectedClipIndex.coerceIn(0, next.lastIndex)
                            historyVersion++
                            statusBanner = "Redone"
                        }
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = CutroomIcons.Redo, contentDescription = "Redo", tint = if (canRedo) CutroomColors.TextPrimary else CutroomColors.TextMuted.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(CutroomColors.CharcoalElevated).clickable { openMediaPicker() }.padding(horizontal = 9.dp, vertical = 7.dp)
                ) {
                    Text(text = "+ Clip", color = CutroomColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(CutroomColors.AccentGold).clickable { statusBanner = "Export Engine (Media3 Transformer) wires in Phase 11." }.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(text = "Export", color = CutroomColors.CanvasBlack, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(CutroomColors.CanvasBlack)
        ) {
            if (videoClips.isNotEmpty()) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            player = exoPlayer
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                        }
                    },
                    update = { view -> if (view.player !== exoPlayer) view.player = exoPlayer },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(16.dp))
                        .background(CutroomColors.CharcoalSurface)
                        .clickable { openMediaPicker() }
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(imageVector = CutroomIcons.ImportMedia, contentDescription = "Import Video", tint = CutroomColors.AccentGold, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = "Tap to Import Video", color = CutroomColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(text = "Pick recordings from Movies/Cutroom or Gallery", color = CutroomColors.TextMuted, fontSize = 11.sp)
                }
            }

            if (colourGrade.vignette > 0.01f) {
                Box(modifier = Modifier.fillMaxSize().background(Brush.radialGradient(colors = listOf(Color.Transparent, Color.Black.copy(alpha = (colourGrade.vignette * 0.65f).coerceIn(0f, 0.72f))))))
            }

            pipOverlay?.let { pip ->
                if (pip.isVisibleAt(positionMs) || videoClips.isEmpty()) {
                    val pipW = (320 * pip.scale).toInt().coerceIn(84, 210).dp
                    val pipH = (190 * pip.scale).toInt().coerceIn(56, 140).dp
                    Box(
                        modifier = Modifier
                            .align(pip.position.toAlignment())
                            .padding(14.dp)
                            .size(width = pipW, height = pipH)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.5.dp, CutroomColors.AccentGold, RoundedCornerShape(10.dp))
                            .background(CutroomColors.CharcoalSurface)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    player = pipPlayer
                                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                                }
                            },
                            update = { view -> if (view.player !== pipPlayer) view.player = pipPlayer },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            imageOverlays.forEach { item ->
                if (item.isVisibleAt(positionMs) || videoClips.isEmpty()) {
                    val bitmap: ImageBitmap? = remember(item.uri) {
                        runCatching {
                            context.contentResolver.openInputStream(Uri.parse(item.uri))?.use { stream ->
                                BitmapFactory.decodeStream(stream)?.asImageBitmap()
                            }
                        }.getOrNull()
                    }
                    if (bitmap != null) {
                        val alphaVal = if (videoClips.isEmpty()) item.opacity else OverlayEngine.computeAlpha(item, positionMs)
                        val zoomVal = if (videoClips.isEmpty()) 1f else OverlayEngine.computeZoomFactor(item, positionMs)
                        val imgSize = (280 * item.scale).toInt().coerceIn(64, 220).dp
                        val isSelected = selectedImageId == item.id
                        Image(
                            bitmap = bitmap,
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .align(item.position.toAlignment())
                                .padding(14.dp)
                                .size(imgSize)
                                .graphicsLayer {
                                    alpha = alphaVal
                                    scaleX = zoomVal
                                    scaleY = zoomVal
                                }
                                .border(if (isSelected) 1.5.dp else 0.dp, if (isSelected) CutroomColors.AccentGold else Color.Transparent, RoundedCornerShape(6.dp))
                                .clickable { selectedImageId = item.id; activeTool = StudioTool.IMAGES }
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .clickable {
                        aspectRatio = when (aspectRatio) { "16:9" -> "9:16"; "9:16" -> "1:1"; "1:1" -> "4:5"; else -> "16:9" }
                    },
                shape = RoundedCornerShape(8.dp),
                color = CutroomColors.CharcoalElevated,
                border = BorderStroke(1.dp, CutroomColors.BorderSubtle)
            ) {
                Text(text = aspectRatio, color = CutroomColors.AccentGold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
            statusBanner?.let { banner ->
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                    shape = RoundedCornerShape(50),
                    color = CutroomColors.CharcoalSurface.copy(alpha = 0.9f)
                ) {
                    Text(text = banner, color = CutroomColors.TextPrimary, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth().background(CutroomColors.CharcoalSurface).padding(horizontal = 14.dp, vertical = 6.dp)) {
            if (videoClips.isNotEmpty() && durationMs > 0L) {
                Slider(
                    value = positionMs.coerceIn(0L, durationMs).toFloat(),
                    onValueChange = { newPos ->
                        positionMs = newPos.toLong()
                        exoPlayer.seekTo(positionMs)
                        if (pipOverlay != null) pipPlayer.seekTo((positionMs - pipOverlay!!.startMs).coerceAtLeast(0L))
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = CutroomColors.AccentGold,
                        activeTrackColor = CutroomColors.AccentGold,
                        inactiveTrackColor = CutroomColors.CharcoalElevated
                    ),
                    modifier = Modifier.fillMaxWidth().height(26.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = TimecodeFormatter.formatMs(positionMs), color = CutroomColors.AccentGold, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(CutroomColors.CharcoalElevated)
                        .clickable {
                            if (videoClips.isEmpty()) {
                                openMediaPicker()
                            } else if (exoPlayer.isPlaying) {
                                exoPlayer.pause()
                            } else {
                                if (exoPlayer.playbackState == Player.STATE_ENDED) exoPlayer.seekTo(0, 0L)
                                exoPlayer.play()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = if (isPlaying) CutroomIcons.Pause else CutroomIcons.Play, contentDescription = "Play or Pause", tint = CutroomColors.TextPrimary, modifier = Modifier.size(18.dp))
                }
                Text(text = TimecodeFormatter.formatMs(durationMs), color = CutroomColors.TextMuted, fontSize = 12.sp)
            }
        }

        HorizontalDivider(color = CutroomColors.BorderSubtle)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .background(CutroomColors.CharcoalBackground)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(text = "V1", color = CutroomColors.AccentGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                    Row(
                        modifier = Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(6.dp)).background(CutroomColors.CharcoalSurface).horizontalScroll(rememberScrollState()).padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (videoClips.isEmpty()) {
                            Box(modifier = Modifier.fillMaxHeight().clickable { openMediaPicker() }.padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
                                Text(text = "+ Import video clip to V1", color = CutroomColors.TextMuted, fontSize = 10.sp)
                            }
                        } else {
                            videoClips.forEachIndexed { index, clip ->
                                val selected = index == selectedClipIndex
                                val widthDp = ((clip.effectiveDurationMs / 1000L).coerceIn(3L, 40L) * 8).toInt().coerceIn(84, 260)
                                Box(
                                    modifier = Modifier
                                        .width(widthDp.dp).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                                        .background(CutroomColors.TrackVideo)
                                        .border(if (selected) 1.5.dp else 0.dp, if (selected) CutroomColors.AccentGold else Color.Transparent, RoundedCornerShape(4.dp))
                                        .clickable { selectedClipIndex = index; exoPlayer.seekTo(index, 0L); positionMs = 0L; durationMs = clip.effectiveDurationMs }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(text = "${clip.displayName} (${TimecodeFormatter.formatMs(clip.effectiveDurationMs)})", color = CutroomColors.TextPrimary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(text = "V2", color = CutroomColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                    Box(
                        modifier = Modifier.weight(1f).height(24.dp).clip(RoundedCornerShape(6.dp)).background(CutroomColors.CharcoalSurface).clickable { activeTool = StudioTool.IMAGES }.padding(2.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val pip = pipOverlay
                        if (pip == null) {
                            Text(text = "+ PiP Video Overlay", color = CutroomColors.TextMuted.copy(alpha = 0.7f), fontSize = 9.sp, modifier = Modifier.padding(horizontal = 6.dp))
                        } else {
                            Box(modifier = Modifier.width(150.dp).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(CutroomColors.TrackOverlay).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                                Text(text = "PiP: ${pip.displayName}", color = CutroomColors.TextPrimary, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(text = "IMG", color = CutroomColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                    Row(
                        modifier = Modifier.weight(1f).height(24.dp).clip(RoundedCornerShape(6.dp)).background(CutroomColors.CharcoalSurface).horizontalScroll(rememberScrollState()).padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (imageOverlays.isEmpty()) {
                            Box(modifier = Modifier.fillMaxHeight().clickable { activeTool = StudioTool.IMAGES; imagePickerLauncher.launch(arrayOf("image/*")) }.padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
                                Text(text = "+ Images / Logos", color = CutroomColors.TextMuted.copy(alpha = 0.7f), fontSize = 9.sp)
                            }
                        } else {
                            imageOverlays.forEach { img ->
                                val selected = img.id == selectedImageId
                                Box(
                                    modifier = Modifier
                                        .width(110.dp).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                                        .background(CutroomColors.TrackImage)
                                        .border(if (selected) 1.dp else 0.dp, if (selected) CutroomColors.AccentGold else Color.Transparent, RoundedCornerShape(4.dp))
                                        .clickable { selectedImageId = img.id; activeTool = StudioTool.IMAGES }
                                        .padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(text = img.displayName, color = CutroomColors.TextPrimary, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                RemainingTracks.forEach { track ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(text = track.code, color = CutroomColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                        Box(modifier = Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(6.dp)).background(CutroomColors.CharcoalSurface).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                            Text(text = track.name, color = CutroomColors.TextMuted.copy(alpha = 0.7f), fontSize = 9.sp)
                        }
                    }
                }
            }
        }

        activeTool?.let { tool ->
            HorizontalDivider(color = CutroomColors.BorderSubtle)
            if (tool == StudioTool.COLOUR) {
                ColourStudioTray(
                    grade = colourGrade,
                    activeControl = activeColourControl,
                    onSelectPreset = { preset -> colourGrade = preset; statusBanner = "Preset: ${preset.presetName}" },
                    onSelectControl = { activeColourControl = it },
                    onUpdateValue = { v -> colourGrade = colourGrade.withControl(activeColourControl, v) },
                    onReset = { colourGrade = ColourGradeState(); statusBanner = "Colour reset" },
                    onDismiss = { activeTool = null }
                )
            } else {
                StudioToolTray(tool = tool, onAction = { action -> handleToolAction(tool, action) }, onDismiss = { activeTool = null })
            }
        }

        HorizontalDivider(color = CutroomColors.BorderSubtle)
        Row(
            modifier = Modifier.fillMaxWidth().background(CutroomColors.CharcoalSurface).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StudioTool.entries.forEach { tool ->
                val selected = activeTool == tool
                Column(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (selected) CutroomColors.AccentGoldMuted else Color.Transparent).clickable { activeTool = if (selected) null else tool }.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(imageVector = tool.icon, contentDescription = tool.label, tint = if (selected) CutroomColors.AccentGold else CutroomColors.TextSecondary, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = tool.label, color = if (selected) CutroomColors.AccentGold else CutroomColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun StudioToolTray(
    tool: StudioTool,
    onAction: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = when (tool) {
        StudioTool.TRIM -> listOf("Trim Start", "Trim End", "Duplicate", "Delete")
        StudioTool.SPLIT -> listOf("Split at Playhead", "Move Left", "Move Right")
        StudioTool.AUDIO -> listOf("Import Music", "Record Voiceover", "Volume", "Fade In/Out", "Ducking")
        StudioTool.TEXT -> listOf("Title", "Subtitle", "Brand Intro", "Brand Outro", "Logo Watermark")
        StudioTool.IMAGES -> listOf("Add Image", "Add PiP (V2)", "Position", "Scale", "Fade", "Subtle Zoom", "Duration +2s", "Remove")
        StudioTool.COLOUR -> listOf("Cinematic", "Warm", "Cool", "Natural", "Vibrant", "Moody", "Film", "B&W", "Soft", "Corporate")
        StudioTool.TRANSITIONS -> listOf("Fade", "Cross Dissolve", "Slide", "Zoom", "Wipe", "Simple Push")
        StudioTool.EFFECTS -> listOf("Blur", "BG Blur", "Vignette", "Basic Zoom", "Slow Mo", "Fast Mo", "Freeze Frame")
    }
    Column(
        modifier = Modifier.fillMaxWidth().background(CutroomColors.CharcoalElevated).padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = "${tool.label} Controls", style = MaterialTheme.typography.labelMedium, color = CutroomColors.AccentGold)
            Text(text = "Done", style = MaterialTheme.typography.labelMedium, color = CutroomColors.TextSecondary, modifier = Modifier.clickable(onClick = onDismiss))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { opt ->
                CutroomOptionChip(label = opt, selected = false, onClick = { onAction(opt) })
            }
        }
    }
}

@Composable
private fun ColourStudioTray(
    grade: ColourGradeState,
    activeControl: ColourControl,
    onSelectPreset: (ColourGradeState) -> Unit,
    onSelectControl: (ColourControl) -> Unit,
    onUpdateValue: (Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val isPositiveOnly = activeControl == ColourControl.VIGNETTE
    val currentValue = grade.valueOf(activeControl)
    val valueRange = if (isPositiveOnly) 0f..1f else -1f..1f

    Column(
        modifier = Modifier.fillMaxWidth().background(CutroomColors.CharcoalElevated).padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = "Colour Studio \u2022 ", style = MaterialTheme.typography.labelMedium, color = CutroomColors.AccentGold)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(text = "Reset", style = MaterialTheme.typography.labelMedium, color = CutroomColors.RecordRed, modifier = Modifier.clickable(onClick = onReset))
                Text(text = "Done", style = MaterialTheme.typography.labelMedium, color = CutroomColors.TextSecondary, modifier = Modifier.clickable(onClick = onDismiss))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ColourPresets.all.forEach { preset ->
                CutroomOptionChip(label = preset.presetName, selected = grade.presetName == preset.presetName, onClick = { onSelectPreset(preset) })
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ColourControl.entries.forEach { ctrl ->
                CutroomOptionChip(label = ctrl.label, selected = activeControl == ctrl, onClick = { onSelectControl(ctrl) })
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(text = activeControl.label, color = CutroomColors.TextSecondary, fontSize = 11.sp, modifier = Modifier.width(82.dp))
            Slider(
                value = currentValue,
                onValueChange = onUpdateValue,
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    thumbColor = CutroomColors.AccentGold,
                    activeTrackColor = CutroomColors.AccentGold,
                    inactiveTrackColor = CutroomColors.CharcoalSurface
                ),
                modifier = Modifier.weight(1f).height(26.dp)
            )
            Text(text = "", color = CutroomColors.AccentGold, fontSize = 11.sp, modifier = Modifier.width(34.dp))
        }
    }
}