package com.cutroom.studio.feature.recorder

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.cutroom.studio.core.design.CutroomBadge
import com.cutroom.studio.core.design.CutroomCard
import com.cutroom.studio.core.design.CutroomColors
import com.cutroom.studio.core.design.CutroomIcons
import com.cutroom.studio.core.design.CutroomOptionChip
import com.cutroom.studio.core.design.CutroomSectionHeader
import com.cutroom.studio.core.recording.DeviceRecordingCapabilities
import com.cutroom.studio.core.recording.RecordingAudioMode
import com.cutroom.studio.core.recording.RecordingCodec
import com.cutroom.studio.core.recording.RecordingConfig
import com.cutroom.studio.core.recording.RecordingResolution
import com.cutroom.studio.core.recording.RecordingStateManager
import com.cutroom.studio.core.recording.RecordingStatus
import com.cutroom.studio.core.recording.ScreenRecordService

@Composable
fun RecorderScreen(onOpenStudio: () -> Unit) {
    val context = LocalContext.current
    val uiState by RecordingStateManager.state.collectAsState()
    val hevcSupported = remember { DeviceRecordingCapabilities.supportsHevcEncoder() }

    var resolution by remember { mutableStateOf(RecordingResolution.FHD_1080) }
    var fps by remember { mutableIntStateOf(30) }
    var isLandscape by remember { mutableStateOf(false) }
    var audioMode by remember { mutableStateOf(RecordingAudioMode.MICROPHONE) }
    var codec by remember { mutableStateOf(RecordingCodec.H264) }
    var overlayEnabled by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    val currentConfig = RecordingConfig(
        resolution = resolution,
        fps = fps,
        isLandscape = isLandscape,
        audioMode = audioMode,
        codec = codec
    )

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenRecordService.start(context, result.resultCode, data, currentConfig)
        } else {
            RecordingStateManager.onError("Screen recording permission cancelled.")
        }
    }

    fun launchScreenCaptureConsent() {
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        launchScreenCaptureConsent()
    }

    fun startRecordingFlow() {
        val needed = mutableListOf<String>()
        if (audioMode != RecordingAudioMode.MUTE &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        } else {
            launchScreenCaptureConsent()
        }
    }

    val isActive = uiState.status != RecordingStatus.IDLE

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CutroomColors.CharcoalBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = "Record", style = MaterialTheme.typography.headlineSmall)
            CutroomBadge(
                text = if (isActive) "${uiState.status.name} \u2022 ${ScreenRecordService.formatDuration(uiState.elapsedSeconds)}" else "MP4 \u2022 ${codec.label}",
                accentColor = CutroomColors.RecordRed,
                backgroundColor = CutroomColors.RecordRedMuted
            )
        }

        if (isActive) {
            CutroomCard(modifier = Modifier.fillMaxWidth()) {
                Text(text = "Recording Active", style = MaterialTheme.typography.titleMedium, color = CutroomColors.RecordRed)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = ScreenRecordService.formatDuration(uiState.elapsedSeconds),
                    color = CutroomColors.TextPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CutroomOptionChip(
                        label = if (uiState.status == RecordingStatus.PAUSED) "Resume" else "Pause",
                        selected = uiState.status == RecordingStatus.PAUSED,
                        onClick = {
                            if (uiState.status == RecordingStatus.PAUSED) ScreenRecordService.resume(context)
                            else ScreenRecordService.pause(context)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CutroomOptionChip(
                        label = "Stop & Save",
                        selected = true,
                        onClick = { ScreenRecordService.stop(context) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        CutroomCard(modifier = Modifier.fillMaxWidth()) {
            CutroomSectionHeader(title = "Resolution", trailing = "${currentConfig.width}x${currentConfig.height}")
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecordingResolution.entries.forEach { item ->
                    CutroomOptionChip(label = item.label, selected = resolution == item, onClick = { if (!isActive) resolution = item })
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            CutroomSectionHeader(title = "Frame Rate")
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(24, 30, 60).forEach { item ->
                    CutroomOptionChip(label = "${item}fps", selected = fps == item, onClick = { if (!isActive) fps = item })
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            CutroomSectionHeader(title = "Orientation & Codec", trailing = if (hevcSupported) "HEVC Ready" else "H.264 Only")
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CutroomOptionChip(label = "Portrait", selected = !isLandscape, onClick = { if (!isActive) isLandscape = false })
                CutroomOptionChip(label = "Landscape", selected = isLandscape, onClick = { if (!isActive) isLandscape = true })
                RecordingCodec.entries.forEach { item ->
                    CutroomOptionChip(label = item.label, selected = codec == item, onClick = { if (!isActive) codec = item })
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            CutroomSectionHeader(title = "Audio Capture")
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecordingAudioMode.entries.forEach { item ->
                    CutroomOptionChip(label = item.label, selected = audioMode == item, onClick = { if (!isActive) audioMode = item })
                }
            }
        }

        CutroomCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                overlayEnabled = Settings.canDrawOverlays(context)
                if (!overlayEnabled) {
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    context.startActivity(intent)
                }
            }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Floating Controls", style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                    Text(text = if (overlayEnabled) "Enabled \u2022 Draggable timer pill active" else "Tap to grant Display Over Other Apps", style = MaterialTheme.typography.bodySmall)
                }
                CutroomBadge(text = if (overlayEnabled) "ON" else "ENABLE")
            }
        }

        if (!isActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CutroomColors.RecordRed)
                    .clickable { startRecordingFlow() }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = CutroomIcons.Record, contentDescription = "Start Screen Recording", tint = CutroomColors.TextPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(text = "Start Screen Recording", color = CutroomColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        uiState.lastError?.let { err ->
            CutroomCard(modifier = Modifier.fillMaxWidth()) {
                Text(text = err, style = MaterialTheme.typography.bodySmall, color = CutroomColors.RecordRed)
            }
        }

        uiState.lastSavedLabel?.let { saved ->
            CutroomCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenStudio) {
                Text(text = "Saved: $saved", style = MaterialTheme.typography.bodyMedium, color = CutroomColors.AccentGold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "Ready in Gallery. Tap to open Studio.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
