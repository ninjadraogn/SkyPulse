package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.ai.AiFeatureConfig
import com.example.data.alerts.BackgroundHealthLevel
import com.example.data.alerts.BackgroundUsageConfig
import com.example.data.alerts.OsBackgroundHealthSnapshot
import com.example.data.alerts.RadarStormAlertAudioConfig
import com.example.data.firebase.SavedLocationDoc
import com.example.data.firebase.UserPreferencesDoc
import com.example.data.weather.AlertSeverity
import com.example.data.weather.GeoLocation
import com.example.data.weather.PersonalStationConfig
import com.example.data.weather.PwsSyncState
import com.example.data.weather.RadarColorPaletteConfig
import com.example.data.weather.SavedLocationPreview
import com.example.data.weather.SummaryTone
import com.example.data.weather.WeatherFormatters
import com.example.ui.FirestoreListState
import com.example.ui.forecast.ExpressiveWeatherGlyph
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationManagerSheet(
    activeLocation: GeoLocation,
    isActiveLocationSaved: Boolean,
    useFahrenheit: Boolean,
    orderedSavedLocations: List<SavedLocationDoc>,
    homeLocationId: String?,
    savedLocationPreviews: Map<String, SavedLocationPreview>,
    searchQuery: String,
    searchResults: List<GeoLocation>,
    isSearching: Boolean,
    isLocatingGps: Boolean,
    savedLocationsState: FirestoreListState<List<SavedLocationDoc>>,
    onSearchQueryChange: (String) -> Unit,
    onRequestGpsLocation: () -> Unit,
    onToggleSaveActiveLocation: () -> Unit,
    onSelectLocation: (GeoLocation) -> Unit,
    onSaveLocation: (GeoLocation) -> Unit,
    onSetHomeLocation: (SavedLocationDoc) -> Unit,
    onMoveSavedLocation: (String, Boolean) -> Unit,
    onDeleteSaved: (String, String?) -> Unit,
    onOpenLocationRadar: (GeoLocation) -> Unit = {},
    onOpenCityComparison: () -> Unit = {},
    onRefreshPreviews: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var alertsOnlyFilter by remember { mutableStateOf(false) }
    val alertedCityCount = orderedSavedLocations.count { doc ->
        (savedLocationPreviews[doc.id]?.activeAlertCount ?: 0) > 0
    }
    val totalActiveAlertsAcrossCities = orderedSavedLocations.sumOf { doc ->
        savedLocationPreviews[doc.id]?.activeAlertCount ?: 0
    }
    val displayedSavedLocations = remember(orderedSavedLocations, savedLocationPreviews, alertsOnlyFilter) {
        if (alertsOnlyFilter) {
            orderedSavedLocations.filter { (savedLocationPreviews[it.id]?.activeAlertCount ?: 0) > 0 }
        } else {
            orderedSavedLocations
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Saved Cities Storm Watch",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Live temperatures & official severe weather badges",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenCityComparison()
                        },
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("saved_cities_compare_button")
                    ) {
                        Text("Compare")
                    }
                    IconButton(
                        onClick = onRefreshPreviews,
                        modifier = Modifier.testTag("saved_cities_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh saved cities weather and severe alerts",
                            tint = PixelWarmPeach
                        )
                    }
                }
            }

            if (orderedSavedLocations.isNotEmpty()) {
                val hasAlerts = alertedCityCount > 0
                val bannerColor = if (hasAlerts) Color(0xFFFF5C7A) else Color(0xFF4ADE80)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = bannerColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("saved_cities_storm_watch_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (hasAlerts) Icons.Filled.WarningAmber else Icons.Filled.Shield,
                                contentDescription = null,
                                tint = bannerColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (hasAlerts) {
                                    "$alertedCityCount of ${orderedSavedLocations.size} saved cities under active alerts ($totalActiveAlertsAcrossCities total)"
                                } else {
                                    "All ${orderedSavedLocations.size} saved cities clear of severe warnings"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (hasAlerts) {
                            FilterChip(
                                selected = alertsOnlyFilter,
                                onClick = { alertsOnlyFilter = !alertsOnlyFilter },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = PixelCardBlack.copy(alpha = 0.7f),
                                    labelColor = Color.White,
                                    selectedContainerColor = bannerColor,
                                    selectedLabelColor = Color.White
                                ),
                                label = { Text(if (alertsOnlyFilter) "Alerts Only" else "Filter Alerts") },
                                modifier = Modifier.testTag("saved_cities_alerts_only_chip")
                            )
                        }
                    }
                }
            }

            // Active Location Quick Save / Unsave Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = PixelCardBlack,
                border = BorderStroke(
                    1.dp,
                    if (isActiveLocationSaved) PixelWarmPeach.copy(alpha = 0.5f)
                    else Color.White.copy(alpha = 0.14f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CURRENTLY VIEWING",
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelWarmPeach
                        )
                        Text(
                            text = activeLocation.displayTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    FilledTonalButton(
                        onClick = onToggleSaveActiveLocation,
                        colors = if (isActiveLocationSaved) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = PixelWarmTaupeFill,
                                contentColor = PixelWarmPeach
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = PixelWarmPeach,
                                contentColor = Color(0xFF28180C)
                            )
                        },
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sheet_save_active_location_button")
                    ) {
                        Icon(
                            imageVector = if (isActiveLocationSaved) Icons.Filled.BookmarkAdded else Icons.Filled.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isActiveLocationSaved) "Saved" else "Save City")
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search any city worldwide to view or save...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = PixelWarmPeach) },
                singleLine = true,
                shape = RoundedCornerShape(100.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("location_search_input")
            )

            Button(
                onClick = {
                    onRequestGpsLocation()
                    onDismiss()
                },
                enabled = !isLocatingGps,
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PixelWarmSand,
                    contentColor = Color(0xFF28180C)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("use_gps_location_button")
            ) {
                if (isLocatingGps) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color(0xFF28180C),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text("Use Current GPS Location", fontWeight = FontWeight.SemiBold)
            }

            if (isSearching) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PixelWarmPeach)
                    Text("Searching global station coordinates...", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (searchResults.isNotEmpty()) {
                    item {
                        Text(
                            text = "SEARCH RESULTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelWarmPeach
                        )
                    }
                    items(searchResults, key = { "${it.latitude}_${it.longitude}_${it.name}" }) { loc ->
                        val alreadySaved = orderedSavedLocations.any { doc ->
                            (abs(doc.latitude - loc.latitude) < 0.04 && abs(doc.longitude - loc.longitude) < 0.04) ||
                                (doc.name.equals(loc.name, ignoreCase = true) && doc.region.equals(loc.region, ignoreCase = true))
                        }
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = PixelCardBlack,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectLocation(loc)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = PixelWarmPeach,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = loc.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White
                                    )
                                    Text(
                                        text = loc.fullSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.68f)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onSaveLocation(loc)
                                        onSelectLocation(loc)
                                    },
                                    modifier = Modifier.testTag("save_search_result_${loc.name}")
                                ) {
                                    Icon(
                                        imageVector = if (alreadySaved) Icons.Filled.BookmarkAdded else Icons.Filled.BookmarkAdd,
                                        contentDescription = if (alreadySaved) "${loc.name} saved" else "Save ${loc.name}",
                                        tint = if (alreadySaved) PixelWarmPeach else Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "CLOUD SAVED LOCATIONS (${orderedSavedLocations.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = PixelWarmPeach
                    )
                }

                when (savedLocationsState) {
                    is FirestoreListState.Loading -> {
                        item {
                            Text("Syncing saved locations...", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                        }
                    }
                    is FirestoreListState.Error -> {
                        item {
                            Text(
                                text = savedLocationsState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = PixelCoralAlert
                            )
                        }
                    }
                    is FirestoreListState.Success -> {
                        if (orderedSavedLocations.isEmpty()) {
                            item {
                                Text(
                                    text = "No saved locations yet. Tap Save City above or search for any city to add it to your synced list.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        } else {
                            itemsIndexed(displayedSavedLocations, key = { _, doc -> doc.id }) { index, doc ->
                                val isCurrent = abs(doc.latitude - activeLocation.latitude) < 0.04 &&
                                    abs(doc.longitude - activeLocation.longitude) < 0.04
                                val isHome = doc.id == homeLocationId
                                val preview = savedLocationPreviews[doc.id]
                                val hasCityAlert = (preview?.activeAlertCount ?: 0) > 0
                                val alertAccent = when (preview?.topAlertSeverity) {
                                    AlertSeverity.EXTREME -> Color(0xFFFF3B5C)
                                    AlertSeverity.SEVERE -> Color(0xFFFF9F1C)
                                    AlertSeverity.MODERATE -> Color(0xFFFACC15)
                                    AlertSeverity.MINOR -> Color(0xFF38BDF8)
                                    null -> Color(0xFF4ADE80)
                                }

                                val cardTint = when {
                                    hasCityAlert -> listOf(alertAccent.copy(alpha = 0.24f), PixelCardBlack)
                                    preview == null -> listOf(PixelCardBlack, Color(0xFF14181F))
                                    preview.weatherCode >= 95 -> listOf(Color(0xFF191B26), PixelCardBlack)
                                    preview.weatherCode <= 1 && preview.isDay -> listOf(Color(0xFF183654), PixelCardBlack)
                                    preview.weatherCode <= 1 && !preview.isDay -> listOf(Color(0xFF111C33), PixelCardBlack)
                                    else -> listOf(Color(0xFF232B36), PixelCardBlack)
                                }

                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = PixelCardBlack,
                                    border = when {
                                        hasCityAlert -> BorderStroke(1.5.dp, alertAccent.copy(alpha = 0.85f))
                                        isCurrent -> BorderStroke(1.5.dp, PixelWarmPeach)
                                        isHome -> BorderStroke(1.dp, PixelWarmSand.copy(alpha = 0.55f))
                                        else -> BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectLocation(doc.toGeoLocation())
                                            onDismiss()
                                        }
                                        .testTag("saved_city_card_${doc.id}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Brush.horizontalGradient(cardTint))
                                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        if (isHome) {
                                                            Icon(
                                                                imageVector = Icons.Filled.Home,
                                                                contentDescription = "Default home city",
                                                                tint = PixelWarmPeach,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                        Text(
                                                            text = doc.name,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = Color.White,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        if (isCurrent) {
                                                            Text(
                                                                text = "• Active",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = PixelWarmPeach
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = preview?.conditionTitle
                                                            ?: listOf(doc.region, doc.country).filter { it.isNotBlank() }.joinToString(", "),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = Color.White.copy(alpha = 0.72f)
                                                    )
                                                }

                                                // Live temperature & expressive icon preview
                                                if (preview != null) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                        modifier = Modifier.padding(end = 8.dp)
                                                    ) {
                                                        ExpressiveWeatherGlyph(
                                                            weatherCode = preview.weatherCode,
                                                            isDay = preview.isDay,
                                                            size = 26.dp
                                                        )
                                                        Column(horizontalAlignment = Alignment.End) {
                                                            Text(
                                                                text = WeatherFormatters.formatTemp(preview.temperatureC, useFahrenheit),
                                                                fontSize = 26.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = Color.White
                                                            )
                                                            if (preview.tempMaxC != null && preview.tempMinC != null) {
                                                                Text(
                                                                    text = "H:${WeatherFormatters.formatTemp(preview.tempMaxC, useFahrenheit)} L:${WeatherFormatters.formatTemp(preview.tempMinC, useFahrenheit)}",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = Color.White.copy(alpha = 0.65f)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            // Severe Weather Alert Badge Pill for this saved city
                                            if (preview != null) {
                                                if (hasCityAlert) {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = alertAccent.copy(alpha = 0.22f),
                                                        border = BorderStroke(1.dp, alertAccent.copy(alpha = 0.75f)),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(end = 8.dp)
                                                            .testTag("saved_city_alert_badge_${doc.id}")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Filled.WarningAmber,
                                                                contentDescription = null,
                                                                tint = alertAccent,
                                                                modifier = Modifier.size(15.dp)
                                                            )
                                                            Text(
                                                                text = buildString {
                                                                    append(preview.topAlertBadge ?: preview.topAlertEvent ?: "ALERT")
                                                                    if (preview.activeAlertCount > 1) {
                                                                        append(" +${preview.activeAlertCount - 1}")
                                                                    }
                                                                    preview.topAlertEvent?.let { ev ->
                                                                        append(" • ")
                                                                        append(ev)
                                                                    }
                                                                },
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = Color.White,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Shield,
                                                            contentDescription = null,
                                                            tint = Color(0xFF4ADE80).copy(alpha = 0.85f),
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(
                                                            text = "No active severe alerts",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = Color(0xFF86EFAC).copy(alpha = 0.85f)
                                                        )
                                                    }
                                                }
                                            }

                                            // City controls: Radar Jump, Home, Reorder Up/Down, Delete (all 48dp IconButtons)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (isHome) "Default home city" else listOf(doc.region, doc.country).filter { it.isNotBlank() }.joinToString(", "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isHome) PixelWarmPeach else Color.White.copy(alpha = 0.52f),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            onOpenLocationRadar(doc.toGeoLocation())
                                                            onDismiss()
                                                        },
                                                        modifier = Modifier.testTag("open_radar_${doc.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Radar,
                                                            contentDescription = "Open live radar for ${doc.name}",
                                                            tint = if (hasCityAlert) alertAccent else PixelWarmPeach,
                                                            modifier = Modifier.size(19.dp)
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { onSetHomeLocation(doc) },
                                                        modifier = Modifier.testTag("set_home_${doc.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Home,
                                                            contentDescription = if (isHome) "Clear default home city" else "Set as default home city",
                                                            tint = if (isHome) PixelWarmPeach else Color.White.copy(alpha = 0.55f),
                                                            modifier = Modifier.size(19.dp)
                                                        )
                                                    }
                                                    if (orderedSavedLocations.size > 1 && !alertsOnlyFilter) {
                                                        IconButton(
                                                            onClick = { onMoveSavedLocation(doc.id, true) },
                                                            enabled = index > 0,
                                                            modifier = Modifier.testTag("move_up_${doc.id}")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Filled.KeyboardArrowUp,
                                                                contentDescription = "Move city up",
                                                                tint = if (index > 0) Color.White.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.2f),
                                                                modifier = Modifier.size(20.dp)
                                                            )
                                                        }
                                                        IconButton(
                                                            onClick = { onMoveSavedLocation(doc.id, false) },
                                                            enabled = index < orderedSavedLocations.lastIndex,
                                                            modifier = Modifier.testTag("move_down_${doc.id}")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Filled.KeyboardArrowDown,
                                                                contentDescription = "Move city down",
                                                                tint = if (index < orderedSavedLocations.lastIndex) Color.White.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.2f),
                                                                modifier = Modifier.size(20.dp)
                                                            )
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = { onDeleteSaved(doc.id, doc.name) },
                                                        modifier = Modifier.testTag("delete_saved_${doc.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.DeleteOutline,
                                                            contentDescription = "Remove saved location",
                                                            tint = PixelCoralAlert,
                                                            modifier = Modifier.size(19.dp)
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
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
