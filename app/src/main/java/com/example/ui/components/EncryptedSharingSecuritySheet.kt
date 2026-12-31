package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.mesh.EncryptedWeatherMeshCrypto
import com.example.data.mesh.MeshConsensusEngine
import com.example.data.mesh.MeshSharingConfig
import com.example.data.mesh.RegionalMeshSnapshot
import com.example.data.mesh.TransportHealthCheck
import com.example.data.weather.GroundTruthReport
import com.example.data.weather.WeatherBundle
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncryptedSharingSecuritySheet(
    isSignedIn: Boolean,
    encryptedMeshEnabled: Boolean,
    meshSharingConfig: MeshSharingConfig = MeshSharingConfig(),
    hasCirclePassphrase: Boolean,
    regionalMeshSnapshot: RegionalMeshSnapshot?,
    activeLocalReport: GroundTruthReport?,
    activeBundle: WeatherBundle? = null,
    meshSyncError: String?,
    lastDispatchSummary: String? = null,
    transportHealthChecks: List<TransportHealthCheck> = emptyList(),
    isRunningDiagnostics: Boolean = false,
    pendingRelayPacketCount: Int = 0,
    isReRelayingPackets: Boolean = false,
    onRunDiagnostics: () -> Unit = {},
    onReRelayPackets: () -> Unit = {},
    onToggleEncryptedMesh: (Boolean) -> Unit,
    onUpdateMeshSharingConfig: (MeshSharingConfig) -> Unit = {},
    onSaveCirclePassphrase: (String) -> Unit,
    onClearCirclePassphrase: () -> Unit,
    onGeneratePortablePacket: (
        conditionLabel: String,
        tempFeelDelta: String,
        windEstimate: String?,
        visibilityEstimate: String?
    ) -> String,
    onImportPortablePacket: (String) -> Boolean,
    onSignInWithGoogle: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var passphraseDraft by remember { mutableStateOf("") }
    var importPacketDraft by remember { mutableStateOf("") }
    var showQrPacket by remember { mutableStateOf<String?>(null) }
    var showSetupWalkthrough by remember { mutableStateOf(false) }

    val activeMediums = meshSharingConfig.activeMediumBadges(isSignedIn)
    val zoneShort = meshSharingConfig.zonePrecision.shortLabel
    val consensusResult = remember(regionalMeshSnapshot, activeBundle) {
        MeshConsensusEngine.evaluate(regionalMeshSnapshot, activeBundle)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated,
        sheetMaxWidth = 880.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            val useTwoColumns = maxWidth >= 680.dp

            val masterToggleCard: @Composable () -> Unit = {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(
                        1.dp,
                        if (encryptedMeshEnabled) Color(0xFF34D399).copy(alpha = 0.5f)
                        else Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Opt In to Encrypted Weather Sharing",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (encryptedMeshEnabled) {
                                        "Active on ${activeMediums.joinToString(" + ")} • $zoneShort zone • No Google account needed."
                                    } else {
                                        "Off by default — your weather check-ins stay strictly private on this device."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.74f)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = encryptedMeshEnabled,
                                onCheckedChange = onToggleEncryptedMesh,
                                modifier = Modifier.testTag("opt_in_encrypted_mesh_switch")
                            )
                        }

                        if (!meshSyncError.isNullOrBlank()) {
                            Text(
                                text = meshSyncError,
                                style = MaterialTheme.typography.bodySmall,
                                color = PixelCoralAlert
                            )
                        }
                    }
                }
            }

            val fingerprintCard: @Composable () -> Unit = {
                if (regionalMeshSnapshot != null) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = PixelCardBlack,
                        border = BorderStroke(1.dp, PixelRainBlue.copy(alpha = 0.32f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = PixelRainBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "ACTIVE ANONYMIZED CELL FINGERPRINT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PixelRainBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Coarse Grid: ${regionalMeshSnapshot.gridCell.displayLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f),
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Blind Tag: ${regionalMeshSnapshot.blindCellTagPreview}  •  6h Epoch #${regionalMeshSnapshot.activeEpochBucket}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Fields: ${meshSharingConfig.sharedFieldsSummary()}  •  ${regionalMeshSnapshot.totalRecentCount} verified report(s) in last ${meshSharingConfig.reportLifetime.shortLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF34D399)
                            )
                            if (regionalMeshSnapshot.reports.isNotEmpty()) {
                                val sources = regionalMeshSnapshot.reports
                                    .map { it.sourceTransport }
                                    .distinct()
                                    .joinToString(", ")
                                Text(
                                    text = "Received via: $sources",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            }
                        }
                    }
                }
            }

            val passphraseCard: @Composable () -> Unit = {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(
                        1.dp,
                        if (hasCirclePassphrase) PixelWarmPeach.copy(alpha = 0.45f)
                        else Color.White.copy(alpha = 0.12f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Key,
                                    contentDescription = null,
                                    tint = PixelWarmPeach,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Private Circle Passphrase (Optional)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (hasCirclePassphrase) {
                                TextButton(
                                    onClick = {
                                        passphraseDraft = ""
                                        onClearCirclePassphrase()
                                    },
                                    modifier = Modifier.testTag("clear_circle_passphrase_button")
                                ) {
                                    Text("Remove", color = PixelCoralAlert)
                                }
                            }
                        }

                        Text(
                            text = if (hasCirclePassphrase) {
                                "Locked in Android Keystore. Only people with your exact passphrase can derive the blind topic or decrypt reports — recommended whenever using the ~1 km zone."
                            } else {
                                "Leave blank for the open regional mesh, or set a shared passphrase so only your trusted group can locate and decrypt reports across all mediums."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.74f),
                            lineHeight = 17.sp
                        )

                        OutlinedTextField(
                            value = passphraseDraft,
                            onValueChange = { passphraseDraft = it.take(80) },
                            placeholder = {
                                Text(
                                    if (hasCirclePassphrase) "Enter new passphrase to rotate key..."
                                    else "Optional shared group passphrase (min 8 chars)"
                                )
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("circle_passphrase_input")
                        )

                        OutlinedButton(
                            onClick = {
                                onSaveCirclePassphrase(passphraseDraft)
                                passphraseDraft = ""
                            },
                            enabled = passphraseDraft.trim().length >= 8,
                            shape = RoundedCornerShape(100.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_circle_passphrase_button")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Lock Passphrase in Android Keystore")
                        }
                    }
                }
            }

            val packetBridgeCard: @Composable () -> Unit = {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = null,
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Compact Packet Bridge (Share / Sideband / LoRa)",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Exports a compact AES-256-GCM SKYPULSE2 packet (~${EncryptedWeatherMeshCrypto.estimateCompactPacketByteLength(meshSharingConfig)} B) for Sideband/LXMF, Meshtastic BLE/USB companion apps, Signal, or SMS. Accepts both SKYPULSE2 and legacy SKYPULSE1 packets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.74f),
                            lineHeight = 17.sp
                        )

                        if (activeLocalReport != null) {
                            Button(
                                onClick = {
                                    val packet = onGeneratePortablePacket(
                                        activeLocalReport.conditionLabel,
                                        activeLocalReport.tempFeelDelta,
                                        if (meshSharingConfig.shareWindEstimate) activeLocalReport.windEstimate else null,
                                        if (meshSharingConfig.shareVisibilityEstimate) activeLocalReport.visibilityEstimate else null
                                    )
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Encrypted SkyPulse $zoneShort Weather Packet")
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Encrypted SkyPulse $zoneShort weather report (paste into SkyPulse -> Encrypted Sharing or relay via Sideband/Meshtastic):\n$packet"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share Encrypted Weather Packet"))
                                },
                                shape = RoundedCornerShape(100.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PixelWarmSand,
                                    contentColor = Color(0xFF28180C)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("share_account_free_packet_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Share \"${activeLocalReport.conditionLabel}\" ($zoneShort SKYPULSE2)",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    showQrPacket = onGeneratePortablePacket(
                                        activeLocalReport.conditionLabel,
                                        activeLocalReport.tempFeelDelta,
                                        if (meshSharingConfig.shareWindEstimate) activeLocalReport.windEstimate else null,
                                        if (meshSharingConfig.shareVisibilityEstimate) activeLocalReport.visibilityEstimate else null
                                    )
                                },
                                shape = RoundedCornerShape(100.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("show_offline_qr_button")
                            ) {
                                Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Show Offline QR Code (No Internet Needed)")
                            }
                        } else {
                            Text(
                                text = "Log a weather check-in first to export an encrypted packet.",
                                style = MaterialTheme.typography.labelSmall,
                                color = PixelWarmPeach
                            )
                        }

                        OutlinedTextField(
                            value = importPacketDraft,
                            onValueChange = { importPacketDraft = it.take(1200) },
                            placeholder = { Text("Paste SKYPULSE2... or SKYPULSE1... packet") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_encrypted_packet_input")
                        )

                        OutlinedButton(
                            onClick = {
                                if (onImportPortablePacket(importPacketDraft)) {
                                    importPacketDraft = ""
                                }
                            },
                            enabled = importPacketDraft.contains("SKYPULSE2.") || importPacketDraft.contains("SKYPULSE1."),
                            shape = RoundedCornerShape(100.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("verify_import_packet_button")
                        ) {
                            Text("Verify & Decrypt Nearby Packet")
                        }
                    }
                }
            }

            val securityOverviewCard: @Composable () -> Unit = {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Security & Anonymization Architecture",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        SecuritySpecBullet(
                            title = "1. Authenticated AES-256-GCM + AAD",
                            detail = "Every report is encrypted on-device with a unique 256-bit key (100k-round PBKDF2-HMAC-SHA256 + per-report 128-bit salt HKDF) and a fresh 96-bit SecureRandom nonce. Associated Data binds ciphertext to its blind zone tag and 6-hour epoch."
                        )
                        SecuritySpecBullet(
                            title = "2. Customizable Spatial Anonymization",
                            detail = "Exact GPS coordinates are discarded before encryption. Pick ~1 km (best with a Circle Passphrase), ~5 km, ~11 km, or ~25 km grid snapping."
                        )
                        SecuritySpecBullet(
                            title = "3. Reticulum-Style Medium Independence",
                            detail = "Identical compact SKYPULSE2 packets (<228 B) travel across HTTPS relays, local Wi-Fi multicast, Reticulum TCP/HDLC (rnsd), Meshtastic LoRa TCP, and share sheets — zero Google account required."
                        )
                        SecuritySpecBullet(
                            title = "4. Strict HTTPS & Zero PII",
                            detail = "Public relays strictly require HTTPS (cleartext HTTP is blocked app-wide). Payloads allowlist only selected weather enums and fuzzed timestamps — no usernames, emails, device IDs, or free text."
                        )
                        SecuritySpecBullet(
                            title = "5. Hardware-Backed Keystore (Zero Backup)",
                            detail = "Optional Private Circle passphrases are encrypted locally via AndroidKeyStore AES-256-GCM and excluded from cloud backups."
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.EnhancedEncryption,
                        contentDescription = null,
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Encrypted Weather Sharing",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Account-Free • Multi-Medium • AES-256-GCM • $zoneShort Zone",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF34D399)
                        )
                    }
                }

                MeshConsensusBannerCard(consensus = consensusResult)

                OutlinedButton(
                    onClick = { showSetupWalkthrough = true },
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_mesh_walkthrough_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reticulum & Meshtastic Setup Guide")
                }

                if (useTwoColumns) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            masterToggleCard()
                            fingerprintCard()
                            MeshDataPrivacyCustomizerCard(
                                config = meshSharingConfig,
                                hasCirclePassphrase = hasCirclePassphrase,
                                onUpdateConfig = onUpdateMeshSharingConfig
                            )
                            passphraseCard()
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            MeshMultiMediumSelectorCard(
                                config = meshSharingConfig,
                                isSignedIn = isSignedIn,
                                lastDispatchSummary = lastDispatchSummary,
                                onUpdateConfig = onUpdateMeshSharingConfig,
                                onSignInWithGoogle = onSignInWithGoogle
                            )
                            MeshHealthAndRelayCard(
                                healthChecks = transportHealthChecks,
                                isRunningDiagnostics = isRunningDiagnostics,
                                pendingRelayPacketCount = pendingRelayPacketCount,
                                isReRelayingPackets = isReRelayingPackets,
                                onRunDiagnostics = onRunDiagnostics,
                                onReRelayPackets = onReRelayPackets
                            )
                            packetBridgeCard()
                            securityOverviewCard()
                        }
                    }
                } else {
                    masterToggleCard()
                    fingerprintCard()
                    MeshDataPrivacyCustomizerCard(
                        config = meshSharingConfig,
                        hasCirclePassphrase = hasCirclePassphrase,
                        onUpdateConfig = onUpdateMeshSharingConfig
                    )
                    MeshMultiMediumSelectorCard(
                        config = meshSharingConfig,
                        isSignedIn = isSignedIn,
                        lastDispatchSummary = lastDispatchSummary,
                        onUpdateConfig = onUpdateMeshSharingConfig,
                        onSignInWithGoogle = onSignInWithGoogle
                    )
                    MeshHealthAndRelayCard(
                        healthChecks = transportHealthChecks,
                        isRunningDiagnostics = isRunningDiagnostics,
                        pendingRelayPacketCount = pendingRelayPacketCount,
                        isReRelayingPackets = isReRelayingPackets,
                        onRunDiagnostics = onRunDiagnostics,
                        onReRelayPackets = onReRelayPackets
                    )
                    passphraseCard()
                    packetBridgeCard()
                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                    securityOverviewCard()
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    val qrPayload = showQrPacket
    if (qrPayload != null) {
        MeshOfflineQrShareDialog(
            packet = qrPayload,
            conditionLabel = activeLocalReport?.conditionLabel ?: "Weather",
            zoneLabel = zoneShort,
            onDismiss = { showQrPacket = null }
        )
    }

    if (showSetupWalkthrough) {
        MeshSetupWalkthroughSheet(onDismiss = { showSetupWalkthrough = false })
    }
}

@Composable
private fun SecuritySpecBullet(title: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = PixelWarmPeach,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.78f),
            lineHeight = 17.sp
        )
    }
}
