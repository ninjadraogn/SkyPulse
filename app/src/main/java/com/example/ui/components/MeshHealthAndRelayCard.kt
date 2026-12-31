package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.automirrored.filled.ForwardToInbox
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.mesh.TransportHealthCheck
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach

@Composable
fun MeshHealthAndRelayCard(
    healthChecks: List<TransportHealthCheck>,
    isRunningDiagnostics: Boolean,
    pendingRelayPacketCount: Int,
    isReRelayingPackets: Boolean,
    onRunDiagnostics: () -> Unit,
    onReRelayPackets: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, PixelRainBlue.copy(alpha = 0.35f)),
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
                    imageVector = Icons.Filled.MonitorHeart,
                    contentDescription = null,
                    tint = PixelRainBlue,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Transport Diagnostics & Relay Cache",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Test TLS/UDP/TCP reachability or re-relay cached encrypted packets across mediums.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                        lineHeight = 16.sp
                    )
                }
            }

            OutlinedButton(
                onClick = onRunDiagnostics,
                enabled = !isRunningDiagnostics,
                shape = RoundedCornerShape(100.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("run_mesh_diagnostics_button")
            ) {
                if (isRunningDiagnostics) {
                    CircularProgressIndicator(
                        color = PixelRainBlue,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isRunningDiagnostics) "Probing Active Transports..." else "Run Live Transport Test")
            }

            if (healthChecks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    healthChecks.forEach { check ->
                        val icon = when {
                            !check.isEnabled -> Icons.Filled.PauseCircleOutline
                            check.isReachable -> Icons.Filled.CheckCircle
                            else -> Icons.Filled.ErrorOutline
                        }
                        val tint = when {
                            !check.isEnabled -> Color.White.copy(alpha = 0.42f)
                            check.isReachable -> Color(0xFF34D399)
                            else -> PixelCoralAlert
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = check.mediumName,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = if (check.isEnabled) 0.92f else 0.55f),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = check.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ForwardToInbox,
                    contentDescription = null,
                    tint = PixelWarmPeach,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Store-and-Forward Relay Cache",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$pendingRelayPacketCount opaque encrypted packet(s) cached for cross-medium bridging.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
            }

            OutlinedButton(
                onClick = onReRelayPackets,
                enabled = !isReRelayingPackets && pendingRelayPacketCount > 0,
                shape = RoundedCornerShape(100.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("re_relay_packets_button")
            ) {
                if (isReRelayingPackets) {
                    CircularProgressIndicator(
                        color = PixelWarmPeach,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(Icons.AutoMirrored.Filled.ForwardToInbox, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (isReRelayingPackets) "Bridging Packets..."
                    else "Re-Relay $pendingRelayPacketCount Cached Packet(s)"
                )
            }
        }
    }
}
