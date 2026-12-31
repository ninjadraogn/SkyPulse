package com.example.ui.forecast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.weather.PersonalStationConfig
import com.example.data.weather.PersonalStationObservation
import com.example.data.weather.PersonalStationProvider
import com.example.data.weather.PwsSyncState
import com.example.data.weather.WeatherFormatters
import com.example.ui.components.FeatureHelpIconButton
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill
import java.util.Locale
import kotlin.math.roundToInt

private val PwsEmeraldAccent = Color(0xFF34D399)
private val PwsEmeraldBg = Color(0xFF0E2920)
private val PwsAmberAccent = Color(0xFFFBBF24)

private data class ExtraSensorTileData(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val detail: String,
    val accent: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyWeatherStationCard(
    config: PersonalStationConfig,
    pwsState: PwsSyncState,
    useFahrenheit: Boolean,
    useMph: Boolean,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit
) {
    val useImperial = useMph || useFahrenheit

    when {
        !config.enabled && pwsState is PwsSyncState.Disconnected -> {
            // Compact discovery card when no personal weather station is connected yet
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSettings)
                    .testTag("pws_connect_banner_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(PwsEmeraldBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SettingsInputAntenna,
                            contentDescription = null,
                            tint = PwsEmeraldAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Add Your Local Weather Station",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tempest, Ambient, Ecowitt, AcuRite, VEVOR & Logia • Indoor, solar, rain & lightning",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FeatureHelpIconButton(
                        title = "Personal Weather Station (PWS)",
                        summary = "Connect your own home weather station (Tempest, Ambient Weather, Ecowitt, AcuRite, Weather Underground, etc.) for backyard-level telemetry.",
                        details = listOf(
                            "Extra Sensors" to "Displays indoor temp/humidity, solar radiation, rain rate, lightning strike count, and battery status.",
                            "Consensus Blending" to "Optionally blend your home station into SkyPulse's local temperature and wind consensus."
                        ),
                        testTag = "help_pws_banner_button"
                    )
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = PwsEmeraldBg,
                        border = BorderStroke(1.dp, PwsEmeraldAccent.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "Connect",
                            style = MaterialTheme.typography.labelMedium,
                            color = PwsEmeraldAccent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        pwsState is PwsSyncState.Connected -> {
            val obs = pwsState.observation
            val extraTiles = remember(obs, useFahrenheit, useMph) {
                buildExtraSensorTiles(obs, useFahrenheit, useImperial)
            }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, PwsEmeraldAccent.copy(alpha = 0.38f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pws_live_telemetry_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(PwsEmeraldAccent)
                                )
                                Text(
                                    text = "MY WEATHER STATION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PwsEmeraldAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                if (config.useInConsensus) {
                                    Surface(
                                        shape = RoundedCornerShape(100.dp),
                                        color = PwsEmeraldBg
                                    ) {
                                        Text(
                                            text = "IN CONSENSUS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PwsEmeraldAccent,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = obs.stationName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${obs.provider.displayName} • ${WeatherFormatters.formatUpdatedClock(obs.observedAtMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("pws_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh personal weather station",
                                tint = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("pws_configure_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = "Configure personal weather station",
                                tint = PixelWarmPeach
                            )
                        }
                    }

                    // Primary backyard outdoor readout
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = WeatherFormatters.formatTempWithUnit(obs.temperatureC, useFahrenheit),
                                style = MaterialTheme.typography.displaySmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            val subLine = buildList {
                                obs.feelsLikeC?.let {
                                    add("Feels ${WeatherFormatters.formatTemp(it, useFahrenheit)}")
                                }
                                obs.dewPointC?.let {
                                    add("Dew ${WeatherFormatters.formatTemp(it, useFahrenheit)}")
                                }
                            }.joinToString(" • ")
                            if (subLine.isNotBlank()) {
                                Text(
                                    text = subLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PixelWarmSand
                                )
                            }
                        }

                        // Compact outdoor telemetry chips
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            obs.humidityPercent?.let { hum ->
                                Text(
                                    text = "Humidity $hum%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            obs.windSpeedKmh?.let { ws ->
                                val dir = obs.windDirectionDeg?.let { " ${WeatherFormatters.windCardinal(it)}" }.orEmpty()
                                val gust = obs.windGustKmh?.takeIf { it > ws + 1.5 }?.let {
                                    " (G ${WeatherFormatters.formatWind(it, useMph)})"
                                }.orEmpty()
                                Text(
                                    text = "Wind ${WeatherFormatters.formatWind(ws, useMph)}$dir$gust",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                            }
                            obs.pressureHpa?.let { hpa ->
                                val (pVal, pUnit) = WeatherFormatters.formatPressure(hpa, useImperial)
                                Text(
                                    text = "Barometer $pVal $pUnit",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }

                    // Extra hardware-only sensors grid
                    if (extraTiles.isNotEmpty()) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        Text(
                            text = "EXTRA STATION SENSORS",
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelWarmSand,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            maxItemsInEachRow = 2
                        ) {
                            extraTiles.forEach { tile ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = PixelCardElevated,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = tile.icon,
                                                contentDescription = null,
                                                tint = tile.accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = tile.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.72f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = tile.value,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (tile.detail.isNotBlank()) {
                                            Text(
                                                text = tile.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.65f),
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
            }
        }

        pwsState is PwsSyncState.Syncing -> {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, PwsEmeraldAccent.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pws_syncing_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.4.dp,
                        color = PwsEmeraldAccent
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = config.resolvedName,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Syncing live telemetry from ${config.provider.shortLabel}...",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
            }
        }

        pwsState is PwsSyncState.Error -> {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, PixelCoralAlert.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pws_error_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = PixelCoralAlert,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${config.resolvedName} Offline",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = pwsState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRefresh,
                            shape = RoundedCornerShape(100.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pws_error_retry_button")
                        ) {
                            Text("Retry")
                        }
                        Button(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(100.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PixelWarmPeach,
                                contentColor = Color(0xFF28180C)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pws_error_configure_button")
                        ) {
                            Text("Configure")
                        }
                    }
                }
            }
        }
    }
}

private fun buildExtraSensorTiles(
    obs: PersonalStationObservation,
    useFahrenheit: Boolean,
    useImperial: Boolean
): List<ExtraSensorTileData> = buildList {
    if (obs.indoorTempC != null || obs.indoorHumidityPercent != null) {
        val tempStr = obs.indoorTempC?.let { WeatherFormatters.formatTempWithUnit(it, useFahrenheit) } ?: "--"
        val humStr = obs.indoorHumidityPercent?.let { "Indoor RH $it%" } ?: "Console sensor"
        add(
            ExtraSensorTileData(
                icon = Icons.Filled.Home,
                label = "Indoor Climate",
                value = tempStr,
                detail = humStr,
                accent = PixelWarmPeach
            )
        )
    }

    if (obs.rainRateMmPerHour != null || obs.dailyRainMm != null) {
        val rate = obs.rainRateMmPerHour?.let {
            val (v, u) = WeatherFormatters.formatPrecipitationAmount(it, useImperial)
            "$v $u/hr"
        } ?: "0/hr"
        val daily = obs.dailyRainMm?.let {
            val (v, u) = WeatherFormatters.formatPrecipitationAmount(it, useImperial)
            "Today: $v $u"
        } ?: "Live gauge"
        add(
            ExtraSensorTileData(
                icon = Icons.Filled.WaterDrop,
                label = "Backyard Rain",
                value = rate,
                detail = daily,
                accent = Color(0xFF60A5FA)
            )
        )
    }

    if (obs.solarRadiationWm2 != null || obs.uvIndex != null) {
        val mainVal = when {
            obs.solarRadiationWm2 != null -> "${obs.solarRadiationWm2.roundToInt()} W/m²"
            obs.uvIndex != null -> String.format(Locale.US, "UV %.1f", obs.uvIndex)
            else -> "--"
        }
        val sub = buildList {
            if (obs.solarRadiationWm2 != null && obs.uvIndex != null) {
                add(String.format(Locale.US, "UV %.1f", obs.uvIndex))
            }
            obs.illuminanceLux?.let { add("${String.format(Locale.US, "%,d", it)} lux") }
        }.joinToString(" • ").ifBlank { "Local irradiance" }
        add(
            ExtraSensorTileData(
                icon = Icons.Filled.WbSunny,
                label = "Solar & UV",
                value = mainVal,
                detail = sub,
                accent = PwsAmberAccent
            )
        )
    }

    if (obs.lightningStrikeCount != null || obs.lightningLastDistanceKm != null) {
        val strikes = obs.lightningStrikeCount ?: 0
        val distStr = obs.lightningLastDistanceKm?.takeIf { it > 0.0 }?.let { km ->
            if (useImperial) {
                String.format(Locale.US, "Last: %.1f mi", km * 0.621371)
            } else {
                String.format(Locale.US, "Last: %.1f km", km)
            }
        } ?: "Local detector"
        add(
            ExtraSensorTileData(
                icon = Icons.Filled.Bolt,
                label = "Lightning",
                value = "$strikes strikes",
                detail = distStr,
                accent = PixelCoralAlert
            )
        )
    }

    obs.pm25UgM3?.let { pm ->
        val rating = when {
            pm <= 12.0 -> "Good air"
            pm <= 35.4 -> "Moderate"
            pm <= 55.4 -> "Sensitive"
            else -> "Elevated"
        }
        add(
            ExtraSensorTileData(
                icon = Icons.Filled.Air,
                label = "Local PM2.5",
                value = String.format(Locale.US, "%.1f µg/m³", pm),
                detail = rating,
                accent = PwsEmeraldAccent
            )
        )
    }

    if (obs.soilMoisturePercent != null || obs.soilTempC != null) {
        val valueStr = obs.soilMoisturePercent?.let { "$it%" }
            ?: obs.soilTempC?.let { WeatherFormatters.formatTempWithUnit(it, useFahrenheit) }
            ?: "--"
        val detailStr = if (obs.soilMoisturePercent != null && obs.soilTempC != null) {
            "Soil ${WeatherFormatters.formatTempWithUnit(obs.soilTempC, useFahrenheit)}"
        } else {
            "Garden probe"
        }
        add(
            ExtraSensorTileData(
                icon = Icons.Filled.Eco,
                label = "Soil Sensor",
                value = valueStr,
                detail = detailStr,
                accent = PwsEmeraldAccent
            )
        )
    }

    obs.batteryStatus?.let { batt ->
        add(
            ExtraSensorTileData(
                icon = Icons.Filled.BatteryStd,
                label = "Station Power",
                value = batt,
                detail = "Hardware array",
                accent = Color(0xFFA7F3D0)
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalWeatherStationSheet(
    config: PersonalStationConfig,
    hasSavedCredentials: Boolean,
    pwsState: PwsSyncState,
    onSaveAndTest: (PersonalStationConfig, String, String) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedProvider by remember(config) { mutableStateOf(config.provider) }
    var nickname by remember(config) { mutableStateOf(config.nickname) }
    var stationId by remember(config) { mutableStateOf(config.stationId) }
    var macAddress by remember(config) { mutableStateOf(config.macAddress) }
    var customUrl by remember(config) { mutableStateOf(config.customEndpointUrl) }
    var useInConsensus by remember(config) { mutableStateOf(config.useInConsensus) }

    var apiKeyInput by remember { mutableStateOf("") }
    var appKeyInput by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var showAppKey by remember { mutableStateOf(false) }

    val isTesting = pwsState is PwsSyncState.Syncing

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF14181F),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Sensors,
                    contentDescription = null,
                    tint = PwsEmeraldAccent,
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text(
                        text = "Personal Weather Station",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "Connect your own backyard hardware for hyper-local extra sensors",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            // Provider picker horizontal chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Station Platform / Hardware",
                    style = MaterialTheme.typography.labelLarge,
                    color = PixelWarmSand
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PersonalStationProvider.entries.forEach { provider ->
                        val isSelected = provider == selectedProvider
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = if (isSelected) PwsEmeraldAccent else PixelCardBlack,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) PwsEmeraldAccent else Color.White.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { selectedProvider = provider }
                                .testTag("pws_provider_${provider.name}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = provider.shortLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) Color(0xFF062117) else Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Compatible hardware & setup tip card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = selectedProvider.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = PixelWarmPeach,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Compatible: ${selectedProvider.compatibleHardware}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.90f),
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = selectedProvider.setupHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
            }

            // Nickname input
            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it.take(48) },
                label = { Text("Station Nickname (Optional)") },
                placeholder = { Text("e.g. Backyard Roof Sensor") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pws_nickname_input")
            )

            // Provider-specific identifier input
            if (selectedProvider.needsStationId) {
                OutlinedTextField(
                    value = stationId,
                    onValueChange = { stationId = it.take(40) },
                    label = {
                        Text(
                            if (selectedProvider == PersonalStationProvider.TEMPEST) "Tempest Station ID (Numeric)"
                            else "PWS Station ID"
                        )
                    },
                    placeholder = {
                        Text(
                            if (selectedProvider == PersonalStationProvider.TEMPEST) "e.g. 12345"
                            else "e.g. KCASANFR123"
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (selectedProvider == PersonalStationProvider.TEMPEST) {
                            KeyboardType.Number
                        } else {
                            KeyboardType.Ascii
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pws_station_id_input")
                )
            }

            if (selectedProvider.needsMacAddress) {
                val isOptionalMac = selectedProvider == PersonalStationProvider.AMBIENT_WEATHER
                OutlinedTextField(
                    value = macAddress,
                    onValueChange = { macAddress = it.take(24) },
                    label = {
                        Text(if (isOptionalMac) "Device MAC Address (Optional)" else "Gateway MAC Address")
                    },
                    placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pws_mac_input")
                )
            }

            if (selectedProvider.needsCustomUrl) {
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it.take(250) },
                    label = { Text("HTTPS JSON Endpoint URL") },
                    placeholder = { Text("https://weather.example.com/current.json") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pws_custom_url_input")
                )
            }

            // Encrypted Credentials Section
            if (hasSavedCredentials && config.provider == selectedProvider) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PwsEmeraldBg,
                    border = BorderStroke(1.dp, PwsEmeraldAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = PwsEmeraldAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Station keys encrypted on this device. Leave key fields blank to keep existing keys.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PwsEmeraldAccent
                        )
                    }
                }
            }

            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it.take(256) },
                label = { Text(selectedProvider.apiKeyLabel) },
                placeholder = {
                    Text(
                        if (hasSavedCredentials && config.provider == selectedProvider) {
                            "Saved securely (enter new key to replace)"
                        } else if (selectedProvider.apiKeyOptional) {
                            "Optional"
                        } else {
                            "Paste your key or token"
                        }
                    )
                },
                singleLine = true,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showApiKey = !showApiKey }) {
                        Icon(
                            imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (showApiKey) "Hide key" else "Show key"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pws_api_key_input")
            )

            if (selectedProvider.needsApplicationKey) {
                OutlinedTextField(
                    value = appKeyInput,
                    onValueChange = { appKeyInput = it.take(256) },
                    label = { Text("Application Key") },
                    placeholder = {
                        Text(
                            if (hasSavedCredentials && config.provider == selectedProvider) {
                                "Saved securely (enter new key to replace)"
                            } else {
                                "Paste your application key"
                            }
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showAppKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showAppKey = !showAppKey }) {
                            Icon(
                                imageVector = if (showAppKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showAppKey) "Hide application key" else "Show application key"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pws_app_key_input")
                )
            }

            // Consensus toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Blend into Forecast Consensus",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Text(
                        text = "Weight your backyard sensor (2.5x) alongside METAR & forecast models",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = useInConsensus,
                    onCheckedChange = { useInConsensus = it },
                    modifier = Modifier.testTag("pws_consensus_switch")
                )
            }

            // Live status feedback inside sheet
            when (pwsState) {
                is PwsSyncState.Connected -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = PwsEmeraldBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = PwsEmeraldAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Connected to ${pwsState.observation.stationName} (${pwsState.observation.extraSensorCount} extra sensors active)",
                                style = MaterialTheme.typography.bodySmall,
                                color = PwsEmeraldAccent
                            )
                        }
                    }
                }

                is PwsSyncState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF34161A),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = PixelCoralAlert,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = pwsState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = PixelCoralAlert
                            )
                        }
                    }
                }

                else -> Unit
            }

            // Primary Test & Save button
            Button(
                onClick = {
                    val updated = PersonalStationConfig(
                        enabled = true,
                        provider = selectedProvider,
                        nickname = nickname.trim(),
                        stationId = stationId.trim(),
                        macAddress = macAddress.trim(),
                        customEndpointUrl = customUrl.trim(),
                        useInConsensus = useInConsensus
                    )
                    onSaveAndTest(updated, apiKeyInput.trim(), appKeyInput.trim())
                },
                enabled = !isTesting,
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PwsEmeraldAccent,
                    contentColor = Color(0xFF062117)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("pws_save_and_test_button")
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.2.dp,
                        color = Color(0xFF062117)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Testing Connection...", fontWeight = FontWeight.SemiBold)
                } else {
                    Text("Test & Save Weather Station", fontWeight = FontWeight.SemiBold)
                }
            }

            if (config.enabled || hasSavedCredentials) {
                OutlinedButton(
                    onClick = {
                        onDisconnect()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pws_disconnect_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Disconnect & Wipe Saved Keys")
                }
            }

            Text(
                text = "Privacy: Your station keys are encrypted in Android Keystore, excluded from cloud backups, and never shared with third parties.",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f)
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
