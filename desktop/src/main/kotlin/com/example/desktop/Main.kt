package com.example.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.*
import com.example.desktop.platform.DesktopPlatform
import com.example.desktop.state.DesktopNavDestination
import com.example.desktop.state.SkyPulseDesktopController
import com.example.desktop.state.SkyPulseDesktopUiState
import com.example.desktop.ui.screens.*
import com.example.desktop.ui.theme.*
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage
import java.util.Locale
import javax.imageio.ImageIO

private fun loadAppIconImage(resourcePath: String = "icons/skypulse.png"): BufferedImage? = runCatching {
    val stream = Thread.currentThread().contextClassLoader?.getResourceAsStream(resourcePath)
        ?: return@runCatching null
    stream.use { ImageIO.read(it) }
}.getOrNull()

fun main() = application {
    val lightIconImage = remember { loadAppIconImage("icons/skypulse.png") }
    val darkIconImage = remember { loadAppIconImage("icons/skypulse_dark.png") }
    var trayIconRef by remember { mutableStateOf<TrayIcon?>(null) }
    val controller = remember {
        SkyPulseDesktopController(
            trayIconProvider = { trayIconRef },
            onExitForUpdate = { exitApplication() }
        )
    }
    val state by controller.state.collectAsState()
    val useDarkIcon = state.appIconStyle.resolveEffective(state.darkTheme) == com.example.desktop.platform.AppIconStyle.DARK
    val appIconImage = if (useDarkIcon) darkIconImage ?: lightIconImage else lightIconImage ?: darkIconImage
    val appWindowPainter = remember(appIconImage) { appIconImage?.toPainter() }
    var mainWindowVisible by remember { mutableStateOf(true) }

    // Attach Windows System Tray icon for quiet monitoring & quick consensus tooltip
    DisposableEffect(Unit) {
        var attachedIcon: TrayIcon? = null
        if (SystemTray.isSupported()) {
            runCatching {
                val img = appIconImage ?: BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
                    val g = createGraphics()
                    g.color = java.awt.Color(0x38, 0xBD, 0xF8)
                    g.fillOval(2, 2, 12, 12)
                    g.color = java.awt.Color(0x08, 0x10, 0x1E)
                    g.fillOval(5, 5, 6, 6)
                    g.dispose()
                }
                val popup = PopupMenu().apply {
                    add(MenuItem("Open SkyPulse Weather").apply {
                        addActionListener { mainWindowVisible = true }
                    })
                    add(MenuItem("Toggle Floating Mini-Widget").apply {
                        addActionListener { controller.toggleMiniWidget() }
                    })
                    addSeparator()
                    add(MenuItem("Exit SkyPulse").apply {
                        addActionListener {
                            controller.shutdown()
                            exitApplication()
                        }
                    })
                }
                attachedIcon = TrayIcon(img, "SkyPulse Weather", popup).apply {
                    isImageAutoSize = true
                    addActionListener { mainWindowVisible = true }
                }
                SystemTray.getSystemTray().add(attachedIcon)
                trayIconRef = attachedIcon
            }
        }
        onDispose {
            attachedIcon?.let { runCatching { SystemTray.getSystemTray().remove(it) } }
            controller.shutdown()
        }
    }

    // Keep system tray icon image synced with Light / Dark icon preference (Windows & Linux)
    LaunchedEffect(appIconImage) {
        if (appIconImage != null) {
            trayIconRef?.image = appIconImage
        }
    }

    // Keep system tray tooltip synced with live consensus readout
    LaunchedEffect(state.bundle, state.useFahrenheit) {
        val snap = state.widgetSnapshot
        if (snap != null) {
            trayIconRef?.toolTip = "SkyPulse • ${snap.locationName}: ${snap.tempDisplay} • ${snap.consensusBadgeLabel}"
        }
    }

    if (mainWindowVisible) {
        Window(
            onCloseRequest = {
                controller.shutdown()
                exitApplication()
            },
            title = "SkyPulse Weather — ${DesktopPlatform.osDisplayName}",
            icon = appWindowPainter,
            state = rememberWindowState(size = DpSize(1340.dp, 860.dp))
        ) {
            LaunchedEffect(appIconImage) {
                if (appIconImage != null) {
                    window.iconImage = appIconImage
                }
            }
            SkyPulseDesktopTheme(visualTheme = state.visualTheme) {
                SkyPulseDesktopShell(state = state, controller = controller)
            }
        }
    }

    // Optional Floating Desktop Mini-Widget Window
    if (state.showMiniWidget) {
        Window(
            onCloseRequest = controller::toggleMiniWidget,
            title = "SkyPulse Mini-Widget",
            icon = appWindowPainter,
            alwaysOnTop = true,
            resizable = false,
            state = rememberWindowState(size = DpSize(340.dp, 184.dp))
        ) {
            LaunchedEffect(appIconImage) {
                if (appIconImage != null) {
                    window.iconImage = appIconImage
                }
            }
            SkyPulseDesktopTheme(visualTheme = state.visualTheme) {
                FloatingDesktopMiniWidget(state = state)
            }
        }
    }
}

@Composable
private fun SkyPulseDesktopShell(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current

    SkyPulseCanvasBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Integrated Telemetry Status Header Strip
            DesktopTelemetryHeaderBar(state = state, controller = controller)
            HorizontalDivider(color = t.divider, thickness = 1.dp)

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Sleek Themed Vertical Navigation Rail
                Column(
                    modifier = Modifier
                        .width(82.dp)
                        .fillMaxHeight()
                        .background(t.railBg)
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val navItems: List<Pair<DesktopNavDestination, ImageVector>> = listOf(
                        DesktopNavDestination.FORECAST to Icons.Default.WbSunny,
                        DesktopNavDestination.RADAR to Icons.Default.Radar,
                        DesktopNavDestination.ALERTS to Icons.Default.Warning,
                        DesktopNavDestination.CITIES to Icons.Default.LocationCity,
                        DesktopNavDestination.MESH to Icons.Default.Security,
                        DesktopNavDestination.SETTINGS to Icons.Default.Settings
                    )
                    navItems.forEach { (dest, icon) ->
                        val selected = state.activeNav == dest
                        val alertCount = if (dest == DesktopNavDestination.ALERTS) state.activeUnacknowledgedAlerts.size else 0
                        DesktopRailItem(
                            label = dest.label,
                            icon = icon,
                            selected = selected,
                            badgeCount = alertCount,
                            onClick = { controller.selectNav(dest) }
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    // Floating Mini-Widget toggle at bottom of rail
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(t.subRadius))
                            .background(if (state.showMiniWidget) t.accentSoft else Color.Transparent)
                            .border(
                                1.dp,
                                if (state.showMiniWidget) t.accentBorder else Color.Transparent,
                                RoundedCornerShape(t.subRadius)
                            )
                            .clickable(onClick = controller::toggleMiniWidget),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.PictureInPictureAlt,
                            contentDescription = "Toggle Floating Mini-Widget",
                            tint = if (state.showMiniWidget) t.accentText else t.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                VerticalDivider(color = t.divider, thickness = 1.dp)

                // Active Screen Area
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (state.activeNav) {
                        DesktopNavDestination.FORECAST -> ForecastDashboardScreen(state, controller)
                        DesktopNavDestination.RADAR -> RadarDesktopScreen(state, controller)
                        DesktopNavDestination.ALERTS -> AlertsDesktopScreen(state, controller)
                        DesktopNavDestination.CITIES -> MultiCityComparisonScreen(state, controller)
                        DesktopNavDestination.MESH -> EncryptedMeshScreen(state, controller)
                        DesktopNavDestination.SETTINGS -> SettingsDesktopScreen(state, controller)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopTelemetryHeaderBar(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current
    val loc = state.selectedLocation
    val c = state.bundle?.consensus
    val alertCount = state.activeUnacknowledgedAlerts.size

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(t.titleBarBg)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Brand + Live Consensus Telemetry Ticker
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(t.accentSoft)
                    .border(1.dp, t.accentBorder, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Cloud,
                    contentDescription = "SkyPulse",
                    tint = t.accentText,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = "SkyPulse Weather",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = t.textPrimary
            )

            // Live location + consensus readout pill
            Surface(
                shape = RoundedCornerShape(t.pillRadius),
                color = t.cardSubtleBg,
                border = BorderStroke(1.dp, t.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (state.isOfflineFallback) t.warn else t.good)
                    )
                    Text(
                        text = buildString {
                            append(loc.name.uppercase(Locale.US))
                            append(" • ")
                            append(String.format(Locale.US, "%.2f°, %.2f°", loc.latitude, loc.longitude))
                            if (c != null) {
                                append(" • CONSENSUS ${c.agreementScorePercent}% (${c.activeStationCount} STN)")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily),
                        color = t.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (alertCount > 0) {
                SkyPulseBadge(
                    text = "$alertCount SEVERE ALERT${if (alertCount > 1) "S" else ""}",
                    textColor = t.danger,
                    backgroundColor = t.dangerSoft,
                    borderColor = t.dangerBorder,
                    modifier = Modifier.clickable { controller.selectNav(DesktopNavDestination.ALERTS) }
                )
            }
        }

        // Quick 3-Theme Switcher right in the header bar!
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DesktopVisualTheme.entries.forEach { themeOption ->
                val selected = state.visualTheme == themeOption
                val swatch = when (themeOption) {
                    DesktopVisualTheme.ATMOSPHERIC_GLASS -> Color(0xFF38BDF8)
                    DesktopVisualTheme.AERO_TELEMETRY -> Color(0xFFF59E0B)
                    DesktopVisualTheme.DAYLIGHT_NORDIC -> Color(0xFF2563EB)
                }
                Surface(
                    shape = RoundedCornerShape(t.pillRadius),
                    color = if (selected) t.accentSoft else Color.Transparent,
                    border = BorderStroke(1.dp, if (selected) t.accentBorder else t.cardBorder.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(t.pillRadius))
                        .clickable { controller.setVisualTheme(themeOption) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(if (themeOption == DesktopVisualTheme.AERO_TELEMETRY) RoundedCornerShape(2.dp) else CircleShape)
                                .background(swatch)
                        )
                        Text(
                            text = themeOption.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = if (t.preferMonoNumbers) TelemetryMonoFamily else BodyFontFamily,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) t.accentText else t.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopRailItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    val t = LocalSkyPulseTokens.current
    val shape = RoundedCornerShape(t.subRadius)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) t.accentSoft else Color.Transparent)
            .border(1.dp, if (selected) t.accentBorder else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 4.dp)
    ) {
        // Aero Telemetry crisp left indicator bar
        if (selected && t.showLeftActiveRailBar) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .height(24.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(t.accent)
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) t.accentText else t.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
                if (badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 5.dp, y = (-4).dp)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(t.danger),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "$badgeCount",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = Color.White
                        )
                    }
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = if (t.preferMonoNumbers) TelemetryMonoFamily else BodyFontFamily,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) t.accentText else t.textMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FloatingDesktopMiniWidget(state: SkyPulseDesktopUiState) {
    val t = LocalSkyPulseTokens.current
    val snap = state.widgetSnapshot
    SkyPulseCanvasBackdrop(modifier = Modifier.fillMaxSize().padding(10.dp)) {
        SkyPulseCard(
            modifier = Modifier.fillMaxSize(),
            isHero = true,
            contentPadding = PaddingValues(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    snap?.locationName ?: state.selectedLocation.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = t.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                SkyPulseBadge(
                    text = snap?.consensusBadgeLabel ?: "Syncing...",
                    textColor = t.accentText,
                    backgroundColor = t.accentSoft,
                    borderColor = t.accentBorder
                )
            }
            Spacer(Modifier.height(6.dp))
            if (snap != null) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        snap.tempDisplay,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontFamily = if (t.preferMonoNumbers) TelemetryMonoFamily else DisplayFontFamily
                        ),
                        color = t.accentText
                    )
                    Text(snap.conditionTitle, style = MaterialTheme.typography.bodyMedium, color = t.textSecondary)
                }
                if (state.activeUnacknowledgedAlerts.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "⚠ ${state.activeUnacknowledgedAlerts.first().event}",
                        style = MaterialTheme.typography.labelMedium,
                        color = t.danger,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text("Waiting for live weather...", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
            }
        }
    }
}
