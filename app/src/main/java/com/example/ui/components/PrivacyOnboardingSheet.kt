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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyOnboardingSheet(
    onConfigureEncryptedSharing: () -> Unit,
    onContinuePrivate: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onContinuePrivate,
        containerColor = PixelCardElevated,
        sheetMaxWidth = 680.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Welcome to SkyPulse",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Private by default • Offline-ready • Zero account required",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF34D399)
                    )
                }
            }

            OnboardingHighlightCard(
                icon = Icons.Filled.Lock,
                tint = Color(0xFF34D399),
                title = "1. No Account & Zero Personal Data",
                body = "Your saved cities, weather reports, and preferences stay strictly on this device unless you opt in. Local backups are excluded and logs automatically scrub emails, tokens, and exact coordinates."
            )

            OnboardingHighlightCard(
                icon = Icons.Filled.Hub,
                tint = PixelRainBlue,
                title = "2. Encrypted Multi-Medium Sharing (Opt-In)",
                body = "Share anonymized AES-256-GCM reports across HTTPS relays, Reticulum LAN/TCP nodes, Meshtastic LoRa radios, or Share Sheets. Pick your zone radius (~1 km to ~25 km) and exact weather fields."
            )

            OnboardingHighlightCard(
                icon = Icons.Filled.CloudOff,
                tint = PixelWarmPeach,
                title = "3. Works Offline & Across Every Screen",
                body = "Recent forecasts cache locally with an \"Updated X ago\" banner whenever you go offline. Rotate your phone, unfold, or open on a tablet for automatic multi-column layouts."
            )

            Button(
                onClick = onContinuePrivate,
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PixelWarmPeach,
                    contentColor = Color(0xFF28180C)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("onboarding_continue_private_button")
            ) {
                Text("Start in Private Mode", fontWeight = FontWeight.SemiBold)
            }

            OutlinedButton(
                onClick = onConfigureEncryptedSharing,
                shape = RoundedCornerShape(100.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("onboarding_open_mesh_button")
            ) {
                Icon(Icons.Filled.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Customize Encrypted Mesh First")
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun OnboardingHighlightCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String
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
                    .size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.76f),
                    lineHeight = 17.sp
                )
            }
        }
    }
}
