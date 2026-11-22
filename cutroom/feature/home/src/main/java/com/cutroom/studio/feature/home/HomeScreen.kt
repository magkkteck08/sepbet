package com.cutroom.studio.feature.home

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutroom.studio.core.design.CutroomBadge
import com.cutroom.studio.core.design.CutroomCard
import com.cutroom.studio.core.design.CutroomColors
import com.cutroom.studio.core.design.CutroomIcons
import com.cutroom.studio.core.design.CutroomQuickTile
import com.cutroom.studio.core.design.CutroomSectionHeader
import java.util.Locale

private data class DeviceStorageSnapshot(val freeGb: Double, val totalGb: Double) {
    val usedFraction: Float get() = if (totalGb <= 0.0) 0f else ((totalGb - freeGb) / totalGb).toFloat().coerceIn(0f, 1f)
}

private fun readDeviceStorage(): DeviceStorageSnapshot {
    return try {
        val stat = StatFs(Environment.getDataDirectory().path)
        val gb = 1024.0 * 1024.0 * 1024.0
        DeviceStorageSnapshot(stat.availableBytes / gb, stat.totalBytes / gb)
    } catch (_: Throwable) {
        DeviceStorageSnapshot(0.0, 0.0)
    }
}

@Composable
fun HomeScreen(
    onNewProject: (String) -> Unit,
    onStartScreenRecording: () -> Unit,
    onStartCameraRecording: () -> Unit,
    onImportMedia: () -> Unit,
    onOpenSubscription: () -> Unit
) {
    val storage = remember { readDeviceStorage() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CutroomColors.CharcoalBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "CUTROOM",
                    color = CutroomColors.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp
                )
                Text(text = "Record \u2022 Edit \u2022 Polish \u2022 Export", style = MaterialTheme.typography.bodySmall)
            }
            Box(modifier = Modifier.clickable(onClick = onOpenSubscription)) {
                CutroomBadge(text = "PRO \u2022 \u20A64,000/MO")
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(CutroomColors.AccentGold)
                .clickable { onNewProject("Untitled Project") }
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "New Project", color = CutroomColors.CanvasBlack, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = "Open multi-track studio workspace", color = CutroomColors.CanvasBlack.copy(alpha = 0.78f), fontSize = 12.sp)
                }
                Box(
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(CutroomColors.CanvasBlack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = CutroomIcons.Plus, contentDescription = "New Project", tint = CutroomColors.AccentGold, modifier = Modifier.size(20.dp))
                }
            }
        }

        CutroomSectionHeader(title = "Quick Actions")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CutroomQuickTile(
                title = "Screen Record",
                subtitle = "MediaProjection",
                icon = CutroomIcons.Screen,
                accent = CutroomColors.RecordRed,
                onClick = onStartScreenRecording,
                modifier = Modifier.weight(1f)
            )
            CutroomQuickTile(
                title = "Camera Video",
                subtitle = "Direct capture",
                icon = CutroomIcons.Camera,
                accent = CutroomColors.AccentGold,
                onClick = onStartCameraRecording,
                modifier = Modifier.weight(1f)
            )
        }
        CutroomCard(modifier = Modifier.fillMaxWidth(), onClick = onImportMedia) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(CutroomColors.AccentGoldMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = CutroomIcons.ImportMedia, contentDescription = "Import Media", tint = CutroomColors.AccentGold, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(text = "Import Media", style = MaterialTheme.typography.titleMedium, fontSize = 15.sp)
                    Text(text = "Videos, screenshots, logos, and audio from device", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        CutroomSectionHeader(title = "Device Storage", trailing = "Local-first")
        CutroomCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = "Available Storage", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    text = String.format(Locale.US, "%.1f GB free / %.0f GB", storage.freeGb, storage.totalGb),
                    style = MaterialTheme.typography.bodySmall,
                    color = CutroomColors.AccentGold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { storage.usedFraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                color = CutroomColors.AccentGold,
                trackColor = CutroomColors.CharcoalElevated
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "All projects stay on device. Zero cloud uploads, zero watermarks.", style = MaterialTheme.typography.bodySmall)
        }

        CutroomSectionHeader(title = "Recent Projects", trailing = "0 saved")
        CutroomCard(modifier = Modifier.fillMaxWidth(), onClick = { onNewProject("BizRep Demo") }) {
            Text(text = "No saved projects yet", style = MaterialTheme.typography.titleMedium, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "Start a screen recording or tap here to open the multi-track Studio.", style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}
