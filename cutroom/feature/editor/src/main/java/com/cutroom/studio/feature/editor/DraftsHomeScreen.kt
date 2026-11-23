package com.cutroom.studio.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutroom.studio.core.design.CutroomColors
import com.cutroom.studio.core.media.DraftStorage
import com.cutroom.studio.core.media.DraftSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DraftsHomeScreen(
    onOpenProject: (String) -> Unit
) {
    val context = LocalContext.current
    var drafts by remember { mutableStateOf<List<DraftSummary>>(emptyList()) }
    var newName by remember { mutableStateOf("") }

    fun refresh() {
        drafts = DraftStorage.listDrafts(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(Unit) { refresh() }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh() }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CutroomColors.CanvasBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(text = "CUTROOM", color = CutroomColors.AccentGold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
        Text(text = "Lightweight Ad & Video Studio", color = CutroomColors.TextMuted, fontSize = 12.sp)

        Spacer(modifier = Modifier.height(18.dp))

        // New Ad Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(CutroomColors.CharcoalSurface)
                .border(1.dp, CutroomColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text(text = "Start New Project", color = CutroomColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Project name (optional)...", color = CutroomColors.TextMuted, fontSize = 12.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = CutroomColors.TextPrimary,
                        unfocusedTextColor = CutroomColors.TextPrimary,
                        focusedBorderColor = CutroomColors.AccentGold,
                        unfocusedBorderColor = CutroomColors.BorderSubtle
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(CutroomColors.AccentGold)
                        .clickable {
                            val stamp = SimpleDateFormat("MMMdd_HHmm", Locale.US).format(Date())
                            val target = newName.trim().ifBlank { "Ad_$stamp" }
                            newName = ""
                            onOpenProject(target)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(text = "+ New Ad", color = CutroomColors.CanvasBlack, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text = "Saved Drafts (${drafts.size})", style = MaterialTheme.typography.titleSmall, color = CutroomColors.TextSecondary)
            Text(text = "Refresh", color = CutroomColors.AccentGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { refresh() })
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (drafts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CutroomColors.CharcoalSurface)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "No saved drafts yet. Tap + New Ad to start.", color = CutroomColors.TextMuted, fontSize = 12.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                items(drafts, key = { it.projectName }) { draft ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CutroomColors.CharcoalSurface)
                            .border(1.dp, CutroomColors.BorderSubtle, RoundedCornerShape(14.dp))
                            .clickable { onOpenProject(draft.projectName) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = draft.projectName, color = CutroomColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.height(3.dp))
                            val details = buildString {
                                append("${draft.clipCount} clip(s) \u2022 ${draft.textCount} text \u2022 ${draft.imageCount} img")
                                if (draft.hasMusic) append(" \u2022 Music")
                            }
                            Text(text = details, color = CutroomColors.TextMuted, fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(CutroomColors.CharcoalElevated)
                                .clickable {
                                    DraftStorage.clear(context, draft.projectName)
                                    refresh()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(text = "Delete", color = CutroomColors.RecordRed, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
