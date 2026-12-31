package com.example.desktop.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.debug.AppDebugLogger
import com.example.data.weather.*
import com.example.desktop.platform.DesktopCloudSyncConfig
import com.example.desktop.platform.DesktopPlatform
import com.example.desktop.state.SkyPulseDesktopController
import com.example.desktop.state.SkyPulseDesktopUiState
import com.example.desktop.ui.theme.*

@Composable
fun SettingsDesktopScreen(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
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

    // Google Sign-In & Cloud Sync config state
    var syncClientId by remember(state.cloudSyncConfig) { mutableStateOf(state.cloudSyncConfig.googleClientId) }
    var syncApiKey by remember(state.cloudSyncConfig) { mutableStateOf(state.cloudSyncConfig.firebaseWebApiKey) }
    var syncProjectId by remember(state.cloudSyncConfig) { mutableStateOf(state.cloudSyncConfig.firebaseProjectId) }
    var syncDatabaseId by remember(state.cloudSyncConfig) { mutableStateOf(state.cloudSyncConfig.firestoreDatabaseId) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text("Settings, Networks & Privacy", style = MaterialTheme.typography.headlineMedium)

        // Google Sign-In & Cross-Device Cloud Sync (Android • Windows • Linux)
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Google Sign-In & Cross-Device Sync", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Sign in with the same Google account on Android, Windows, and Linux to automatically sync saved cities and preferences via Firebase Firestore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val signedIn = state.authSession != null
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (signedIn) TelemetryMintContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            if (signedIn) "Signed In" else "Local Only",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (signedIn) TelemetryMint else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                state.cloudSyncStatusMessage?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.labelMedium, color = PixelWarmSand)
                }

                if (state.authSession == null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = syncClientId,
                            onValueChange = { syncClientId = it },
                            label = { Text("Google OAuth Desktop Client ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = syncApiKey,
                            onValueChange = { syncApiKey = it },
                            label = { Text("Firebase Web API Key") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = syncProjectId,
                            onValueChange = { syncProjectId = it },
                            label = { Text("Firebase Project ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = syncDatabaseId,
                            onValueChange = { syncDatabaseId = it },
                            label = { Text("Firestore Database ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(onClick = {
                            controller.saveCloudSyncConfig(
                                DesktopCloudSyncConfig(
                                    googleClientId = syncClientId,
                                    firebaseWebApiKey = syncApiKey,
                                    firebaseProjectId = syncProjectId,
                                    firestoreDatabaseId = syncDatabaseId
                                )
                            )
                        }) {
                            Text("Save Config (Encrypted)")
                        }
                        Button(
                            onClick = {
                                controller.saveCloudSyncConfig(
                                    DesktopCloudSyncConfig(
                                        googleClientId = syncClientId,
                                        firebaseWebApiKey = syncApiKey,
                                        firebaseProjectId = syncProjectId,
                                        firestoreDatabaseId = syncDatabaseId
                                    )
                                )
                                controller.signInWithGoogle()
                            },
                            enabled = !state.isSigningIn
                        ) {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isSigningIn) "Waiting for Browser..." else "Sign in with Google")
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { controller.syncWithCloud(manual = true) },
                            enabled = !state.isSyncingCloud
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isSyncingCloud) "Syncing..." else "Sync Now")
                        }
                        OutlinedButton(onClick = controller::signOutGoogle) {
                            Text("Sign Out")
                        }
                    }
                }
            }
        }

        // Row 1: Display Units & Theme + Smart Cards Presets
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Display & Units", style = MaterialTheme.typography.titleLarge)
                    ToggleRow("Temperature in Fahrenheit (°F)", state.useFahrenheit, controller::setUseFahrenheit)
                    ToggleRow("Wind & Visibility in mph / mi", state.useMph, controller::setUseMph)
                    ToggleRow("Dark Obsidian Theme", state.darkTheme, controller::setDarkTheme)
                    ToggleRow("Floating Desktop Mini-Widget", state.showMiniWidget) { controller.toggleMiniWidget() }
                }
            }

            Surface(
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Smart Contextual Cards", style = MaterialTheme.typography.titleLarge)
                    ToggleRow(
                        "Auto-hide calm / dry telemetry cards",
                        state.smartCardConfig.masterEnabled
                    ) {
                        controller.updateSmartCardConfig(state.smartCardConfig.copy(masterEnabled = it))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmartVisibilityPreset.entries.forEach { preset ->
                            FilledTonalButton(
                                onClick = { controller.updateSmartCardConfig(SmartCardVisibilityConfig.forPreset(preset)) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(preset.label)
                            }
                        }
                    }
                    Text(
                        "Rain threshold: ${state.smartCardConfig.thresholds.rainChancePercent}% • Wind: ${state.smartCardConfig.thresholds.windMph} mph • UV: ${state.smartCardConfig.thresholds.uvIndex}",
                        style = MaterialTheme.typography.labelMedium,
                        color = PixelWarmSand
                    )
                }
            }
        }

        // Community Station Networks (Keyless + DPAPI-encrypted optional API-key networks)
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Community Weather Networks", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Keyless networks work immediately. Optional API-key networks are encrypted at rest with ${DesktopPlatform.secretBackendLabel}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                CommunityNetworkId.entries.forEach { net ->
                    val enabled = net in state.enabledCommunityNetworks
                    val configured = !net.requiresAccount || net in state.configuredCommunityNetworks
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${net.displayName}  (${net.accessBadge})", style = MaterialTheme.typography.titleSmall, color = PixelWarmPeach)
                                Text(net.coverageSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (net.requiresAccount) {
                                OutlinedButton(onClick = {
                                    editingNetwork = net
                                    netPrimaryKey = ""
                                    netSecondaryKey = ""
                                    netKeyError = null
                                }) {
                                    Text(if (configured) "Update Key" else "Setup Key")
                                }
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { controller.toggleCommunityNetwork(net, it) }
                            )
                        }
                    }
                }
            }
        }

        // Personal Weather Station (DPAPI-encrypted)
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Personal Weather Station (PWS)", style = MaterialTheme.typography.titleLarge)
                    Switch(
                        checked = state.pwsConfig.enabled,
                        onCheckedChange = { controller.savePwsConfig(state.pwsConfig.copy(enabled = it), "", "") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PersonalStationProvider.entries.forEach { p ->
                        FilterChip(
                            selected = pwsProvider == p,
                            onClick = { pwsProvider = p },
                            label = { Text(p.shortLabel) }
                        )
                    }
                }
                Text(pwsProvider.setupHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

        // Row: Optional AI (OFF by default) + Privacy / Wipe + Sanitized Diagnostic Log
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Optional AI Assistant (Off by Default)", style = MaterialTheme.typography.titleLarge)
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
                            FilledTonalButton(onClick = {
                                controller.saveAiApiKey(aiKeyInput)
                                aiKeyInput = ""
                            }) { Text("Encrypt & Save Key") }
                            if (state.aiHasApiKey) {
                                OutlinedButton(onClick = { controller.saveAiApiKey("") }) { Text("Remove Key") }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Privacy & Local Data Wipe", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Local path: ${controller.paths.rootDir.absolutePath}\nSecrets: ${DesktopPlatform.secretBackendLabel} • HTTPS-only • Redirects disabled • Zero PII",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { showWipeConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimsonDeep),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Wipe All Local Data & Credentials")
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Software Updates (GitHub Releases)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Installed version: v${state.currentVersion} • Source: github.com/ninjadraogn/SkyPulse",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ToggleRow("Check GitHub for updates on startup", state.autoCheckUpdates, controller::setAutoCheckUpdates)
                    state.updateStatusMessage?.let { msg ->
                        Text(
                            msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.availableUpdate != null) TelemetryMint else PixelWarmSand
                        )
                    }
                    state.availableUpdate?.let { info ->
                        if (info.releaseNotes.isNotBlank()) {
                            Text(
                                info.releaseNotes.take(240),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { controller.checkForUpdates(manual = true) },
                            enabled = !state.isCheckingForUpdates
                        ) {
                            if (state.isCheckingForUpdates) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isCheckingForUpdates) "Checking..." else "Check for Updates")
                        }
                        if (state.availableUpdate != null) {
                            if (state.availableUpdate.assetFor() != null) {
                                Button(
                                    onClick = controller::installAvailableUpdate,
                                    enabled = !state.isInstallingUpdate
                                ) {
                                    Text(
                                        if (state.isInstallingUpdate) "Installing..."
                                        else "Update & Restart (v${state.availableUpdate.latestVersion})"
                                    )
                                }
                            }
                            OutlinedButton(onClick = { controller.openUpdatePage(preferInstallerAsset = false) }) {
                                Text("Release Page")
                            }
                        } else {
                            OutlinedButton(onClick = { controller.openUpdatePage(preferInstallerAsset = false) }) {
                                Text("Releases Page")
                            }
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.weight(1.1f),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sanitized Diagnostic Log (${debugLogs.size})", style = MaterialTheme.typography.titleLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { clipboard.setText(AnnotatedString(AppDebugLogger.exportAsText())) }) { Text("Copy") }
                            TextButton(onClick = AppDebugLogger::clear) { Text("Clear") }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        debugLogs.take(10).forEach { entry ->
                            Text(
                                "[${entry.timestamp}] [${entry.level.tag}] [${entry.category.label}] ${entry.message}",
                                style = MaterialTheme.typography.labelSmall,
                                color = when (entry.level) {
                                    com.example.data.debug.DebugLevel.ERROR -> AlertCrimson
                                    com.example.data.debug.DebugLevel.WARN -> PixelSunGold
                                    com.example.data.debug.DebugLevel.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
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
                    netKeyError?.let { Text(it, color = AlertCrimson, style = MaterialTheme.typography.bodySmall) }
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
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimsonDeep)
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
