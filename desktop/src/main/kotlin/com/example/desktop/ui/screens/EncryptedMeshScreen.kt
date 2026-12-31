package com.example.desktop.ui.screens

import androidx.compose.foundation.Image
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
import com.example.data.mesh.*
import com.example.desktop.platform.DesktopPlatform
import com.example.desktop.state.SkyPulseDesktopController
import com.example.desktop.state.SkyPulseDesktopUiState
import com.example.desktop.ui.theme.*

@Composable
fun EncryptedMeshScreen(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val clipboard = LocalClipboardManager.current
    var selectedCondition by remember { mutableStateOf("Clear") }
    var selectedTempFeel by remember { mutableStateOf("Spot On") }
    var importPacketInput by remember { mutableStateOf("") }
    var importFeedback by remember { mutableStateOf<String?>(null) }
    var passphraseInput by remember { mutableStateOf("") }

    val qrBitmap = remember(state.lastGeneratedMeshPacket) {
        state.lastGeneratedMeshPacket?.let { MeshQrCodeEncoder.encodeToImageBitmap(it, sizePx = 280) }
    }

    Row(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Left: Compose E2EE Weather Check-In + Privacy Zone Controls
        Column(
            modifier = Modifier.weight(1.2f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Encrypted Weather Mesh (E2EE)", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Zero-PII AES-256-GCM + PBKDF2-HMAC-SHA256 weather check-ins with coarse geographic zones (exact coordinates are never transmitted).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Check-in Composer
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Create Anonymous Check-In", style = MaterialTheme.typography.titleLarge)

                    Text("Observed Condition", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Clear", "Partly Cloudy", "Overcast", "Rain", "Snow", "Fog", "Wind", "Lightning").take(4).forEach { cond ->
                            FilterChip(
                                selected = selectedCondition == cond,
                                onClick = { selectedCondition = cond },
                                label = { Text(cond) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Snow", "Fog", "Wind", "Lightning").forEach { cond ->
                            FilterChip(
                                selected = selectedCondition == cond,
                                onClick = { selectedCondition = cond },
                                label = { Text(cond) }
                            )
                        }
                    }

                    Text("Temperature Feel vs Forecast", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EncryptedWeatherMeshCrypto.ALLOWED_TEMP_FEELS.forEach { feel ->
                            FilterChip(
                                selected = selectedTempFeel == feel,
                                onClick = { selectedTempFeel = feel },
                                label = { Text(feel) }
                            )
                        }
                    }

                    Button(
                        onClick = { controller.createMeshCheckIn(selectedCondition, selectedTempFeel) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Encrypt & Generate SKYPULSE2 Packet + QR")
                    }
                }
            }

            // Coarse Zone Precision & Private Circle Passphrase
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Zone Precision & Private Circle", style = MaterialTheme.typography.titleLarge)
                    val cfg = state.meshSharingConfig
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MeshZonePrecision.entries.forEach { z ->
                            FilterChip(
                                selected = cfg.zonePrecision == z,
                                onClick = { controller.updateMeshSharingConfig(cfg.copy(zonePrecision = z)) },
                                label = { Text(z.shortLabel) }
                            )
                        }
                    }
                    Text(cfg.zonePrecision.privacyNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    OutlinedTextField(
                        value = passphraseInput,
                        onValueChange = { passphraseInput = it },
                        label = { Text("Optional Private Circle Passphrase (${DesktopPlatform.secretBackendShortLabel})") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            controller.saveMeshPassphrase(passphraseInput)
                            passphraseInput = ""
                        }) {
                            Text("Save Passphrase")
                        }
                        if (state.meshHasPassphrase) {
                            OutlinedButton(onClick = { controller.saveMeshPassphrase("") }) {
                                Text("Clear (Use Public Mesh)")
                            }
                        }
                    }
                    Text(
                        if (state.meshHasPassphrase) "Mode: Private Circle (encrypted passphrase active)"
                        else "Mode: Public Regional Mesh (open community key)",
                        style = MaterialTheme.typography.labelMedium,
                        color = TelemetryMint
                    )
                }
            }
        }

        // Right: Offline QR Code + Packet Import + Decrypted Regional Consensus
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // QR & Portable Packet Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Offline QR & Compact Radio Packet", style = MaterialTheme.typography.titleLarge)
                    if (qrBitmap != null && state.lastGeneratedMeshPacket != null) {
                        Image(bitmap = qrBitmap, contentDescription = "Encrypted Mesh QR Code", modifier = Modifier.size(210.dp))
                        Text(
                            state.lastGeneratedMeshPacket.take(54) + "...",
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelWarmSand
                        )
                        FilledTonalButton(onClick = {
                            clipboard.setText(AnnotatedString(state.lastGeneratedMeshPacket))
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy SKYPULSE2 Packet")
                        }
                    } else {
                        Text("Generate a check-in on the left to render its offline QR code.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Import Packet
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Import & Verify Peer Packet", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = importPacketInput,
                        onValueChange = { importPacketInput = it },
                        placeholder = { Text("Paste SKYPULSE2.... packet") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        val ok = controller.importMeshPacket(importPacketInput)
                        importFeedback = if (ok) {
                            importPacketInput = ""
                            "Verified GCM tag & decrypted packet!"
                        } else {
                            "Rejected: tampered, expired, wrong zone, or mismatched passphrase."
                        }
                    }) {
                        Text("Verify & Import")
                    }
                    importFeedback?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = PixelWarmPeach)
                    }
                }
            }

            // Decrypted Regional Consensus Summary
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Regional Mesh Snapshot", style = MaterialTheme.typography.titleLarge)
                    val snap = state.meshSnapshot
                    if (snap == null) {
                        Text("No local relay packets yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Coarse Cell: ${snap.gridCell.displayLabel}  •  Blind Tag: ${snap.blindCellTagPreview}", style = MaterialTheme.typography.labelMedium, color = PixelWarmSand)
                        Text("Verified Check-Ins: ${snap.totalRecentCount}  •  Rejected Ciphertexts: ${snap.rejectedCiphertextCount}", style = MaterialTheme.typography.bodySmall)
                        state.meshConsensus?.let { cons ->
                            Text(cons.headline, style = MaterialTheme.typography.titleSmall, color = TelemetryMint)
                        }
                    }
                }
            }
        }
    }
}
