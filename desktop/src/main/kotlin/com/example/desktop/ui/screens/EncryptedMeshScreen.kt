package com.example.desktop.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
    val t = LocalSkyPulseTokens.current
    val clipboard = LocalClipboardManager.current
    var selectedCondition by remember { mutableStateOf("Clear") }
    var selectedTempFeel by remember { mutableStateOf("Spot On") }
    var importPacketInput by remember { mutableStateOf("") }
    var importFeedback by remember { mutableStateOf<String?>(null) }
    var passphraseInput by remember { mutableStateOf("") }

    val qrBitmap = remember(state.lastGeneratedMeshPacket) {
        state.lastGeneratedMeshPacket?.let { MeshQrCodeEncoder.encodeToImageBitmap(it, sizePx = 280) }
    }

    Box(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.widthIn(max = 1260.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Encrypted Weather Mesh", style = MaterialTheme.typography.headlineMedium, color = t.textPrimary)
                    SkyPulseBadge(
                        text = "AES-256-GCM • ZERO PII",
                        textColor = t.good,
                        backgroundColor = t.goodSoft,
                        borderColor = t.goodBorder
                    )
                }
                Text(
                    "PBKDF2-HMAC-SHA256 weather check-ins using coarse geographic zones (exact coordinates are never transmitted).",
                    style = MaterialTheme.typography.bodySmall,
                    color = t.textSecondary
                )
            }

            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left: Compose E2EE Check-In + Privacy Zone Controls
                Column(
                    modifier = Modifier.weight(1.2f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SkyPulseSectionTitle(title = "Create Anonymous Check-In")

                            Text("Observed Condition", style = MaterialTheme.typography.labelMedium, color = t.textMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Clear", "Partly Cloudy", "Overcast", "Rain").forEach { cond ->
                                    SkyPulsePill(
                                        label = cond,
                                        selected = selectedCondition == cond,
                                        onClick = { selectedCondition = cond }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Snow", "Fog", "Wind", "Lightning").forEach { cond ->
                                    SkyPulsePill(
                                        label = cond,
                                        selected = selectedCondition == cond,
                                        onClick = { selectedCondition = cond }
                                    )
                                }
                            }

                            Text("Temperature Feel vs Forecast", style = MaterialTheme.typography.labelMedium, color = t.textMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                EncryptedWeatherMeshCrypto.ALLOWED_TEMP_FEELS.forEach { feel ->
                                    SkyPulsePill(
                                        label = feel,
                                        selected = selectedTempFeel == feel,
                                        onClick = { selectedTempFeel = feel }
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
                    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SkyPulseSectionTitle(title = "Zone Precision & Private Circle")
                                SkyPulseBadge(
                                    text = if (state.meshHasPassphrase) "PRIVATE CIRCLE" else "PUBLIC MESH",
                                    textColor = t.good,
                                    backgroundColor = t.goodSoft,
                                    borderColor = t.goodBorder
                                )
                            }

                            val cfg = state.meshSharingConfig
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MeshZonePrecision.entries.forEach { z ->
                                    SkyPulsePill(
                                        label = z.shortLabel,
                                        selected = cfg.zonePrecision == z,
                                        onClick = { controller.updateMeshSharingConfig(cfg.copy(zonePrecision = z)) }
                                    )
                                }
                            }
                            Text(cfg.zonePrecision.privacyNote, style = MaterialTheme.typography.bodySmall, color = t.textSecondary)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = passphraseInput,
                                    onValueChange = { passphraseInput = it },
                                    label = { Text("Optional Private Circle Passphrase (${DesktopPlatform.secretBackendShortLabel})") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(onClick = {
                                    controller.saveMeshPassphrase(passphraseInput)
                                    passphraseInput = ""
                                }) {
                                    Text("Save")
                                }
                                if (state.meshHasPassphrase) {
                                    OutlinedButton(onClick = { controller.saveMeshPassphrase("") }) {
                                        Text("Clear")
                                    }
                                }
                            }
                        }
                    }
                }

                // Right: Offline QR Code + Packet Import + Decrypted Regional Consensus
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SkyPulseSectionTitle(title = "Offline QR & Compact Radio Packet")
                                SkyPulseBadge(
                                    text = "SKYPULSE2",
                                    textColor = t.accentText,
                                    backgroundColor = t.accentSoft,
                                    borderColor = t.accentBorder
                                )
                            }
                            if (qrBitmap != null && state.lastGeneratedMeshPacket != null) {
                                // White contrast matte ensures QR cameras scan cleanly on dark & light themes
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White)
                                        .padding(10.dp)
                                ) {
                                    Image(bitmap = qrBitmap, contentDescription = "Encrypted Mesh QR Code", modifier = Modifier.size(196.dp))
                                }
                                SkyPulseSubCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(10.dp)) {
                                    Text(
                                        state.lastGeneratedMeshPacket.take(64) + "...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = t.accentText
                                    )
                                }
                                Button(
                                    onClick = { clipboard.setText(AnnotatedString(state.lastGeneratedMeshPacket)) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy SKYPULSE2 Packet")
                                }
                            } else {
                                SkyPulseSubCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                                    Text(
                                        "Generate an encrypted check-in on the left to render its offline QR code & radio packet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = t.textMuted
                                    )
                                }
                            }
                        }
                    }

                    // Import Packet
                    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SkyPulseSectionTitle(title = "Import & Verify Peer Packet")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = importPacketInput,
                                    onValueChange = { importPacketInput = it },
                                    placeholder = { Text("Paste SKYPULSE2.... packet") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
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
                                    Text("Verify")
                                }
                            }
                            importFeedback?.let {
                                Text(it, style = MaterialTheme.typography.labelMedium, color = t.accentText)
                            }
                        }
                    }

                    // Decrypted Regional Consensus Summary
                    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SkyPulseSectionTitle(title = "Regional Mesh Snapshot")
                            val snap = state.meshSnapshot
                            if (snap == null) {
                                Text("No local relay packets yet.", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                            } else {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SkyPulseSubCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                                        Text("COARSE CELL", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                                        Text(snap.gridCell.displayLabel, style = MaterialTheme.typography.labelLarge.copy(fontFamily = TelemetryMonoFamily), color = t.textPrimary)
                                    }
                                    SkyPulseSubCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                                        Text("BLIND TAG", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                                        Text(snap.blindCellTagPreview, style = MaterialTheme.typography.labelLarge.copy(fontFamily = TelemetryMonoFamily), color = t.accentText)
                                    }
                                }
                                Text(
                                    "Verified Check-Ins: ${snap.totalRecentCount}  •  Rejected Ciphertexts: ${snap.rejectedCiphertextCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.textSecondary
                                )
                                state.meshConsensus?.let { cons ->
                                    Text(cons.headline, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = t.good)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
