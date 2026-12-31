package com.example.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.example.data.weather.WeatherFormatters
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

fun main() = application {
    var trayIconRef by remember { mutableStateOf<TrayIcon?>(null) }
    val controller = remember {
        SkyPulseDesktopController(
            trayIconProvider = { trayIconRef },
            onExitForUpdate = { exitApplication() }
        )
    }
    val state by controller.state.collectAsState()
    var mainWindowVisible by remember { mutableStateOf(true) }

    // Attach Windows System Tray icon for quiet monitoring & quick consensus tooltip
    DisposableEffect(Unit) {
        var attachedIcon: TrayIcon? = null
        if (SystemTray.isSupported()) {
            runCatching {
                val img = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
                    val g = createGraphics()
                    g.color = java.awt.Color(0xF3, 0xC3, 0xA3)
                    g.fillOval(2, 2, 12, 12)
                    g.color = java.awt.Color(0x0A, 0x0C, 0x10)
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
            state = rememberWindowState(size = DpSize(1280.dp, 840.dp))
        ) {
            SkyPulseDesktopTheme(darkTheme = state.darkTheme) {
                SkyPulseDesktopShell(state = state, controller = controller)
            }
        }
    }

    // Optional Floating Desktop Mini-Widget Window (replaces Android AppWidgets)
    if (state.showMiniWidget) {
        Window(
            onCloseRequest = controller::toggleMiniWidget,
            title = "SkyPulse Mini-Widget",
            alwaysOnTop = true,
            resizable = false,
            state = rememberWindowState(size = DpSize(330.dp, 175.dp))
        ) {
            SkyPulseDesktopTheme(darkTheme = state.darkTheme) {
                FloatingDesktopMiniWidget(state = state, controller = controller)
            }
        }
    }
}

@Composable
private fun SkyPulseDesktopShell(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Desktop Side Navigation Rail
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surface,
                header = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        Icon(
                            Icons.Default.Cloud,
                            contentDescription = "SkyPulse",
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("SkyPulse", style = MaterialTheme.typography.labelSmall, color = PixelWarmSand)
                    }
                }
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
                    val alertCount = if (dest == DesktopNavDestination.ALERTS) state.activeUnacknowledgedAlerts.size else 0
                    NavigationRailItem(
                        selected = state.activeNav == dest,
                        onClick = { controller.selectNav(dest) },
                        icon = {
                            if (alertCount > 0) {
                                BadgedBox(badge = { Badge { Text("$alertCount") } }) {
                                    Icon(icon, contentDescription = dest.label)
                                }
                            } else {
                                Icon(icon, contentDescription = dest.label)
                            }
                        },
                        label = { Text(dest.label) }
                    )
                }

                Spacer(Modifier.weight(1f))

                IconButton(onClick = controller::toggleMiniWidget) {
                    Icon(
                        Icons.Default.PictureInPictureAlt,
                        contentDescription = "Toggle Floating Mini-Widget",
                        tint = if (state.showMiniWidget) PixelWarmPeach else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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

@Composable
private fun FloatingDesktopMiniWidget(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val snap = state.widgetSnapshot
    Surface(
        modifier = Modifier.fillMaxSize().background(DeepObsidian).padding(12.dp),
        shape = RoundedCornerShape(16.dp),
        color = ElevatedNavy
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    snap?.locationName ?: state.selectedLocation.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = IceWhite
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = PixelWarmTaupeDeep
                ) {
                    Text(
                        snap?.consensusBadgeLabel ?: "Syncing...",
                        style = MaterialTheme.typography.labelSmall,
                        color = PixelWarmSand,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (snap != null) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        snap.tempDisplay,
                        style = MaterialTheme.typography.headlineLarge,
                        color = PixelWarmPeach
                    )
                    Text(snap.conditionTitle, style = MaterialTheme.typography.bodyMedium, color = MistGray)
                }
                if (state.activeUnacknowledgedAlerts.isNotEmpty()) {
                    Text(
                        "⚠ ${state.activeUnacknowledgedAlerts.first().event}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AlertCrimson
                    )
                }
            } else {
                Text("Waiting for live weather...", style = MaterialTheme.typography.bodySmall, color = MistGray)
            }
        }
    }
}
