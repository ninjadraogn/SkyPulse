package com.example.ui.components

import android.content.Intent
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.security.PortableSettingsProfile
import com.example.data.security.SettingsImportResult
import com.example.data.security.SettingsProfileEngine
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.TelemetryMonoFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsProfileSheet(
    currentProfile: PortableSettingsProfile,
    onApplyImportedProfile: (PortableSettingsProfile, List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val exportedJson = remember(currentProfile) { SettingsProfileEngine.exportJson(currentProfile) }
    var importText by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated,
        sheetMaxWidth = 720.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Export / Import Settings",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF34D399).copy(alpha = 0.12f),
                border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = "Privacy protected export",
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "API keys, passphrases, emails, and saved locations are automatically stripped.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("SkyPulse Settings", exportedJson))
                        isError = false
                        statusMessage = "Copied non-PII settings profile to clipboard"
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_profile_copy_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy JSON")
                }
                Button(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "SkyPulse Settings Profile")
                            putExtra(Intent.EXTRA_TEXT, exportedJson)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share SkyPulse settings"))
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PixelWarmPeach,
                        contentColor = Color(0xFF1A120A)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_profile_share_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", fontWeight = FontWeight.SemiBold)
                }
            }

            OutlinedTextField(
                value = importText,
                onValueChange = { importText = it },
                label = { Text("Paste exported JSON profile to restore") },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = TelemetryMonoFamily),
                minLines = 4,
                maxLines = 7,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_profile_import_input")
            )

            statusMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (isError) PixelCoralAlert else Color(0xFF34D399)).copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) PixelCoralAlert else Color(0xFF34D399),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Button(
                onClick = {
                    when (val result = SettingsProfileEngine.importJson(importText)) {
                        is SettingsImportResult.Success -> {
                            onApplyImportedProfile(result.profile, result.strippedSensitiveKeys)
                            isError = false
                            statusMessage = if (result.strippedSensitiveKeys.isNotEmpty()) {
                                "Imported! Stripped ${result.strippedSensitiveKeys.size} sensitive field(s)."
                            } else {
                                "Settings profile restored!"
                            }
                        }
                        is SettingsImportResult.Error -> {
                            isError = true
                            statusMessage = result.message
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PixelCardBlack,
                    contentColor = PixelWarmPeach
                ),
                border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_profile_import_button")
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Validate & Restore Profile", fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
