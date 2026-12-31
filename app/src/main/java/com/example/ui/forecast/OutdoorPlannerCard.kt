package com.example.ui.forecast

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.WbTwilight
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.weather.ComfortRating
import com.example.data.weather.CommuteWindowSummary
import com.example.data.weather.OutdoorWindowPlannerEngine
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand

@Composable
fun OutdoorPlannerCard(
    bundle: WeatherBundle,
    useFahrenheit: Boolean,
    useMph: Boolean,
    showDetails: Boolean = true,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val plan = remember(bundle.hourly, useFahrenheit, useMph) {
        OutdoorWindowPlannerEngine.evaluate(
            hourly = bundle.hourly,
            useFahrenheit = useFahrenheit,
            useMph = useMph
        )
    } ?: return

    var expanded by remember { mutableStateOf(false) }

    fun ratingColor(rating: ComfortRating): Color = when (rating) {
        ComfortRating.GREAT -> Color(0xFF34D399)
        ComfortRating.FAIR -> PixelWarmSand
        ComfortRating.POOR -> PixelCoralAlert
    }

    val bestColor = ratingColor(plan.bestWindowRating)

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("outdoor_planner_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = showDetails) { expanded = !expanded }
                .padding(horizontal = 18.dp, vertical = if (compact) 14.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                        contentDescription = null,
                        tint = bestColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Outdoor & Commute",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = bestColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, bestColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "${plan.bestWindowRating.label} • ${plan.bestWindowScore}",
                        style = MaterialTheme.typography.labelSmall,
                        color = bestColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // Best 2-hour window hero row
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = bestColor.copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "BEST 2-HOUR WINDOW",
                        style = MaterialTheme.typography.labelSmall,
                        color = bestColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = plan.bestWindowLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = plan.bestWindowSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }

            // AM & PM Commute pills
            if (plan.morningCommute != null || plan.eveningCommute != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    plan.morningCommute?.let { am ->
                        CommuteChip(
                            commute = am,
                            accent = ratingColor(am.rating),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    plan.eveningCommute?.let { pm ->
                        CommuteChip(
                            commute = pm,
                            accent = ratingColor(pm.rating),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (showDetails) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .testTag("outdoor_planner_expand_row"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (expanded) "Hide hourly comfort" else "Show hourly comfort",
                        style = MaterialTheme.typography.labelMedium,
                        color = PixelWarmPeach
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse hourly comfort" else "Expand hourly comfort",
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = expanded) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(plan.hourlySlots) { slot ->
                            val c = ratingColor(slot.rating)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.05f),
                                border = BorderStroke(1.dp, c.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = slot.hourLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.72f)
                                    )
                                    Text(
                                        text = "${slot.score}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = WeatherFormatters.formatTemp(slot.temperatureC, useFahrenheit),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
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

@Composable
private fun CommuteChip(
    commute: CommuteWindowSummary,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.05f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.WbTwilight,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = commute.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Text(
                text = "${commute.rating.label} (${commute.score})",
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = commute.summary,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
