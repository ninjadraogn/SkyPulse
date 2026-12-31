package com.example.desktop.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
                .header("User-Agent", "SkyPulseWeatherDesktop/1.0")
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

    // Animate radar playback
    LaunchedEffect(isPlaying, frames.size) {
        if (isPlaying && frames.size > 1) {
            while (true) {
                delay(700L)
                frameIndex = (frameIndex + 1) % frames.size
            }
        }
    }

    // Load HTTPS RainViewer tile for current frame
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
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Left: Interactive Radar Map & Playback Controls
        Column(
            modifier = Modifier.weight(1.6f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Interactive Doppler Radar", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Click any station pin to inspect telemetry, quality badge, and consensus weight",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RadarLayerType.entries.forEach { lt ->
                        FilterChip(
                            selected = layerType == lt,
                            onClick = { layerType = lt },
                            label = { Text(lt.label) }
                        )
                    }
                }
            }

            // Palette selector row
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RadarPalettePreset.entries.take(5).forEach { preset ->
                    FilterChip(
                        selected = state.radarPalette == preset,
                        onClick = { controller.selectRadarPalette(preset) },
                        label = { Text(preset.shortLabel) }
                    )
                }
            }

            // Radar Canvas with Station Pins + Storm Cell Overlays
            Surface(
                shape = MaterialTheme.shapes.large,
                color = PixelCardBlack,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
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

                        // Radar range rings & grid
                        val center = Offset(w / 2f, h / 2f)
                        listOf(0.18f, 0.34f, 0.48f).forEach { frac ->
                            drawCircle(
                                color = OutlineNavy.copy(alpha = 0.45f),
                                radius = min(w, h) * frac,
                                center = center,
                                style = Stroke(width = 1.2f)
                            )
                        }
                        drawLine(OutlineNavy.copy(alpha = 0.3f), Offset(0f, h / 2f), Offset(w, h / 2f), 1f)
                        drawLine(OutlineNavy.copy(alpha = 0.3f), Offset(w / 2f, 0f), Offset(w / 2f, h), 1f)

                        // Live HTTPS RainViewer tile
                        radarTileBitmap?.let { bmp ->
                            drawImage(
                                image = bmp,
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(w.toInt(), h.toInt()),
                                alpha = 0.78f
                            )
                        }

                        // Storm cells overlay
                        bundle?.trackedStormCells.orEmpty().forEach { cell ->
                            val cx = (((cell.longitude - (centerLon - spanDeg)) / (spanDeg * 2.0)) * w).toFloat()
                            val cy = ((((centerLat + spanDeg) - cell.latitude) / (spanDeg * 2.0)) * h).toFloat()
                            if (cx in 0f..w && cy in 0f..h) {
                                drawCircle(AlertCrimson.copy(alpha = 0.30f), radius = 26f, center = Offset(cx, cy))
                                drawCircle(AlertCrimson, radius = 6f, center = Offset(cx, cy))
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
                                drawCircle(Color.White.copy(alpha = 0.9f), radius = 14f, center = Offset(px, py), style = Stroke(width = 3f))
                            }
                            drawCircle(pinColor, radius = if (isSelected) 10f else 7.5f, center = Offset(px, py))
                        }
                    }

                    // Legend overlay
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DeepObsidian.copy(alpha = 0.85f),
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
                }
            }

            // Playback controls
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { isPlaying = !isPlaying },
                        enabled = frames.size > 1
                    ) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause")
                    }
                    Slider(
                        value = frameIndex.toFloat(),
                        onValueChange = { frameIndex = it.roundToInt().coerceIn(0, (frames.size - 1).coerceAtLeast(0)) },
                        valueRange = 0f..(frames.size - 1).coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f),
                        enabled = frames.size > 1
                    )
                    Text(
                        if (currentFrame == null) "No radar frames"
                        else if (currentFrame.isNowcast) "Nowcast +${(frameIndex + 1)}"
                        else "Frame ${frameIndex + 1}/${frames.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = PixelWarmSand
                    )
                }
            }
        }

        // Right: Station Inspector Side Panel
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.weight(0.95f).fillMaxHeight()
        ) {
            Column(
                modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Station Inspector", style = MaterialTheme.typography.titleLarge)

                if (selectedStation == null) {
                    Text("No stations loaded for this area yet.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    val quality = state.stationQualityMap[selectedStation.stationId]
                    val consensusTemp = bundle?.consensus?.temperatureC ?: selectedStation.temperatureC
                    val deltaC = selectedStation.temperatureC - consensusTemp

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(selectedStation.stationName, style = MaterialTheme.typography.titleMedium, color = PixelWarmPeach)
                            Text(
                                "${selectedStation.stationId} • ${selectedStation.sourceType.name.replace('_', ' ')}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                WeatherFormatters.formatTempWithUnit(selectedStation.temperatureC, state.useFahrenheit),
                                style = MaterialTheme.typography.headlineLarge
                            )
                            Text(
                                "Delta vs Consensus: ${String.format(Locale.US, "%+.1f°C", deltaC)} • Quality: ${quality?.qualityLevel?.label ?: "Good"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TelemetryMint
                            )
                            quality?.reason?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            selectedStation.humidityPercent?.let { Text("Humidity: $it%", style = MaterialTheme.typography.bodySmall) }
                            selectedStation.windSpeedKmh?.let { Text("Wind: ${WeatherFormatters.formatWind(it, state.useMph)}", style = MaterialTheme.typography.bodySmall) }
                            selectedStation.pressureHpa?.let { Text("Pressure: ${it.roundToInt()} hPa", style = MaterialTheme.typography.bodySmall) }
                            selectedStation.distanceKm?.let { Text("Distance: ${String.format(Locale.US, "%.1f km", it)}", style = MaterialTheme.typography.bodySmall) }
                        }
                    }

                    // Live source weight slider
                    val currentWeight = state.weights.weightFor(selectedStation).toFloat()
                    Text("Source Consensus Weight: ${String.format(Locale.US, "%.2fx", currentWeight)}", style = MaterialTheme.typography.titleSmall)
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("All Nearby Stations (${stations.size})", style = MaterialTheme.typography.titleSmall)
                stations.forEach { st ->
                    val isSel = st.stationId == selectedStation?.stationId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { controller.selectRadarStation(st.stationId) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(st.stationName, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        Text(WeatherFormatters.formatTempWithUnit(st.temperatureC, state.useFahrenheit), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun PinLegend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = IceWhite)
    }
}

private fun latLonToTile(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
    val n = 1 shl zoom
    val x = ((lon + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
    val latRad = Math.toRadians(lat.coerceIn(-85.0, 85.0))
    val y = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
    return x to y
}
