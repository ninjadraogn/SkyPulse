package com.example.ui.radar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.weather.RadarStationInfo
import com.example.data.weather.RadarStationLayerEngine
import com.example.data.weather.RadarStationProduct
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmTaupeFill
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Distinct per-station ring & badge accent palette so overlapping multi-station
 * radar coverage rings and pins remain visually clear on the dark map.
 */
val MULTI_STATION_ACCENTS = listOf(
    Color(0xFFF6C29F), // Warm Peach
    Color(0xFF38BDF8), // Sky Cyan
    Color(0xFF34D399), // Emerald
    Color(0xFFC084FC)  // Soft Violet
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiStationRadarSheet(
    radarStations: List<RadarStationInfo>,
    selectedStationIds: List<String>,
    selectedProduct: RadarStationProduct,
    showCompositeUnderlay: Boolean,
    showRadarTowersOnMap: Boolean,
    useMph: Boolean,
    onToggleStation: (String) -> Unit,
    onSelectStationsPreset: (List<String>) -> Unit,
    onSelectProduct: (RadarStationProduct) -> Unit,
    onToggleCompositeUnderlay: (Boolean) -> Unit,
    onToggleRadarTowersOnMap: (Boolean) -> Unit,
    onCenterOnRadarStation: (RadarStationInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = PixelCardBlack,
        labelColor = Color.White.copy(alpha = 0.80f),
        selectedContainerColor = PixelWarmTaupeFill,
        selectedLabelColor = PixelWarmPeach
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = PixelWarmPeach.copy(alpha = 0.18f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CellTower,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Multi-Station Radar Layers",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (selectedStationIds.isEmpty()) {
                                "Composite mosaic active • Tap stations to overlay"
                            } else {
                                "${selectedStationIds.size} of ${RadarStationLayerEngine.MAX_SELECTED_RADAR_STATIONS} Doppler towers active (${selectedProduct.code})"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.70f)
                        )
                    }
                }
                if (selectedStationIds.isNotEmpty()) {
                    TextButton(
                        onClick = { onSelectStationsPreset(emptyList()) },
                        modifier = Modifier.testTag("clear_radar_stations_button")
                    ) {
                        Text("Clear", color = PixelWarmPeach)
                    }
                }
            }

            if (radarStations.isNotEmpty()) {
                // Quick Multi-Station Presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val primaryId = radarStations.firstOrNull()?.id
                    val topTwoIds = radarStations.take(2).map { it.id }

                    RadarPresetPill(
                        label = "Mosaic Only",
                        selected = selectedStationIds.isEmpty(),
                        onClick = {
                            onSelectStationsPreset(emptyList())
                            onToggleCompositeUnderlay(true)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("radar_preset_mosaic")
                    )
                    if (primaryId != null) {
                        RadarPresetPill(
                            label = "Primary ($primaryId)",
                            selected = selectedStationIds.size == 1 && selectedStationIds.first().equals(primaryId, ignoreCase = true),
                            onClick = { onSelectStationsPreset(listOf(primaryId)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("radar_preset_primary")
                        )
                    }
                    if (topTwoIds.size >= 2) {
                        RadarPresetPill(
                            label = "Dual-Site (${topTwoIds.size})",
                            selected = selectedStationIds.size == 2 && topTwoIds.all { id -> selectedStationIds.any { it.equals(id, ignoreCase = true) } },
                            onClick = { onSelectStationsPreset(topTwoIds) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("radar_preset_dual")
                        )
                    }
                }

                // NEXRAD Level-III Single-Station Product Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "STATION RADAR PRODUCT (LEVEL-III)",
                        style = MaterialTheme.typography.labelSmall,
                        color = PixelWarmPeach,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RadarStationProduct.entries.forEach { product ->
                            val isSelected = selectedProduct == product
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectProduct(product) },
                                shape = RoundedCornerShape(50),
                                colors = chipColors,
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = Color.White.copy(alpha = 0.15f),
                                    selectedBorderColor = PixelWarmPeach.copy(alpha = 0.65f)
                                ),
                                label = { Text("${product.shortLabel} (${product.code})") },
                                modifier = Modifier.testTag("radar_product_${product.code}")
                            )
                        }
                    }
                    Text(
                        text = "${selectedProduct.shortLabel}: ${selectedProduct.subtitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

                // Layer Blending Toggles
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Layers,
                                    contentDescription = null,
                                    tint = PixelWarmPeach,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Composite Mosaic Underlay",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White
                                    )
                                    Text(
                                        text = if (showCompositeUnderlay) {
                                            "Blends animated mosaic underneath station layers"
                                        } else {
                                            "Solo single-site Doppler radar layers only"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.65f)
                                    )
                                }
                            }
                            Switch(
                                checked = showCompositeUnderlay,
                                onCheckedChange = onToggleCompositeUnderlay,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF1A120A),
                                    checkedTrackColor = PixelWarmPeach
                                ),
                                modifier = Modifier.testTag("toggle_composite_underlay")
                            )
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Radar,
                                    contentDescription = null,
                                    tint = PixelWarmPeach,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Radar Towers & Coverage Rings",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Plot WSR-88D tower markers & 125 nm scan rings on map",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.65f)
                                    )
                                }
                            }
                            Switch(
                                checked = showRadarTowersOnMap,
                                onCheckedChange = onToggleRadarTowersOnMap,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF1A120A),
                                    checkedTrackColor = PixelWarmPeach
                                ),
                                modifier = Modifier.testTag("toggle_radar_towers")
                            )
                        }
                    }
                }

                // Nearby WSR-88D Doppler Stations List
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "NEARBY WSR-88D DOPPLER STATIONS (SELECT UP TO ${RadarStationLayerEngine.MAX_SELECTED_RADAR_STATIONS})",
                        style = MaterialTheme.typography.labelSmall,
                        color = PixelWarmPeach,
                        fontWeight = FontWeight.Bold
                    )

                    radarStations.forEach { station ->
                        val selectedIndex = selectedStationIds.indexOfFirst { it.equals(station.id, ignoreCase = true) }
                        val isSelected = selectedIndex >= 0
                        val accentColor = if (isSelected) {
                            MULTI_STATION_ACCENTS[selectedIndex % MULTI_STATION_ACCENTS.size]
                        } else {
                            Color.White.copy(alpha = 0.35f)
                        }
                        val distLabel = if (useMph) {
                            "${(station.distanceKm * 0.621371).roundToInt()} mi"
                        } else {
                            "${station.distanceKm.roundToInt()} km"
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) PixelCardBlack else PixelCardBlack.copy(alpha = 0.72f),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.10f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleStation(station.id) }
                                .testTag("radar_station_option_${station.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Selection indicator badge
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) accentColor else Color.White.copy(alpha = 0.10f)
                                        )
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selected radar station",
                                            tint = Color(0xFF1A120A),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.CellTower,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.65f),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = station.id,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isSelected) accentColor else Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (station.isPrimary) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = PixelWarmTaupeFill
                                            ) {
                                                Text(
                                                    text = "PRIMARY",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PixelWarmPeach,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "• $distLabel",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.68f)
                                        )
                                    }
                                    Text(
                                        text = "${station.name} • ${station.stationType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        onCenterOnRadarStation(station)
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("center_radar_station_${station.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MyLocation,
                                        contentDescription = "Center map on ${station.id}",
                                        tint = Color.White.copy(alpha = 0.78f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Outside US WSR-88D range (international cities)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Global Composite Radar Active",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Individual WSR-88D single-station Doppler towers cover North America & US territories. Outside that range, SkyPulse automatically blends Global Precipitation Radar, IR Satellite, and regional METAR telemetry.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.74f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun RadarPresetPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) PixelWarmTaupeFill else PixelCardBlack,
        border = BorderStroke(
            1.dp,
            if (selected) PixelWarmPeach else Color.White.copy(alpha = 0.14f)
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 13.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) PixelWarmPeach else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
