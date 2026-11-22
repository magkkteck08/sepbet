package com.cutroom.studio.feature.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutroom.studio.core.design.CutroomColors
import com.cutroom.studio.core.design.CutroomIcons
import com.cutroom.studio.core.design.CutroomOptionChip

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

private data class TimelineTrackSpec(val code: String, val name: String, val color: Color, val sampleWidthDp: Int)

private val BlueprintTracks = listOf(
    TimelineTrackSpec("V1", "Main Video", CutroomColors.TrackVideo, 210),
    TimelineTrackSpec("V2", "Overlay", CutroomColors.TrackOverlay, 110),
    TimelineTrackSpec("IMG", "Images / Logo", CutroomColors.TrackImage, 90),
    TimelineTrackSpec("TXT", "Titles", CutroomColors.TrackText, 120),
    TimelineTrackSpec("A1", "Original Audio", CutroomColors.TrackAudio, 210),
    TimelineTrackSpec("A2", "Music", CutroomColors.TrackAudio, 180),
    TimelineTrackSpec("A3", "Voiceover / SFX", CutroomColors.TrackAudio, 95)
)

@Composable
fun StudioScreen(
    projectName: String,
    onBack: () -> Unit
) {
    var isPlaying by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf<StudioTool?>(null) }
    var aspectRatio by remember { mutableStateOf("16:9") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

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
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = CutroomIcons.Back, contentDescription = "Back", tint = CutroomColors.TextPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = projectName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).clickable { statusBanner = "Undo ready (Phase 5)" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = CutroomIcons.Undo, contentDescription = "Undo", tint = CutroomColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).clickable { statusBanner = "Redo ready (Phase 5)" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = CutroomIcons.Redo, contentDescription = "Redo", tint = CutroomColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(CutroomColors.AccentGold)
                        .clickable { statusBanner = "Export Engine (Media3 Transformer) wires in Phase 11." }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(text = "Export", color = CutroomColors.CanvasBlack, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(CutroomColors.CanvasBlack)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "PREVIEW CANVAS ($aspectRatio)", color = CutroomColors.TextMuted, fontSize = 12.sp, letterSpacing = 1.5.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = statusBanner ?: "Non-destructive Media3 player mounts in Phase 4",
                    color = CutroomColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).clickable {
                    aspectRatio = when (aspectRatio) { "16:9" -> "9:16"; "9:16" -> "1:1"; "1:1" -> "4:5"; else -> "16:9" }
                },
                shape = RoundedCornerShape(8.dp),
                color = CutroomColors.CharcoalElevated,
                border = BorderStroke(1.dp, CutroomColors.BorderSubtle)
            ) {
                Text(text = aspectRatio, color = CutroomColors.AccentGold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CutroomColors.CharcoalSurface)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "00:00.0", color = CutroomColors.AccentGold, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Box(
                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(50)).background(CutroomColors.CharcoalElevated).clickable { isPlaying = !isPlaying },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) CutroomIcons.Pause else CutroomIcons.Play,
                    contentDescription = "Play or Pause",
                    tint = CutroomColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(text = "00:30.0", color = CutroomColors.TextMuted, fontSize = 12.sp)
        }

        HorizontalDivider(color = CutroomColors.BorderSubtle)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(215.dp)
                .background(CutroomColors.CharcoalBackground)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                BlueprintTracks.forEach { track ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(text = track.code, color = CutroomColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(CutroomColors.CharcoalSurface)
                                .padding(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(track.sampleWidthDp.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(track.color.copy(alpha = 0.72f))
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(text = track.name, color = CutroomColors.TextPrimary, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(CutroomColors.AccentGold)
            )
        }

        activeTool?.let { tool ->
            HorizontalDivider(color = CutroomColors.BorderSubtle)
            StudioToolTray(tool = tool, onDismiss = { activeTool = null })
        }

        HorizontalDivider(color = CutroomColors.BorderSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CutroomColors.CharcoalSurface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StudioTool.entries.forEach { tool ->
                val selected = activeTool == tool
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) CutroomColors.AccentGoldMuted else Color.Transparent)
                        .clickable { activeTool = if (selected) null else tool }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = tool.label,
                        tint = if (selected) CutroomColors.AccentGold else CutroomColors.TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tool.label,
                        color = if (selected) CutroomColors.AccentGold else CutroomColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioToolTray(tool: StudioTool, onDismiss: () -> Unit) {
    val options = when (tool) {
        StudioTool.TRIM -> listOf("Trim Start", "Trim End", "Duplicate", "Delete")
        StudioTool.SPLIT -> listOf("Split at Playhead", "Merge Next", "Reorder")
        StudioTool.AUDIO -> listOf("Import Music", "Record Voiceover", "Volume", "Fade In/Out", "Ducking")
        StudioTool.TEXT -> listOf("Title", "Subtitle", "Brand Intro", "Brand Outro", "Logo Watermark")
        StudioTool.IMAGES -> listOf("Insert Between", "Overlay PiP", "Duration", "Fade", "Subtle Zoom")
        StudioTool.COLOUR -> listOf("Cinematic", "Warm", "Cool", "Natural", "Vibrant", "Moody", "Film", "B&W", "Soft", "Corporate")
        StudioTool.TRANSITIONS -> listOf("Fade", "Cross Dissolve", "Slide", "Zoom", "Wipe", "Simple Push")
        StudioTool.EFFECTS -> listOf("Blur", "BG Blur", "Vignette", "Basic Zoom", "Slow Mo", "Fast Mo", "Freeze Frame")
    }
    var selectedItem by remember(tool) { mutableStateOf(options.first()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CutroomColors.CharcoalElevated)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = "${tool.label} Controls", style = MaterialTheme.typography.labelMedium, color = CutroomColors.AccentGold)
            Text(text = "Done", style = MaterialTheme.typography.labelMedium, color = CutroomColors.TextSecondary, modifier = Modifier.clickable(onClick = onDismiss))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { opt ->
                CutroomOptionChip(label = opt, selected = selectedItem == opt, onClick = { selectedItem = opt })
            }
        }
    }
}
