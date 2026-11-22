package com.cutroom.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cutroom.studio.core.design.CutroomBadge
import com.cutroom.studio.core.design.CutroomCard
import com.cutroom.studio.core.design.CutroomColors
import com.cutroom.studio.core.design.CutroomOptionChip
import com.cutroom.studio.core.design.CutroomSectionHeader

@Composable
fun SettingsScreen() {
    var defaultRes by remember { mutableStateOf("1080p") }
    var defaultFps by remember { mutableStateOf("30fps") }
    var defaultRatio by remember { mutableStateOf("16:9") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CutroomColors.CharcoalBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "Settings", style = MaterialTheme.typography.headlineSmall)

        CutroomSectionHeader(title = "Subscription")
        CutroomCard(modifier = Modifier.fillMaxWidth()) {
            CutroomBadge(text = "CUTROOM PREMIUM \u2022 \u20A64,000/MONTH")
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = "Full Studio Unlocked (Development Build)", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Zero watermarks, zero artificial restrictions. Paystack verification and offline entitlement caching wire in Phase 13.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        CutroomSectionHeader(title = "Export Defaults")
        CutroomCard(modifier = Modifier.fillMaxWidth()) {
            Text(text = "Default Resolution", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("720p", "1080p", "1440p", "4K").forEach { item ->
                    CutroomOptionChip(label = item, selected = defaultRes == item, onClick = { defaultRes = item })
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "Default Frame Rate", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("24fps", "30fps", "60fps").forEach { item ->
                    CutroomOptionChip(label = item, selected = defaultFps == item, onClick = { defaultFps = item })
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "Default Aspect Ratio", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("16:9", "9:16", "1:1", "4:5", "Original").forEach { item ->
                    CutroomOptionChip(label = item, selected = defaultRatio == item, onClick = { defaultRatio = item })
                }
            }
        }

        CutroomSectionHeader(title = "Privacy & Build")
        CutroomCard(modifier = Modifier.fillMaxWidth()) {
            Text(text = "Cutroom v1.0.0-alpha02", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "Package: com.cutroom.studio \u2022 Target Android 16 (API 36)", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "No mandatory account. No automatic cloud uploads.", style = MaterialTheme.typography.bodySmall, color = CutroomColors.TextMuted)
        }
    }
}
