package com.cutroom.studio.feature.projects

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cutroom.studio.core.design.CutroomBadge
import com.cutroom.studio.core.design.CutroomCard
import com.cutroom.studio.core.design.CutroomColors
import com.cutroom.studio.core.design.CutroomOptionChip
import com.cutroom.studio.core.design.CutroomSectionHeader

private val ShowcaseTemplates = listOf(
    "Software Showcase",
    "Website Demo",
    "Mobile App Walkthrough",
    "Business Advertisement",
    "Feature Announcement",
    "Company Introduction",
    "Tutorial & How-To"
)

@Composable
fun ProjectsScreen(onOpenProject: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CutroomColors.CharcoalBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "Projects", style = MaterialTheme.typography.headlineSmall)

        CutroomCard(modifier = Modifier.fillMaxWidth()) {
            CutroomBadge(text = "PRODUCT SHOWCASE MODE")
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = "Launch a 5-scene commercial template", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Opening title \u2022 Product demo \u2022 Screenshots \u2022 Highlights \u2022 Brand outro. Fully editable.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShowcaseTemplates.forEach { template ->
                    CutroomOptionChip(label = template, selected = false, onClick = { onOpenProject(template) })
                }
            }
        }

        CutroomSectionHeader(title = "Local Projects", trailing = "Room DB \u2022 Phase 12")
        CutroomCard(modifier = Modifier.fillMaxWidth(), onClick = { onOpenProject("Untitled Project") }) {
            Text(text = "Non-destructive local workspace", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Your source videos remain untouched. Auto-save and crash recovery attach in Phase 12.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
