package com.example.ui.forecast

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.weather.CommunityNetworkCredentials
import com.example.data.weather.CommunityNetworkId
import com.example.data.weather.CommunityNetworkTestState
import com.example.data.weather.UNAVAILABLE_PUBLIC_NETWORKS
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand

private val NetworkTeal = Color(0xFF5EEAD4)
private val NetworkTealBg = Color(0xFF0E292A)
private val NetworkEmerald = Color(0xFF34D399)
private val NetworkAmber = Color(0xFFFBBF24)
private val NetworkError = Color(0xFFFCA5A5)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityStationNetworksSheet(
    enabledNetworks: Set<CommunityNetworkId>,
    configuredNetworks: Set<CommunityNetworkId>,
    testStates: Map<CommunityNetworkId, CommunityNetworkTestState>,
    onToggleNetwork: (CommunityNetworkId, Boolean) -> Unit,
    onSaveAndTest: (CommunityNetworkId, CommunityNetworkCredentials) -> Unit,
    onRemoveCredentials: (CommunityNetworkId) -> Unit,
    onOpenPersonalStation: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var expandedNetwork by remember { mutableStateOf<CommunityNetworkId?>(CommunityNetworkId.SYNOPTIC_CWOP) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF14181F),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Public,
                    contentDescription = null,
                    tint = NetworkTeal,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Neighborhood Station Networks",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "Blend nearby people's weather stations for sharper local accuracy",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            // Security / privacy assurance banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NetworkTealBg,
                border = BorderStroke(1.dp, NetworkTeal.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = NetworkTeal,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "All API keys are encrypted on-device (excluded from cloud backup). Citizen coordinates are rounded to ~1 km and outlier-filtered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }

            // Section 1: Free & Keyless
            Text(
                text = "Auto-Active • Free & No Account",
                style = MaterialTheme.typography.labelLarge,
                color = PixelWarmSand
            )
            CommunityNetworkId.entries.filter { !it.requiresAccount }.forEach { net ->
                val isEnabled = net in enabledNetworks
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(
                        1.dp,
                        if (isEnabled) NetworkTeal.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = net.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                NetworkBadgePill(text = net.accessBadge, color = NetworkEmerald)
                            }
                            Text(
                                text = net.coverageSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { onToggleNetwork(net, it) },
                            modifier = Modifier.testTag("community_network_toggle_${net.name}")
                        )
                    }
                }
            }

            // Section 2: Optional account/key-backed public networks
            Text(
                text = "Add More Networks • Account or Key Needed",
                style = MaterialTheme.typography.labelLarge,
                color = PixelWarmSand
            )
            CommunityNetworkId.entries.filter { it.requiresAccount }.forEach { net ->
                CommunityKeyNetworkCard(
                    network = net,
                    isExpanded = expandedNetwork == net,
                    isEnabled = net in enabledNetworks,
                    hasSavedKey = net in configuredNetworks,
                    testState = testStates[net] ?: CommunityNetworkTestState.Idle,
                    onToggleExpand = {
                        expandedNetwork = if (expandedNetwork == net) null else net
                    },
                    onToggleEnabled = { onToggleNetwork(net, it) },
                    onSaveAndTest = { creds -> onSaveAndTest(net, creds) },
                    onRemoveKey = { onRemoveCredentials(net) }
                )
            }

            // Section 3: Personal Hardware Station shortcut
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, NetworkEmerald.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDismiss()
                        onOpenPersonalStation()
                    }
                    .testTag("community_open_personal_station_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SettingsInputAntenna,
                        contentDescription = null,
                        tint = NetworkEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Own a Home Weather Station?",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Connect Ambient Weather, Ecowitt, Tempest, Weather Underground, or Custom HTTPS JSON here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open Personal Weather Station setup",
                        tint = NetworkEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Section 4: Honest notes on networks without open public pull APIs
            Text(
                text = "Other Networks Checked",
                style = MaterialTheme.typography.labelLarge,
                color = PixelWarmSand
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UNAVAILABLE_PUBLIC_NETWORKS.forEach { info ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = info.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                NetworkBadgePill(text = info.badge, color = Color.White.copy(alpha = 0.65f))
                            }
                            Text(
                                text = info.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("community_networks_done_button")
            ) {
                Text("Done")
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun CommunityKeyNetworkCard(
    network: CommunityNetworkId,
    isExpanded: Boolean,
    isEnabled: Boolean,
    hasSavedKey: Boolean,
    testState: CommunityNetworkTestState,
    onToggleExpand: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSaveAndTest: (CommunityNetworkCredentials) -> Unit,
    onRemoveKey: () -> Unit
) {
    var primaryInput by remember(network) { mutableStateOf("") }
    var secondaryInput by remember(network) { mutableStateOf("") }
    var showPrimary by remember { mutableStateOf(false) }
    var showSecondary by remember { mutableStateOf(false) }

    val badgeColor = when {
        network.isPaidOrCreditBased -> NetworkAmber
        hasSavedKey && isEnabled -> NetworkEmerald
        else -> PixelWarmPeach
    }
    val borderColor = when {
        hasSavedKey && isEnabled -> NetworkEmerald.copy(alpha = 0.45f)
        isExpanded -> NetworkTeal.copy(alpha = 0.4f)
        else -> Color.White.copy(alpha = 0.14f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Card header (min 48dp touch target)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("community_network_header_${network.name}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = network.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        NetworkBadgePill(
                            text = if (hasSavedKey) "Connected" else network.accessBadge,
                            color = if (hasSavedKey) NetworkEmerald else badgeColor
                        )
                    }
                    Text(
                        text = network.coverageSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse ${network.displayName}" else "Expand ${network.displayName}",
                    tint = Color.White.copy(alpha = 0.72f)
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // How to add instructions
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1A2029),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = null,
                                    tint = PixelWarmPeach,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "How to add (${network.portalUrlLabel})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PixelWarmPeach,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            network.setupSteps.forEachIndexed { idx, step ->
                                Text(
                                    text = "${idx + 1}. $step",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.80f)
                                )
                            }
                        }
                    }

                    if (hasSavedKey) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = NetworkEmerald,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Saved securely • Enabled in forecasts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NetworkEmerald
                                )
                            }
                            Switch(
                                checked = isEnabled,
                                onCheckedChange = onToggleEnabled,
                                modifier = Modifier.testTag("community_network_toggle_${network.name}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = primaryInput,
                        onValueChange = { primaryInput = it.take(512) },
                        label = { Text(network.primaryKeyLabel) },
                        placeholder = {
                            Text(if (hasSavedKey) "Saved (enter new key to replace)" else network.primaryPlaceholder)
                        },
                        singleLine = true,
                        visualTransformation = if (showPrimary) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPrimary = !showPrimary }) {
                                Icon(
                                    imageVector = if (showPrimary) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPrimary) "Hide key" else "Show key"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("community_primary_input_${network.name}")
                    )

                    if (network.requiresSecondaryKey) {
                        OutlinedTextField(
                            value = secondaryInput,
                            onValueChange = { secondaryInput = it.take(512) },
                            label = { Text(network.secondaryKeyLabel) },
                            placeholder = {
                                Text(if (hasSavedKey) "Saved (enter new secret to replace)" else network.secondaryPlaceholder)
                            },
                            singleLine = true,
                            visualTransformation = if (showSecondary) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showSecondary = !showSecondary }) {
                                    Icon(
                                        imageVector = if (showSecondary) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showSecondary) "Hide secret" else "Show secret"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("community_secondary_input_${network.name}")
                        )
                    }

                    // Test status feedback
                    when (testState) {
                        is CommunityNetworkTestState.Testing -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = NetworkTeal,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Testing connection…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NetworkTeal
                                )
                            }
                        }
                        is CommunityNetworkTestState.Success -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = NetworkEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Connected • Found ${testState.stationCount} nearby station${if (testState.stationCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NetworkEmerald
                                )
                            }
                        }
                        is CommunityNetworkTestState.Error -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = NetworkError,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = testState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NetworkError
                                )
                            }
                        }
                        CommunityNetworkTestState.Idle -> Unit
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveAndTest(
                                    CommunityNetworkCredentials(
                                        primaryKey = primaryInput,
                                        secondaryKey = secondaryInput
                                    )
                                )
                            },
                            enabled = testState !is CommunityNetworkTestState.Testing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NetworkTeal,
                                contentColor = Color(0xFF06211F)
                            ),
                            shape = RoundedCornerShape(100.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("community_save_test_${network.name}")
                        ) {
                            Text(
                                text = if (hasSavedKey && primaryInput.isBlank() && secondaryInput.isBlank()) "Re-Test Saved" else "Save & Test",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (hasSavedKey) {
                            OutlinedButton(
                                onClick = {
                                    primaryInput = ""
                                    secondaryInput = ""
                                    onRemoveKey()
                                },
                                shape = RoundedCornerShape(100.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("community_remove_key_${network.name}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Remove ${network.displayName} key",
                                    tint = NetworkError,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Remove", color = NetworkError)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkBadgePill(
    text: String,
    color: Color
) {
    Surface(
        shape = CircleShape,
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}
