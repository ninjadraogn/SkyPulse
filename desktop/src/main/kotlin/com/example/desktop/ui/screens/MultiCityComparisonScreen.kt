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
import androidx.compose.ui.unit.dp
import com.example.data.weather.WeatherFormatters
import com.example.desktop.platform.WindowsLocationProvider
import com.example.desktop.state.DesktopNavDestination
import com.example.desktop.state.SkyPulseDesktopController
import com.example.desktop.state.SkyPulseDesktopUiState
import com.example.desktop.ui.theme.*

@Composable
fun MultiCityComparisonScreen(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Multi-City Comparison", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Side-by-side live overview across your saved cities",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(onClick = controller::refreshCityPreviews) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Refresh All Cities")
            }
        }

        // Saved cities side-by-side cards (3 per row on desktop)
        state.savedLocations.chunked(3).forEach { rowCities ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                rowCities.forEach { city ->
                    val preview = state.cityPreviews["${city.name}_${city.region}"]
                    val isSelected = city.name == state.selectedLocation.name && city.region == state.selectedLocation.region
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.large,
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 2.dp
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(city.name, style = MaterialTheme.typography.titleLarge)
                                    Text(city.fullSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (state.savedLocations.size > 1) {
                                    IconButton(onClick = { controller.removeSavedLocation(city) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            if (preview != null) {
                                Text(
                                    WeatherFormatters.formatTempWithUnit(preview.temperatureC, state.useFahrenheit),
                                    style = MaterialTheme.typography.displaySmall,
                                    color = PixelWarmPeach
                                )
                                Text(preview.conditionTitle, style = MaterialTheme.typography.titleSmall)
                                val hi = preview.tempMaxC?.let { WeatherFormatters.formatTemp(it, state.useFahrenheit) } ?: "--"
                                val lo = preview.tempMinC?.let { WeatherFormatters.formatTemp(it, state.useFahrenheit) } ?: "--"
                                Text(
                                    "H $hi / L $lo",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text("Click Refresh All Cities to load preview", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            Button(
                                onClick = {
                                    controller.selectLocation(city)
                                    controller.selectNav(DesktopNavDestination.FORECAST)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isSelected) "Active City" else "Open Forecast")
                            }
                        }
                    }
                }
                repeat(3 - rowCities.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text("Quick-Add Major Cities", style = MaterialTheme.typography.titleLarge)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WindowsLocationProvider.presetCities.take(6).forEach { preset ->
                val alreadyAdded = state.savedLocations.any { it.name.equals(preset.name, true) }
                AssistChip(
                    onClick = { if (!alreadyAdded) controller.selectLocation(preset) },
                    label = { Text(if (alreadyAdded) "${preset.name} ✓" else "+ ${preset.name}") }
                )
            }
        }
    }
}
