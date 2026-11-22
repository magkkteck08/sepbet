package com.cutroom.studio.core.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CutroomCard(
    modifier: Modifier = Modifier,
    containerColor: Color = CutroomColors.CharcoalSurface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardModifier = if (onClick != null) modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick) else modifier
    Surface(
        modifier = cardModifier,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, CutroomColors.BorderSubtle)
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun CutroomBadge(
    text: String,
    accentColor: Color = CutroomColors.AccentGold,
    backgroundColor: Color = CutroomColors.AccentGoldMuted
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text = text, color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
    }
}

@Composable
fun CutroomOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) CutroomColors.AccentGoldMuted else CutroomColors.CharcoalElevated,
        border = BorderStroke(1.dp, if (selected) CutroomColors.AccentGold else CutroomColors.BorderSubtle)
    ) {
        Text(
            text = label,
            color = if (selected) CutroomColors.AccentGold else CutroomColors.TextPrimary,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@Composable
fun CutroomSectionHeader(title: String, trailing: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title.uppercase(), style = MaterialTheme.typography.titleSmall)
        if (trailing != null) {
            Text(text = trailing, style = MaterialTheme.typography.bodySmall, color = CutroomColors.TextMuted)
        }
    }
}

@Composable
fun CutroomQuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color = CutroomColors.AccentGold,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    CutroomCard(modifier = modifier, onClick = onClick) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.size(12.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
        Spacer(modifier = Modifier.size(2.dp))
        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = CutroomColors.TextMuted)
    }
}
