package com.example.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.weather.*
import com.example.desktop.state.SkyPulseDesktopController
import com.example.desktop.state.SkyPulseDesktopUiState
import com.example.desktop.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.math.*

private object DesktopRadarTileLoader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps) throw java.io.IOException("Blocked non-HTTPS radar tile URL")
            chain.proceed(req)
        }
        .build()

    suspend fun loadTile(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "SkyPulseWeatherDesktop/1.4")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                val img = ImageIO.read(ByteArrayInputStream(bytes)) ?: return@use null
                img.toComposeImageBitmap()
            }
        }.getOrNull()
    }
}

@Composable
fun RadarDesktopScreen(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current
    val bundle = state.bundle
    val radar = bundle?.radar
    var layerType by remember { mutableStateOf(RadarLayerType.PRECIPITATION) }
    val frames = remember(radar, layerType) {
        when (layerType) {
            RadarLayerType.PRECIPITATION -> radar?.precipitationTimeline.orEmpty()
            RadarLayerType.SATELLITE_IR -> radar?.satelliteFrames.orEmpty()
        }
    }
    var frameIndex by remember(frames) { mutableStateOf((frames.size - 1).coerceAtLeast(0)) }
    var isPlaying by remember { mutableStateOf(false) }
    var radarTileBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(isPlaying, frames.size) {
        if (isPlaying && frames.size > 1) {
            while (true) {
                delay(700L)
                frameIndex = (frameIndex + 1) % frames.size
            }
        }
    }

    val currentFrame = frames.getOrNull(frameIndex)
    LaunchedEffect(currentFrame, bundle?.location, state.radarPalette) {
        val loc = bundle?.location ?: return@LaunchedEffect
        val host = radar?.host?.takeIf { it.startsWith("https://") } ?: return@LaunchedEffect
        val frame = currentFrame ?: return@LaunchedEffect
        val zoom = 6
        val (tx, ty) = latLonToTile(loc.latitude, loc.longitude, zoom)
        val colorScheme = when (state.radarPalette) {
            RadarPalettePreset.CLASSIC_NWS -> 2
            RadarPalettePreset.DEUTERANOPIA_SAFE -> 4
            RadarPalettePreset.TRITANOPIA_SAFE -> 6
            RadarPalettePreset.OKABE_ITO -> 7
            RadarPalettePreset.HIGH_CONTRAST_MONO -> 0
            RadarPalettePreset.CUSTOM -> 2
        }
        val url = "$host${frame.path}/512/$zoom/$tx/$ty/$colorScheme/1_1.png"
        radarTileBitmap = DesktopRadarTileLoader.loadTile(url)
    }

    val stations = bundle?.stations.orEmpty()
    val selectedStation = stations.firstOrNull { it.stationId == state.selectedRadarStationId }
        ?: stations.firstOrNull()

    Row(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left: Framed Interactive Doppler Radar Scope with Floating HUD Overlays
        SkyPulseCard(
            modifier = Modifier.weight(1.65f).fillMaxHeight(),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkyPulseSectionTitle(
                        title = "Interactive Doppler Radar",
                        subtitle = "Click any station pin to inspect telemetry, quality badge, and consensus weight"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RadarLayerType.entries.forEach { lt ->
                            SkyPulsePill(
                                label = lt.label,
                                selected = layerType == lt,
                                onClick = { layerType = lt }
                            )
                        }
                    }
                }

                // Palette selector + radar status
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RadarPalettePreset.entries.take(5).forEach { preset ->
                            SkyPulsePill(
                                label = preset.shortLabel,
                                selected = state.radarPalette == preset,
                                onClick = { controller.selectRadarPalette(preset) }
                            )
                        }
                    }
                    Text(
                        text = if (layerType == RadarLayerType.PRECIPITATION) "PRECIP REFLECTIVITY • ZOOM 6" else "INFRARED CLOUD TOPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.textMuted
                    )
                }

                // High-contrast dark radar viewport (stays deep slate even in Daylight Nordic so dBZ pops!)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(t.subRadius + 2.dp))
                        .background(Color(0xFF060B12))
                        .border(1.dp, t.cardBorder, RoundedCornerShape(t.subRadius + 2.dp))
                ) {
                    val centerLat = bundle?.location?.latitude ?: 47.6062
                    val centerLon = bundle?.location?.longitude ?: -122.3321
                    val spanDeg = 1.6

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(stations) {
                                detectTapGestures { tap ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val hit = stations.minByOrNull { st ->
                                        val sLat = st.latitude ?: centerLat
                                        val sLon = st.longitude ?: centerLon
                                        val px = (((sLon - (centerLon - spanDeg)) / (spanDeg * 2.0)) * w).toFloat()
                                        val py = ((((centerLat + spanDeg) - sLat) / (spanDeg * 2.0)) * h).toFloat()
                                        hypot(tap.x - px, tap.y - py)
                                    }
                                    if (hit != null) {
                                        controller.selectRadarStation(hit.stationId)
                                    }
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height

                        // Subtle coordinate grid
                        val gridStep = 48.dp.toPx()
                        var gx = gridStep
                        while (gx < w) {
                            drawLine(Color(0x1294C5FF), Offset(gx, 0f), Offset(gx, h), 1f)
                            gx += gridStep
                        }
                        var gy = gridStep
                        while (gy < h) {
                            drawLine(Color(0x1294C5FF), Offset(0f, gy), Offset(w, gy), 1f)
                            gy += gridStep
                        }

                        // Live HTTPS RainViewer tile
                        radarTileBitmap?.let { bmp ->
                            drawImage(
                                image = bmp,
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(w.toInt(), h.toInt()),
                                alpha = 0.80f
                            )
                        }

                        // Radar range rings & crosshairs
                        val center = Offset(w / 2f, h / 2f)
                        val ringColor = if (t.showAeroGrid) Color(0x45F59E0B) else Color(0x3894C5FF)
                        listOf(0.18f, 0.34f, 0.47f).forEach { frac ->
                            drawCircle(
                                color = ringColor,
                                radius = min(w, h) * frac,
                                center = center,
                                style = Stroke(
                                    width = 1.2f,
                                    pathEffect = if (t.showAeroGrid) PathEffect.dashPathEffect(floatArrayOf(6f, 4f)) else null
                                )
                            )
                        }
                        drawLine(Color(0x2494C5FF), Offset(0f, h / 2f), Offset(w, h / 2f), 1f)
                        drawLine(Color(0x2494C5FF), Offset(w / 2f, 0f), Offset(w / 2f, h), 1f)

                        // Center location beacon
                        drawCircle(Color(0x35FB7185), radius = 16f, center = center)
                        drawCircle(Color(0xFFFB7185), radius = 4.5f, center = center)

                        // Storm cells overlay
                        bundle?.trackedStormCells.orEmpty().forEach { cell ->
                            val cx = (((cell.longitude - (centerLon - spanDeg)) / (spanDeg * 2.0)) * w).toFloat()
                            val cy = ((((centerLat + spanDeg) - cell.latitude) / (spanDeg * 2.0)) * h).toFloat()
                            if (cx in 0f..w && cy in 0f..h) {
                                drawCircle(Color(0x44FB7185), radius = 26f, center = Offset(cx, cy))
                                drawCircle(Color(0xFFFB7185), radius = 6f, center = Offset(cx, cy))
                            }
                        }

                        // Color-coded Station Pins
                        stations.forEachIndexed { idx, st ->
                            val angle = (idx * 67.0) * PI / 180.0
                            val fallbackOffset = 0.18 * ((idx % 4) + 1)
                            val sLat = st.latitude ?: (centerLat + sin(angle) * fallbackOffset)
                            val sLon = st.longitude ?: (centerLon + cos(angle) * fallbackOffset)
                            val px = (((sLon - (centerLon - spanDeg)) / (spanDeg * 2.0)) * w).toFloat().coerceIn(24f, w - 24f)
                            val py = ((((centerLat + spanDeg) - sLat) / (spanDeg * 2.0)) * h).toFloat().coerceIn(24f, h - 24f)
                            val pinColor = when (st.sourceType) {
                                StationSourceType.PERSONAL_STATION -> PinPersonalStation
                                StationSourceType.COMMUNITY_PWS -> PinCommunityPws
                                StationSourceType.GROUND_METAR, StationSourceType.NUMERICAL_MODEL -> PinMetarModel
                            }
                            val isSelected = st.stationId == selectedStation?.stationId
                            if (isSelected) {
                                drawCircle(Color(0x44FBBF24), radius = 18f, center = Offset(px, py))
                                drawCircle(Color(0xFFFBBF24), radius = 12f, center = Offset(px, py), style = Stroke(width = 2.4f))
                            }
                            drawCircle(pinColor, radius = if (isSelected) 7.5f else 5.5f, center = Offset(px, py))
                        }
                    }

                    // Floating HUD Top-Left: Pin Legend
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xCC0A111E),
                        border = BorderStroke(1.dp, Color(0x3394C5FF)),
                        modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PinLegend("Personal", PinPersonalStation)
                            PinLegend("Community PWS", PinCommunityPws)
                            PinLegend("METAR / Model", PinMetarModel)
                        }
                    }

                    // Floating HUD Top-Right: dBZ Reflectivity Gradient Legend
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xCC0A111E),
                        border = BorderStroke(1.dp, Color(0x3394C5FF)),
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("dBZ", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                            Box(
                                modifier = Modifier
                                    .width(84.dp)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color(0xFF0EA5E9),
                                                Color(0xFF22C55E),
                                                Color(0xFFEAB308),
                                                Color(0xFFEF4444)
                                            )
                                        )
                                    )
                            )
                            Text("55+", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                        }
                    }

                    // Floating HUD Bottom: Translucent Scrubber Playback Bar
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xD90A111E),
                        border = BorderStroke(1.dp, Color(0x3394C5FF)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = t.accent,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = frames.size > 1) { isPlaying = !isPlaying }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = t.onAccentButton,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Slider(
                                value = frameIndex.toFloat(),
                                onValueChange = { frameIndex = it.roundToInt().coerceIn(0, (frames.size - 1).coerceAtLeast(0)) },
                                valueRange = 0f..(frames.size - 1).coerceAtLeast(1).toFloat(),
                                modifier = Modifier.weight(1f),
                                enabled = frames.size > 1
                            )
                            Text(
                                if (currentFrame == null) "No frames"
                                else if (currentFrame.isNowcast) "Nowcast +${frameIndex + 1}"
                                else "Frame ${frameIndex + 1}/${frames.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFE2E8F0)
                            )
                        }
                    }
                }
            }
        }

        // Right: Station Inspector Dock
        SkyPulseCard(
            modifier = Modifier.weight(0.95f).fillMaxHeight(),
            contentPadding = PaddingValues(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkyPulseSectionTitle(title = "Station Inspector")
                    selectedStation?.let { st ->
                        val q = state.stationQualityMap[st.stationId]
                        SkyPulseBadge(
                            text = q?.qualityLevel?.label ?: "Live",
                            textColor = t.good,
                            backgroundColor = t.goodSoft,
                            borderColor = t.goodBorder
                        )
                    }
                }

                if (selectedStation == null) {
                    Text("No stations loaded for this area yet.", style = MaterialTheme.typography.bodyMedium, color = t.textMuted)
                } else {
                    val quality = state.stationQualityMap[selectedStation.stationId]
                    val consensusTemp = bundle?.consensus?.temperatureC ?: selectedStation.temperatureC
                    val deltaC = selectedStation.temperatureC - consensusTemp

                    SkyPulseSubCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                        Text(
                            selectedStation.stationName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = if (t.preferMonoNumbers) TelemetryMonoFamily else BodyFontFamily
                            ),
                            color = t.textPrimary
                        )
                        Text(
                            "${selectedStation.stationId} • ${selectedStation.sourceType.name.replace('_', ' ')}",
                            style = MaterialTheme.typography.labelSmall,
                            color = t.textMuted
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                WeatherFormatters.formatTempWithUnit(selectedStation.temperatureC, state.useFahrenheit),
                                style = MaterialTheme.typography.displaySmall.copy(fontFamily = TelemetryMonoFamily),
                                color = t.accentText
                            )
                            SkyPulseBadge(
                                text = "Delta ${String.format(Locale.US, "%+.1f°C", deltaC)}",
                                textColor = if (deltaC < 0) t.info else t.warn,
                                backgroundColor = if (deltaC < 0) t.infoSoft else t.warnSoft
                            )
                        }
                        quality?.reason?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = t.divider)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            InspectorStat("Humidity", selectedStation.humidityPercent?.let { "$it%" } ?: "--")
                            InspectorStat("Wind", selectedStation.windSpeedKmh?.let { WeatherFormatters.formatWind(it, state.useMph) } ?: "--")
                            InspectorStat("Distance", selectedStation.distanceKm?.let { String.format(Locale.US, "%.1f km", it) } ?: "--")
                        }
                    }

                    // Live Consensus Weight Calibration Slider
                    val currentWeight = state.weights.weightFor(selectedStation).toFloat()
                    SkyPulseSubCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Source Consensus Weight", style = MaterialTheme.typography.labelLarge, color = t.textSecondary)
                            Text(
                                String.format(Locale.US, "%.2fx", currentWeight),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = TelemetryMonoFamily),
                                color = t.accentText
                            )
                        }
                        Slider(
                            value = currentWeight,
                            onValueChange = { newW ->
                                val w = newW.toDouble()
                                val updated = when {
                                    selectedStation.sourceType == StationSourceType.PERSONAL_STATION -> state.weights.copy(personalStationWeight = w)
                                    selectedStation.sourceType == StationSourceType.GROUND_METAR -> state.weights.copy(metarWeight = w)
                                    selectedStation.sourceType == StationSourceType.COMMUNITY_PWS -> state.weights.copy(communityWeight = w)
                                    selectedStation.stationId.contains("ECMWF", true) -> state.weights.copy(ecmwfWeight = w)
                                    selectedStation.stationId.contains("GFS", true) -> state.weights.copy(gfsWeight = w)
                                    else -> state.weights.copy(iconWeight = w)
                                }
                                controller.updateWeights(updated)
                            },
                            valueRange = 0f..3f
                        )
                    }
                }

                HorizontalDivider(color = t.divider)
                Text(
                    "All Nearby Stations (${stations.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = t.textMuted
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    stations.forEach { st ->
                        val isSel = st.stationId == selectedStation?.stationId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(t.subRadius))
                                .background(if (isSel) t.accentSoft else Color.Transparent)
                                .border(1.dp, if (isSel) t.accentBorder else Color.Transparent, RoundedCornerShape(t.subRadius))
                                .clickable { controller.selectRadarStation(st.stationId) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                st.stationName,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = if (t.preferMonoNumbers) TelemetryMonoFamily else BodyFontFamily,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isSel) t.accentText else t.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                WeatherFormatters.formatTempWithUnit(st.temperatureC, state.useFahrenheit),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isSel) t.accentText else t.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorStat(label: String, value: String) {
    val t = LocalSkyPulseTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = t.textMuted)
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontFamily = TelemetryMonoFamily), color = t.textPrimary)
    }
}

@Composable
private fun PinLegend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFE2E8F0))
    }
}

private fun latLonToTile(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
    val n = 1 shl zoom
    val x = ((lon + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
    val latRad = Math.toRadians(lat.coerceIn(-85.0, 85.0))
    val y = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
    return x to y
}
