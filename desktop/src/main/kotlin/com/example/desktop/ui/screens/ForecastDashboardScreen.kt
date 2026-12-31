package com.example.desktop.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.weather.*
import com.example.desktop.state.*
import com.example.desktop.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.math.*

private object MiniRadarPreviewLoader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps) throw java.io.IOException("Blocked non-HTTPS radar tile")
            chain.proceed(req)
        }
        .build()

    suspend fun loadTile(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "SkyPulseWeatherDesktop/1.5")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                ImageIO.read(ByteArrayInputStream(bytes))?.toComposeImageBitmap()
            }
        }.getOrNull()
    }
}

@Composable
fun ForecastDashboardScreen(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current
    val workspace = state.modularWorkspace
    val preset = workspace.activePreset
    val maxCols = preset.columns
    val slots = workspace.activeSlots
    val hiddenModules = workspace.availableModulesToAdd

    var customizeMode by remember { mutableStateOf(false) }
    var widgetDockOpen by remember { mutableStateOf(false) }
    var showLocationSheet by remember { mutableStateOf(false) }

    // Click-hold-drag state
    val cardBounds = remember { mutableStateMapOf<DashboardModuleId, Rect>() }
    var draggingId by remember { mutableStateOf<DashboardModuleId?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var hoveredTargetId by remember { mutableStateOf<DashboardModuleId?>(null) }

    fun updateDragTarget(sourceId: DashboardModuleId, offset: Offset) {
        val srcRect = cardBounds[sourceId] ?: return
        val probePoint = srcRect.center + offset
        hoveredTargetId = cardBounds.entries
            .firstOrNull { (id, rect) -> id != sourceId && rect.contains(probePoint) }
            ?.key
    }

    fun finishDrag() {
        val src = draggingId
        val dst = hoveredTargetId
        if (src != null && dst != null && src != dst) {
            controller.reorderDashboardModule(src, dst)
        }
        draggingId = null
        dragOffset = Offset.Zero
        hoveredTargetId = null
    }

    // Load live mini radar preview bitmap whenever MINI_RADAR is active
    val bundle = state.bundle
    val hasMiniRadar = slots.any { it.id == DashboardModuleId.MINI_RADAR }
    var miniRadarBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(hasMiniRadar, bundle?.location, bundle?.radar, state.radarPalette) {
        if (!hasMiniRadar) return@LaunchedEffect
        val loc = bundle?.location ?: return@LaunchedEffect
        val radar = bundle.radar ?: return@LaunchedEffect
        val host = radar.host.takeIf { it.startsWith("https://") } ?: return@LaunchedEffect
        val frame = radar.precipitationTimeline.lastOrNull() ?: return@LaunchedEffect
        val zoom = 6
        val n = 1 shl zoom
        val tx = ((loc.longitude + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
        val latRad = Math.toRadians(loc.latitude.coerceIn(-85.0, 85.0))
        val ty = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
        val url = "$host${frame.path}/512/$zoom/$tx/$ty/2/1_1.png"
        miniRadarBitmap = MiniRadarPreviewLoader.loadTile(url)
    }

    Row(modifier = Modifier.fillMaxSize()) {
        // Main Modular Workspace Column
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Centered container (airier in Minimal Calm Focus mode, full comfortable width in Commuter/Storm Pro)
            val contentWidthMod = if (preset == DashboardWorkspacePreset.MINIMAL) {
                Modifier.widthIn(max = 1020.dp).fillMaxWidth()
            } else {
                Modifier.widthIn(max = 1400.dp).fillMaxWidth()
            }

            Column(
                modifier = contentWidthMod,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ============================================================
                // CLEAN SINGLE-ROW TOP BAR (Zero Clutter!)
                // ============================================================
                CleanModularTopBar(
                    state = state,
                    controller = controller,
                    activePreset = preset,
                    hiddenCount = hiddenModules.size,
                    customizeMode = customizeMode,
                    dockOpen = widgetDockOpen,
                    onOpenLocationPicker = { showLocationSheet = !showLocationSheet },
                    onSelectPreset = controller::selectWorkspacePreset,
                    onToggleDock = { widgetDockOpen = !widgetDockOpen },
                    onToggleCustomize = {
                        customizeMode = !customizeMode
                        if (customizeMode && !widgetDockOpen && hiddenModules.isNotEmpty()) {
                            widgetDockOpen = true
                        }
                    }
                )

                // Collapsible Location, Search & Model Popover Card (only opens when clicked!)
                AnimatedVisibility(visible = showLocationSheet, enter = fadeIn(), exit = fadeOut()) {
                    LocationAndModelPopoverCard(
                        state = state,
                        controller = controller,
                        onClose = { showLocationSheet = false }
                    )
                }

                // Compact Status / Error / Offline / Update / Severe Alert Banners
                CompactForecastBanners(state = state, controller = controller)

                // Subtle Edit-Mode Guide Banner
                if (customizeMode) {
                    SkyPulseSubCard(
                        backgroundColor = t.accentSoft,
                        accentBorder = t.accentBorder,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.DragIndicator, contentDescription = null, tint = t.accentText, modifier = Modifier.size(16.dp))
                                Text(
                                    "Customize Mode — Click & hold any card (or drag ⋮⋮) to rearrange, click S/M/W to resize, or × to hide.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.textPrimary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SkyPulsePill(
                                    label = "Reset ${preset.label}",
                                    selected = false,
                                    onClick = controller::resetActiveWorkspacePreset
                                )
                                SkyPulsePill(
                                    label = "Done",
                                    selected = true,
                                    onClick = {
                                        customizeMode = false
                                        widgetDockOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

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

                // ============================================================
                // MODULAR DRAG-AND-DROP BENTO GRID
                // ============================================================
                if (slots.isEmpty()) {
                    SkyPulseCard(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Your workspace is clean & empty", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                                Text("Add only the weather modules you want from the Widget Library.", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(onClick = { widgetDockOpen = true }) { Text("Open Widget Library") }
                                    OutlinedButton(onClick = controller::resetActiveWorkspacePreset) { Text("Restore ${preset.label}") }
                                }
                            }
                        }
                    }
                } else {
                    val rows = remember(slots, maxCols) { packSlotsIntoRows(slots, maxCols) }
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        rows.forEach { rowSlots ->
                            val rowWeightSum = rowSlots.sumOf { it.clampedSpan(maxCols) }
                            val rowHasDragging = rowSlots.any { it.id == draggingId }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (rowHasDragging) 20f else 0f),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                rowSlots.forEach { slot ->
                                    val span = slot.clampedSpan(maxCols)
                                    val isDragging = draggingId == slot.id
                                    val isDropTarget = hoveredTargetId == slot.id && draggingId != null && draggingId != slot.id
                                    val currentId by rememberUpdatedState(slot.id)

                                    DraggableModuleShell(
                                        slot = slot,
                                        maxCols = maxCols,
                                        customizeMode = customizeMode,
                                        isHero = slot.id == DashboardModuleId.HERO,
                                        isDragging = isDragging,
                                        isDropTarget = isDropTarget,
                                        dragOffset = if (isDragging) dragOffset else Offset.Zero,
                                        onBoundsChanged = { rect -> cardBounds[slot.id] = rect },
                                        onDragStart = {
                                            draggingId = currentId
                                            dragOffset = Offset.Zero
                                        },
                                        onDragDelta = { delta ->
                                            dragOffset += delta
                                            updateDragTarget(currentId, dragOffset)
                                        },
                                        onDragEnd = { finishDrag() },
                                        onCycleSize = { controller.cycleDashboardModuleSpan(slot.id) },
                                        onRemove = { controller.removeDashboardModule(slot.id) },
                                        modifier = Modifier
                                            .weight(span.toFloat())
                                            .zIndex(if (isDragging) 30f else 1f)
                                    ) {
                                        when (slot.id) {
                                            DashboardModuleId.HERO -> ModularHeroContent(bundle, state)
                                            DashboardModuleId.WIND_COMPASS -> ModularWindCompassContent(bundle, state)
                                            DashboardModuleId.HOURLY -> ModularHourlyContent(bundle.hourly, state.useFahrenheit, span)
                                            DashboardModuleId.TRENDS -> ModularTrendChartContent(bundle.hourly, state.useFahrenheit, state.useMph)
                                            DashboardModuleId.DAILY -> ModularDailyContent(bundle.daily, state.useFahrenheit)
                                            DashboardModuleId.COMMUTE -> ModularCommuteContent(state.outdoorPlan, state.useFahrenheit)
                                            DashboardModuleId.STATIONS -> ModularStationsContent(bundle, state, controller)
                                            DashboardModuleId.MINI_RADAR -> ModularMiniRadarContent(bundle, miniRadarBitmap, controller)
                                            DashboardModuleId.TELEMETRY -> ModularTelemetryContent(bundle, state, controller)
                                        }
                                    }
                                }
                                if (rowWeightSum < maxCols) {
                                    Spacer(Modifier.weight((maxCols - rowWeightSum).toFloat()))
                                }
                            }
                        }
                    }
                }

                // ============================================================
                // INLINE QUICK-ADD BAR (Variant B ergonomics right below cards!)
                // ============================================================
                if (hiddenModules.isNotEmpty() && !widgetDockOpen) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Add module:",
                            style = MaterialTheme.typography.labelMedium,
                            color = t.textMuted
                        )
                        hiddenModules.take(5).forEach { mod ->
                            SkyPulsePill(
                                label = "+ ${mod.title}",
                                selected = false,
                                onClick = { controller.addDashboardModule(mod) }
                            )
                        }
                        if (hiddenModules.size > 5) {
                            SkyPulsePill(
                                label = "All (${hiddenModules.size}) →",
                                selected = false,
                                onClick = { widgetDockOpen = true }
                            )
                        }
                    }
                }
            }
        }

        // ============================================================
        // SLIDE-OUT WIDGET LIBRARY DOCK (Variant A!)
        // ============================================================
        AnimatedVisibility(
            visible = widgetDockOpen,
            enter = expandHorizontally() + fadeIn(),
            exit = shrinkHorizontally() + fadeOut()
        ) {
            Row(modifier = Modifier.fillMaxHeight()) {
                VerticalDivider(color = t.divider, thickness = 1.dp)
                WidgetLibraryDock(
                    hiddenModules = hiddenModules,
                    activePreset = preset,
                    onAddModule = controller::addDashboardModule,
                    onResetPreset = controller::resetActiveWorkspacePreset,
                    onClose = { widgetDockOpen = false }
                )
            }
        }
    }
}

private fun packSlotsIntoRows(
    slots: List<DashboardModuleSlot>,
    maxCols: Int
): List<List<DashboardModuleSlot>> {
    val rows = mutableListOf<List<DashboardModuleSlot>>()
    var currentRow = mutableListOf<DashboardModuleSlot>()
    var usedCols = 0
    slots.forEach { slot ->
        val span = slot.clampedSpan(maxCols)
        if (usedCols + span > maxCols && currentRow.isNotEmpty()) {
            rows.add(currentRow)
            currentRow = mutableListOf()
            usedCols = 0
        }
        currentRow.add(slot)
        usedCols += span
    }
    if (currentRow.isNotEmpty()) rows.add(currentRow)
    return rows
}

// =========================================================================
// CLEAN SINGLE-ROW TOP BAR + COLLAPSIBLE CITY/SEARCH/MODEL POPOVER
// =========================================================================
@Composable
private fun CleanModularTopBar(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController,
    activePreset: DashboardWorkspacePreset,
    hiddenCount: Int,
    customizeMode: Boolean,
    dockOpen: Boolean,
    onOpenLocationPicker: () -> Unit,
    onSelectPreset: (DashboardWorkspacePreset) -> Unit,
    onToggleDock: () -> Unit,
    onToggleCustomize: () -> Unit
) {
    val t = LocalSkyPulseTokens.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Clean clickable City + Model dropdown pill
        Surface(
            shape = RoundedCornerShape(t.pillRadius),
            color = t.cardBg,
            border = BorderStroke(1.dp, t.cardBorder),
            modifier = Modifier
                .clip(RoundedCornerShape(t.pillRadius))
                .clickable(onClick = onOpenLocationPicker)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = t.accentText, modifier = Modifier.size(16.dp))
                Text(
                    text = state.selectedLocation.displayTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = t.textPrimary
                )
                Text(
                    text = "• ${state.forecastSource.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = t.textMuted
                )
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Switch city or model", tint = t.textMuted, modifier = Modifier.size(16.dp))
            }
        }

        // Center: 3 Workspace Presets (Minimal / Commuter / Storm Pro)
        Surface(
            shape = RoundedCornerShape(t.pillRadius),
            color = t.cardBg,
            border = BorderStroke(1.dp, t.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DashboardWorkspacePreset.entries.forEach { preset ->
                    val selected = activePreset == preset
                    Surface(
                        shape = RoundedCornerShape(t.pillRadius),
                        color = if (selected) t.accentSoft else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, t.accentBorder) else null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(t.pillRadius))
                            .clickable { onSelectPreset(preset) }
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = if (t.preferMonoNumbers) TelemetryMonoFamily else BodyFontFamily,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) t.accentText else t.textSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Right: + Widgets | Customize | Refresh
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SkyPulsePill(
                label = if (hiddenCount > 0) "+ Widgets ($hiddenCount)" else "Widgets",
                selected = dockOpen,
                onClick = onToggleDock
            )
            SkyPulsePill(
                label = if (customizeMode) "Done" else "Customize",
                selected = customizeMode,
                onClick = onToggleCustomize,
                leadingContent = {
                    Icon(
                        if (customizeMode) Icons.Default.Check else Icons.Default.DashboardCustomize,
                        contentDescription = null,
                        tint = if (customizeMode) t.accentText else t.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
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
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = t.accent)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = t.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LocationAndModelPopoverCard(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController,
    onClose: () -> Unit
) {
    val t = LocalSkyPulseTokens.current
    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = controller::updateSearchQuery,
                    placeholder = { Text("Search city, state, or ICAO...", color = t.textMuted, style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(t.pillRadius)
                )
                SkyPulsePill(
                    label = "Use OS Location",
                    selected = false,
                    onClick = {
                        controller.requestWindowsGeolocation()
                        onClose()
                    },
                    leadingContent = {
                        Icon(Icons.Default.MyLocation, contentDescription = null, tint = t.accentText, modifier = Modifier.size(14.dp))
                    }
                )
                IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = t.textMuted, modifier = Modifier.size(18.dp))
                }
            }

            if (state.searchResults.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.searchResults.take(5).forEach { result ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(t.subRadius))
                                .background(t.cardSubtleBg)
                                .clickable {
                                    controller.selectLocation(result)
                                    onClose()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = t.accentText, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(result.displayTitle, style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text(result.country, style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Saved:", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                    state.savedLocations.take(5).forEach { city ->
                        val selected = city.name == state.selectedLocation.name && city.region == state.selectedLocation.region
                        SkyPulsePill(
                            label = city.name,
                            selected = selected,
                            onClick = {
                                controller.selectLocation(city)
                                onClose()
                            }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Model:", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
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
    }
}

// =========================================================================
// CLICK-HOLD-DRAG MODULAR CARD SHELL
// =========================================================================
@Composable
private fun DraggableModuleShell(
    slot: DashboardModuleSlot,
    maxCols: Int,
    customizeMode: Boolean,
    isHero: Boolean,
    isDragging: Boolean,
    isDropTarget: Boolean,
    dragOffset: Offset,
    onBoundsChanged: (Rect) -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onCycleSize: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val t = LocalSkyPulseTokens.current
    val shape = RoundedCornerShape(t.cardRadius)
    val span = slot.clampedSpan(maxCols)
    val sizeLabel = if (maxCols == 3) {
        when (span) {
            3 -> "W"
            2 -> "M"
            else -> "S"
        }
    } else {
        if (span >= 2) "2×" else "1×"
    }

    val startCb by rememberUpdatedState(onDragStart)
    val deltaCb by rememberUpdatedState(onDragDelta)
    val endCb by rememberUpdatedState(onDragEnd)

    val cardBgModifier = if (isDropTarget) {
        Modifier.background(t.accentSoft, shape)
    } else if (isHero) {
        Modifier.background(Brush.linearGradient(listOf(t.heroGradStart, t.heroGradEnd)), shape)
    } else {
        Modifier.background(t.cardBg, shape)
    }

    val borderBrush = when {
        isDragging || isDropTarget -> Brush.verticalGradient(listOf(t.accent, t.accent))
        customizeMode -> Brush.verticalGradient(listOf(t.accentBorder, t.cardBorder))
        else -> Brush.verticalGradient(listOf(t.cardTopHighlight, t.cardBorder))
    }

    Column(
        modifier = modifier
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) }
            .graphicsLayer {
                translationX = dragOffset.x
                translationY = dragOffset.y
                scaleX = if (isDragging) 1.024f else 1f
                scaleY = if (isDragging) 1.024f else 1f
                alpha = if (isDragging) 0.94f else 1f
                shadowElevation = if (isDragging) 28f else if (t.cardShadowElevation > 0.dp) 6f else 0f
            }
            .clip(shape)
            .then(cardBgModifier)
            .border(
                width = if (isDragging || isDropTarget) 2.dp else 1.dp,
                brush = borderBrush,
                shape = shape
            )
            // Click-and-hold anywhere on the card to pick up and drag!
            .pointerInput(slot.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { startCb() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        deltaCb(dragAmount)
                    },
                    onDragEnd = { endCb() },
                    onDragCancel = { endCb() }
                )
            }
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Minimal Modular Header Bar (immediate drag from grip + clean resize & remove controls)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(slot.id) {
                    detectDragGestures(
                        onDragStart = { startCb() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            deltaCb(dragAmount)
                        },
                        onDragEnd = { endCb() },
                        onDragCancel = { endCb() }
                    )
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DragIndicator,
                    contentDescription = "Drag to reorder",
                    tint = if (isDragging || customizeMode) t.accentText else t.textMuted.copy(alpha = 0.55f),
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (t.preferMonoNumbers) slot.id.title.uppercase(Locale.US) else slot.id.title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = if (t.preferMonoNumbers) TelemetryMonoFamily else BodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = if (t.preferMonoNumbers) 0.8.sp else 0.sp
                    ),
                    color = if (isDropTarget) t.accentText else t.textSecondary
                )
                if (isDropTarget) {
                    SkyPulseBadge(
                        text = "DROP HERE",
                        textColor = t.onAccentButton,
                        backgroundColor = t.accent
                    )
                }
            }

            // Quiet size & hide controls (always 1-click accessible, brighter in Customize Mode)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(t.pillRadius),
                    color = if (customizeMode) t.accentSoft else t.cardSubtleBg,
                    border = BorderStroke(1.dp, if (customizeMode) t.accentBorder else t.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(t.pillRadius))
                        .clickable(onClick = onCycleSize)
                ) {
                    Text(
                        text = sizeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily),
                        color = if (customizeMode) t.accentText else t.textMuted,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (customizeMode) t.dangerSoft else t.cardSubtleBg,
                    border = BorderStroke(1.dp, if (customizeMode) t.dangerBorder else t.cardBorder),
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRemove)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Hide ${slot.id.title}",
                            tint = if (customizeMode) t.danger else t.textMuted,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }

        content()
    }
}

// =========================================================================
// SLIDE-OUT WIDGET LIBRARY DOCK (Variant A)
// =========================================================================
@Composable
private fun WidgetLibraryDock(
    hiddenModules: List<DashboardModuleId>,
    activePreset: DashboardWorkspacePreset,
    onAddModule: (DashboardModuleId) -> Unit,
    onResetPreset: () -> Unit,
    onClose: () -> Unit
) {
    val t = LocalSkyPulseTokens.current
    Column(
        modifier = Modifier
            .width(284.dp)
            .fillMaxHeight()
            .background(t.railBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Widget Library", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                Text("Click + to add cards to ${activePreset.label}", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
            }
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close dock", tint = t.textMuted, modifier = Modifier.size(16.dp))
            }
        }

        HorizontalDivider(color = t.divider)

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hiddenModules.isEmpty()) {
                SkyPulseSubCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                    Text("All 9 weather modules are currently on your workspace.", style = MaterialTheme.typography.bodySmall, color = t.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text("Click × on any card to tuck it back here anytime.", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                }
            } else {
                hiddenModules.forEach { mod ->
                    SkyPulseSubCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(mod.title, style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                                Text(mod.subtitle, style = MaterialTheme.typography.labelSmall, color = t.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            SkyPulsePill(
                                label = "+ Add",
                                selected = true,
                                onClick = { onAddModule(mod) }
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = t.divider)
        OutlinedButton(onClick = onResetPreset, modifier = Modifier.fillMaxWidth()) {
            Text("Reset ${activePreset.label} Defaults")
        }
    }
}

// =========================================================================
// INDIVIDUAL CLEAN MODULAR WIDGET CONTENTS
// =========================================================================
@Composable
private fun ModularHeroContent(bundle: WeatherBundle, state: SkyPulseDesktopUiState) {
    val t = LocalSkyPulseTokens.current
    val c = bundle.consensus
    val today = bundle.daily.firstOrNull()
    val vis = WeatherFormatters.formatVisibility(c.visibilityKm, state.useMph)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                Text(c.conditionTitle, style = MaterialTheme.typography.headlineSmall, color = t.accentText)
                Text(
                    "Feels like ${WeatherFormatters.formatTempWithUnit(c.feelsLikeC, state.useFahrenheit)}  •  ${c.agreementScorePercent}% consensus (${c.activeStationCount} stations)",
                    style = MaterialTheme.typography.bodySmall,
                    color = t.textSecondary
                )
            }

            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(t.subRadius + 4.dp))
                    .background(t.accentSoft)
                    .border(1.dp, t.accentBorder, RoundedCornerShape(t.subRadius + 4.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = weatherCodeIcon(c.weatherCode, c.isDay),
                    contentDescription = c.conditionTitle,
                    tint = t.accentText,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        // Calm, uncluttered 4-pill summary bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuietStatPill("Humidity", "${c.humidityPercent}%", Modifier.weight(1f))
            QuietStatPill("Pressure", "${c.pressureHpa.roundToInt()} hPa", Modifier.weight(1f))
            QuietStatPill("Visibility", "${vis.first} ${vis.second}", Modifier.weight(1f))
            QuietStatPill("UV Index", String.format(Locale.US, "%.1f", c.uvIndex), Modifier.weight(1f))
        }
    }
}

@Composable
private fun QuietStatPill(label: String, value: String, modifier: Modifier) {
    val t = LocalSkyPulseTokens.current
    SkyPulseSubCard(modifier = modifier, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = t.textMuted, maxLines = 1)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = TelemetryMonoFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = t.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun ModularWindCompassContent(bundle: WeatherBundle, state: SkyPulseDesktopUiState) {
    val t = LocalSkyPulseTokens.current
    val c = bundle.consensus
    val speedLabel = WeatherFormatters.formatWind(c.windSpeedKmh, state.useMph)
    val gustLabel = WeatherFormatters.formatWind(c.windGustKmh, state.useMph)
    val cardinal = compassCardinal(c.windDirectionDeg)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.size(116.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerR = size.minDimension / 2f - 6f
                val innerR = outerR - 11f

                drawCircle(
                    color = t.cardBorder,
                    radius = outerR,
                    center = center,
                    style = Stroke(width = 1.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)))
                )
                drawCircle(color = t.divider, radius = innerR, center = center, style = Stroke(width = 1f))

                listOf(0f, 90f, 180f, 270f).forEach { deg ->
                    rotate(deg, pivot = center) {
                        drawLine(
                            color = if (deg == 0f) t.accent else t.textMuted.copy(alpha = 0.6f),
                            start = Offset(center.x, center.y - outerR - 2f),
                            end = Offset(center.x, center.y - outerR + 6f),
                            strokeWidth = if (deg == 0f) 2.5f else 1.4f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                rotate(c.windDirectionDeg.toFloat(), pivot = center) {
                    val arrow = Path().apply {
                        moveTo(center.x, center.y - innerR + 2f)
                        lineTo(center.x + 7f, center.y + 6f)
                        lineTo(center.x, center.y - 1f)
                        lineTo(center.x - 7f, center.y + 6f)
                        close()
                    }
                    drawPath(arrow, color = t.accent)
                    drawLine(
                        color = t.textSecondary.copy(alpha = 0.65f),
                        start = Offset(center.x, center.y + 3f),
                        end = Offset(center.x, center.y + innerR - 6f),
                        strokeWidth = 2f,
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(color = t.textPrimary, radius = 3.5f, center = center)
            }
            Text("N", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = t.accentText, modifier = Modifier.align(Alignment.TopCenter))
            Text("S", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = t.textMuted, modifier = Modifier.align(Alignment.BottomCenter))
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                speedLabel,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = TelemetryMonoFamily, fontWeight = FontWeight.Bold),
                color = t.textPrimary
            )
            Text(
                "$cardinal (${c.windDirectionDeg}°)  •  Gusts $gustLabel",
                style = MaterialTheme.typography.labelMedium,
                color = t.warn
            )
        }
    }
}

@Composable
private fun ModularHourlyContent(hourly: List<HourlyForecastItem>, useFahrenheit: Boolean, span: Int) {
    val t = LocalSkyPulseTokens.current
    val count = when {
        span >= 3 -> 12
        span == 2 -> 8
        else -> 5
    }
    val items = remember(hourly, count) { hourly.take(count) }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Text(item.hourLabel, style = MaterialTheme.typography.labelSmall, color = if (isNow) t.accentText else t.textMuted, maxLines = 1)
                    Icon(
                        imageVector = weatherCodeIcon(item.weatherCode, isDay = true),
                        contentDescription = null,
                        tint = if (item.precipProbability >= 40) t.info else t.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        WeatherFormatters.formatTemp(item.temperatureC, useFahrenheit),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = TelemetryMonoFamily, fontWeight = FontWeight.Bold),
                        color = t.textPrimary
                    )
                    Box(
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(99.dp)).background(t.divider)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth((item.precipProbability / 100f).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(t.accent)
                        )
                    }
                    Text("${item.precipProbability}%", style = MaterialTheme.typography.labelSmall, color = if (item.precipProbability >= 30) t.accentText else t.textMuted)
                }
            }
        }
    }
}

private enum class ModularTrendMetric(val label: String) {
    TEMP("Temp"), RAIN("Rain %"), WIND("Wind"), UV("UV")
}

@Composable
private fun ModularTrendChartContent(hourly: List<HourlyForecastItem>, useFahrenheit: Boolean, useMph: Boolean) {
    val t = LocalSkyPulseTokens.current
    var metric by remember { mutableStateOf(ModularTrendMetric.TEMP) }
    val sample = remember(hourly) { hourly.take(24) }
    var selectedIdx by remember(sample, metric) { mutableStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val safeIdx = selectedIdx.coerceIn(0, (sample.size - 1).coerceAtLeast(0))
            val inspected = sample.getOrNull(safeIdx)
            val readout = inspected?.let {
                when (metric) {
                    ModularTrendMetric.TEMP -> WeatherFormatters.formatTempWithUnit(it.temperatureC, useFahrenheit)
                    ModularTrendMetric.RAIN -> "${it.precipProbability}% rain"
                    ModularTrendMetric.WIND -> WeatherFormatters.formatWind(it.windSpeedKmh, useMph)
                    ModularTrendMetric.UV -> "UV ${String.format(Locale.US, "%.1f", it.uvIndex)}"
                }
            } ?: "--"
            Text(
                "${inspected?.hourLabel ?: "Now"}: $readout",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = TelemetryMonoFamily),
                color = t.accentText
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ModularTrendMetric.entries.forEach { m ->
                    SkyPulsePill(label = m.label, selected = metric == m, onClick = { metric = m })
                }
            }
        }

        if (sample.size >= 2) {
            val values = sample.map { item ->
                when (metric) {
                    ModularTrendMetric.TEMP -> if (useFahrenheit) item.temperatureC * 9.0 / 5.0 + 32.0 else item.temperatureC
                    ModularTrendMetric.RAIN -> item.precipProbability.toDouble()
                    ModularTrendMetric.WIND -> if (useMph) item.windSpeedKmh * 0.621371 else item.windSpeedKmh
                    ModularTrendMetric.UV -> item.uvIndex
                }
            }
            val minVal = values.minOrNull() ?: 0.0
            val maxVal = (values.maxOrNull() ?: 1.0).let { if (it <= minVal) minVal + 1.0 else it }
            val lineColor = when (metric) {
                ModularTrendMetric.TEMP -> t.chartStroke
                ModularTrendMetric.RAIN -> t.info
                ModularTrendMetric.WIND -> t.good
                ModularTrendMetric.UV -> t.warn
            }
            val safeIdx = selectedIdx.coerceIn(0, sample.lastIndex)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .pointerInput(sample.size) {
                        detectTapGestures { offset ->
                            val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            selectedIdx = (ratio * sample.lastIndex).roundToInt().coerceIn(0, sample.lastIndex)
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                val padY = 10f
                val usableH = (h - padY * 2f).coerceAtLeast(1f)

                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val gy = padY + frac * usableH
                    drawLine(t.chartGrid, Offset(0f, gy), Offset(w, gy), 1f)
                }

                val points = values.mapIndexed { idx, v ->
                    val x = (idx.toFloat() / sample.lastIndex.coerceAtLeast(1)) * w
                    val norm = ((v - minVal) / (maxVal - minVal)).toFloat().coerceIn(0f, 1f)
                    Offset(x, h - padY - norm * usableH)
                }
                val linePath = Path().apply {
                    points.forEachIndexed { idx, pt -> if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }
                }
                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(points.last().x, h - padY)
                    lineTo(points.first().x, h - padY)
                    close()
                }
                drawPath(
                    areaPath,
                    Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.28f), Color.Transparent), startY = padY, endY = h - padY)
                )
                drawPath(linePath, lineColor, style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round))

                val selPt = points[safeIdx]
                drawLine(lineColor.copy(alpha = 0.4f), Offset(selPt.x, padY), Offset(selPt.x, h - padY), 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)))
                drawCircle(lineColor, radius = 5.5f, center = selPt)
                drawCircle(Color.White, radius = 2.2f, center = selPt)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(0, sample.size / 3, (sample.size * 2) / 3, sample.lastIndex).distinct().filter { it in sample.indices }.forEach { idx ->
                    Text(sample[idx].hourLabel, style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                }
            }
        }
    }
}

@Composable
private fun ModularDailyContent(daily: List<DailyForecastItem>, useFahrenheit: Boolean) {
    val t = LocalSkyPulseTokens.current
    val week = remember(daily) { daily.take(6) }
    val weekMin = remember(week) { week.minOfOrNull { it.tempMinC } ?: 0.0 }
    val weekMax = remember(week) { (week.maxOfOrNull { it.tempMaxC } ?: 10.0).coerceAtLeast(weekMin + 1.0) }
    val weekSpan = (weekMax - weekMin).coerceAtLeast(1.0)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        week.forEachIndexed { idx, day ->
            val startFrac = ((day.tempMinC - weekMin) / weekSpan).toFloat().coerceIn(0f, 0.88f)
            val endFrac = ((day.tempMaxC - weekMin) / weekSpan).toFloat().coerceIn(startFrac + 0.12f, 1f)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    day.dayLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium),
                    color = t.textPrimary,
                    modifier = Modifier.width(50.dp)
                )
                Icon(
                    imageVector = weatherCodeIcon(day.weatherCode, isDay = true),
                    contentDescription = null,
                    tint = if (day.precipProbability >= 40) t.info else t.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    "${day.precipProbability}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (day.precipProbability >= 30) t.accentText else t.textMuted,
                    modifier = Modifier.width(30.dp)
                )
                Text(WeatherFormatters.formatTemp(day.tempMinC, useFahrenheit), style = MaterialTheme.typography.labelSmall, color = t.textMuted, modifier = Modifier.width(26.dp))
                Canvas(modifier = Modifier.weight(1f).height(7.dp)) {
                    val r = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(t.divider, cornerRadius = r)
                    val bx = startFrac * size.width
                    val bw = ((endFrac - startFrac) * size.width).coerceAtLeast(size.height)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(t.tempRangeStart, t.tempRangeEnd), startX = bx, endX = bx + bw),
                        topLeft = Offset(bx, 0f),
                        size = Size(bw, size.height),
                        cornerRadius = r
                    )
                }
                Text(WeatherFormatters.formatTemp(day.tempMaxC, useFahrenheit), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = t.textPrimary, modifier = Modifier.width(28.dp))
            }
        }
    }
}

@Composable
private fun ModularCommuteContent(plan: OutdoorWindowPlan?, useFahrenheit: Boolean) {
    val t = LocalSkyPulseTokens.current
    if (plan == null) {
        Text("Waiting for hourly planner...", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SkyPulseSubCard(
            backgroundColor = t.goodSoft,
            accentBorder = t.goodBorder,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Best · ${plan.bestWindowLabel}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = t.good)
                SkyPulseBadge(text = "${plan.bestWindowScore}/100", textColor = t.good, backgroundColor = t.cardBg, borderColor = t.goodBorder)
            }
            Spacer(Modifier.height(3.dp))
            Text(plan.bestWindowSummary, style = MaterialTheme.typography.bodySmall, color = t.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            plan.morningCommute?.let { am ->
                val col = if (am.score >= 70) t.good else if (am.score >= 40) t.warn else t.danger
                SkyPulseSubCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                    Text("AM (${am.score}/100)", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                    Text(am.rating.label, style = MaterialTheme.typography.titleSmall, color = col)
                    Text("${WeatherFormatters.formatTempWithUnit(am.temperatureC, useFahrenheit)} · ${am.precipProbability}%", style = MaterialTheme.typography.labelSmall, color = t.textSecondary)
                }
            }
            plan.eveningCommute?.let { pm ->
                val col = if (pm.score >= 70) t.good else if (pm.score >= 40) t.warn else t.danger
                SkyPulseSubCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                    Text("PM (${pm.score}/100)", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                    Text(pm.rating.label, style = MaterialTheme.typography.titleSmall, color = col)
                    Text("${WeatherFormatters.formatTempWithUnit(pm.temperatureC, useFahrenheit)} · ${pm.precipProbability}%", style = MaterialTheme.typography.labelSmall, color = t.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun ModularStationsContent(
    bundle: WeatherBundle,
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current
    val consensusTemp = bundle.consensus.temperatureC

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        bundle.stations.take(5).forEach { station ->
            val quality = state.stationQualityMap[station.stationId]
            val deltaC = station.temperatureC - consensusTemp
            val deltaColor = when {
                abs(deltaC) < 0.8 -> t.good
                deltaC < 0.0 -> t.info
                else -> t.warn
            }
            val (badgeFg, badgeBg) = when (quality?.qualityLevel) {
                StationQualityLevel.TRUSTED -> t.good to t.goodSoft
                StationQualityLevel.GOOD -> t.info to t.infoSoft
                StationQualityLevel.OUTLIER -> t.danger to t.dangerSoft
                else -> t.warn to t.warnSoft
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
                Text(
                    station.stationName,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = t.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(String.format(Locale.US, "%+.1f°", deltaC), style = MaterialTheme.typography.labelSmall, color = deltaColor)
                SkyPulseBadge(text = quality?.qualityLevel?.label ?: "Live", textColor = badgeFg, backgroundColor = badgeBg)
                Text(WeatherFormatters.formatTempWithUnit(station.temperatureC, state.useFahrenheit), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = t.textPrimary)
            }
        }
    }
}

@Composable
private fun ModularMiniRadarContent(
    bundle: WeatherBundle,
    tileBitmap: ImageBitmap?,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current
    val centerLat = bundle.location.latitude
    val centerLon = bundle.location.longitude
    val spanDeg = 1.6

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(174.dp)
            .clip(RoundedCornerShape(t.subRadius))
            .background(Color(0xFF060B12))
            .border(1.dp, t.cardBorder, RoundedCornerShape(t.subRadius))
            .clickable { controller.selectNav(DesktopNavDestination.RADAR) }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val c = Offset(w / 2f, h / 2f)

            tileBitmap?.let { bmp ->
                drawImage(bmp, dstOffset = IntOffset.Zero, dstSize = IntSize(w.toInt(), h.toInt()), alpha = 0.80f)
            }

            listOf(0.22f, 0.42f).forEach { frac ->
                drawCircle(Color(0x3894C5FF), radius = min(w, h) * frac, center = c, style = Stroke(1f))
            }
            drawLine(Color(0x2094C5FF), Offset(0f, h / 2f), Offset(w, h / 2f), 1f)
            drawLine(Color(0x2094C5FF), Offset(w / 2f, 0f), Offset(w / 2f, h), 1f)

            bundle.stations.take(10).forEach { st ->
                val sLat = st.latitude ?: return@forEach
                val sLon = st.longitude ?: return@forEach
                val px = (((sLon - (centerLon - spanDeg)) / (spanDeg * 2.0)) * w).toFloat().coerceIn(10f, w - 10f)
                val py = ((((centerLat + spanDeg) - sLat) / (spanDeg * 2.0)) * h).toFloat().coerceIn(10f, h - 10f)
                drawCircle(PinCommunityPws, radius = 3.5f, center = Offset(px, py))
            }

            drawCircle(Color(0x35FB7185), radius = 12f, center = c)
            drawCircle(Color(0xFFFB7185), radius = 3.5f, center = c)
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xCC0A111E),
            border = BorderStroke(1.dp, Color(0x3394C5FF)),
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
        ) {
            Text(
                "LIVE RADAR • ${bundle.stations.size} STN",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE2E8F0),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xCC0A111E),
            border = BorderStroke(1.dp, Color(0x4438BDF8)),
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
        ) {
            Text(
                "Expand →",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF7DD3FC),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ModularTelemetryContent(
    bundle: WeatherBundle,
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current
    val c = bundle.consensus
    val moon = remember { MoonAstronomyCalculator.compute() }
    val tiles = listOf(
        Triple("Air Quality", bundle.airQuality?.let { "AQI ${it.usAqi}" } ?: "N/A", bundle.airQuality?.categoryLabel ?: "Unavailable"),
        Triple("Dew Point", WeatherFormatters.formatTempWithUnit(c.dewPointC, state.useFahrenheit), "Humidity ${c.humidityPercent}%"),
        Triple("Sun & Moon", bundle.daylight?.let { "${it.sunriseLabel}–${it.sunsetLabel}" } ?: "Astronomy", "${moon.phaseName} (${moon.illuminationPercent}%)"),
        Triple("Cloud Cover", "${c.cloudCoverPercent}%", "Pressure ${c.pressureHpa.roundToInt()} hPa")
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (label, value, sub) ->
                    SkyPulseSubCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(11.dp)) {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = TelemetryMonoFamily, fontWeight = FontWeight.Bold), color = t.accentText)
                        Text(sub, style = MaterialTheme.typography.labelSmall, color = t.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// =========================================================================
// COMPACT BANNERS + HELPERS
// =========================================================================
@Composable
private fun CompactForecastBanners(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current

    state.errorMessage?.let { msg ->
        CompactBannerStrip("ERROR", msg, t.danger, t.dangerSoft, t.dangerBorder, controller::clearBanner)
    }
    state.statusBanner?.let { msg ->
        CompactBannerStrip("INFO", msg, t.accentText, t.accentSoft, t.accentBorder, controller::clearBanner)
    }
    if (state.isOfflineFallback) {
        CompactBannerStrip("OFFLINE", "Showing cached local forecast.", t.warn, t.warnSoft, t.warnBorder, null)
    }
    val updateInfo = state.availableUpdate
    if (updateInfo != null && !state.updateBannerDismissed) {
        SkyPulseSubCard(
            backgroundColor = t.goodSoft,
            accentBorder = t.goodBorder,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, tint = t.good, modifier = Modifier.size(17.dp))
                Text(
                    "SkyPulse v${updateInfo.latestVersion} is available (installed: v${updateInfo.currentVersion}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = t.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (updateInfo.assetFor() != null) {
                    Button(onClick = controller::installAvailableUpdate, enabled = !state.isInstallingUpdate) {
                        Text(if (state.isInstallingUpdate) "Updating..." else "Update & Restart")
                    }
                } else {
                    OutlinedButton(onClick = { controller.openUpdatePage(preferInstallerAsset = false) }) {
                        Text("View Release")
                    }
                }
                IconButton(onClick = controller::dismissUpdateBanner, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = t.textSecondary, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
    if (state.activeUnacknowledgedAlerts.isNotEmpty()) {
        val top = state.activeUnacknowledgedAlerts.first()
        SkyPulseSubCard(
            backgroundColor = t.dangerSoft,
            accentBorder = t.dangerBorder,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = t.danger, modifier = Modifier.size(18.dp))
                Text(
                    "${top.severity.label.uppercase()}: ${top.event} — ${top.headline.ifBlank { top.areaDesc }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = t.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                SkyPulsePill(label = "Acknowledge", selected = false, onClick = { controller.acknowledgeAlert(top) })
            }
        }
    }
}

@Composable
private fun CompactBannerStrip(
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
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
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
                IconButton(onClick = onDismiss, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = t.textSecondary, modifier = Modifier.size(14.dp))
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
