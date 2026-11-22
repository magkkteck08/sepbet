package com.cutroom.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutroom.studio.core.design.CutroomColors
import com.cutroom.studio.core.design.CutroomTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CutroomTheme {
                Column(
                    modifier = Modifier.fillMaxSize().background(CutroomColors.CharcoalBackground).padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = "CUTROOM", color = CutroomColors.AccentGold, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = "Phase 1 Foundation Ready", color = CutroomColors.TextSecondary, fontSize = 14.sp)
                }
            }
        }
    }
}
