package com.example.ui.radar

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.alerts.RadarStormAlertAudioConfig
import com.example.data.firebase.UserPreferencesDoc
import com.example.data.weather.RadarColorPaletteConfig
import com.example.data.weather.RadarPinInspection
import com.example.data.weather.RadarStationProduct
import com.example.data.weather.StormCellTrend
import com.example.data.weather.TrackedStormCell
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmTaupeFill
import java.util.Locale
import kotlin.math.roundToInt

internal fun stormTrendColor(trend: StormCellTrend): Color = when (trend) {
    StormCellTrend.INTENSIFYING -> Color(0xFFFF5C7A)
    StormCellTrend.STEADY -> Color(0xFF7DD3FC)
    StormCellTrend.WEAKENING -> Color(0xFF4ADE80)
}

internal fun stormTrendIcon(trend: StormCellTrend): ImageVector = when (trend) {
    StormCellTrend.INTENSIFYING -> Icons.AutoMirrored.Filled.TrendingUp
    StormCellTrend.STEADY -> Icons.AutoMirrored.Filled.TrendingFlat
    StormCellTrend.WEAKENING -> Icons.AutoMirrored.Filled.TrendingDown
}

@Composable
internal fun StormTrendBadge(
    trend: StormCellTrend,
    modifier: Modifier = Modifier
) {
    val accent = stormTrendColor(trend)
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.58f)),
        modifier = modifier.testTag("storm_trend_badge_${trend.name.lowercase(Locale.US)}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = stormTrendIcon(trend),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = trend.label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Interactive card displaying live meteorological inspection data for any tapped map coordinate:
 * - Great-circle distance & compass bearing from the user
 * - Matching official NWS Warning Polygons containing the tapped coordinate
 * - Nearest tracked storm cell, intensification trend badge, and ETA to the tapped point
 * - Nearest live regional temperature, wind, and precipitation telemetry
 */
@Composable
internal fun RadarPinInspectionCard(
    inspection: RadarPinInspection,
    preferences: UserPreferencesDoc,
    palette: RadarColorPaletteConfig,
    onCenterOnPin: () -> Unit,
    onOpenAlerts: () -> Unit,
    onInspectCell: (TrackedStormCell) -> Unit,
    onDismiss: () -> Unit
) {
    val useImperial = preferences.useMph || preferences.useFahrenheit
    val hasWarning = inspection.containingAlerts.isNotEmpty()
    val borderTint = if (hasWarning) {
        Color(palette.alertArgbFor(inspection.containingAlerts.first().severity)).copy(alpha = 0.78f)
    } else {
        PixelWarmPeach.copy(alpha = 0.52f)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.2.dp, borderTint),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("radar_pin_inspection_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GpsFixed,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Radar Pin Inspector",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        val distLabel = formatStormDistance(inspection.distanceFromUserKm, useImperial)
                        Text(
                            text = String.format(
                                Locale.US,
                                "%.3f°, %.3f° • %s %s of you",
                                inspection.latitude,
                                inspection.longitude,
                                distLabel,
                                inspection.bearingCardinal
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onCenterOnPin,
                        modifier = Modifier.testTag("radar_pin_center_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MyLocation,
                            contentDescription = "Center radar map on inspected pin",
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("radar_pin_dismiss_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear radar inspection pin",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Active NWS Warning Polygons containing this exact point
            if (hasWarning) {
                inspection.containingAlerts.take(2).forEach { alert ->
                    val alertColor = Color(palette.alertArgbFor(alert.severity))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = alertColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, alertColor.copy(alpha = 0.68f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onOpenAlerts)
                            .testTag("radar_pin_alert_match_${alert.id.hashCode()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = alertColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${alert.event} (${alert.severity.label})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (alert.headline.isNotBlank()) {
                                    Text(
                                        text = alert.headline,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.80f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PixelCardElevated.copy(alpha = 0.8f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No active NWS warning polygons covering this coordinate.",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Nearest Tracked Storm Cell & ETA to the tapped pin
            inspection.nearestStormCell?.let { cell ->
                val accent = stormSeverityColor(cell.severity, palette)
                val distText = inspection.nearestStormDistanceKm?.let {
                    formatStormDistance(it, useImperial)
                } ?: "--"
                val etaText = when (val eta = inspection.etaToPinMinutes) {
                    0 -> "Over pin now"
                    null -> "Outside direct path"
                    else -> "ETA ~${eta}m to pin"
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PixelCardElevated,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onInspectCell(cell) }
                        .testTag("radar_pin_nearest_storm_row")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${cell.label} • $distText from pin",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                StormTrendBadge(trend = cell.trend)
                            }
                            Text(
                                text = "$etaText • Moving ${WeatherFormatters.windCardinal(cell.headingTowardDeg)} @ ${WeatherFormatters.formatWind(cell.speedKmh, preferences.useMph)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Nearest Live Surface Telemetry sample
            inspection.nearestSpatialPoint?.let { pt ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PinMetricChip(
                        label = "Temp",
                        value = WeatherFormatters.formatTempWithUnit(pt.temperatureC, preferences.useFahrenheit),
                        modifier = Modifier.weight(1f)
                    )
                    PinMetricChip(
                        label = "Wind",
                        value = "${WeatherFormatters.windCardinal(pt.windDirectionDeg)} ${WeatherFormatters.formatWind(pt.windSpeedKmh, preferences.useMph)}",
                        modifier = Modifier.weight(1f)
                    )
                    PinMetricChip(
                        label = "Precip",
                        value = if (pt.precipRateMmPerHour >= 0.05) {
                            String.format(Locale.US, "%.1f mm/h", pt.precipRateMmPerHour)
                        } else {
                            "Dry"
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PinMetricChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = PixelCardElevated,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.56f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Collapsible Pro Radar Tools bottom sheet that keeps advanced meteorological layers,
 * base maps, multi-station radars, palette customization, and storm alert audio organized
 * in one place instead of cluttering the map viewport.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RadarProToolsSheet(
    radarMode: RadarSourceMode,
    baseMapStyle: BaseMapStyle,
    fieldOverlay: MapFieldOverlay,
    radarOpacity: Float,
    showAlertPolygons: Boolean,
    alertPolygonCount: Int,
    showStormTracks: Boolean,
    trackedStormCount: Int,
    showStationPins: Boolean,
    groundStationCount: Int,
    showWindFlow: Boolean,
    showHudRings: Boolean,
    selectedRadarStationCount: Int,
    nearbyRadarStationCount: Int,
    selectedRadarProduct: RadarStationProduct,
    radarPaletteConfig: RadarColorPaletteConfig,
    radarAlertAudioConfig: RadarStormAlertAudioConfig,
    onSelectRadarMode: (RadarSourceMode) -> Unit,
    onSelectBaseMapStyle: (BaseMapStyle) -> Unit,
    onSelectFieldOverlay: (MapFieldOverlay) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onToggleAlertPolygons: () -> Unit,
    onToggleStormTracks: () -> Unit,
    onToggleStationPins: () -> Unit,
    onToggleWindFlow: () -> Unit,
    onToggleHudRings: () -> Unit,
    onOpenMultiStationSheet: () -> Unit,
    onOpenRadarPaletteSettings: () -> Unit,
    onOpenStormAudioSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = PixelCardElevated,
        labelColor = Color.White.copy(alpha = 0.82f),
        iconColor = Color.White.copy(alpha = 0.82f),
        selectedContainerColor = PixelWarmTaupeFill,
        selectedLabelColor = PixelWarmPeach,
        selectedLeadingIconColor = PixelWarmPeach
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PixelCardBlack,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Pro Radar Layers & Tools",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap anywhere on the radar map to drop an inspection pin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("radar_pro_tools_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close Pro Radar Tools",
                        tint = Color.White
                    )
                }
            }

            // 1. Radar Feed Source
            Text(
                text = "RADAR FEED",
                style = MaterialTheme.typography.labelSmall,
                color = PixelWarmPeach,
                fontWeight = FontWeight.Bold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RadarSourceMode.entries.forEach { mode ->
                    val isSelected = radarMode == mode && fieldOverlay == MapFieldOverlay.NONE
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            onSelectRadarMode(mode)
                            onSelectFieldOverlay(MapFieldOverlay.NONE)
                        },
                        shape = RoundedCornerShape(50),
                        colors = chipColors,
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("pro_tools_source_${mode.name}")
                    )
                }
            }

            // 2. Atmospheric Fields
            Text(
                text = "ATMOSPHERIC FIELDS & MAP STYLE",
                style = MaterialTheme.typography.labelSmall,
                color = PixelWarmPeach,
                fontWeight = FontWeight.Bold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = fieldOverlay == MapFieldOverlay.TEMPERATURE,
                    onClick = {
                        onSelectFieldOverlay(
                            if (fieldOverlay == MapFieldOverlay.TEMPERATURE) MapFieldOverlay.NONE else MapFieldOverlay.TEMPERATURE
                        )
                    },
                    shape = RoundedCornerShape(50),
                    colors = chipColors,
                    leadingIcon = { Icon(Icons.Filled.Thermostat, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Temp Map") },
                    modifier = Modifier.testTag("pro_tools_overlay_temp")
                )
                FilterChip(
                    selected = fieldOverlay == MapFieldOverlay.WIND_SPEED,
                    onClick = {
                        onSelectFieldOverlay(
                            if (fieldOverlay == MapFieldOverlay.WIND_SPEED) MapFieldOverlay.NONE else MapFieldOverlay.WIND_SPEED
                        )
                    },
                    shape = RoundedCornerShape(50),
                    colors = chipColors,
                    leadingIcon = { Icon(Icons.Filled.Air, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Wind Map") },
                    modifier = Modifier.testTag("pro_tools_overlay_wind")
                )
                FilterChip(
                    selected = fieldOverlay == MapFieldOverlay.ACCUMULATION,
                    onClick = {
                        onSelectFieldOverlay(
                            if (fieldOverlay == MapFieldOverlay.ACCUMULATION) MapFieldOverlay.NONE else MapFieldOverlay.ACCUMULATION
                        )
                    },
                    shape = RoundedCornerShape(50),
                    colors = chipColors,
                    leadingIcon = { Icon(Icons.Filled.Grain, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("24h Rain Accum") },
                    modifier = Modifier.testTag("pro_tools_overlay_accum")
                )
                BaseMapStyle.entries.forEach { style ->
                    val isSelected = baseMapStyle == style
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectBaseMapStyle(style) },
                        shape = RoundedCornerShape(50),
                        colors = chipColors,
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text("Map: ${style.label}") },
                        modifier = Modifier.testTag("pro_tools_basemap_${style.name}")
                    )
                }
            }

            // 3. Map Overlays
            Text(
                text = "MAP OVERLAYS",
                style = MaterialTheme.typography.labelSmall,
                color = PixelWarmPeach,
                fontWeight = FontWeight.Bold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = showAlertPolygons,
                    onClick = onToggleAlertPolygons,
                    shape = RoundedCornerShape(50),
                    colors = chipColors,
                    leadingIcon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("NWS Polygons ($alertPolygonCount)") },
                    modifier = Modifier.testTag("pro_tools_toggle_polygons")
                )
                FilterChip(
                    selected = showStormTracks,
                    onClick = onToggleStormTracks,
                    shape = RoundedCornerShape(50),
                    colors = chipColors,
                    leadingIcon = { Icon(Icons.Filled.Timeline, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Storm Tracks ($trackedStormCount)") },
                    modifier = Modifier.testTag("pro_tools_toggle_tracks")
                )
                FilterChip(
                    selected = showStationPins,
                    onClick = onToggleStationPins,
                    shape = RoundedCornerShape(50),
                    colors = chipColors,
                    leadingIcon = { Icon(Icons.Filled.Sensors, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("METAR Stations ($groundStationCount)") },
                    modifier = Modifier.testTag("pro_tools_toggle_stations")
                )
                FilterChip(
                    selected = showWindFlow,
                    onClick = onToggleWindFlow,
                    shape = RoundedCornerShape(50),
                    colors = chipColors,
                    label = { Text("Wind Streamlines") },
                    modifier = Modifier.testTag("pro_tools_toggle_streamlines")
                )
                FilterChip(
                    selected = showHudRings,
                    onClick = onToggleHudRings,
                    shape = RoundedCornerShape(50),
                    colors = chipColors,
                    label = { Text("Doppler HUD Rings") },
                    modifier = Modifier.testTag("pro_tools_toggle_hud_rings")
                )
            }

            // Radar Opacity Slider
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Radar Opacity",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${(radarOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = PixelWarmPeach,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = radarOpacity,
                    onValueChange = onOpacityChange,
                    valueRange = 0.25f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = PixelWarmPeach,
                        activeTrackColor = PixelWarmPeach,
                        inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                    ),
                    modifier = Modifier.testTag("pro_tools_opacity_slider")
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

            // 4. Pro Instrument Drawers
            Text(
                text = "PRO STORM INSTRUMENTS",
                style = MaterialTheme.typography.labelSmall,
                color = PixelWarmPeach,
                fontWeight = FontWeight.Bold
            )

            ProToolActionRow(
                icon = Icons.Filled.CellTower,
                title = "Multi-Station WSR-88D Radars",
                subtitle = if (selectedRadarStationCount > 0) {
                    "$selectedRadarStationCount active site(s) • ${selectedRadarProduct.shortLabel}"
                } else {
                    "$nearbyRadarStationCount nearby NEXRAD towers • Reflectivity, Velocity & CC"
                },
                active = selectedRadarStationCount > 0,
                testTag = "pro_tools_open_multi_station",
                onClick = {
                    onDismiss()
                    onOpenMultiStationSheet()
                }
            )

            ProToolActionRow(
                icon = Icons.Filled.Palette,
                title = "Colorblind Radar & Track Palette",
                subtitle = "Active preset: ${radarPaletteConfig.statusBadge()}",
                active = radarPaletteConfig.requiresTileRemapping,
                testTag = "pro_tools_open_palette",
                onClick = {
                    onDismiss()
                    onOpenRadarPaletteSettings()
                }
            )

            ProToolActionRow(
                icon = if (radarAlertAudioConfig.radarLoopAlertsEnabled) {
                    Icons.Filled.NotificationsActive
                } else {
                    Icons.Filled.NotificationsOff
                },
                title = "Severe Loop Alert Audio & Vibration",
                subtitle = if (radarAlertAudioConfig.radarLoopAlertsEnabled) {
                    "Active • ${radarAlertAudioConfig.audioTone.label} / ${radarAlertAudioConfig.vibrationPattern.label}"
                } else {
                    "Muted during radar playback"
                },
                active = radarAlertAudioConfig.radarLoopAlertsEnabled,
                testTag = "pro_tools_open_audio",
                onClick = {
                    onDismiss()
                    onOpenStormAudioSettings()
                }
            )
        }
    }
}

@Composable
private fun ProToolActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PixelCardElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) PixelWarmPeach.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.08f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) PixelWarmPeach else Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (active) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = PixelWarmPeach.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = "ON",
                        style = MaterialTheme.typography.labelSmall,
                        color = PixelWarmPeach,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
