package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.firebase.SavedLocationDoc
import com.example.data.weather.GeoLocation
import com.example.data.weather.SavedLocationPreview
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach

private data class CityCompareEntry(
    val id: String,
    val name: String,
    val region: String,
    val isActive: Boolean,
    val geoLocation: GeoLocation,
    val tempC: Double?,
    val highC: Double?,
    val lowC: Double?,
    val feelsLikeC: Double?,
    val condition: String,
    val windKmh: Double?,
    val humidityPct: Int?,
    val alertCount: Int
)

/**
 * Responsive side-by-side comparison sheet for active and saved cities.
 * Uses horizontal scroll on phones and multi-column grid spacing on wide/tablet displays.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiCityComparisonSheet(
    activeLocation: GeoLocation,
    activeBundle: WeatherBundle?,
    savedLocations: List<SavedLocationDoc>,
    previews: Map<String, SavedLocationPreview>,
    useFahrenheit: Boolean,
    useMph: Boolean,
    onSelectCity: (GeoLocation) -> Unit,
    onRefreshPreviews: () -> Unit,
    onDismiss: () -> Unit
) {
    val entries = buildList {
        val activeAlreadySaved = savedLocations.any {
            it.name.equals(activeLocation.name, ignoreCase = true) &&
                kotlin.math.abs(it.latitude - activeLocation.latitude) < 0.08
        }
        val activeDaily = activeBundle?.daily?.firstOrNull()
        add(
            CityCompareEntry(
                id = "active",
                name = activeLocation.name,
                region = activeLocation.region.ifBlank { activeLocation.country },
                isActive = true,
                geoLocation = activeLocation,
                tempC = activeBundle?.consensus?.temperatureC,
                highC = activeDaily?.tempMaxC,
                lowC = activeDaily?.tempMinC,
                feelsLikeC = activeBundle?.consensus?.feelsLikeC,
                condition = activeBundle?.consensus?.conditionTitle ?: "Syncing...",
                windKmh = activeBundle?.consensus?.windSpeedKmh,
                humidityPct = activeBundle?.consensus?.humidityPercent,
                alertCount = activeBundle?.alerts?.size ?: 0
            )
        )
        savedLocations.forEach { doc ->
            if (activeAlreadySaved &&
                doc.name.equals(activeLocation.name, ignoreCase = true) &&
                kotlin.math.abs(doc.latitude - activeLocation.latitude) < 0.08
            ) {
                return@forEach
            }
            val p = previews[doc.id]
            add(
                CityCompareEntry(
                    id = doc.id,
                    name = doc.name,
                    region = doc.region,
                    isActive = false,
                    geoLocation = doc.toGeoLocation(),
                    tempC = p?.temperatureC,
                    highC = p?.tempMaxC,
                    lowC = p?.tempMinC,
                    feelsLikeC = null,
                    condition = p?.conditionTitle ?: "Tap Refresh",
                    windKmh = null,
                    humidityPct = null,
                    alertCount = p?.activeAlertCount ?: 0
                )
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated,
        sheetMaxWidth = 960.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            val cardWidth = if (maxWidth >= 680.dp) 220.dp else 178.dp

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = "Compare Cities",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Side-by-side conditions across ${entries.size} location(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onRefreshPreviews,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("compare_cities_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh city previews", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refresh")
                    }
                }

                if (entries.size <= 1) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = PixelCardBlack,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Save one or more extra cities in Saved Cities to compare temperatures, highs/lows, and severe alerts side-by-side.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.76f),
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    entries.forEach { city ->
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = PixelCardBlack,
                            border = BorderStroke(
                                1.2.dp,
                                when {
                                    city.alertCount > 0 -> PixelCoralAlert.copy(alpha = 0.7f)
                                    city.isActive -> PixelWarmPeach.copy(alpha = 0.75f)
                                    else -> Color.White.copy(alpha = 0.14f)
                                }
                            ),
                            modifier = Modifier
                                .width(cardWidth)
                                .clickable {
                                    onSelectCity(city.geoLocation)
                                    onDismiss()
                                }
                                .testTag("compare_city_card_${city.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (city.isActive) "ACTIVE" else "SAVED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (city.isActive) PixelWarmPeach else PixelRainBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (city.alertCount > 0) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.WarningAmber,
                                                contentDescription = "Active weather alerts",
                                                tint = PixelCoralAlert,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "${city.alertCount}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PixelCoralAlert,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Column {
                                    Text(
                                        text = city.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = city.region.ifBlank { "Weather location" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.62f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = city.tempC?.let { WeatherFormatters.formatTempWithUnit(it, useFahrenheit) } ?: "—",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    text = city.condition,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PixelWarmPeach,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

                                CompareStatRow(
                                    label = "High / Low",
                                    value = if (city.highC != null && city.lowC != null) {
                                        "${WeatherFormatters.formatTemp(city.highC, useFahrenheit)} / ${WeatherFormatters.formatTemp(city.lowC, useFahrenheit)}"
                                    } else "—"
                                )
                                CompareStatRow(
                                    label = "Feels Like",
                                    value = city.feelsLikeC?.let { WeatherFormatters.formatTempWithUnit(it, useFahrenheit) } ?: "—"
                                )
                                CompareStatRow(
                                    label = "Wind",
                                    value = city.windKmh?.let { WeatherFormatters.formatWind(it, useMph) } ?: "—"
                                )
                                CompareStatRow(
                                    label = "Humidity",
                                    value = city.humidityPct?.let { "$it%" } ?: "—"
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Tap any city card to switch your full forecast, radar, and alert feed to that location.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.62f)
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun CompareStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.62f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.Medium
        )
    }
}
