package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.mesh.MeshConsensusResult
import com.example.data.mesh.MeshConsensusStatus
import com.example.data.mesh.MeshQrCodeEncoder
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand

@Composable
fun MeshConsensusBannerCard(
    consensus: MeshConsensusResult,
    modifier: Modifier = Modifier
) {
    val accent = when (consensus.status) {
        MeshConsensusStatus.STRONG_MATCH -> Color(0xFF34D399)
        MeshConsensusStatus.PARTIAL_MATCH -> PixelWarmPeach
        MeshConsensusStatus.DIVERGES -> PixelCoralAlert
        MeshConsensusStatus.NO_REPORTS -> PixelRainBlue
    }
    val icon = when (consensus.status) {
        MeshConsensusStatus.STRONG_MATCH -> Icons.Filled.CheckCircle
        MeshConsensusStatus.DIVERGES -> Icons.Filled.WarningAmber
        else -> Icons.AutoMirrored.Filled.CompareArrows
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("mesh_consensus_banner")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = consensus.status.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                    if (consensus.totalReports > 0) {
                        Text(
                            text = "${consensus.agreementPercent}% match",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                Text(
                    text = consensus.headline,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = consensus.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
fun MeshOfflineQrShareDialog(
    packet: String,
    conditionLabel: String,
    zoneLabel: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val qrBitmap = remember(packet) {
        MeshQrCodeEncoder.encodeToBitmap(packet, sizePx = 560)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = null,
                    tint = Color(0xFF34D399)
                )
                Text("Offline Encrypted QR", color = Color.White)
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "\"$conditionLabel\" • $zoneLabel zone • ${packet.toByteArray().size} B SKYPULSE2",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF34D399),
                    fontFamily = FontFamily.Monospace
                )

                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Offline QR code for encrypted weather report",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Text(
                        text = "Packet exceeded QR display limit — use Copy or Share instead.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PixelCoralAlert
                    )
                }

                Text(
                    text = "Zero internet, Bluetooth, or Google account required. Any nearby device can scan this QR with its stock camera to copy the ciphertext and paste it into SkyPulse.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.76f),
                    lineHeight = 16.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            context.getSystemService(android.content.ClipboardManager::class.java)
                                ?.setPrimaryClip(android.content.ClipData.newPlainText("SkyPulse Mesh Packet", packet))
                        },
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("qr_copy_packet_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, packet)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Encrypted Packet"))
                        },
                        shape = RoundedCornerShape(100.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PixelWarmSand,
                            contentColor = Color(0xFF28180C)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("qr_share_packet_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = PixelWarmPeach)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeshSetupWalkthroughSheet(
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated,
        sheetMaxWidth = 760.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Hub,
                    contentDescription = null,
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(26.dp)
                )
                Column {
                    Text(
                        text = "Reticulum & Meshtastic Setup Guide",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Send the same encrypted SKYPULSE2 packets over internet, Wi-Fi, or radio",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            WalkthroughStepCard(
                icon = Icons.Filled.Wifi,
                tint = Color(0xFF34D399),
                title = "1. Local Wi-Fi Multicast (Zero Setup)",
                steps = "Keep Reticulum LAN UDP enabled. Devices on the same home, camp, or emergency router exchange encrypted packets automatically with no internet or account."
            )

            WalkthroughStepCard(
                icon = Icons.Filled.Router,
                tint = PixelRainBlue,
                title = "2. Reticulum Node / Sideband (TCP/HDLC)",
                steps = "Run rnsd with a TCPServerInterface on a Raspberry Pi, laptop, or Termux node. Enter its LAN IP (e.g. 192.168.1.50) and port 4242, then tap Run Live Transport Test. Packets also paste cleanly into Sideband / LXMF."
            )

            WalkthroughStepCard(
                icon = Icons.Filled.Hub,
                tint = PixelWarmPeach,
                title = "3. Meshtastic LoRa Radio (TCP Bridge)",
                steps = "Connect your Meshtastic radio to the same Wi-Fi network (or use the Meshtastic app's TCP bridge). Enter its LAN IP and port 4403. SkyPulse keeps packets compact under LoRa's 228-byte limit."
            )

            WalkthroughStepCard(
                icon = Icons.Filled.Lock,
                tint = Color(0xFF34D399),
                title = "4. Private Circle Safety Tip (~1 km Zones)",
                steps = "When narrowing your zone to ~1 km for block-level accuracy, lock a shared Circle Passphrase (8+ chars) in Android Keystore so only your group can decrypt or locate the blind cell tag."
            )

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PixelWarmPeach,
                    contentColor = Color(0xFF28180C)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("mesh_walkthrough_done_button")
            ) {
                Text("Got It", fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun WalkthroughStepCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    steps: String
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = steps,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    lineHeight = 17.sp
                )
            }
        }
    }
}
