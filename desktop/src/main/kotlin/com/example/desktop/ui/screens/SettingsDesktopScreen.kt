package com.example.desktop.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.debug.AppDebugLogger
import com.example.data.weather.*
import com.example.desktop.platform.AppIconStyle
import com.example.desktop.platform.DesktopPlatform
import com.example.desktop.state.SkyPulseDesktopController
import com.example.desktop.state.SkyPulseDesktopUiState
import com.example.desktop.ui.theme.*
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.imageio.ImageIO

@Composable
fun SettingsDesktopScreen(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val t = LocalSkyPulseTokens.current
    val clipboard = LocalClipboardManager.current
    val debugLogs by AppDebugLogger.entries.collectAsState()
    var showWipeConfirm by remember { mutableStateOf(false) }

    // Community network key dialog state
    var editingNetwork by remember { mutableStateOf<CommunityNetworkId?>(null) }
    var netPrimaryKey by remember { mutableStateOf("") }
    var netSecondaryKey by remember { mutableStateOf("") }
    var netKeyError by remember { mutableStateOf<String?>(null) }

    // Personal station form state
    var pwsProvider by remember(state.pwsConfig) { mutableStateOf(state.pwsConfig.provider) }
    var pwsStationId by remember(state.pwsConfig) { mutableStateOf(state.pwsConfig.stationId) }
    var pwsCustomUrl by remember(state.pwsConfig) { mutableStateOf(state.pwsConfig.customEndpointUrl) }
    var pwsApiKey by remember { mutableStateOf("") }
    var pwsAppKey by remember { mutableStateOf("") }

    // Optional AI key state (OFF by default)
    var aiKeyInput by remember { mutableStateOf("") }

    // Zero-Account Cross-Device Encrypted Sync state
    var syncPassphrase by remember { mutableStateOf("") }
    var syncCodeInput by remember { mutableStateOf("") }

    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.widthIn(max = 1220.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text("Settings, Appearance & Privacy", style = MaterialTheme.typography.headlineMedium, color = t.textPrimary)
                Text(
                    "Choose your visual theme, tune station networks, and manage zero-account encrypted backups",
                    style = MaterialTheme.typography.bodySmall,
                    color = t.textSecondary
                )
            }

            // ============================================================
            // APPEARANCE THEME PICKER (All 3 Visual Variations!)
            // ============================================================
            SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SkyPulseSectionTitle(
                            title = "Appearance Theme",
                            subtitle = "Switch live between Atmospheric Glass, Aero Telemetry, and Daylight Nordic"
                        )
                        SkyPulseBadge(
                            text = state.visualTheme.label.uppercase(),
                            textColor = t.accentText,
                            backgroundColor = t.accentSoft,
                            borderColor = t.accentBorder
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DesktopVisualTheme.entries.forEach { option ->
                            val selected = state.visualTheme == option
                            val previewTokens = tokensForTheme(option)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(t.subRadius + 2.dp))
                                    .background(if (selected) t.accentSoft else t.cardSubtleBg)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) t.accent else t.cardBorder,
                                        shape = RoundedCornerShape(t.subRadius + 2.dp)
                                    )
                                    .clickable { controller.setVisualTheme(option) }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Mini UI preview strip for each theme
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(previewTokens.canvasTop)
                                        .border(1.dp, previewTokens.cardBorder, RoundedCornerShape(8.dp))
                                        .padding(6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Mini rail preview
                                    Box(
                                        modifier = Modifier
                                            .width(12.dp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(previewTokens.railBg)
                                    )
                                    // Mini hero card preview
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(previewTokens.cardBg)
                                            .border(1.dp, previewTokens.cardBorder, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(8.dp).clip(CircleShape).background(previewTokens.accent))
                                            Box(Modifier.width(34.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(previewTokens.textPrimary.copy(alpha = 0.7f)))
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(Modifier.width(22.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(previewTokens.good))
                                            Box(Modifier.width(18.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(previewTokens.info))
                                            Box(Modifier.width(16.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(previewTokens.warn))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            option.label,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (selected) t.accentText else t.textPrimary
                                        )
                                        Text(
                                            option.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = t.textMuted
                                        )
                                    }
                                    if (selected) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = "Active", tint = t.accent, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ============================================================
            // CROSS-DEVICE SYNC (Ergonomic 2-Column Export / Import)
            // ============================================================
            SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SkyPulseSectionTitle(
                            title = "Cross-Device Sync (Zero Accounts • E2EE)",
                            subtitle = "Sync saved cities, units, station weights, community networks, and alerts across Windows, Linux, and Android"
                        )
                        SkyPulseBadge(
                            text = "AES-256-GCM",
                            textColor = t.good,
                            backgroundColor = t.goodSoft,
                            borderColor = t.goodBorder
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SkyPulseSubCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(14.dp)) {
                            Text("Export Encrypted Backup", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = syncPassphrase,
                                onValueChange = { syncPassphrase = it },
                                label = { Text("Sync Passphrase (4+ characters)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    val code = controller.generateSyncCode(syncPassphrase)
                                    if (code != null) clipboard.setText(AnnotatedString(code))
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Generate Sync Code")
                                }
                                OutlinedButton(onClick = {
                                    val fd = FileDialog(null as Frame?, "Export Encrypted SkyPulse Backup", FileDialog.SAVE).apply {
                                        file = "skypulse-sync.skypulse"
                                        isVisible = true
                                    }
                                    if (fd.directory != null && fd.file != null) {
                                        controller.exportSyncBackupToFile(File(fd.directory, fd.file), syncPassphrase)
                                    }
                                }) {
                                    Text("Export .skypulse")
                                }
                            }
                        }

                        SkyPulseSubCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(14.dp)) {
                            Text("Import From Another Device", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = syncCodeInput,
                                onValueChange = { syncCodeInput = it },
                                label = { Text("Paste SKYPULSE_SYNC1... code") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    if (controller.importSyncCode(syncCodeInput, syncPassphrase)) {
                                        syncCodeInput = ""
                                    }
                                }) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import Code")
                                }
                                OutlinedButton(onClick = {
                                    val fd = FileDialog(null as Frame?, "Import Encrypted SkyPulse Backup", FileDialog.LOAD).apply {
                                        isVisible = true
                                    }
                                    if (fd.directory != null && fd.file != null) {
                                        controller.importSyncBackupFromFile(File(fd.directory, fd.file), syncPassphrase)
                                    }
                                }) {
                                    Text("Import File")
                                }
                            }
                        }
                    }

                    state.deviceSyncStatusMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.labelMedium, color = t.accentText)
                    }
                }
            }

            // ============================================================
            // DISPLAY & UNITS + SMART CONTEXTUAL CARDS
            // ============================================================
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SkyPulseCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SkyPulseSectionTitle(title = "Display, Units & Icon")
                        ToggleRow("Temperature in Fahrenheit (°F)", state.useFahrenheit, controller::setUseFahrenheit)
                        ToggleRow("Wind & Visibility in mph / mi", state.useMph, controller::setUseMph)
                        ToggleRow("Floating Desktop Mini-Widget", state.showMiniWidget) { controller.toggleMiniWidget() }

                        HorizontalDivider(color = t.divider)

                        val activeIconPath = state.appIconStyle.resourcePath(state.darkTheme)
                        val iconPreviewPainter = remember(activeIconPath) {
                            runCatching {
                                Thread.currentThread().contextClassLoader
                                    ?.getResourceAsStream(activeIconPath)
                                    ?.use { ImageIO.read(it) }
                                    ?.toPainter()
                            }.getOrNull()
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (iconPreviewPainter != null) {
                                Image(
                                    painter = iconPreviewPainter,
                                    contentDescription = "Selected SkyPulse app icon",
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("App Icon Style", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                                Text("Window, mini-widget & system tray icon", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppIconStyle.entries.forEach { style ->
                                SkyPulsePill(
                                    label = style.label,
                                    selected = state.appIconStyle == style,
                                    onClick = { controller.setAppIconStyle(style) }
                                )
                            }
                        }
                    }
                }

                SkyPulseCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SkyPulseSectionTitle(title = "Smart Contextual Cards")
                        ToggleRow(
                            "Auto-hide calm / dry telemetry cards",
                            state.smartCardConfig.masterEnabled
                        ) {
                            controller.updateSmartCardConfig(state.smartCardConfig.copy(masterEnabled = it))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmartVisibilityPreset.entries.forEach { preset ->
                                SkyPulsePill(
                                    label = preset.label,
                                    selected = false,
                                    onClick = { controller.updateSmartCardConfig(SmartCardVisibilityConfig.forPreset(preset)) }
                                )
                            }
                        }
                        SkyPulseSubCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                            Text(
                                "Rain ≥ ${state.smartCardConfig.thresholds.rainChancePercent}%  •  Wind ≥ ${state.smartCardConfig.thresholds.windMph} mph  •  UV ≥ ${state.smartCardConfig.thresholds.uvIndex}",
                                style = MaterialTheme.typography.labelMedium,
                                color = t.accentText
                            )
                        }
                    }
                }
            }

            // ============================================================
            // COMMUNITY WEATHER NETWORKS (2-Column Grid — fixes ultrawide stretching!)
            // ============================================================
            SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SkyPulseSectionTitle(
                        title = "Community Weather Networks",
                        subtitle = "Keyless networks work immediately. Optional API keys are encrypted at rest with ${DesktopPlatform.secretBackendLabel}."
                    )

                    CommunityNetworkId.entries.chunked(2).forEach { rowNets ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowNets.forEach { net ->
                                val enabled = net in state.enabledCommunityNetworks
                                val configured = !net.requiresAccount || net in state.configuredCommunityNetworks
                                SkyPulseSubCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(net.displayName, style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                                                SkyPulseBadge(
                                                    text = net.accessBadge,
                                                    textColor = if (net.requiresAccount) t.textSecondary else t.good,
                                                    backgroundColor = if (net.requiresAccount) t.cardBg else t.goodSoft
                                                )
                                            }
                                            Text(net.coverageSummary, style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                                        }
                                        if (net.requiresAccount) {
                                            SkyPulsePill(
                                                label = if (configured) "Update Key" else "Setup Key",
                                                selected = configured,
                                                onClick = {
                                                    editingNetwork = net
                                                    netPrimaryKey = ""
                                                    netSecondaryKey = ""
                                                    netKeyError = null
                                                }
                                            )
                                        }
                                        Switch(
                                            checked = enabled,
                                            onCheckedChange = { controller.toggleCommunityNetwork(net, it) }
                                        )
                                    }
                                }
                            }
                            if (rowNets.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // ============================================================
            // PERSONAL WEATHER STATION (PWS)
            // ============================================================
            SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SkyPulseSectionTitle(title = "Personal Weather Station (PWS)")
                        Switch(
                            checked = state.pwsConfig.enabled,
                            onCheckedChange = { controller.savePwsConfig(state.pwsConfig.copy(enabled = it), "", "") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PersonalStationProvider.entries.forEach { p ->
                            SkyPulsePill(
                                label = p.shortLabel,
                                selected = pwsProvider == p,
                                onClick = { pwsProvider = p }
                            )
                        }
                    }
                    Text(pwsProvider.setupHint, style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (pwsProvider.needsStationId) {
                            OutlinedTextField(
                                value = pwsStationId,
                                onValueChange = { pwsStationId = it },
                                label = { Text("Station ID") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pwsProvider.needsCustomUrl) {
                            OutlinedTextField(
                                value = pwsCustomUrl,
                                onValueChange = { pwsCustomUrl = it },
                                label = { Text("HTTPS JSON Endpoint URL") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = pwsApiKey,
                            onValueChange = { pwsApiKey = it },
                            label = { Text(pwsProvider.apiKeyLabel) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (pwsProvider.needsApplicationKey) {
                            OutlinedTextField(
                                value = pwsAppKey,
                                onValueChange = { pwsAppKey = it },
                                label = { Text("Application Key") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Button(onClick = {
                        controller.savePwsConfig(
                            state.pwsConfig.copy(
                                enabled = true,
                                provider = pwsProvider,
                                stationId = pwsStationId.trim(),
                                customEndpointUrl = pwsCustomUrl.trim()
                            ),
                            pwsApiKey,
                            pwsAppKey
                        )
                        pwsApiKey = ""
                        pwsAppKey = ""
                    }) {
                        Text("Save PWS (Encrypt Keys via ${DesktopPlatform.secretBackendShortLabel})")
                    }
                }
            }

            // ============================================================
            // OPTIONAL AI + PRIVACY WIPE + UPDATES + DIAGNOSTIC LOG
            // ============================================================
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SkyPulseCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SkyPulseSectionTitle(title = "Optional AI, Updates & Privacy")
                        ToggleRow("Enable optional AI summaries", state.aiEnabled, controller::setAiEnabled)
                        if (state.aiEnabled) {
                            OutlinedTextField(
                                value = aiKeyInput,
                                onValueChange = { aiKeyInput = it },
                                label = { Text("Custom OpenAI-Compatible API Key (${DesktopPlatform.secretBackendShortLabel})") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    controller.saveAiApiKey(aiKeyInput)
                                    aiKeyInput = ""
                                }) { Text("Encrypt & Save Key") }
                                if (state.aiHasApiKey) {
                                    OutlinedButton(onClick = { controller.saveAiApiKey("") }) { Text("Remove Key") }
                                }
                            }
                        }

                        HorizontalDivider(color = t.divider)
                        Text("Software Updates (GitHub Releases)", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                        Text(
                            "Installed version: v${state.currentVersion} • Source: github.com/ninjadraogn/SkyPulse",
                            style = MaterialTheme.typography.bodySmall,
                            color = t.textMuted
                        )
                        ToggleRow("Check GitHub for updates on startup", state.autoCheckUpdates, controller::setAutoCheckUpdates)
                        state.updateStatusMessage?.let { msg ->
                            Text(
                                msg,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.availableUpdate != null) t.good else t.accentText
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { controller.checkForUpdates(manual = true) },
                                enabled = !state.isCheckingForUpdates
                            ) {
                                if (state.isCheckingForUpdates) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = t.onAccentButton)
                                } else {
                                    Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.isCheckingForUpdates) "Checking..." else "Check Updates")
                            }
                            if (state.availableUpdate != null && state.availableUpdate.assetFor() != null) {
                                Button(
                                    onClick = controller::installAvailableUpdate,
                                    enabled = !state.isInstallingUpdate
                                ) {
                                    Text(if (state.isInstallingUpdate) "Installing..." else "Update & Restart")
                                }
                            }
                            OutlinedButton(onClick = { controller.openUpdatePage(preferInstallerAsset = false) }) {
                                Text("Releases")
                            }
                        }

                        HorizontalDivider(color = t.divider)
                        Text("Privacy & Local Data Wipe", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                        Text(
                            "Local path: ${controller.paths.rootDir.absolutePath}\nSecrets: ${DesktopPlatform.secretBackendLabel} • HTTPS-only • Zero PII",
                            style = MaterialTheme.typography.bodySmall,
                            color = t.textMuted
                        )
                        Button(
                            onClick = { showWipeConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimsonDeep, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Wipe All Local Data & Credentials")
                        }
                    }
                }

                SkyPulseCard(modifier = Modifier.weight(1.05f), contentPadding = PaddingValues(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SkyPulseSectionTitle(title = "Sanitized Diagnostic Log (${debugLogs.size})")
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SkyPulsePill(
                                    label = "Copy",
                                    selected = false,
                                    onClick = { clipboard.setText(AnnotatedString(AppDebugLogger.exportAsText())) }
                                )
                                SkyPulsePill(
                                    label = "Clear",
                                    selected = false,
                                    onClick = AppDebugLogger::clear
                                )
                            }
                        }
                        SkyPulseSubCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                if (debugLogs.isEmpty()) {
                                    Text("No diagnostic log entries yet.", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                                } else {
                                    debugLogs.take(12).forEach { entry ->
                                        Text(
                                            "[${entry.timestamp}] [${entry.level.tag}] [${entry.category.label}] ${entry.message}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when (entry.level) {
                                                com.example.data.debug.DebugLevel.ERROR -> t.danger
                                                com.example.data.debug.DebugLevel.WARN -> t.warn
                                                com.example.data.debug.DebugLevel.INFO -> t.textSecondary
                                            }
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

    // Community Network Key Dialog
    editingNetwork?.let { net ->
        AlertDialog(
            onDismissRequest = { editingNetwork = null },
            title = { Text("Configure ${net.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(net.setupSteps.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = netPrimaryKey,
                        onValueChange = { netPrimaryKey = it },
                        label = { Text(net.primaryKeyLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (net.requiresSecondaryKey) {
                        OutlinedTextField(
                            value = netSecondaryKey,
                            onValueChange = { netSecondaryKey = it },
                            label = { Text(net.secondaryKeyLabel) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    netKeyError?.let { Text(it, color = t.danger, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    controller.saveCommunityNetworkCredentials(net, netPrimaryKey, netSecondaryKey)
                        .onSuccess { editingNetwork = null }
                        .onFailure { netKeyError = it.message }
                }) { Text("Save (${DesktopPlatform.secretBackendShortLabel})") }
            },
            dismissButton = {
                Row {
                    if (net in state.configuredCommunityNetworks) {
                        TextButton(onClick = {
                            controller.clearCommunityNetworkCredentials(net)
                            editingNetwork = null
                        }) { Text("Remove Key") }
                    }
                    TextButton(onClick = { editingNetwork = null }) { Text("Cancel") }
                }
            }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Wipe All Local Data?") },
            text = {
                Text("This permanently deletes all cached forecasts, alert history, preferences, diagnostic logs, and encrypted API keys/passphrases from ${controller.paths.rootDir.absolutePath}.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        controller.wipeAllLocalData()
                        showWipeConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimsonDeep, contentColor = Color.White)
                ) { Text("Wipe Everything") }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val t = LocalSkyPulseTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = t.textPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
