package com.example.ui.forecast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.weather.DailyGuidanceEngine
import com.example.data.weather.WeatherBundle
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhatToWearCard(
    bundle: WeatherBundle,
    useFahrenheit: Boolean,
    useMph: Boolean,
    showDetails: Boolean = true,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val advice = remember(bundle, useFahrenheit, useMph) {
        DailyGuidanceEngine.buildClothingAdvice(bundle, useFahrenheit, useMph)
    }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("what_to_wear_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = if (compact) 14.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Checkroom,
                    contentDescription = "What to wear and gear tips",
                    tint = PixelWarmPeach,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "What to Wear",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = advice.headline,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = advice.layerSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.76f)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                advice.tips.forEach { tip ->
                    val accent = if (tip.isUrgent) PixelCoralAlert else PixelWarmPeach
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (tip.isUrgent) {
                                Icon(
                                    imageVector = Icons.Filled.PriorityHigh,
                                    contentDescription = "Important gear tip",
                                    tint = accent,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = tip.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                                if (showDetails && !compact) {
                                    Text(
                                        text = tip.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.68f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
