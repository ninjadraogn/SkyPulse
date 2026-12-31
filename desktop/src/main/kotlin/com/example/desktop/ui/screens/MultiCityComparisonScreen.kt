package com.example.desktop.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.weather.WeatherFormatters
import com.example.desktop.platform.WindowsLocationProvider
import com.example.desktop.state.DesktopNavDestination
import com.example.desktop.state.SkyPulseDesktopController
import com.example.desktop.state.SkyPulseDesktopUiState
import com.example.desktop.ui.theme.*
import java.util.Locale

@Composable
fun MultiCityComparisonScreen(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current

    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.widthIn(max = 1280.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Multi-City Comparison", style = MaterialTheme.typography.headlineMedium, color = t.textPrimary)
                    Text(
                        "Side-by-side live overview across your saved cities",
                        style = MaterialTheme.typography.bodySmall,
                        color = t.textSecondary
                    )
                }
                Button(onClick = controller::refreshCityPreviews) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh All Cities")
                }
            }

            // Saved cities bento cards (3 per row)
            state.savedLocations.chunked(3).forEach { rowCities ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    rowCities.forEach { city ->
                        val preview = state.cityPreviews["${city.name}_${city.region}"]
                        val isSelected = city.name == state.selectedLocation.name && city.region == state.selectedLocation.region
                        SkyPulseCard(
                            modifier = Modifier.weight(1f),
                            isHero = isSelected,
                            contentPadding = PaddingValues(18.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                city.name,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = t.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isSelected) {
                                                SkyPulseBadge(
                                                    text = "ACTIVE",
                                                    textColor = t.accentText,
                                                    backgroundColor = t.accentSoft,
                                                    borderColor = t.accentBorder
                                                )
                                            }
                                        }
                                        Text(
                                            city.fullSubtitle.ifBlank { String.format(Locale.US, "%.2f°, %.2f°", city.latitude, city.longitude) },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = t.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (state.savedLocations.size > 1) {
                                        IconButton(onClick = { controller.removeSavedLocation(city) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = t.textMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }

                                SkyPulseSubCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                                    if (preview != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(preview.conditionTitle, style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                                                val hi = preview.tempMaxC?.let { WeatherFormatters.formatTemp(it, state.useFahrenheit) } ?: "--"
                                                val lo = preview.tempMinC?.let { WeatherFormatters.formatTemp(it, state.useFahrenheit) } ?: "--"
                                                Text("H $hi  •  L $lo", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
                                            }
                                            Text(
                                                WeatherFormatters.formatTempWithUnit(preview.temperatureC, state.useFahrenheit),
                                                style = MaterialTheme.typography.displaySmall.copy(
                                                    fontFamily = TelemetryMonoFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = t.accentText
                                            )
                                        }
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.CloudSync, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(18.dp))
                                            Text("Click Refresh All Cities to fetch live conditions", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                                        }
                                    }
                                }

                                if (isSelected) {
                                    Button(
                                        onClick = {
                                            controller.selectLocation(city)
                                            controller.selectNav(DesktopNavDestination.FORECAST)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Open Active Forecast")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            controller.selectLocation(city)
                                            controller.selectNav(DesktopNavDestination.FORECAST)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Switch to ${city.name}")
                                    }
                                }
                            }
                        }
                    }
                    repeat(3 - rowCities.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            // Visual Quick-Add Major Cities Grid (fixes empty black screen void!)
            SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SkyPulseSectionTitle(
                            title = "Quick-Add Major Cities",
                            subtitle = "Pin major metro areas into your side-by-side comparison grid"
                        )
                        SkyPulseBadge(
                            text = "${state.savedLocations.size} / 12 SAVED",
                            textColor = t.textSecondary,
                            backgroundColor = t.cardSubtleBg,
                            borderColor = t.cardBorder
                        )
                    }

                    WindowsLocationProvider.presetCities.take(6).chunked(3).forEach { rowPresets ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowPresets.forEach { preset ->
                                val alreadyAdded = state.savedLocations.any { it.name.equals(preset.name, true) }
                                SkyPulseSubCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(preset.name, style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                                            Text(
                                                preset.fullSubtitle.ifBlank { String.format(Locale.US, "%.2f°, %.2f°", preset.latitude, preset.longitude) },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = t.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        SkyPulsePill(
                                            label = if (alreadyAdded) "Added ✓" else "+ Add",
                                            selected = alreadyAdded,
                                            onClick = { if (!alreadyAdded) controller.selectLocation(preset) }
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowPresets.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}
