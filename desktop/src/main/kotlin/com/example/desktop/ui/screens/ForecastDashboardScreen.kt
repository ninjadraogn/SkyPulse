package com.example.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.weather.*
import com.example.desktop.state.DesktopNavDestination
import com.example.desktop.state.SkyPulseDesktopController
import com.example.desktop.state.SkyPulseDesktopUiState
import com.example.desktop.ui.theme.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ForecastDashboardScreen(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current
    val scrollState = rememberScrollState()
    var showCardCustomizer by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Toolbar: City title + Search + OS Location + Cards + Model pills
        ForecastTopBar(
            state = state,
            controller = controller,
            onOpenCustomizer = { showCardCustomizer = true }
        )

        // Status / Error / Offline Banners
        state.errorMessage?.let { msg ->
            BannerStrip(
                badge = "ERROR",
                text = msg,
                accentColor = t.danger,
                bgColor = t.dangerSoft,
                borderColor = t.dangerBorder,
                onDismiss = controller::clearBanner
            )
        }
        state.statusBanner?.let { msg ->
            BannerStrip(
                badge = "INFO",
                text = msg,
                accentColor = t.accentText,
                bgColor = t.accentSoft,
                borderColor = t.accentBorder,
                onDismiss = controller::clearBanner
            )
        }
        if (state.isOfflineFallback) {
            BannerStrip(
                badge = "OFFLINE",
                text = "Offline mode — showing cached local forecast from ${controller.paths.rootDir.absolutePath}.",
                accentColor = t.warn,
                bgColor = t.warnSoft,
                borderColor = t.warnBorder,
                onDismiss = null
            )
        }

        val updateInfo = state.availableUpdate
        if (updateInfo != null && !state.updateBannerDismissed) {
            SkyPulseSubCard(
                backgroundColor = t.goodSoft,
                accentBorder = t.goodBorder,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, tint = t.good, modifier = Modifier.size(18.dp))
                    Text(
                        "SkyPulse v${updateInfo.latestVersion} is available on GitHub (installed: v${updateInfo.currentVersion}).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = t.textPrimary,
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
                        OutlinedButton(onClick = { controller.openUpdatePage(preferInstallerAsset = false) }) {
                            Text("View Release")
                        }
                    }
                    IconButton(onClick = controller::dismissUpdateBanner, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = t.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Active unacknowledged severe alerts banner
        if (state.activeUnacknowledgedAlerts.isNotEmpty()) {
            val top = state.activeUnacknowledgedAlerts.first()
            SkyPulseSubCard(
                backgroundColor = t.dangerSoft,
                accentBorder = t.dangerBorder,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = t.danger)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${top.severity.label.uppercase()}: ${top.event}",
                            style = MaterialTheme.typography.titleMedium,
                            color = t.danger
                        )
                        Text(
                            top.headline.ifBlank { top.areaDesc },
                            style = MaterialTheme.typography.bodySmall,
                            color = t.textPrimary,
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
            SkyPulseCard(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (state.isLoading) {
                            CircularProgressIndicator(color = t.accent)
                            Text("Fetching multi-station consensus forecast...", style = MaterialTheme.typography.bodyLarge, color = t.textPrimary)
                        } else {
                            Text("No weather data loaded yet.", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                            Button(onClick = { controller.refreshWeather(true) }) { Text("Fetch Live Weather") }
                        }
                    }
                }
            }
            return@Column
        }

        // Row 1: Primary Hero Conditions + Multi-Station Consensus (with delta bars)
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HeroWeatherCard(
                bundle = bundle,
                state = state,
                modifier = Modifier.weight(1.2f).fillMaxHeight()
            )
            MultiStationConsensusCard(
                bundle = bundle,
                state = state,
                controller = controller,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        // Row 2: 24-Hour Trends (Area Chart + Gridlines) + Outdoor & Commute Planner
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            InteractiveTrendChartCard(
                hourly = bundle.hourly,
                useFahrenheit = state.useFahrenheit,
                useMph = state.useMph,
                modifier = Modifier.weight(1.2f).fillMaxHeight()
            )
            OutdoorPlannerDesktopCard(
                plan = state.outdoorPlan,
                useFahrenheit = state.useFahrenheit,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        // Row 3: Full-Width Hourly Outlook Strip
        HourlyForecastCard(
            hourly = bundle.hourly,
            useFahrenheit = state.useFahrenheit
        )

        // Row 4: 7-Day Forecast (Temperature Range Bars) + Smart Contextual Telemetry Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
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
                modifier = Modifier.weight(1.2f)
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
    val t = LocalSkyPulseTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        state.selectedLocation.displayTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        color = t.textPrimary
                    )
                    SkyPulseBadge(
                        text = state.selectedLocation.fullSubtitle.ifBlank { "Live Consensus" },
                        textColor = t.accentText,
                        backgroundColor = t.accentSoft,
                        borderColor = t.accentBorder
                    )
                }
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = controller::updateSearchQuery,
                placeholder = { Text("Search city or ICAO...", color = t.textMuted, style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.width(230.dp),
                shape = RoundedCornerShape(t.pillRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = t.accent,
                    unfocusedBorderColor = t.cardBorder,
                    focusedContainerColor = t.cardBg,
                    unfocusedContainerColor = t.cardBg,
                    focusedTextColor = t.textPrimary,
                    unfocusedTextColor = t.textPrimary
                )
            )

            SkyPulsePill(
                label = "OS Location",
                selected = false,
                onClick = controller::requestWindowsGeolocation,
                leadingContent = {
                    Icon(Icons.Default.MyLocation, contentDescription = null, tint = t.accentText, modifier = Modifier.size(14.dp))
                }
            )

            SkyPulsePill(
                label = "Cards",
                selected = false,
                onClick = onOpenCustomizer,
                leadingContent = {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = t.textSecondary, modifier = Modifier.size(14.dp))
                }
            )

            Surface(
                shape = RoundedCornerShape(t.pillRadius),
                color = t.cardSubtleBg,
                border = BorderStroke(1.dp, t.cardBorder),
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(t.pillRadius))
                    .clickable(enabled = !state.isLoading) { controller.refreshWeather(forceRefresh = true) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (state.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = t.accent)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = t.textSecondary, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }

        // Live city search dropdown results
        if (state.searchResults.isNotEmpty()) {
            SkyPulseCard(contentPadding = PaddingValues(8.dp), modifier = Modifier.fillMaxWidth()) {
                state.searchResults.take(5).forEach { result ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(t.subRadius))
                            .clickable { controller.selectLocation(result) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = t.accentText, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(result.displayTitle, style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(result.country, style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                    }
                }
            }
        }

        // Saved cities quick switcher + Forecast model pills
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            state.savedLocations.forEach { city ->
                val selected = city.name == state.selectedLocation.name && city.region == state.selectedLocation.region
                SkyPulsePill(
                    label = city.name,
                    selected = selected,
                    onClick = { controller.selectLocation(city) }
                )
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(1.dp)
                    .height(18.dp)
                    .background(t.divider)
            )
            ForecastSource.entries.forEach { src ->
                SkyPulsePill(
                    label = src.label,
                    selected = state.forecastSource == src,
                    onClick = { controller.selectForecastSource(src) }
                )
            }
        }
    }
}

@Composable
private fun HeroWeatherCard(
    bundle: WeatherBundle,
    state: SkyPulseDesktopUiState,
    modifier: Modifier = Modifier
) {
    val t = LocalSkyPulseTokens.current
    val c = bundle.consensus
    val today = bundle.daily.firstOrNull()
    val snap = state.widgetSnapshot
    val vis = WeatherFormatters.formatVisibility(c.visibilityKm, state.useMph)

    SkyPulseCard(
        modifier = modifier,
        isHero = true,
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top section: Weather glyph + Giant temp + H/L + Consensus Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(t.subRadius + 2.dp))
                            .background(t.accentSoft)
                            .border(1.dp, t.accentBorder, RoundedCornerShape(t.subRadius + 2.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = weatherCodeIcon(c.weatherCode, c.isDay),
                            contentDescription = c.conditionTitle,
                            tint = t.accentText,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = WeatherFormatters.formatTempWithUnit(c.temperatureC, state.useFahrenheit),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontFamily = if (t.preferMonoNumbers) TelemetryMonoFamily else DisplayFontFamily
                                ),
                                color = t.textPrimary
                            )
                            if (today != null) {
                                SkyPulseBadge(
                                    text = "H ${WeatherFormatters.formatTemp(today.tempMaxC, state.useFahrenheit)} · L ${WeatherFormatters.formatTemp(today.tempMinC, state.useFahrenheit)}",
                                    textColor = t.textSecondary,
                                    backgroundColor = t.cardSubtleBg,
                                    borderColor = t.cardBorder
                                )
                            }
                        }
                        Text(
                            c.conditionTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = t.textPrimary
                        )
                        Text(
                            "Feels like ${WeatherFormatters.formatTempWithUnit(c.feelsLikeC, state.useFahrenheit)}  •  Dew ${WeatherFormatters.formatTempWithUnit(c.dewPointC, state.useFahrenheit)}  •  Clouds ${c.cloudCoverPercent}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = t.textSecondary
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    SkyPulseBadge(
                        text = snap?.consensusBadgeLabel ?: "${c.agreementScorePercent}% • ${c.activeStationCount} STN",
                        textColor = t.accentText,
                        backgroundColor = t.accentSoft,
                        borderColor = t.accentBorder
                    )
                    Text(
                        "Spread ±${String.format(Locale.US, "%.1f", c.tempSpreadC)}°C",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.textMuted
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Bottom section: Live Wind Vector Compass + 2x2 Frosted Telemetry Tiles (ZERO wasted void!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WindCompassTile(
                    windSpeedLabel = WeatherFormatters.formatWind(c.windSpeedKmh, state.useMph),
                    windGustLabel = WeatherFormatters.formatWind(c.windGustKmh, state.useMph),
                    windDirDeg = c.windDirectionDeg,
                    modifier = Modifier.weight(1.15f)
                )

                Column(
                    modifier = Modifier.weight(1.85f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        HeroMetricTile(
                            label = "Humidity",
                            value = "${c.humidityPercent}%",
                            detail = "Dew ${WeatherFormatters.formatTempWithUnit(c.dewPointC, state.useFahrenheit)}",
                            modifier = Modifier.weight(1f)
                        )
                        HeroMetricTile(
                            label = "Pressure",
                            value = "${c.pressureHpa.roundToInt()} hPa",
                            detail = if (c.pressureHpa >= 1016) "High · Stable" else "Steady",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        HeroMetricTile(
                            label = "Visibility",
                            value = "${vis.first} ${vis.second}",
                            detail = "Cover ${c.cloudCoverPercent}%",
                            modifier = Modifier.weight(1f)
                        )
                        HeroMetricTile(
                            label = "UV Index",
                            value = String.format(Locale.US, "%.1f", c.uvIndex),
                            detail = when {
                                c.uvIndex >= 8.0 -> "Very High"
                                c.uvIndex >= 6.0 -> "High"
                                c.uvIndex >= 3.0 -> "Moderate"
                                else -> "Low"
                            },
                            detailColor = if (c.uvIndex >= 6.0) t.warn else t.good,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WindCompassTile(
    windSpeedLabel: String,
    windGustLabel: String,
    windDirDeg: Int,
    modifier: Modifier = Modifier
) {
    val t = LocalSkyPulseTokens.current
    val cardinal = compassCardinal(windDirDeg)

    SkyPulseSubCard(
        modifier = modifier,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(72.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerR = size.minDimension / 2f - 4f
                    val innerR = outerR - 8f

                    drawCircle(
                        color = t.cardBorder,
                        radius = outerR,
                        center = center,
                        style = Stroke(
                            width = 1.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
                        )
                    )
                    drawCircle(
                        color = t.divider,
                        radius = innerR,
                        center = center,
                        style = Stroke(width = 1f)
                    )

                    // Cardinal tick marks
                    listOf(0f, 90f, 180f, 270f).forEach { deg ->
                        rotate(deg, pivot = center) {
                            drawLine(
                                color = if (deg == 0f) t.accent else t.textMuted.copy(alpha = 0.6f),
                                start = Offset(center.x, center.y - outerR - 1f),
                                end = Offset(center.x, center.y - outerR + 5f),
                                strokeWidth = if (deg == 0f) 2.2f else 1.3f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Live Wind Direction Pointer
                    rotate(windDirDeg.toFloat(), pivot = center) {
                        val arrow = Path().apply {
                            moveTo(center.x, center.y - innerR + 2f)
                            lineTo(center.x + 5.5f, center.y + 4f)
                            lineTo(center.x, center.y - 1f)
                            lineTo(center.x - 5.5f, center.y + 4f)
                            close()
                        }
                        drawPath(arrow, color = t.accent)
                        drawLine(
                            color = t.textSecondary.copy(alpha = 0.7f),
                            start = Offset(center.x, center.y + 2f),
                            end = Offset(center.x, center.y + innerR - 4f),
                            strokeWidth = 1.8f,
                            cap = StrokeCap.Round
                        )
                    }
                    drawCircle(color = t.textPrimary, radius = 2.8f, center = center)
                }
                Text(
                    text = "N",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                    color = t.accentText,
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = (-1).dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "WIND · $cardinal ($windDirDeg°)",
                    style = MaterialTheme.typography.labelSmall,
                    color = t.textMuted,
                    maxLines = 1
                )
                Text(
                    text = windSpeedLabel,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = TelemetryMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = t.textPrimary
                )
                Text(
                    text = "Gusts $windGustLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = t.warn,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HeroMetricTile(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
    detailColor: Color? = null
) {
    val t = LocalSkyPulseTokens.current
    SkyPulseSubCard(modifier = modifier, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
        Text(
            text = if (t.preferMonoNumbers) label.uppercase(Locale.US) else label,
            style = MaterialTheme.typography.labelSmall,
            color = t.textMuted,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = TelemetryMonoFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = t.textPrimary,
            maxLines = 1
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = detailColor ?: t.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MultiStationConsensusCard(
    bundle: WeatherBundle,
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController,
    modifier: Modifier = Modifier
) {
    val t = LocalSkyPulseTokens.current
    val consensusTemp = bundle.consensus.temperatureC

    SkyPulseCard(modifier = modifier, contentPadding = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SkyPulseSectionTitle(
                    title = "Multi-Station Consensus",
                    subtitle = "${bundle.stations.size} live sources • Auto outlier guard active"
                )
                SkyPulsePill(
                    label = "Networks",
                    selected = false,
                    onClick = controller::openCommunityNetworksSettings,
                    leadingContent = {
                        Icon(Icons.Default.Hub, contentDescription = null, tint = t.accentText, modifier = Modifier.size(14.dp))
                    }
                )
            }

            bundle.stations.take(6).forEach { station ->
                val quality = state.stationQualityMap[station.stationId]
                val deltaC = station.temperatureC - consensusTemp
                val deltaFraction = (abs(deltaC) / 6.0).toFloat().coerceIn(0.06f, 1f)
                val deltaBarColor = when {
                    abs(deltaC) < 0.8 -> t.good
                    deltaC < 0.0 -> t.info
                    else -> t.warn
                }
                val (badgeFg, badgeBg) = when (quality?.qualityLevel) {
                    StationQualityLevel.TRUSTED -> t.good to t.goodSoft
                    StationQualityLevel.GOOD -> t.info to t.infoSoft
                    StationQualityLevel.OUTLIER -> t.danger to t.dangerSoft
                    StationQualityLevel.LIMITED -> t.warn to t.warnSoft
                    null -> t.textSecondary to t.cardSubtleBg
                }
                val pinColor = when (station.sourceType) {
                    StationSourceType.PERSONAL_STATION -> PinPersonalStation
                    StationSourceType.COMMUNITY_PWS -> PinCommunityPws
                    StationSourceType.GROUND_METAR, StationSourceType.NUMERICAL_MODEL -> PinMetarModel
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(t.subRadius))
                        .background(t.cardSubtleBg)
                        .border(1.dp, t.cardBorder, RoundedCornerShape(t.subRadius))
                        .clickable {
                            controller.selectRadarStation(station.stationId)
                            controller.selectNav(DesktopNavDestination.RADAR)
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(pinColor))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            station.stationName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = if (t.preferMonoNumbers) TelemetryMonoFamily else BodyFontFamily
                            ),
                            color = t.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            quality?.reason ?: station.conditionLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = t.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Station Temperature Delta Bar (visible across all 3 themes!)
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.width(64.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%+.1f°C", deltaC),
                            style = MaterialTheme.typography.labelSmall,
                            color = deltaBarColor
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(t.divider)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(deltaFraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(deltaBarColor)
                            )
                        }
                    }

                    SkyPulseBadge(
                        text = quality?.qualityLevel?.label ?: "Live",
                        textColor = badgeFg,
                        backgroundColor = badgeBg
                    )

                    Text(
                        WeatherFormatters.formatTempWithUnit(station.temperatureC, state.useFahrenheit),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = t.textPrimary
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
    val t = LocalSkyPulseTokens.current
    var metric by remember { mutableStateOf(TrendMetric.TEMP) }
    val sample = remember(hourly) { hourly.take(24) }
    var selectedIdx by remember(sample, metric) { mutableStateOf(0) }

    SkyPulseCard(modifier = modifier, contentPadding = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkyPulseSectionTitle(title = "24-Hour Trends")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TrendMetric.entries.forEach { m ->
                        SkyPulsePill(
                            label = m.label,
                            selected = metric == m,
                            onClick = { metric = m }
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
                val midVal = (minVal + maxVal) / 2.0
                val lineColor = when (metric) {
                    TrendMetric.TEMP -> t.chartStroke
                    TrendMetric.RAIN -> t.info
                    TrendMetric.WIND -> t.good
                    TrendMetric.UV -> t.warn
                }

                val safeIdx = selectedIdx.coerceIn(0, sample.lastIndex)
                val inspected = sample[safeIdx]
                val readout = when (metric) {
                    TrendMetric.TEMP -> WeatherFormatters.formatTempWithUnit(inspected.temperatureC, useFahrenheit)
                    TrendMetric.RAIN -> "${inspected.precipProbability}% precip"
                    TrendMetric.WIND -> WeatherFormatters.formatWind(inspected.windSpeedKmh, useMph)
                    TrendMetric.UV -> "UV ${String.format(Locale.US, "%.1f", inspected.uvIndex)}"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${inspected.hourLabel}: $readout",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = TelemetryMonoFamily),
                        color = lineColor
                    )
                    Text(
                        "Click chart to inspect any hour",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.textMuted
                    )
                }

                fun formatAxis(v: Double): String = when (metric) {
                    TrendMetric.TEMP -> "${v.roundToInt()}°"
                    TrendMetric.RAIN -> "${v.roundToInt()}%"
                    TrendMetric.WIND -> "${v.roundToInt()}"
                    TrendMetric.UV -> String.format(Locale.US, "%.1f", v)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().height(156.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Y-axis ticks
                    Column(
                        modifier = Modifier.fillMaxHeight().width(32.dp).padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(formatAxis(maxVal), style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                        Text(formatAxis(midVal), style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                        Text(formatAxis(minVal), style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                    }

                    // Area-filled gridline canvas
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pointerInput(sample.size) {
                                detectTapGestures { offset ->
                                    val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    selectedIdx = (ratio * sample.lastIndex).roundToInt().coerceIn(0, sample.lastIndex)
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        val padY = 12f
                        val usableH = (h - padY * 2f).coerceAtLeast(1f)

                        // Horizontal reference gridlines
                        listOf(0f, 0.5f, 1f).forEach { frac ->
                            val gy = padY + frac * usableH
                            drawLine(
                                color = t.chartGrid,
                                start = Offset(0f, gy),
                                end = Offset(w, gy),
                                strokeWidth = 1f,
                                pathEffect = if (t.showAeroGrid) PathEffect.dashPathEffect(floatArrayOf(5f, 5f)) else null
                            )
                        }

                        val points = values.mapIndexed { idx, v ->
                            val x = (idx.toFloat() / sample.lastIndex.coerceAtLeast(1)) * w
                            val norm = ((v - minVal) / (maxVal - minVal)).toFloat().coerceIn(0f, 1f)
                            val y = h - padY - norm * usableH
                            Offset(x, y)
                        }

                        val linePath = Path().apply {
                            points.forEachIndexed { idx, pt ->
                                if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                            }
                        }
                        val areaPath = Path().apply {
                            addPath(linePath)
                            lineTo(points.last().x, h - padY)
                            lineTo(points.first().x, h - padY)
                            close()
                        }

                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineColor.copy(alpha = 0.30f), Color.Transparent),
                                startY = padY,
                                endY = h - padY
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        // Vertical crosshair & active point marker
                        val selPt = points[safeIdx]
                        drawLine(
                            color = lineColor.copy(alpha = 0.45f),
                            start = Offset(selPt.x, padY),
                            end = Offset(selPt.x, h - padY),
                            strokeWidth = 1.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                        )
                        drawCircle(color = lineColor.copy(alpha = 0.25f), radius = 11f, center = selPt)
                        drawCircle(color = lineColor, radius = 5.5f, center = selPt)
                        drawCircle(color = Color.White, radius = 2.2f, center = selPt)
                    }
                }

                // X-axis hour labels
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 40.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val labelIndices = listOf(0, sample.size / 4, sample.size / 2, (sample.size * 3) / 4, sample.lastIndex)
                        .distinct()
                        .filter { it in sample.indices }
                    labelIndices.forEach { idx ->
                        Text(
                            text = sample[idx].hourLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (idx == safeIdx) lineColor else t.textMuted
                        )
                    }
                }
            } else {
                Text("Not enough hourly points yet.", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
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
    val t = LocalSkyPulseTokens.current
    var expanded by remember { mutableStateOf(false) }

    SkyPulseCard(modifier = modifier, contentPadding = PaddingValues(18.dp)) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkyPulseSectionTitle(title = "Outdoor & Commute Planner")
                if (plan != null) {
                    Text(
                        text = if (expanded) "Hide Hourly" else "Hourly Breakdown →",
                        style = MaterialTheme.typography.labelLarge,
                        color = t.accentText,
                        modifier = Modifier.clickable { expanded = !expanded }
                    )
                }
            }

            if (plan == null) {
                Text("Waiting for hourly telemetry...", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
            } else {
                SkyPulseSubCard(
                    backgroundColor = t.goodSoft,
                    accentBorder = t.goodBorder,
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Best 2-Hour Window • ${plan.bestWindowLabel}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = t.good
                        )
                        SkyPulseBadge(
                            text = "${plan.bestWindowScore}/100 ${plan.bestWindowRating.label}",
                            textColor = t.good,
                            backgroundColor = t.cardBg,
                            borderColor = t.goodBorder
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(plan.bestWindowSummary, style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    ScoreProgressBar(score = plan.bestWindowScore, fillColor = t.good)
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
                    HorizontalDivider(color = t.divider)
                    plan.hourlySlots.take(5).forEach { slot ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(slot.hourLabel, style = MaterialTheme.typography.labelMedium, color = t.textPrimary)
                            Text(
                                "${slot.score}/100 • ${slot.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = t.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommuteBox(summary: CommuteWindowSummary, useFahrenheit: Boolean, modifier: Modifier) {
    val t = LocalSkyPulseTokens.current
    val scoreColor = when {
        summary.score >= 70 -> t.good
        summary.score >= 40 -> t.warn
        else -> t.danger
    }
    SkyPulseSubCard(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${summary.label} (${summary.windowText})",
                style = MaterialTheme.typography.labelSmall,
                color = t.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                "${summary.score}/100",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = scoreColor
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(summary.rating.label, style = MaterialTheme.typography.titleSmall, color = scoreColor)
        Text(
            "${WeatherFormatters.formatTempWithUnit(summary.temperatureC, useFahrenheit)} • ${summary.precipProbability}% rain",
            style = MaterialTheme.typography.bodySmall,
            color = t.textSecondary
        )
        Spacer(Modifier.height(8.dp))
        ScoreProgressBar(score = summary.score, fillColor = scoreColor)
    }
}

@Composable
private fun ScoreProgressBar(score: Int, fillColor: Color) {
    val t = LocalSkyPulseTokens.current
    val frac = (score / 100f).coerceIn(0.04f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(t.divider)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(frac)
                .fillMaxHeight()
                .clip(RoundedCornerShape(99.dp))
                .background(fillColor)
        )
    }
}

@Composable
private fun HourlyForecastCard(hourly: List<HourlyForecastItem>, useFahrenheit: Boolean) {
    val t = LocalSkyPulseTokens.current
    val items = remember(hourly) { hourly.take(12) }

    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkyPulseSectionTitle(title = "Hourly Outlook")
                Text(
                    "Next ${items.size} hours • Temp & precipitation chance",
                    style = MaterialTheme.typography.labelSmall,
                    color = t.textMuted
                )
            }
            // Full-width responsive grid row (eliminates empty dark gap on the right!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.forEachIndexed { idx, item ->
                    val isNow = idx == 0
                    SkyPulseSubCard(
                        modifier = Modifier.weight(1f),
                        backgroundColor = if (isNow) t.accentSoft else t.cardSubtleBg,
                        accentBorder = if (isNow) t.accentBorder else t.cardBorder,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                item.hourLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isNow) t.accentText else t.textMuted,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = weatherCodeIcon(item.weatherCode, isDay = true),
                                contentDescription = null,
                                tint = if (item.precipProbability >= 40) t.info else t.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                WeatherFormatters.formatTemp(item.temperatureC, useFahrenheit),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = t.textPrimary
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(t.divider)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((item.precipProbability / 100f).coerceIn(0f, 1f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(t.accent)
                                )
                            }
                            Text(
                                "${item.precipProbability}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.precipProbability >= 30) t.accentText else t.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyForecastCard(daily: List<DailyForecastItem>, useFahrenheit: Boolean, modifier: Modifier) {
    val t = LocalSkyPulseTokens.current
    val week = remember(daily) { daily.take(7) }
    val weekMin = remember(week) { week.minOfOrNull { it.tempMinC } ?: 0.0 }
    val weekMax = remember(week) { (week.maxOfOrNull { it.tempMaxC } ?: 10.0).coerceAtLeast(weekMin + 1.0) }
    val weekSpan = (weekMax - weekMin).coerceAtLeast(1.0)

    SkyPulseCard(modifier = modifier, contentPadding = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkyPulseSectionTitle(title = "7-Day Forecast")
                Text(
                    "${WeatherFormatters.formatTemp(weekMin, useFahrenheit)} — ${WeatherFormatters.formatTemp(weekMax, useFahrenheit)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = t.textMuted
                )
            }
            week.forEachIndexed { idx, day ->
                val startFrac = ((day.tempMinC - weekMin) / weekSpan).toFloat().coerceIn(0f, 0.9f)
                val endFrac = ((day.tempMaxC - weekMin) / weekSpan).toFloat().coerceIn(startFrac + 0.10f, 1f)

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        day.dayLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium),
                        color = t.textPrimary,
                        modifier = Modifier.width(64.dp)
                    )
                    Icon(
                        imageVector = weatherCodeIcon(day.weatherCode, isDay = true),
                        contentDescription = null,
                        tint = if (day.precipProbability >= 40) t.info else t.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        "${day.precipProbability}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (day.precipProbability >= 30) t.accentText else t.textMuted,
                        modifier = Modifier.width(38.dp)
                    )
                    Text(
                        WeatherFormatters.formatTemp(day.tempMinC, useFahrenheit),
                        style = MaterialTheme.typography.labelMedium,
                        color = t.textMuted,
                        modifier = Modifier.width(32.dp)
                    )
                    // Smooth Gradient Temperature Range Bar
                    Canvas(
                        modifier = Modifier.weight(1f).height(8.dp)
                    ) {
                        val r = CornerRadius(size.height / 2f, size.height / 2f)
                        drawRoundRect(color = t.divider, cornerRadius = r)
                        val barX = startFrac * size.width
                        val barW = ((endFrac - startFrac) * size.width).coerceAtLeast(size.height)
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(t.tempRangeStart, t.tempRangeEnd),
                                startX = barX,
                                endX = barX + barW
                            ),
                            topLeft = Offset(barX, 0f),
                            size = Size(barW, size.height),
                            cornerRadius = r
                        )
                    }
                    Text(
                        WeatherFormatters.formatTemp(day.tempMaxC, useFahrenheit),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = TelemetryMonoFamily),
                        color = t.textPrimary,
                        modifier = Modifier.width(34.dp)
                    )
                }
                if (idx < week.lastIndex) {
                    HorizontalDivider(color = t.divider.copy(alpha = 0.6f))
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
    val t = LocalSkyPulseTokens.current
    val c = bundle.consensus
    val moon = remember { MoonAstronomyCalculator.compute() }
    val visPair = WeatherFormatters.formatVisibility(c.visibilityKm, state.useMph)
    val skyLabs = remember(bundle) { SkyLabsEngine.compute(bundle) }
    val allTiles = listOf(
        ForecastCardId.WIND_TILE to Triple("Wind & Gusts", WeatherFormatters.formatWind(c.windSpeedKmh, state.useMph), "Gusts ${WeatherFormatters.formatWind(c.windGustKmh, state.useMph)} • ${compassCardinal(c.windDirectionDeg)}"),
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

    SkyPulseCard(modifier = modifier, contentPadding = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkyPulseSectionTitle(
                    title = "Smart Telemetry Cards",
                    subtitle = if (state.smartCardConfig.masterEnabled)
                        "Showing ${visibleTiles.size}/${allTiles.size} active cards (calm cards auto-hidden)"
                    else
                        "Smart auto-hide paused — showing all enabled cards"
                )
                SkyPulsePill(
                    label = if (state.smartCardConfig.masterEnabled) "Smart On" else "Show All",
                    selected = state.smartCardConfig.masterEnabled,
                    onClick = {
                        controller.updateSmartCardConfig(
                            state.smartCardConfig.copy(masterEnabled = !state.smartCardConfig.masterEnabled)
                        )
                    }
                )
            }

            visibleTiles.chunked(2).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowItems.forEach { (_, triple) ->
                        SkyPulseSubCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(14.dp)) {
                            Text(
                                text = if (t.preferMonoNumbers) triple.first.uppercase(Locale.US) else triple.first,
                                style = MaterialTheme.typography.labelSmall,
                                color = t.textMuted
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = triple.second,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = t.accentText
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(triple.third, style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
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
    val t = LocalSkyPulseTokens.current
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
                            Text(cardId.label, style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                            Text(cardId.subtitle, style = MaterialTheme.typography.bodySmall, color = t.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private fun BannerStrip(
    badge: String,
    text: String,
    accentColor: Color,
    bgColor: Color,
    borderColor: Color,
    onDismiss: (() -> Unit)?
) {
    val t = LocalSkyPulseTokens.current
    SkyPulseSubCard(
        backgroundColor = bgColor,
        accentBorder = borderColor,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SkyPulseBadge(
                text = badge,
                textColor = if (t.theme.isDark) Color(0xFF090B0E) else Color.White,
                backgroundColor = accentColor
            )
            Text(text, style = MaterialTheme.typography.bodySmall, color = t.textPrimary, modifier = Modifier.weight(1f))
            if (onDismiss != null) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = t.textSecondary, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

private fun weatherCodeIcon(code: Int, isDay: Boolean): ImageVector = when (code) {
    0 -> if (isDay) Icons.Default.WbSunny else Icons.Default.NightsStay
    1, 2 -> if (isDay) Icons.Default.WbCloudy else Icons.Default.NightsStay
    3 -> Icons.Default.Cloud
    45, 48 -> Icons.Default.Dehaze
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> Icons.Default.WaterDrop
    71, 73, 75, 77, 85, 86 -> Icons.Default.AcUnit
    95, 96, 99 -> Icons.Default.Thunderstorm
    else -> Icons.Default.Cloud
}

private fun compassCardinal(deg: Int): String {
    val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val norm = ((deg % 360) + 360) % 360
    return dirs[((norm + 22.5) / 45.0).toInt() % 8]
}
