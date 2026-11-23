package com.cutroom.studio.feature.editor

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.cutroom.studio.core.design.CutroomColors
import com.cutroom.studio.core.design.CutroomIcons
import com.cutroom.studio.core.design.CutroomOptionChip
import com.cutroom.studio.core.media.BrandKit
import com.cutroom.studio.core.media.BrandKitStorage
import com.cutroom.studio.core.media.DraftStorage
import com.cutroom.studio.core.media.ImageOverlayItem
import com.cutroom.studio.core.media.MediaMetadataHelper
import com.cutroom.studio.core.media.OverlayEngine
import com.cutroom.studio.core.media.StudioDraft
import com.cutroom.studio.core.media.TextFontFamily
import com.cutroom.studio.core.media.TextOverlayItem
import com.cutroom.studio.core.media.TimecodeFormatter
import com.cutroom.studio.core.media.TimelineClip
import com.cutroom.studio.core.media.TimelineEditorEngine
import com.cutroom.studio.core.media.TimelineHistory
import com.cutroom.studio.core.rendering.ExportAspectRatio
import com.cutroom.studio.core.rendering.ExportHandle
import com.cutroom.studio.core.rendering.ExportOutput
import com.cutroom.studio.core.rendering.ExportResolution
import com.cutroom.studio.core.rendering.VideoExportEngine
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

enum class StudioTool(val label: String, val icon: ImageVector) {
    EDIT("Edit", CutroomIcons.Trim),
    TEXT("Text", CutroomIcons.Text),
    IMAGE("Image", CutroomIcons.Image),
    MUSIC("Music", CutroomIcons.Audio),
    EXPORT("Export", CutroomIcons.ImportMedia)
}

@OptIn(UnstableApi::class)
@Composable
fun StudioScreen(
    projectName: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var videoClips by remember { mutableStateOf<List<TimelineClip>>(emptyList()) }
    var textOverlays by remember { mutableStateOf<List<TextOverlayItem>>(emptyList()) }
    var imageOverlays by remember { mutableStateOf<List<ImageOverlayItem>>(emptyList()) }
    var selectedClipIndex by remember { mutableIntStateOf(0) }
    var selectedTextId by remember { mutableStateOf<String?>(null) }
    var selectedImageId by remember { mutableStateOf<String?>(null) }
    var draftText by remember { mutableStateOf("") }
    var activeTool by remember { mutableStateOf<StudioTool?>(null) }
    var exportResolution by remember { mutableStateOf(ExportResolution.FHD_1080) }
    var aspectRatio by remember { mutableStateOf(ExportAspectRatio.ORIGINAL) }
    var videoVolume by remember { mutableStateOf(1.0f) }
    var musicUri by remember { mutableStateOf<String?>(null) }
    var musicName by remember { mutableStateOf<String?>(null) }
    var musicVolume by remember { mutableStateOf(0.45f) }
    var isExporting by remember { mutableStateOf(false) }
    var exportHandle by remember { mutableStateOf<ExportHandle?>(null) }
    var exportProgress by remember { mutableIntStateOf(0) }
    var lastExport by remember { mutableStateOf<ExportOutput?>(null) }
    var draftLoaded by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var brandKit by remember { mutableStateOf(BrandKitStorage.load(context)) }
    var showBrandKitDialog by remember { mutableStateOf(false) }

    val history = remember { TimelineHistory<List<TimelineClip>>() }
    var historyVersion by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_OFF }
    }
    val musicPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_ONE }
    }

    fun pausePlayback() {
        if (exoPlayer.isPlaying) exoPlayer.pause()
        if (musicPlayer.isPlaying) musicPlayer.pause()
        isPlaying = false
    }

    fun defaultRemainingDurationMs(fromMs: Long): Long {
        val rem = durationMs - fromMs
        return if (rem > 1_000L) rem else 15_000L
    }

    fun commitEdit(next: List<TimelineClip>, message: String, nextSelected: Int = selectedClipIndex) {
        if (next == videoClips) { statusBanner = "Move playhead inside clip first"; return }
        history.record(videoClips)
        historyVersion++
        videoClips = next
        selectedClipIndex = if (next.isEmpty()) 0 else nextSelected.coerceIn(0, next.lastIndex)
        statusBanner = message
    }

    DisposableEffect(exoPlayer, musicPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (musicUri != null) { if (playing) musicPlayer.play() else musicPlayer.pause() }
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) durationMs = exoPlayer.duration.coerceAtLeast(0L)
                else if (state == Player.STATE_ENDED) { isPlaying = false; musicPlayer.pause() }
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                selectedClipIndex = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener); exoPlayer.release(); musicPlayer.release() }
    }

    LaunchedEffect(projectName) {
        DraftStorage.load(context, projectName)?.let { d ->
            videoClips = d.clips
            textOverlays = d.textOverlays
            imageOverlays = d.imageOverlays
            aspectRatio = runCatching { ExportAspectRatio.valueOf(d.aspectRatioName) }.getOrDefault(ExportAspectRatio.ORIGINAL)
            videoVolume = d.videoVolume
            musicUri = d.musicUri
            musicName = d.musicName
            musicVolume = d.musicVolume
            if (d.clips.isNotEmpty()) statusBanner = "Draft restored"
        }
        draftLoaded = true
    }

    LaunchedEffect(draftLoaded, videoClips, textOverlays, imageOverlays, aspectRatio, videoVolume, musicUri, musicVolume) {
        if (draftLoaded) {
            DraftStorage.save(
                context, projectName,
                StudioDraft(videoClips, textOverlays, imageOverlays, aspectRatio.name, videoVolume, musicUri, musicName, musicVolume)
            )
        }
    }

    LaunchedEffect(musicUri) {
        val uri = musicUri
        if (uri == null) {
            musicPlayer.clearMediaItems()
        } else {
            musicPlayer.setMediaItem(MediaItem.fromUri(uri))
            musicPlayer.prepare()
            if (isPlaying) musicPlayer.play()
        }
    }

    LaunchedEffect(videoVolume, musicVolume) {
        exoPlayer.volume = videoVolume
        musicPlayer.volume = musicVolume
    }

    LaunchedEffect(videoClips) {
        if (videoClips.isEmpty()) {
            exoPlayer.clearMediaItems()
            positionMs = 0L; durationMs = 0L
        } else {
            val items = videoClips.map { clip ->
                MediaItem.Builder().setUri(clip.uri).setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder().setStartPositionMs(clip.trimStartMs).setEndPositionMs(clip.trimEndMs).build()
                ).build()
            }
            val targetIdx = selectedClipIndex.coerceIn(0, items.lastIndex)
            exoPlayer.setMediaItems(items, targetIdx, 0L)
            exoPlayer.prepare()
            positionMs = 0L
            durationMs = videoClips[targetIdx].effectiveDurationMs
        }
    }

    LaunchedEffect(isExporting, exportHandle) {
        while (isExporting && exportHandle != null) {
            val p = exportHandle?.progressPercent() ?: -1
            if (p >= 0) exportProgress = p
            delay(150L)
        }
    }

    LaunchedEffect(isPlaying, videoClips.size) {
        while (isPlaying) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            if (d > 0L) durationMs = d
            delay(50L)
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            pausePlayback()
            val imported = uris.map { uri ->
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                TimelineClip.fromImported(MediaMetadataHelper.inspect(context, uri))
            }
            commitEdit(videoClips + imported, "Imported ${imported.size} clip(s)", videoClips.size)
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pausePlayback()
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val meta = MediaMetadataHelper.inspect(context, uri)
            val item = ImageOverlayItem(
                uri = uri.toString(),
                displayName = meta.displayName,
                startMs = positionMs,
                durationMs = defaultRemainingDurationMs(positionMs)
            )
            imageOverlays = imageOverlays + item
            selectedImageId = item.id
            selectedTextId = null
            activeTool = StudioTool.IMAGE
            statusBanner = "Image added at ${TimecodeFormatter.formatMs(positionMs)}"
        }
    }

    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pausePlayback()
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val meta = MediaMetadataHelper.inspect(context, uri)
            musicUri = uri.toString()
            musicName = meta.displayName
            activeTool = StudioTool.MUSIC
            statusBanner = "Music: ${meta.displayName}"
        }
    }

    val brandLogoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val meta = MediaMetadataHelper.inspect(context, uri)
            brandKit = brandKit.copy(logoUri = uri.toString(), logoName = meta.displayName)
            BrandKitStorage.save(context, brandKit)
            statusBanner = "Brand logo saved"
        }
    }

    val canUndo = historyVersion >= 0 && history.canUndo
    val canRedo = historyVersion >= 0 && history.canRedo

    Column(
        modifier = Modifier.fillMaxSize().background(CutroomColors.CanvasBlack).statusBarsPadding().navigationBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth().background(CutroomColors.CharcoalSurface).padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(CutroomIcons.Back, contentDescription = "Back", tint = CutroomColors.TextPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = projectName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    CutroomIcons.Undo, contentDescription = "Undo",
                    tint = if (canUndo) CutroomColors.TextPrimary else CutroomColors.TextMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(20.dp).clickable(enabled = canUndo) {
                        pausePlayback()
                        history.undo(videoClips)?.let { prev -> videoClips = prev; historyVersion++; statusBanner = "Undone" }
                    }
                )
                Icon(
                    CutroomIcons.Redo, contentDescription = "Redo",
                    tint = if (canRedo) CutroomColors.TextPrimary else CutroomColors.TextMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(20.dp).clickable(enabled = canRedo) {
                        pausePlayback()
                        history.redo(videoClips)?.let { next -> videoClips = next; historyVersion++; statusBanner = "Redone" }
                    }
                )
                if (videoClips.isNotEmpty() || textOverlays.isNotEmpty() || imageOverlays.isNotEmpty() || musicUri != null) {
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(CutroomColors.CharcoalElevated).clickable {
                            pausePlayback()
                            videoClips = emptyList()
                            textOverlays = emptyList()
                            imageOverlays = emptyList()
                            musicUri = null
                            musicName = null
                            selectedTextId = null
                            selectedImageId = null
                            draftText = ""
                            activeTool = null
                            DraftStorage.clear(context, projectName)
                            statusBanner = "Draft cleared"
                        }.padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(text = "Clear", color = CutroomColors.RecordRed, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(CutroomColors.CharcoalElevated).clickable {
                        pausePlayback()
                        aspectRatio = aspectRatio.next()
                        statusBanner = "Ratio: ${aspectRatio.label}"
                    }.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(text = aspectRatio.label, color = CutroomColors.AccentGold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(CutroomColors.AccentGold).clickable {
                        pausePlayback()
                        activeTool = StudioTool.EXPORT
                    }.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(text = "Export", color = CutroomColors.CanvasBlack, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Spacious CapCut-Style Preview Stage (Full Canvas, Never Cramped or Top-Blocked)
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1f).background(CutroomColors.CanvasBlack).clipToBounds()
        ) {
            val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            if (videoClips.isNotEmpty()) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            player = exoPlayer
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                        }
                    },
                    update = { view -> if (view.player !== exoPlayer) view.player = exoPlayer },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(18.dp)).background(CutroomColors.CharcoalSurface).clickable { videoPicker.launch(arrayOf("video/*")) }.padding(horizontal = 28.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(CutroomIcons.ImportMedia, contentDescription = "Import", tint = CutroomColors.AccentGold, modifier = Modifier.size(30.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = "Import Video", color = CutroomColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Tap to start editing", color = CutroomColors.TextMuted, fontSize = 11.sp)
                }
            }

            // Stays visible while selected for End Here adjustment, or within startMs..endMs
            imageOverlays.filter { item -> if (isPlaying) item.isVisibleAt(positionMs) else (item.id == selectedImageId || item.isVisibleAt(positionMs) || videoClips.isEmpty()) }.forEach { item ->
                val bitmap: ImageBitmap? = remember(item.uri) {
                    runCatching { context.contentResolver.openInputStream(Uri.parse(item.uri))?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
                }
                if (bitmap != null) {
                    val imgSizeDp = (260 * item.scale).toInt().coerceIn(56, 210).dp
                    val isSel = selectedImageId == item.id
                    Box(
                        modifier = Modifier
                            .offset { IntOffset((canvasW * item.xFraction - 90).roundToInt(), (canvasH * item.yFraction - 90).roundToInt()) }
                            .pointerInput(item.id) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    imageOverlays = imageOverlays.map {
                                        if (it.id == item.id) it.copy(
                                            xFraction = (it.xFraction + drag.x / canvasW).coerceIn(0.08f, 0.92f),
                                            yFraction = (it.yFraction + drag.y / canvasH).coerceIn(0.08f, 0.92f)
                                        ) else it
                                    }
                                }
                            }
                            .clickable { pausePlayback(); selectedImageId = item.id; selectedTextId = null; activeTool = StudioTool.IMAGE }
                            .border(if (isSel) 1.5.dp else 0.dp, if (isSel) CutroomColors.AccentGold else Color.Transparent, RoundedCornerShape(8.dp))
                    ) {
                        Image(bitmap = bitmap, contentDescription = item.displayName, contentScale = ContentScale.Fit, modifier = Modifier.size(imgSizeDp).clip(RoundedCornerShape(10.dp)).graphicsLayer { alpha = item.opacity })
                    }
                }
            }

            // Stays visible while selected for End Here adjustment, or within startMs..endMs
            textOverlays.filter { item -> item.text.isNotBlank() && (if (isPlaying) item.isVisibleAt(positionMs) else (item.id == selectedTextId || item.isVisibleAt(positionMs) || videoClips.isEmpty())) }.forEach { item ->
                val isSel = selectedTextId == item.id
                Box(
                    modifier = Modifier
                        .offset { IntOffset((canvasW * item.xFraction - 110).roundToInt(), (canvasH * item.yFraction - 36).roundToInt()) }
                        .pointerInput(item.id) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                textOverlays = textOverlays.map {
                                    if (it.id == item.id) it.copy(
                                        xFraction = (it.xFraction + drag.x / canvasW).coerceIn(0.1f, 0.9f),
                                        yFraction = (it.yFraction + drag.y / canvasH).coerceIn(0.1f, 0.9f)
                                    ) else it
                                }
                            }
                        }
                        .graphicsLayer { rotationZ = item.rotationDeg }
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(item.style.bgColor))
                        .border(if (isSel) 1.5.dp else 0.dp, if (isSel) CutroomColors.AccentGold else Color.Transparent, RoundedCornerShape(8.dp))
                        .widthIn(max = maxWidth * 0.94f)
                        .clickable { pausePlayback(); selectedTextId = item.id; selectedImageId = null; draftText = item.text; activeTool = StudioTool.TEXT }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = item.text,
                        color = Color(item.style.textColor),
                        fontSize = item.fontSizeSp.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        fontStyle = if (item.style.isItalic) FontStyle.Italic else FontStyle.Normal,
                        fontFamily = when (item.fontFamily) {
                            TextFontFamily.SANS -> FontFamily.SansSerif
                            TextFontFamily.SERIF -> FontFamily.Serif
                            TextFontFamily.MONO -> FontFamily.Monospace
                            TextFontFamily.CONDENSED -> FontFamily.Default
                        }
                    )
                }
            }

            // Bottom toast so the top edge of the video stays 100% clear
            statusBanner?.let { banner ->
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                    shape = RoundedCornerShape(50),
                    color = CutroomColors.CharcoalSurface.copy(alpha = 0.92f)
                ) {
                    Text(text = banner, color = CutroomColors.TextPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp))
                }
            }
        }

        // Playback Bar
        Column(modifier = Modifier.fillMaxWidth().background(CutroomColors.CharcoalSurface).padding(horizontal = 14.dp, vertical = 6.dp)) {
            if (videoClips.isNotEmpty() && durationMs > 0L) {
                Slider(
                    value = positionMs.coerceIn(0L, durationMs).toFloat(),
                    onValueChange = { pos ->
                        pausePlayback()
                        positionMs = pos.toLong()
                        exoPlayer.seekTo(positionMs)
                        if (musicUri != null) musicPlayer.seekTo(positionMs)
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = CutroomColors.AccentGold, activeTrackColor = CutroomColors.AccentGold, inactiveTrackColor = CutroomColors.CharcoalElevated),
                    modifier = Modifier.fillMaxWidth().height(22.dp)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = "${TimecodeFormatter.formatMs(positionMs)} / ${TimecodeFormatter.formatMs(durationMs)}", color = CutroomColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Box(
                    modifier = Modifier.size(34.dp).clip(CircleShape).background(CutroomColors.CharcoalElevated).clickable {
                        if (videoClips.isEmpty()) videoPicker.launch(arrayOf("video/*"))
                        else if (exoPlayer.isPlaying) pausePlayback()
                        else {
                            if (exoPlayer.playbackState == Player.STATE_ENDED) exoPlayer.seekTo(0, 0L)
                            exoPlayer.play()
                            if (musicUri != null) musicPlayer.play()
                        }
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(if (isPlaying) CutroomIcons.Pause else CutroomIcons.Play, contentDescription = "Play", tint = CutroomColors.TextPrimary, modifier = Modifier.size(18.dp))
                }
                Text(text = "+ Clip", color = CutroomColors.AccentGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { pausePlayback(); videoPicker.launch(arrayOf("video/*")) })
            }
        }

        HorizontalDivider(color = CutroomColors.BorderSubtle)

        // Multi-Track Timeline (V1, TXT, IMG)
        Column(modifier = Modifier.fillMaxWidth().background(CutroomColors.CharcoalBackground).padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("V1", color = CutroomColors.AccentGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
                Row(modifier = Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(6.dp)).background(CutroomColors.CharcoalSurface).horizontalScroll(rememberScrollState()).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (videoClips.isEmpty()) {
                        Box(modifier = Modifier.fillMaxHeight().clickable { pausePlayback(); videoPicker.launch(arrayOf("video/*")) }.padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                            Text("+ Tap to add video", color = CutroomColors.TextMuted, fontSize = 10.sp)
                        }
                    } else {
                        videoClips.forEachIndexed { idx, clip ->
                            val sel = idx == selectedClipIndex
                            Box(
                                modifier = Modifier.width(120.dp).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(CutroomColors.TrackVideo)
                                    .border(if (sel) 1.5.dp else 0.dp, if (sel) CutroomColors.AccentGold else Color.Transparent, RoundedCornerShape(5.dp))
                                    .clickable { pausePlayback(); selectedClipIndex = idx; exoPlayer.seekTo(idx, 0L); positionMs = 0L; durationMs = clip.effectiveDurationMs }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text("${clip.displayName} (${TimecodeFormatter.formatMs(clip.effectiveDurationMs)})", color = CutroomColors.TextPrimary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("TXT", color = CutroomColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
                Row(modifier = Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(6.dp)).background(CutroomColors.CharcoalSurface).horizontalScroll(rememberScrollState()).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (textOverlays.isEmpty()) {
                        Box(modifier = Modifier.fillMaxHeight().clickable { pausePlayback(); activeTool = StudioTool.TEXT }.padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                            Text("+ Add timed text", color = CutroomColors.TextMuted, fontSize = 10.sp)
                        }
                    } else {
                        textOverlays.forEach { t ->
                            val sel = t.id == selectedTextId
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(CutroomColors.AccentGoldMuted)
                                    .border(if (sel) 1.dp else 0.dp, if (sel) CutroomColors.AccentGold else Color.Transparent, RoundedCornerShape(5.dp))
                                    .clickable { pausePlayback(); selectedTextId = t.id; selectedImageId = null; draftText = t.text; activeTool = StudioTool.TEXT; positionMs = t.startMs; exoPlayer.seekTo(t.startMs) }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text("${t.text} (${TimecodeFormatter.formatMs(t.startMs)}–${TimecodeFormatter.formatMs(t.endMs)})", color = CutroomColors.AccentGold, fontSize = 9.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("IMG", color = CutroomColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
                Row(modifier = Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(6.dp)).background(CutroomColors.CharcoalSurface).horizontalScroll(rememberScrollState()).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (imageOverlays.isEmpty()) {
                        Box(modifier = Modifier.fillMaxHeight().clickable { pausePlayback(); imagePicker.launch(arrayOf("image/*")) }.padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                            Text("+ Add timed image", color = CutroomColors.TextMuted, fontSize = 10.sp)
                        }
                    } else {
                        imageOverlays.forEach { img ->
                            val sel = img.id == selectedImageId
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(CutroomColors.TrackImage)
                                    .border(if (sel) 1.dp else 0.dp, if (sel) CutroomColors.AccentGold else Color.Transparent, RoundedCornerShape(5.dp))
                                    .clickable { pausePlayback(); selectedImageId = img.id; selectedTextId = null; activeTool = StudioTool.IMAGE; positionMs = img.startMs; exoPlayer.seekTo(img.startMs) }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text("${img.displayName} (${TimecodeFormatter.formatMs(img.startMs)}–${TimecodeFormatter.formatMs(img.endMs)})", color = CutroomColors.TextPrimary, fontSize = 9.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // CapCut-Style Box Editor Tray
        activeTool?.let { tool ->
            HorizontalDivider(color = CutroomColors.BorderSubtle)
            Box(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CutroomColors.CharcoalElevated)
                    .border(1.dp, CutroomColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "${tool.label} Box", style = MaterialTheme.typography.labelMedium, color = CutroomColors.AccentGold)
                        Text(text = "Done", style = MaterialTheme.typography.labelMedium, color = CutroomColors.TextSecondary, modifier = Modifier.clickable { activeTool = null })
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    when (tool) {
                        StudioTool.EDIT -> {
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CutroomOptionChip("Split Here", false, onClick = { pausePlayback(); if (videoClips.isNotEmpty()) commitEdit(TimelineEditorEngine.splitAtPlayhead(videoClips, selectedClipIndex, positionMs), "Split clip") })
                                CutroomOptionChip("Trim Start", false, onClick = { pausePlayback(); if (videoClips.isNotEmpty()) commitEdit(TimelineEditorEngine.trimStartToPlayhead(videoClips, selectedClipIndex, positionMs), "Trimmed start") })
                                CutroomOptionChip("Trim End", false, onClick = { pausePlayback(); if (videoClips.isNotEmpty()) commitEdit(TimelineEditorEngine.trimEndToPlayhead(videoClips, selectedClipIndex, positionMs), "Trimmed end") })
                                CutroomOptionChip("Delete Clip", false, onClick = { pausePlayback(); if (videoClips.isNotEmpty()) commitEdit(TimelineEditorEngine.deleteClip(videoClips, selectedClipIndex), "Deleted clip", (selectedClipIndex - 1).coerceAtLeast(0)) })
                            }
                        }
                        StudioTool.TEXT -> {
                            val activeTxt = textOverlays.firstOrNull { it.id == selectedTextId }
                            OutlinedTextField(
                                value = draftText,
                                onValueChange = { txt ->
                                    pausePlayback()
                                    draftText = txt
                                    selectedTextId?.let { id -> textOverlays = textOverlays.map { if (it.id == id) it.copy(text = txt) else it } }
                                },
                                placeholder = { Text("Type caption (Enter for new line)...", color = CutroomColors.TextMuted, fontSize = 12.sp) },
                                singleLine = false, maxLines = 3,
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = CutroomColors.TextPrimary, unfocusedTextColor = CutroomColors.TextPrimary, focusedBorderColor = CutroomColors.AccentGold, unfocusedBorderColor = CutroomColors.BorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CutroomOptionChip("+ Add Here", true, onClick = {
                                    pausePlayback()
                                    val item = TextOverlayItem(
                                        text = draftText.ifBlank { "Shop Now" },
                                        startMs = positionMs,
                                        durationMs = defaultRemainingDurationMs(positionMs)
                                    )
                                    textOverlays = textOverlays + item; selectedTextId = item.id; selectedImageId = null; draftText = item.text
                                    statusBanner = "Text added at ${TimecodeFormatter.formatMs(positionMs)} (scrub & tap End Here)"
                                })
                                CutroomOptionChip("+ Brand CTA", false, onClick = {
                                    pausePlayback()
                                    if (brandKit.ctaText.isBlank()) {
                                        showBrandKitDialog = true
                                    } else {
                                        val item = TextOverlayItem(
                                            text = brandKit.ctaText,
                                            startMs = positionMs,
                                            durationMs = defaultRemainingDurationMs(positionMs),
                                            style = brandKit.style,
                                            fontFamily = brandKit.fontFamily
                                        )
                                        textOverlays = textOverlays + item; selectedTextId = item.id; selectedImageId = null; draftText = item.text
                                        statusBanner = "Brand CTA added at ${TimecodeFormatter.formatMs(positionMs)}"
                                    }
                                })
                                CutroomOptionChip("Edit Kit", false, onClick = { pausePlayback(); showBrandKitDialog = true })
                                CutroomOptionChip(activeTxt?.style?.label ?: "Style", false, onClick = { pausePlayback(); selectedTextId?.let { id -> textOverlays = textOverlays.map { if (it.id == id) it.copy(style = it.style.next()) else it } } })
                                CutroomOptionChip(activeTxt?.fontFamily?.label ?: "Font", false, onClick = { pausePlayback(); selectedTextId?.let { id -> textOverlays = textOverlays.map { if (it.id == id) it.copy(fontFamily = it.fontFamily.next()) else it } } })
                                CutroomOptionChip("Start Here", false, onClick = { pausePlayback(); selectedTextId?.let { id -> textOverlays = textOverlays.map { if (it.id == id) it.copy(startMs = positionMs, durationMs = (it.endMs - positionMs).coerceAtLeast(1_000L)) else it }; statusBanner = "Start set ${TimecodeFormatter.formatMs(positionMs)}" } })
                                CutroomOptionChip("End Here", false, onClick = { pausePlayback(); selectedTextId?.let { id -> textOverlays = textOverlays.map { if (it.id == id) it.copy(durationMs = (positionMs - it.startMs).coerceAtLeast(1_000L)) else it }; selectedTextId = null; draftText = ""; statusBanner = "Text locked to ${TimecodeFormatter.formatMs(positionMs)}" } })
                                CutroomOptionChip("0° Reset", false, onClick = { pausePlayback(); selectedTextId?.let { id -> textOverlays = textOverlays.map { if (it.id == id) it.copy(rotationDeg = 0f) else it } } })
                                CutroomOptionChip("Delete", false, onClick = { pausePlayback(); selectedTextId?.let { id -> textOverlays = textOverlays.filterNot { it.id == id }; selectedTextId = null; draftText = "" } })
                            }
                            if (activeTxt != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text("Size", color = CutroomColors.TextSecondary, fontSize = 10.sp, modifier = Modifier.width(32.dp))
                                    Slider(value = activeTxt.fontSizeSp, onValueChange = { sz -> pausePlayback(); textOverlays = textOverlays.map { if (it.id == activeTxt.id) it.copy(fontSizeSp = sz) else it } }, valueRange = 10f..42f, colors = SliderDefaults.colors(thumbColor = CutroomColors.AccentGold, activeTrackColor = CutroomColors.AccentGold, inactiveTrackColor = CutroomColors.CharcoalSurface), modifier = Modifier.weight(1f).height(22.dp))
                                    Text("${activeTxt.fontSizeSp.roundToInt()}", color = CutroomColors.AccentGold, fontSize = 10.sp, modifier = Modifier.width(24.dp))
                                    Text("Angle", color = CutroomColors.TextSecondary, fontSize = 10.sp, modifier = Modifier.width(34.dp))
                                    Slider(value = activeTxt.rotationDeg, onValueChange = { ang -> pausePlayback(); textOverlays = textOverlays.map { if (it.id == activeTxt.id) it.copy(rotationDeg = ang) else it } }, valueRange = -45f..45f, colors = SliderDefaults.colors(thumbColor = CutroomColors.AccentGold, activeTrackColor = CutroomColors.AccentGold, inactiveTrackColor = CutroomColors.CharcoalSurface), modifier = Modifier.weight(1f).height(22.dp))
                                    Text("${activeTxt.rotationDeg.roundToInt()}°", color = CutroomColors.AccentGold, fontSize = 10.sp, modifier = Modifier.width(28.dp))
                                }
                            }
                        }
                        StudioTool.IMAGE -> {
                            val activeImg = imageOverlays.firstOrNull { it.id == selectedImageId }
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CutroomOptionChip("+ Add Image", true, onClick = { pausePlayback(); imagePicker.launch(arrayOf("image/*")) })
                                CutroomOptionChip("+ Brand Logo", false, onClick = {
                                    pausePlayback()
                                    val uri = brandKit.logoUri
                                    if (uri.isNullOrBlank()) {
                                        showBrandKitDialog = true
                                    } else {
                                        val item = ImageOverlayItem(
                                            uri = uri,
                                            displayName = brandKit.logoName ?: "Brand Logo",
                                            startMs = positionMs,
                                            durationMs = defaultRemainingDurationMs(positionMs),
                                            scale = 0.28f
                                        )
                                        imageOverlays = imageOverlays + item; selectedImageId = item.id; selectedTextId = null
                                        statusBanner = "Brand logo added at ${TimecodeFormatter.formatMs(positionMs)}"
                                    }
                                })
                                CutroomOptionChip("Edit Kit", false, onClick = { pausePlayback(); showBrandKitDialog = true })
                                CutroomOptionChip("Start Here", false, onClick = { pausePlayback(); selectedImageId?.let { id -> imageOverlays = imageOverlays.map { if (it.id == id) it.copy(startMs = positionMs, durationMs = (it.endMs - positionMs).coerceAtLeast(1_000L)) else it }; statusBanner = "Start set ${TimecodeFormatter.formatMs(positionMs)}" } })
                                CutroomOptionChip("End Here", false, onClick = { pausePlayback(); selectedImageId?.let { id -> imageOverlays = imageOverlays.map { if (it.id == id) it.copy(durationMs = (positionMs - it.startMs).coerceAtLeast(1_000L)) else it }; selectedImageId = null; statusBanner = "Image locked to ${TimecodeFormatter.formatMs(positionMs)}" } })
                                CutroomOptionChip("Delete", false, onClick = { pausePlayback(); selectedImageId?.let { id -> imageOverlays = imageOverlays.filterNot { it.id == id }; selectedImageId = null } })
                            }
                            if (activeImg != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text("Size", color = CutroomColors.TextSecondary, fontSize = 10.sp, modifier = Modifier.width(32.dp))
                                    Slider(value = activeImg.scale, onValueChange = { sc -> pausePlayback(); imageOverlays = imageOverlays.map { if (it.id == activeImg.id) it.copy(scale = sc) else it } }, valueRange = 0.15f..0.85f, colors = SliderDefaults.colors(thumbColor = CutroomColors.AccentGold, activeTrackColor = CutroomColors.AccentGold, inactiveTrackColor = CutroomColors.CharcoalSurface), modifier = Modifier.weight(1f).height(22.dp))
                                    Text("Blend", color = CutroomColors.TextSecondary, fontSize = 10.sp, modifier = Modifier.width(36.dp))
                                    Slider(value = activeImg.opacity, onValueChange = { op -> pausePlayback(); imageOverlays = imageOverlays.map { if (it.id == activeImg.id) it.copy(opacity = op) else it } }, valueRange = 0.2f..1.0f, colors = SliderDefaults.colors(thumbColor = CutroomColors.AccentGold, activeTrackColor = CutroomColors.AccentGold, inactiveTrackColor = CutroomColors.CharcoalSurface), modifier = Modifier.weight(1f).height(22.dp))
                                    Text("${(activeImg.opacity * 100).roundToInt()}%", color = CutroomColors.AccentGold, fontSize = 10.sp, modifier = Modifier.width(32.dp))
                                }
                            }
                        }
                        StudioTool.MUSIC -> {
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                CutroomOptionChip(if (musicUri == null) "+ Add Music" else "Change Song", true, onClick = { pausePlayback(); musicPicker.launch(arrayOf("audio/*")) })
                                if (musicUri != null) {
                                    CutroomOptionChip("Remove Music", false, onClick = { pausePlayback(); musicUri = null; musicName = null; statusBanner = "Music removed" })
                                    Text(musicName.orEmpty(), color = CutroomColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text("Video", color = CutroomColors.TextSecondary, fontSize = 10.sp, modifier = Modifier.width(38.dp))
                                Slider(value = videoVolume, onValueChange = { videoVolume = it }, valueRange = 0f..1f, colors = SliderDefaults.colors(thumbColor = CutroomColors.AccentGold, activeTrackColor = CutroomColors.AccentGold, inactiveTrackColor = CutroomColors.CharcoalSurface), modifier = Modifier.weight(1f).height(22.dp))
                                Text("${(videoVolume * 100).roundToInt()}%", color = CutroomColors.AccentGold, fontSize = 10.sp, modifier = Modifier.width(32.dp))
                                Text("Music", color = CutroomColors.TextSecondary, fontSize = 10.sp, modifier = Modifier.width(38.dp))
                                Slider(value = musicVolume, onValueChange = { musicVolume = it }, valueRange = 0f..1f, colors = SliderDefaults.colors(thumbColor = CutroomColors.AccentGold, activeTrackColor = CutroomColors.AccentGold, inactiveTrackColor = CutroomColors.CharcoalSurface), modifier = Modifier.weight(1f).height(22.dp))
                                Text("${(musicVolume * 100).roundToInt()}%", color = CutroomColors.AccentGold, fontSize = 10.sp, modifier = Modifier.width(32.dp))
                            }
                        }
                        StudioTool.EXPORT -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExportResolution.entries.forEach { res ->
                                    CutroomOptionChip(res.label, exportResolution == res, onClick = { if (!isExporting) exportResolution = res })
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (isExporting) CutroomColors.CharcoalSurface else CutroomColors.AccentGold)
                                        .clickable(enabled = !isExporting) {
                                            isExporting = true
                                            exportProgress = 0
                                            lastExport = null
                                            statusBanner = "Exporting ${exportResolution.label}..."
                                            exportHandle = VideoExportEngine.export(
                                                context = context, clips = videoClips, textOverlays = textOverlays, imageOverlays = imageOverlays,
                                                resolution = exportResolution, aspectRatio = aspectRatio, videoVolume = videoVolume, musicUri = musicUri, musicVolume = musicVolume,
                                                onComplete = { out ->
                                                    isExporting = false
                                                    exportHandle = null
                                                    exportProgress = 100
                                                    lastExport = out
                                                    statusBanner = "Saved to ${out.displayPath}"
                                                },
                                                onError = { err ->
                                                    isExporting = false
                                                    exportHandle = null
                                                    statusBanner = err
                                                }
                                            )
                                        }.padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text(if (isExporting) "${exportProgress}%" else "Save MP4", color = if (isExporting) CutroomColors.AccentGold else CutroomColors.CanvasBlack, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (isExporting) {
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { (exportProgress / 100f).coerceIn(0f, 1f) },
                                    color = CutroomColors.AccentGold,
                                    trackColor = CutroomColors.CharcoalSurface,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                                )
                            } else if (lastExport != null) {
                                val exported = lastExport!!
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text("Ready to post", color = CutroomColors.AccentGold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    CutroomOptionChip("Play", false, onClick = {
                                        exported.contentUri?.let { uri ->
                                            val playIntent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(uri, "video/mp4")
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            runCatching { context.startActivity(playIntent) }
                                        }
                                    })
                                    CutroomOptionChip("Share", true, onClick = {
                                        exported.contentUri?.let { uri ->
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "video/mp4"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share Video")) }
                                        }
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Tool Bar
        HorizontalDivider(color = CutroomColors.BorderSubtle)
        Row(
            modifier = Modifier.fillMaxWidth().background(CutroomColors.CharcoalSurface).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StudioTool.entries.forEach { tool ->
                val sel = activeTool == tool
                Column(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (sel) CutroomColors.AccentGoldMuted else Color.Transparent).clickable { pausePlayback(); activeTool = if (sel) null else tool }.padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(tool.icon, contentDescription = tool.label, tint = if (sel) CutroomColors.AccentGold else CutroomColors.TextSecondary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(tool.label, color = if (sel) CutroomColors.AccentGold else CutroomColors.TextSecondary, fontSize = 11.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
    if (showBrandKitDialog) {
        var kitCta by remember(brandKit) { mutableStateOf(brandKit.ctaText) }
        var kitStyle by remember(brandKit) { mutableStateOf(brandKit.style) }
        var kitFont by remember(brandKit) { mutableStateOf(brandKit.fontFamily) }
        AlertDialog(
            onDismissRequest = { showBrandKitDialog = false },
            containerColor = CutroomColors.CharcoalElevated,
            title = { Text("Brand Kit", color = CutroomColors.AccentGold, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = kitCta,
                        onValueChange = { kitCta = it },
                        placeholder = { Text("Default CTA (e.g. @yourbrand)", color = CutroomColors.TextMuted, fontSize = 12.sp) },
                        singleLine = false, maxLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = CutroomColors.TextPrimary,
                            unfocusedTextColor = CutroomColors.TextPrimary,
                            focusedBorderColor = CutroomColors.AccentGold,
                            unfocusedBorderColor = CutroomColors.BorderSubtle
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CutroomOptionChip("Style: ${kitStyle.label}", false, onClick = { kitStyle = kitStyle.next() })
                        CutroomOptionChip("Font: ${kitFont.label}", false, onClick = { kitFont = kitFont.next() })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CutroomOptionChip(if (brandKit.logoUri == null) "Pick Logo" else "Change Logo", true, onClick = { brandLogoPicker.launch(arrayOf("image/*")) })
                        if (brandKit.logoUri != null) {
                            CutroomOptionChip("Remove", false, onClick = {
                                brandKit = brandKit.copy(logoUri = null, logoName = null)
                                BrandKitStorage.save(context, brandKit)
                            })
                        }
                    }
                    brandKit.logoName?.let { name ->
                        Text("Logo: $name", color = CutroomColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
            confirmButton = {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(CutroomColors.AccentGold).clickable {
                        brandKit = brandKit.copy(ctaText = kitCta.trim(), style = kitStyle, fontFamily = kitFont)
                        BrandKitStorage.save(context, brandKit)
                        showBrandKitDialog = false
                        statusBanner = "Brand Kit saved"
                    }.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Save Kit", color = CutroomColors.CanvasBlack, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Text("Cancel", color = CutroomColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.clickable { showBrandKitDialog = false }.padding(horizontal = 10.dp, vertical = 8.dp))
            }
        )
    }
}