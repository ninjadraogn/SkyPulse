package com.example.ui.forecast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.weather.DailyForecastItem
import com.example.data.weather.ForecastSource
import com.example.data.weather.HourlyForecastItem
import com.example.data.weather.ModelHourlyProjection
import com.example.data.weather.SevereAlert
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherBriefSynthesizer
import com.example.data.weather.WeatherFormatters
import com.example.ui.components.FeatureHelpIconButton
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelPillBorder
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

@Composable
fun PixelWeatherBriefCard(
    bundle: WeatherBundle,
    useFahrenheit: Boolean,
    useMph: Boolean,
    aiSummaryOverride: String? = null
) {
    var expanded by remember { mutableStateOf(true) }
    val briefText = remember(bundle, useFahrenheit, useMph, aiSummaryOverride) {
        aiSummaryOverride?.takeIf { it.isNotBlank() }
            ?: WeatherBriefSynthesizer.buildBrief(bundle, useFahrenheit, useMph)
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag("pixel_weather_brief_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = "Weather Brief",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }

                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse weather brief" else "Expand weather brief",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(22.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Text(
                    text = briefText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
fun PixelSevereAlertCard(
    alert: SevereAlert,
    totalCount: Int,
    isUpdated: Boolean = false,
    onAcknowledge: (() -> Unit)? = null,
    onAcknowledgeAll: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, PixelCoralAlert.copy(alpha = 0.42f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("severe_alert_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = "Active severe weather alert",
                        tint = PixelCoralAlert,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (totalCount > 1) "${alert.event} (+${totalCount - 1})" else alert.event,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PixelCoralAlert,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isUpdated) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PixelWarmPeach.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "Updated",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = PixelWarmPeach,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            val bodyPreview = alert.description.ifBlank { alert.headline }
                .replace("\n", " ")
                .replace(Regex("\\s+"), " ")
                .trim()

            Text(
                text = bodyPreview,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 20.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = alert.senderName.ifBlank { "National Weather Service" },
                    style = MaterialTheme.typography.labelMedium.copy(
                        textDecoration = TextDecoration.Underline
                    ),
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onAcknowledge != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (totalCount > 1 && onAcknowledgeAll != null) {
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = PixelCardElevated,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable(onClick = onAcknowledgeAll)
                                    .testTag("severe_alert_ack_all_button")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Ack all",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = PixelWarmTaupeFill,
                            border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable(onClick = onAcknowledge)
                                .testTag("severe_alert_ack_button")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Acknowledge",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PixelWarmPeach
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PixelHourlyForecastCard(
    hourly: List<HourlyForecastItem>,
    useFahrenheit: Boolean,
    useMph: Boolean,
    isDayNow: Boolean,
    modelProjections: List<ModelHourlyProjection> = emptyList(),
    activeSource: ForecastSource = ForecastSource.AUTO_CONSENSUS
) {
    var showChart by remember { mutableStateOf(false) }
    var showModelSpread by remember { mutableStateOf(true) }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pixel_hourly_card")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = "Hourly forecast",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showChart && modelProjections.size >= 2) {
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = if (showModelSpread) PixelWarmTaupeFill else Color.White.copy(alpha = 0.08f),
                            modifier = Modifier
                                .clickable { showModelSpread = !showModelSpread }
                                .testTag("toggle_model_spread_chip")
                        ) {
                            Text(
                                text = "Spread",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (showModelSpread) PixelWarmPeach else Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = if (showChart) PixelWarmTaupeFill else Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .clickable { showChart = !showChart }
                            .testTag("toggle_hourly_chart_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ShowChart,
                                contentDescription = "Toggle 24 hour possible futures curve",
                                tint = if (showChart) PixelWarmPeach else Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (showChart) "Strip" else if (modelProjections.size >= 2) "Futures" else "Chart",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (showChart) PixelWarmPeach else Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }

                    FeatureHelpIconButton(
                        title = "Hourly & Possible Futures",
                        summary = "Switch between the clean hourly strip and an interactive temperature/rain curve comparing global weather models.",
                        details = listOf(
                            "Futures / Chart" to "Plots hourly temperature and rain chances across the next 24 hours.",
                            "Model Spread" to "Shows the shaded range between ECMWF (European), NOAA GFS (US), and DWD ICON (German) forecasts — narrower bands mean higher forecast confidence."
                        ),
                        testTag = "help_hourly_futures_button"
                    )
                }
            }

            if (showChart && hourly.size >= 2) {
                Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                    InteractiveHourlyChartCard(
                        hourly = hourly,
                        useFahrenheit = useFahrenheit,
                        useMph = useMph,
                        modelProjections = modelProjections,
                        showModelSpread = showModelSpread,
                        activeSourceLabel = activeSource.label
                    )
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(hourly, key = { it.timeIso }) { hour ->
                        val hourDay = inferIsDayHour(hour.hourLabel, isDayNow)
                        Column(
                            modifier = Modifier
                                .width(56.dp)
                                .padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = WeatherFormatters.formatTemp(hour.temperatureC, useFahrenheit),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            ExpressiveWeatherGlyph(
                                weatherCode = hour.weatherCode,
                                isDay = hourDay,
                                size = 26.dp
                            )
                            Text(
                                text = "${hour.precipProbability}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hour.precipProbability >= 40) {
                                    PixelRainBlue
                                } else {
                                    Color.White.copy(alpha = 0.72f)
                                }
                            )
                            Text(
                                text = hour.hourLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (hour.hourLabel == "Now") FontWeight.SemiBold else FontWeight.Normal,
                                color = if (hour.hourLabel == "Now") Color.White else Color.White.copy(alpha = 0.78f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PixelTenDayForecastCard(
    daily: List<DailyForecastItem>,
    useFahrenheit: Boolean,
    onDayClick: (DailyForecastItem) -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pixel_ten_day_card")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarToday,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${daily.size}-day forecast",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
                Text(
                    text = "Tap day",
                    style = MaterialTheme.typography.labelSmall,
                    color = PixelWarmPeach.copy(alpha = 0.85f)
                )
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(daily, key = { it.dateIso }) { day ->
                    val isToday = day.dayLabel == "Today"
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = if (isToday) Color(0xFF141311) else Color.Transparent,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isToday) PixelWarmSand.copy(alpha = 0.35f) else PixelPillBorder
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .clickable { onDayClick(day) }
                            .testTag("daily_pill_${day.dateIso}")
                    ) {
                        Column(
                            modifier = Modifier
                                .width(78.dp)
                                .padding(vertical = 14.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = WeatherFormatters.formatTemp(day.tempMaxC, useFahrenheit),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                                Text(
                                    text = WeatherFormatters.formatTemp(day.tempMinC, useFahrenheit),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            ExpressiveWeatherGlyph(
                                weatherCode = day.weatherCode,
                                isDay = true,
                                size = 26.dp
                            )

                            Text(
                                text = if (isToday && day.isTimeAwareRemaining) "${day.precipProbability}% rem" else "${day.precipProbability}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (day.precipProbability >= 40) PixelRainBlue else Color.White.copy(alpha = 0.76f),
                                maxLines = 1
                            )

                            if (!day.secondaryPrecipBadge.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = PixelRainBlue.copy(alpha = 0.16f),
                                    border = BorderStroke(0.8.dp, PixelRainBlue.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = day.secondaryPrecipBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                        color = PixelRainBlue,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(2.dp))
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = day.dayLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium,
                                    color = Color.White,
                                    maxLines = 1
                                )
                                Text(
                                    text = WeatherFormatters.formatShortDate(day.dateIso),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.62f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PixelPrecipitationQuickTile(
    bundle: WeatherBundle,
    useImperial: Boolean,
    onOpenPrecipitationDetail: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val todayMm = bundle.daily.firstOrNull()?.precipitationSumMm ?: bundle.consensus.precipitationMm
    val (rawAmount, unitLabel) = WeatherFormatters.formatPrecipitationAmount(todayMm, useImperial)
    val amountLabel = if (useImperial && todayMm > 0.0 && (todayMm / 25.4) < 0.05) {
        "<0.05"
    } else {
        rawAmount
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable(onClick = onOpenPrecipitationDetail)
            .testTag("pixel_precipitation_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Grain,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Precipitation",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontSize = 36.sp, fontWeight = FontWeight.SemiBold)) {
                            append(amountLabel)
                        }
                        withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Normal)) {
                            append(" $unitLabel")
                        }
                    },
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = if (bundle.daily.firstOrNull()?.isTimeAwareRemaining == true) {
                        "Remaining today"
                    } else {
                        "Total rain for the day"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
fun PixelConsensusQuickTile(
    bundle: WeatherBundle,
    onInspectStations: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = bundle.consensus
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable(onClick = onInspectStations)
            .testTag("pixel_stations_summary_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Sensors,
                    contentDescription = null,
                    tint = PixelWarmPeach,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Consensus",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${c.agreementScorePercent}%",
                    fontSize = 36.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = "${c.activeStationCount} stations • Tap to tune",
                    style = MaterialTheme.typography.bodySmall,
                    color = PixelWarmPeach,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
fun PixelPrecipAndStationsRow(
    bundle: WeatherBundle,
    useImperial: Boolean,
    onOpenPrecipitationDetail: () -> Unit = {},
    onInspectStations: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PixelPrecipitationQuickTile(
            bundle = bundle,
            useImperial = useImperial,
            onOpenPrecipitationDetail = onOpenPrecipitationDetail,
            modifier = Modifier.weight(1f)
        )
        PixelConsensusQuickTile(
            bundle = bundle,
            onInspectStations = onInspectStations,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun PixelWeatherMapPreviewCard(
    bundle: WeatherBundle,
    onOpenRadar: () -> Unit
) {
    val context = LocalContext.current
    val zoom = 7
    val (centerX, centerY) = remember(bundle.location.latitude, bundle.location.longitude) {
        latLonToTileCoords(bundle.location.latitude, bundle.location.longitude, zoom)
    }
    val radarHost = bundle.radar?.host
    val latestRadarPath = bundle.radar?.precipitationTimeline?.lastOrNull()?.path

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenRadar)
            .testTag("pixel_weather_map_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = "Weather map",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
                Text(
                    text = "Live radar",
                    style = MaterialTheme.typography.labelLarge,
                    color = PixelWarmPeach
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF152430)),
                contentAlignment = Alignment.Center
            ) {
                // 3-tile wide live Esri ArcGIS Dark basemap + Radar overlay strip
                Row(modifier = Modifier.fillMaxSize()) {
                    (-1..1).forEach { dx ->
                        val tx = centerX + dx
                        val baseUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/$zoom/$centerY/$tx"
                        val labelsUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/$zoom/$centerY/$tx"
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(baseUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(labelsUrl)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (!radarHost.isNullOrBlank() && !latestRadarPath.isNullOrBlank()) {
                                val radarUrl = "$radarHost$latestRadarPath/256/$zoom/$tx/$centerY/2/1_1.png"
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(radarUrl)
                                        .crossfade(false)
                                        .build(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alpha = 0.65f,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                // Subtle atmospheric teal tint to match Google Weather's map aesthetic
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF1A4352).copy(alpha = 0.22f))
                )

                // Center Coral Location Pin
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.35f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = "Current weather map location",
                        tint = PixelCoralAlert,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(34.dp)
                    )
                }
            }
        }
    }
}

private fun latLonToTileCoords(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
    val n = 1 shl zoom
    val x = floor(((lon + 180.0) / 360.0) * n).toInt().coerceIn(0, n - 1)
    val latRad = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
    val y = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
    return x to y
}

private fun inferIsDayHour(hourLabel: String, defaultIsDay: Boolean): Boolean {
    if (hourLabel.equals("Now", ignoreCase = true)) return defaultIsDay
    val upper = hourLabel.uppercase()
    val num = upper.filter { it.isDigit() }.toIntOrNull() ?: return defaultIsDay
    val hour24 = when {
        upper.contains("AM") -> if (num == 12) 0 else num
        upper.contains("PM") -> if (num == 12) 12 else num + 12
        else -> num
    }
    return hour24 in 6..18
}
