package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.mesh.EncryptedWeatherMeshCrypto
import com.example.data.mesh.MeshReportLifetime
import com.example.data.mesh.MeshSharingConfig
import com.example.data.mesh.MeshTimeFuzzing
import com.example.data.mesh.MeshZonePrecision
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeshDataPrivacyCustomizerCard(
    config: MeshSharingConfig,
    hasCirclePassphrase: Boolean,
    onUpdateConfig: (MeshSharingConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val estimatedBytes = remember(config) {
        EncryptedWeatherMeshCrypto.estimateCompactPacketByteLength(config)
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, PixelRainBlue.copy(alpha = 0.32f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = PixelRainBlue,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Customize Shared Data & Zone Size",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Packet estimate: ~$estimatedBytes B (fits LoRa 228 B limit)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF34D399),
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            // Zone Precision selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Area Zone Radius",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.9f),
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MeshZonePrecision.entries.forEach { precision ->
                        FilterChip(
                            selected = config.zonePrecision == precision,
                            onClick = { onUpdateConfig(config.copy(zonePrecision = precision)) },
                            label = { Text(precision.shortLabel) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("zone_precision_${precision.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = buildString {
                        append(config.zonePrecision.detailLabel)
                        append(" — ")
                        append(config.zonePrecision.privacyNote)
                        if (config.zonePrecision == MeshZonePrecision.KM_1 && !hasCirclePassphrase) {
                            append(" Tip: add a Circle Passphrase below before using ~1 km publicly.")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (config.zonePrecision == MeshZonePrecision.KM_1 && !hasCirclePassphrase) {
                        PixelWarmPeach
                    } else {
                        Color.White.copy(alpha = 0.72f)
                    },
                    lineHeight = 16.sp
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // Optional Weather Fields
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Included Weather Fields",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.9f),
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = true,
                        onClick = {},
                        enabled = false,
                        label = { Text("Condition (Required)") },
                        modifier = Modifier.height(48.dp)
                    )
                    FilterChip(
                        selected = config.shareTempFeel,
                        onClick = { onUpdateConfig(config.copy(shareTempFeel = !config.shareTempFeel)) },
                        label = { Text("Temp Feel") },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("field_toggle_temp_feel")
                    )
                    FilterChip(
                        selected = config.shareWindEstimate,
                        onClick = { onUpdateConfig(config.copy(shareWindEstimate = !config.shareWindEstimate)) },
                        label = { Text("Wind Level") },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("field_toggle_wind")
                    )
                    FilterChip(
                        selected = config.shareVisibilityEstimate,
                        onClick = { onUpdateConfig(config.copy(shareVisibilityEstimate = !config.shareVisibilityEstimate)) },
                        label = { Text("Visibility") },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("field_toggle_visibility")
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // Time Fuzzing & Expiry
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Timestamp Fuzzing (Anti-Correlation)",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.9f),
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MeshTimeFuzzing.entries.forEach { fuzz ->
                        FilterChip(
                            selected = config.timeFuzzing == fuzz,
                            onClick = { onUpdateConfig(config.copy(timeFuzzing = fuzz)) },
                            label = { Text(fuzz.shortLabel) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("time_fuzz_${fuzz.intervalMinutes}m")
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Report Expiry Window",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.9f),
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MeshReportLifetime.entries.forEach { lifetime ->
                        FilterChip(
                            selected = config.reportLifetime == lifetime,
                            onClick = { onUpdateConfig(config.copy(reportLifetime = lifetime)) },
                            label = { Text(lifetime.shortLabel) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("report_expiry_${lifetime.hours}h")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MeshMultiMediumSelectorCard(
    config: MeshSharingConfig,
    isSignedIn: Boolean,
    lastDispatchSummary: String?,
    onUpdateConfig: (MeshSharingConfig) -> Unit,
    onSignInWithGoogle: () -> Unit,
    modifier: Modifier = Modifier
) {
    var relayUrlDraft by remember(config.openRelayBaseUrl) { mutableStateOf(config.openRelayBaseUrl) }
    var rnsHostDraft by remember(config.reticulumTcpHost) { mutableStateOf(config.reticulumTcpHost) }
    var rnsPortDraft by remember(config.reticulumTcpPort) { mutableStateOf(config.reticulumTcpPort.toString()) }
    var loraHostDraft by remember(config.meshtasticTcpHost) { mutableStateOf(config.meshtasticTcpHost) }
    var loraPortDraft by remember(config.meshtasticTcpPort) { mutableStateOf(config.meshtasticTcpPort.toString()) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Hub,
                    contentDescription = null,
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Multi-Medium Transports (Reticulum-Style)",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Send the exact same AES-256-GCM packet over Internet, Wi-Fi, Reticulum, and LoRa simultaneously.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                        lineHeight = 16.sp
                    )
                }
            }

            if (!lastDispatchSummary.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF102820),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Last fan-out: $lastDispatchSummary",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF6EE7B7),
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // 1. Open HTTPS Pub-Sub Relay
            MediumToggleRow(
                icon = Icons.Filled.Public,
                title = "Open HTTPS Pub-Sub Relay",
                badge = "No Account",
                subtitle = "Blind topic relay over HTTPS (default ntfy.sh or your own HTTPS server). Polls every 45s.",
                checked = config.openRelayEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(openRelayEnabled = it)) },
                testTag = "medium_toggle_https_relay"
            )
            if (config.openRelayEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = relayUrlDraft,
                        onValueChange = { relayUrlDraft = it.take(180) },
                        label = { Text("HTTPS Relay URL") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_relay_url_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val sanitized = MeshSharingConfig.sanitizeHttpsBaseUrl(relayUrlDraft)
                                ?: MeshSharingConfig.DEFAULT_OPEN_RELAY_URL
                            relayUrlDraft = sanitized
                            onUpdateConfig(config.copy(openRelayBaseUrl = sanitized))
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Apply")
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 2. Reticulum LAN UDP Multicast
            MediumToggleRow(
                icon = Icons.Filled.Wifi,
                title = "Reticulum LAN UDP Multicast",
                badge = "No Internet",
                subtitle = "Local Wi-Fi multicast (239.255.77.83:42420). Shares directly with nearby devices on the same network.",
                checked = config.reticulumLanEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(reticulumLanEnabled = it)) },
                testTag = "medium_toggle_rns_lan"
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 3. Reticulum TCP/HDLC Transport Node (rnsd)
            MediumToggleRow(
                icon = Icons.Filled.Router,
                title = "Reticulum TCP/HDLC Node (rnsd)",
                badge = "LoRa / I2P",
                subtitle = "Connects to your Reticulum node (HDLC framing) to bridge RNode LoRa, packet radio, or I2P.",
                checked = config.reticulumTcpEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(reticulumTcpEnabled = it)) },
                testTag = "medium_toggle_rns_tcp"
            )
            if (config.reticulumTcpEnabled || rnsHostDraft.isNotBlank()) {
                NodeHostPortRow(
                    host = rnsHostDraft,
                    port = rnsPortDraft,
                    hostHint = "rnsd host / LAN IP",
                    defaultPort = MeshSharingConfig.DEFAULT_RETICULUM_TCP_PORT,
                    onHostChange = { rnsHostDraft = it.take(128) },
                    onPortChange = { rnsPortDraft = it.filter(Char::isDigit).take(5) },
                    onSave = {
                        val cleanHost = MeshSharingConfig.sanitizeHost(rnsHostDraft)
                        val cleanPort = rnsPortDraft.toIntOrNull()?.coerceIn(1, 65535)
                            ?: MeshSharingConfig.DEFAULT_RETICULUM_TCP_PORT
                        rnsHostDraft = cleanHost
                        rnsPortDraft = cleanPort.toString()
                        onUpdateConfig(
                            config.copy(
                                reticulumTcpHost = cleanHost,
                                reticulumTcpPort = cleanPort,
                                reticulumTcpEnabled = cleanHost.isNotBlank()
                            )
                        )
                    },
                    hostTag = "rns_tcp_host_input"
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 4. Meshtastic LoRa TCP Node
            MediumToggleRow(
                icon = Icons.Filled.Radio,
                title = "Meshtastic LoRa TCP Node",
                badge = "Off-Grid RF",
                subtitle = "Broadcasts compact SKYPULSE2 (<228 B) packets over a Meshtastic Wi-Fi/TCP radio bridge (:4403).",
                checked = config.meshtasticTcpEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(meshtasticTcpEnabled = it)) },
                testTag = "medium_toggle_meshtastic"
            )
            if (config.meshtasticTcpEnabled || loraHostDraft.isNotBlank()) {
                NodeHostPortRow(
                    host = loraHostDraft,
                    port = loraPortDraft,
                    hostHint = "Meshtastic IP (e.g. 192.168.4.1)",
                    defaultPort = MeshSharingConfig.DEFAULT_MESHTASTIC_TCP_PORT,
                    onHostChange = { loraHostDraft = it.take(128) },
                    onPortChange = { loraPortDraft = it.filter(Char::isDigit).take(5) },
                    onSave = {
                        val cleanHost = MeshSharingConfig.sanitizeHost(loraHostDraft)
                        val cleanPort = loraPortDraft.toIntOrNull()?.coerceIn(1, 65535)
                            ?: MeshSharingConfig.DEFAULT_MESHTASTIC_TCP_PORT
                        loraHostDraft = cleanHost
                        loraPortDraft = cleanPort.toString()
                        onUpdateConfig(
                            config.copy(
                                meshtasticTcpHost = cleanHost,
                                meshtasticTcpPort = cleanPort,
                                meshtasticTcpEnabled = cleanHost.isNotBlank()
                            )
                        )
                    },
                    hostTag = "meshtastic_host_input"
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 5. Optional Google Cloud Firestore Relay
            MediumToggleRow(
                icon = Icons.Filled.CloudQueue,
                title = "Google Cloud Firestore Relay",
                badge = "Optional",
                subtitle = "Adds real-time Firestore sync alongside your account-free mediums (uses Google Sign-In strictly as anti-spam).",
                checked = config.googleCloudRelayEnabled && isSignedIn,
                onCheckedChange = { checked ->
                    if (checked && !isSignedIn) {
                        onSignInWithGoogle()
                    } else {
                        onUpdateConfig(config.copy(googleCloudRelayEnabled = checked))
                    }
                },
                testTag = "medium_toggle_cloud_relay"
            )
        }
    }
}

@Composable
private fun MediumToggleRow(
    icon: ImageVector,
    title: String,
    badge: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) Color(0xFF34D399) else Color.White.copy(alpha = 0.5f),
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = Color.White.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = PixelWarmPeach,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f),
                lineHeight = 15.sp
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun NodeHostPortRow(
    host: String,
    port: String,
    hostHint: String,
    defaultPort: Int,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onSave: () -> Unit,
    hostTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = host,
            onValueChange = onHostChange,
            placeholder = { Text(hostHint) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .weight(1f)
                .testTag(hostTag)
        )
        OutlinedTextField(
            value = port,
            onValueChange = onPortChange,
            placeholder = { Text("$defaultPort") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.width(86.dp)
        )
        OutlinedButton(
            onClick = onSave,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.height(48.dp)
        ) {
            Text("Save")
        }
    }
}
