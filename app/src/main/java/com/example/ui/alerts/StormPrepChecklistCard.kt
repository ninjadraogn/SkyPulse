package com.example.ui.alerts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.weather.DailyGuidanceEngine
import com.example.data.weather.SevereAlert
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelWarmPeach

@Composable
fun StormPrepChecklistCard(
    alerts: List<SevereAlert>,
    checkedIds: Set<String>,
    onToggleItem: (String) -> Unit,
    onResetChecklist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val items = remember(alerts) {
        DailyGuidanceEngine.buildStormPrepChecklist(alerts)
    }
    val completedCount = remember(items, checkedIds) {
        items.count { it.id in checkedIds }
    }
    val progress = if (items.isEmpty()) 0f else completedCount.toFloat() / items.size.toFloat()

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.22f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("storm_prep_checklist_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Checklist,
                        contentDescription = "Storm preparedness checklist",
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Storm Prep Checklist",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$completedCount of ${items.size} ready" +
                                if (alerts.isNotEmpty()) " • Tailored for active alerts" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
                if (completedCount > 0) {
                    TextButton(
                        onClick = onResetChecklist,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("storm_prep_reset_button")
                    ) {
                        Text("Reset", color = PixelWarmPeach)
                    }
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                color = if (progress >= 1f) Color(0xFF34D399) else PixelWarmPeach,
                trackColor = Color.White.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            )

            items.forEach { item ->
                val isChecked = item.id in checkedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onToggleItem(item.id) }
                        .padding(vertical = 2.dp)
                        .testTag("storm_prep_item_${item.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = { onToggleItem(item.id) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = Color(0xFF34D399),
                            checkmarkColor = Color(0xFF0A0F14)
                        )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isChecked) Color.White.copy(alpha = 0.52f) else Color.White,
                            textDecoration = if (isChecked) TextDecoration.LineThrough else null,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${item.category} • ${item.subtitle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.58f)
                        )
                    }
                }
            }
        }
    }
}
