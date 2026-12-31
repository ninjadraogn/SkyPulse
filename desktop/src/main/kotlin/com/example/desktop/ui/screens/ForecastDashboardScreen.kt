package com.example.desktop.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.weather.*
import com.example.desktop.platform.DesktopPlatform
import com.example.desktop.state.SkyPulseDesktopController
import com.example.desktop.state.SkyPulseDesktopUiState
import com.example.desktop.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ForecastDashboardScreen(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val scrollState = rememberScrollState()
    var showCardCustomizer by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Top Toolbar: City switcher + Search + Windows Location + Customize
        ForecastTopBar(
            state = state,
            controller = controller,
            onOpenCustomizer = { showCardCustomizer = true }
        )

        // Status / Error / Offline Banners
        state.errorMessage?.let { msg ->
            BannerCard(
                text = msg,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                onDismiss = controller::clearBanner
            )
        }
        state.statusBanner?.let { msg ->
            BannerCard(
                text = msg,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                onDismiss = controller::clearBanner
            )
        }
        if (state.isOfflineFallback) {
            BannerCard(
                text = "Offline mode — showing cached local forecast from ${controller.paths.rootDir.absolutePath}.",
                containerColor = SolarAmberContainer,
                contentColor = OnSolarAmberContainer,
                onDismiss = null
            )
        }
        val updateInfo = state.availableUpdate
        if (updateInfo != null && !state.updateBannerDismissed) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = TelemetryMintContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, tint = TelemetryMint, modifier = Modifier.size(18.dp))
                    Text(
                        "SkyPulse v${updateInfo.latestVersion} is available on GitHub (installed: v${updateInfo.currentVersion}).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnTelemetryMintContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (updateInfo.assetFor() != null) {
                        Button(
                            onClick = controller::installAvailableUpdate,
                            enabled = !state.isInstallingUpdate
                        ) {
                            Text(if (state.isInstallingUpdate) "Updating..." else "Update & Restart")
                        }
                    } else {
                        FilledTonalButton(onClick = { controller.openUpdatePage(preferInstallerAsset = false) }) {
                            Text("View Release")
                        }
                    }
                    IconButton(onClick = controller::dismissUpdateBanner, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = OnTelemetryMintContainer, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Active unacknowledged severe alerts banner
        if (state.activeUnacknowledgedAlerts.isNotEmpty()) {
            val top = state.activeUnacknowledgedAlerts.first()
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = AlertCrimsonContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = AlertCrimson)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${top.severity.label.uppercase()}: ${top.event}",
                            style = MaterialTheme.typography.titleMedium,
                            color = OnAlertCrimsonContainer
                        )
                        Text(
                            top.headline.ifBlank { top.areaDesc },
                            style = MaterialTheme.typography.bodySmall,
                            color = OnAlertCrimsonContainer.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(onClick = { controller.acknowledgeAlert(top) }) {
                        Text("Acknowledge")
                    }
                }
            }
        }

        val bundle = state.bundle
        if (bundle == null) {
            Box(
                modifier = Modifier.fillMaxWidth().height(260.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.isLoading) {
                        CircularProgressIndicator(color = PixelWarmPeach)
                        Text("Fetching multi-station consensus forecast...", style = MaterialTheme.typography.bodyLarge)
                    } else {
                        Text("No weather data loaded yet.", style = MaterialTheme.typography.titleMedium)
                        Button(onClick = { controller.refreshWeather(true) }) { Text("Fetch Live Weather") }
                    }
                }
            }
            return@Column
        }

        // Two-Column Primary Hero + Multi-Station Consensus Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            HeroWeatherCard(
                bundle = bundle,
                state = state,
                controller = controller,
                modifier = Modifier.weight(1.15f)
            )
            MultiStationConsensusCard(
                bundle = bundle,
                state = state,
                controller = controller,
                modifier = Modifier.weight(1f)
            )
        }

        // Two-Column Trends Chart + Outdoor & Commute Planner Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            InteractiveTrendChartCard(
                hourly = bundle.hourly,
                useFahrenheit = state.useFahrenheit,
                useMph = state.useMph,
                modifier = Modifier.weight(1.15f)
            )
            OutdoorPlannerDesktopCard(
                plan = state.outdoorPlan,
                useFahrenheit = state.useFahrenheit,
                modifier = Modifier.weight(1f)
            )
        }

        // Hourly Strip
        HourlyForecastCard(
            hourly = bundle.hourly,
            useFahrenheit = state.useFahrenheit
        )

        // Two-Column 7-Day Forecast + Smart Contextual Telemetry Bento Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.Top
        ) {
            DailyForecastCard(
                daily = bundle.daily,
                useFahrenheit = state.useFahrenheit,
                modifier = Modifier.weight(1f)
            )
            SmartTelemetryBentoGrid(
                bundle = bundle,
                state = state,
                controller = controller,
                modifier = Modifier.weight(1.25f)
            )
        }
    }

    if (showCardCustomizer) {
        CardCustomizerDialog(
            state = state,
            controller = controller,
            onDismiss = { showCardCustomizer = false }
        )
    }
}

@Composable
private fun ForecastTopBar(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController,
    onOpenCustomizer: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    state.selectedLocation.displayTitle,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    state.selectedLocation.fullSubtitle.ifBlank { "Multi-Station Consensus Dashboard" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = controller::updateSearchQuery,
                placeholder = { Text("Search city...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.width(240.dp),
                shape = RoundedCornerShape(14.dp)
            )

            FilledTonalButton(onClick = controller::requestWindowsGeolocation) {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("OS Location")
            }

            FilledTonalButton(onClick = onOpenCustomizer) {
                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Cards")
            }

            IconButton(
                onClick = { controller.refreshWeather(forceRefresh = true) },
                enabled = !state.isLoading
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                }
            }
        }

        // Live city search dropdown results
        if (state.searchResults.isNotEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    state.searchResults.take(5).forEach { result ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { controller.selectLocation(result) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = PixelWarmPeach, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(result.displayTitle, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.width(8.dp))
                            Text(result.country, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Saved cities quick switcher + Forecast source chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            state.savedLocations.forEach { city ->
                val selected = city.name == state.selectedLocation.name && city.region == state.selectedLocation.region
                FilterChip(
                    selected = selected,
                    onClick = { controller.selectLocation(city) },
                    label = { Text(city.name) }
                )
            }
            Spacer(Modifier.width(12.dp))
            ForecastSource.entries.forEach { src ->
                AssistChip(
                    onClick = { controller.selectForecastSource(src) },
                    label = { Text(src.label) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (state.forecastSource == src) PixelWarmTaupeFill else Color.Transparent,
                        labelColor = if (state.forecastSource == src) PixelWarmPeach else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}

@Composable
private fun HeroWeatherCard(
    bundle: WeatherBundle,
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController,
    modifier: Modifier = Modifier
) {
    val c = bundle.consensus
    val today = bundle.daily.firstOrNull()
    val snap = state.widgetSnapshot

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(
                        WeatherFormatters.formatTempWithUnit(c.temperatureC, state.useFahrenheit),
                        style = MaterialTheme.typography.displayLarge,
                        color = PixelWarmPeach
                    )
                    Text(
                        c.conditionTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        buildString {
                            append("Feels like ${WeatherFormatters.formatTempWithUnit(c.feelsLikeC, state.useFahrenheit)}")
                            if (today != null) {
                                append("  •  H ${WeatherFormatters.formatTemp(today.tempMaxC, state.useFahrenheit)}")
                                append(" / L ${WeatherFormatters.formatTemp(today.tempMinC, state.useFahrenheit)}")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = PixelWarmTaupeDeep,
                        border = androidx.compose.foundation.BorderStroke(1.dp, PixelPillBorder)
                    ) {
                        Text(
                            text = snap?.consensusBadgeLabel ?: "${c.agreementScorePercent}% • ${c.activeStationCount} stn",
                            style = MaterialTheme.typography.labelMedium,
                            color = PixelWarmSand,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Text(
                        "Spread ±${String.format(Locale.US, "%.1f", c.tempSpreadC)}°C",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Quick summary telemetry strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MiniStat("Wind", WeatherFormatters.formatWind(c.windSpeedKmh, state.useMph))
                MiniStat("Humidity", "${c.humidityPercent}%")
                MiniStat("UV Index", String.format(Locale.US, "%.1f", c.uvIndex))
                MiniStat("Pressure", "${c.pressureHpa.roundToInt()} hPa")
                val vis = WeatherFormatters.formatVisibility(c.visibilityKm, state.useMph)
                MiniStat("Visibility", "${vis.first} ${vis.second}")
            }
        }
    }
}

@Composable
private fun MultiStationConsensusCard(
    bundle: WeatherBundle,
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Multi-Station Consensus", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${bundle.stations.size} live sources • Auto outlier guard active",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = controller::openCommunityNetworksSettings,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Networks")
                }
            }

            bundle.stations.take(6).forEach { station ->
                val quality = state.stationQualityMap[station.stationId]
                val badgeColor = when (quality?.qualityLevel) {
                    StationQualityLevel.TRUSTED -> TelemetryMint
                    StationQualityLevel.GOOD -> RadarCyan
                    StationQualityLevel.OUTLIER -> AlertCrimson
                    StationQualityLevel.LIMITED -> PixelSunGold
                    null -> MistGray
                }
                val pinColor = when (station.sourceType) {
                    StationSourceType.PERSONAL_STATION -> PinPersonalStation
                    StationSourceType.COMMUNITY_PWS -> PinCommunityPws
                    StationSourceType.GROUND_METAR, StationSourceType.NUMERICAL_MODEL -> PinMetarModel
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(pinColor))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            station.stationName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            quality?.reason ?: station.conditionLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            quality?.qualityLevel?.label ?: "Live",
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        WeatherFormatters.formatTempWithUnit(station.temperatureC, state.useFahrenheit),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private enum class TrendMetric(val label: String) {
    TEMP("Temp"),
    RAIN("Rain %"),
    WIND("Wind"),
    UV("UV")
}

@Composable
private fun InteractiveTrendChartCard(
    hourly: List<HourlyForecastItem>,
    useFahrenheit: Boolean,
    useMph: Boolean,
    modifier: Modifier = Modifier
) {
    var metric by remember { mutableStateOf(TrendMetric.TEMP) }
    val sample = remember(hourly) { hourly.take(24) }
    var selectedIdx by remember(sample, metric) { mutableStateOf(0) }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("24-Hour Trends", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TrendMetric.entries.forEach { m ->
                        FilterChip(
                            selected = metric == m,
                            onClick = { metric = m },
                            label = { Text(m.label) }
                        )
                    }
                }
            }

            if (sample.size >= 2) {
                val values = sample.map { item ->
                    when (metric) {
                        TrendMetric.TEMP -> if (useFahrenheit) item.temperatureC * 9.0 / 5.0 + 32.0 else item.temperatureC
                        TrendMetric.RAIN -> item.precipProbability.toDouble()
                        TrendMetric.WIND -> if (useMph) item.windSpeedKmh * 0.621371 else item.windSpeedKmh
                        TrendMetric.UV -> item.uvIndex
                    }
                }
                val minVal = values.minOrNull() ?: 0.0
                val maxVal = (values.maxOrNull() ?: 1.0).let { if (it <= minVal) minVal + 1.0 else it }
                val lineColor = when (metric) {
                    TrendMetric.TEMP -> PixelWarmPeach
                    TrendMetric.RAIN -> PixelRainBlue
                    TrendMetric.WIND -> TelemetryMint
                    TrendMetric.UV -> PixelSunGold
                }

                val safeIdx = selectedIdx.coerceIn(0, sample.lastIndex)
                val inspected = sample[safeIdx]
                val readout = when (metric) {
                    TrendMetric.TEMP -> WeatherFormatters.formatTempWithUnit(inspected.temperatureC, useFahrenheit)
                    TrendMetric.RAIN -> "${inspected.precipProbability}% chance"
                    TrendMetric.WIND -> WeatherFormatters.formatWind(inspected.windSpeedKmh, useMph)
                    TrendMetric.UV -> "UV ${String.format(Locale.US, "%.1f", inspected.uvIndex)}"
                }
                Text(
                    "${inspected.hourLabel}: $readout  (click chart to inspect any hour)",
                    style = MaterialTheme.typography.labelMedium,
                    color = lineColor
                )

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .pointerInput(sample.size) {
                            detectTapGestures { offset ->
                                val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                selectedIdx = (ratio * sample.lastIndex).roundToInt().coerceIn(0, sample.lastIndex)
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val padY = 14f
                    val usableH = (h - padY * 2f).coerceAtLeast(1f)

                    val path = Path()
                    val points = values.mapIndexed { idx, v ->
                        val x = (idx.toFloat() / sample.lastIndex.coerceAtLeast(1)) * w
                        val norm = ((v - minVal) / (maxVal - minVal)).toFloat().coerceIn(0f, 1f)
                        val y = h - padY - norm * usableH
                        Offset(x, y)
                    }
                    points.forEachIndexed { idx, pt ->
                        if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    }
                    drawPath(path, color = lineColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))

                    val selPt = points[safeIdx]
                    drawLine(
                        color = lineColor.copy(alpha = 0.4f),
                        start = Offset(selPt.x, 0f),
                        end = Offset(selPt.x, h),
                        strokeWidth = 2f
                    )
                    drawCircle(color = lineColor, radius = 6f, center = selPt)
                }
            } else {
                Text("Not enough hourly points yet.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun OutdoorPlannerDesktopCard(
    plan: OutdoorWindowPlan?,
    useFahrenheit: Boolean,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Outdoor & Commute Planner", style = MaterialTheme.typography.titleLarge)
                if (plan != null) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Hide Hourly" else "Hourly Breakdown")
                    }
                }
            }

            if (plan == null) {
                Text("Waiting for hourly telemetry...", style = MaterialTheme.typography.bodySmall)
            } else {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = TelemetryMintContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Best 2-Hour Window • ${plan.bestWindowLabel}", style = MaterialTheme.typography.titleMedium, color = TelemetryMint)
                        Text(plan.bestWindowSummary, style = MaterialTheme.typography.bodyMedium)
                        Text("Comfort Score: ${plan.bestWindowScore}/100 (${plan.bestWindowRating.label})", style = MaterialTheme.typography.labelMedium, color = PixelWarmSand)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    plan.morningCommute?.let { am ->
                        CommuteBox(am, useFahrenheit, Modifier.weight(1f))
                    }
                    plan.eveningCommute?.let { pm ->
                        CommuteBox(pm, useFahrenheit, Modifier.weight(1f))
                    }
                }

                if (expanded) {
                    plan.hourlySlots.take(6).forEach { slot ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(slot.hourLabel, style = MaterialTheme.typography.labelMedium)
                            Text("${slot.score}/100 • ${slot.reason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommuteBox(summary: CommuteWindowSummary, useFahrenheit: Boolean, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${summary.label} (${summary.windowText})", style = MaterialTheme.typography.labelMedium, color = PixelWarmPeach)
            Text("${summary.rating.label} • ${summary.score}/100", style = MaterialTheme.typography.titleSmall)
            Text(
                "${WeatherFormatters.formatTempWithUnit(summary.temperatureC, useFahrenheit)} • ${summary.precipProbability}% rain",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HourlyForecastCard(hourly: List<HourlyForecastItem>, useFahrenheit: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Hourly Outlook", style = MaterialTheme.typography.titleLarge)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                hourly.take(18).forEach { item ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.width(82.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(item.hourLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(WeatherFormatters.formatTemp(item.temperatureC, useFahrenheit), style = MaterialTheme.typography.titleMedium, color = PixelWarmPeach)
                            Text("${item.precipProbability}%", style = MaterialTheme.typography.labelSmall, color = PixelRainBlue)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyForecastCard(daily: List<DailyForecastItem>, useFahrenheit: Boolean, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("7-Day Forecast", style = MaterialTheme.typography.titleLarge)
            daily.take(7).forEach { day ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(day.dayLabel, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(90.dp))
                    Text(
                        "${day.precipProbability}% rain",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (day.precipProbability >= 30) PixelRainBlue else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "${WeatherFormatters.formatTemp(day.tempMaxC, useFahrenheit)} / ${WeatherFormatters.formatTemp(day.tempMinC, useFahrenheit)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = PixelWarmPeach
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartTelemetryBentoGrid(
    bundle: WeatherBundle,
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController,
    modifier: Modifier
) {
    val c = bundle.consensus
    val moon = remember { MoonAstronomyCalculator.compute() }
    val visPair = WeatherFormatters.formatVisibility(c.visibilityKm, state.useMph)
    val skyLabs = remember(bundle) { SkyLabsEngine.compute(bundle) }
    val allTiles = listOf(
        ForecastCardId.WIND_TILE to Triple("Wind & Gusts", WeatherFormatters.formatWind(c.windSpeedKmh, state.useMph), "Gusts ${WeatherFormatters.formatWind(c.windGustKmh, state.useMph)}"),
        ForecastCardId.UV_TILE to Triple("UV Index", String.format(Locale.US, "%.1f", c.uvIndex), if (c.uvIndex >= 6) "High exposure" else "Low–Moderate"),
        ForecastCardId.AIR_QUALITY_TILE to Triple("Air Quality", bundle.airQuality?.let { "AQI ${it.usAqi}" } ?: "N/A", bundle.airQuality?.categoryLabel ?: "Unavailable"),
        ForecastCardId.VISIBILITY_TILE to Triple("Visibility", "${visPair.first} ${visPair.second}", "Cloud cover ${c.cloudCoverPercent}%"),
        ForecastCardId.HUMIDITY_TILE to Triple("Humidity", "${c.humidityPercent}%", "Dew point ${WeatherFormatters.formatTempWithUnit(c.dewPointC, state.useFahrenheit)}"),
        ForecastCardId.PRESSURE_TILE to Triple("Pressure", "${c.pressureHpa.roundToInt()} hPa", if (c.pressureHpa >= 1016) "High pressure" else "Steady"),
        ForecastCardId.SUN_MOON_TILE to Triple("Sun & Moon", bundle.daylight?.let { "${it.sunriseLabel} – ${it.sunsetLabel}" } ?: "Astronomy", "${moon.phaseName} (${moon.illuminationPercent}%)"),
        ForecastCardId.POLLEN_CARD to Triple("Pollen", if (bundle.airQuality?.hasPollenData == true) "Active" else "Low", "Next Full Moon: ${moon.nextFullMoonLabel}")
    )

    val visibleTiles = allTiles.filter { (id, _) ->
        id !in state.layoutConfig.hidden &&
            SmartCardVisibilityEngine.shouldDisplayCard(id, bundle, skyLabs, state.smartCardConfig)
    }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Smart Telemetry Cards", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (state.smartCardConfig.masterEnabled)
                            "Showing ${visibleTiles.size}/${allTiles.size} relevant cards (calm cards auto-hidden)"
                        else
                            "Smart auto-hide paused — showing all enabled cards",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilterChip(
                    selected = state.smartCardConfig.masterEnabled,
                    onClick = {
                        controller.updateSmartCardConfig(
                            state.smartCardConfig.copy(masterEnabled = !state.smartCardConfig.masterEnabled)
                        )
                    },
                    label = { Text(if (state.smartCardConfig.masterEnabled) "Smart On" else "Show All") }
                )
            }

            visibleTiles.chunked(2).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowItems.forEach { (_, triple) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(triple.first, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(triple.second, style = MaterialTheme.typography.titleLarge, color = PixelWarmPeach)
                                Text(triple.third, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CardCustomizerDialog(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Forecast Cards") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.layoutConfig.normalized().order.forEach { cardId ->
                    val hidden = cardId in state.layoutConfig.hidden
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cardId.label, style = MaterialTheme.typography.titleSmall)
                            Text(cardId.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { controller.moveCard(cardId, -1) }) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move Up")
                        }
                        IconButton(onClick = { controller.moveCard(cardId, +1) }) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move Down")
                        }
                        Switch(checked = !hidden, onCheckedChange = { controller.toggleCardHidden(cardId) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
        dismissButton = {
            TextButton(onClick = controller::resetCardLayout) { Text("Reset Defaults") }
        }
    )
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BannerCard(
    text: String,
    containerColor: Color,
    contentColor: Color,
    onDismiss: (() -> Unit)?
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = contentColor, modifier = Modifier.weight(1f))
            if (onDismiss != null) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = contentColor, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
