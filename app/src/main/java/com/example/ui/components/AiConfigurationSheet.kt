package com.example.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.example.data.ai.AiFeatureConfig
import com.example.data.ai.AiProviderMode
import com.example.data.ai.CUSTOM_AI_PRESETS
import com.example.data.ai.CustomEndpointValidator
import com.example.data.ai.EndpointValidationResult
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiConfigurationSheet(
    aiConfig: AiFeatureConfig,
    hasSavedCustomKey: Boolean,
    onUpdateAiConfig: (AiFeatureConfig) -> Unit,
    onSaveCustomApiKey: (String) -> Unit,
    onClearCustomApiKey: () -> Unit,
    onDismiss: () -> Unit
) {
    var baseUrlInput by remember(aiConfig.customBaseUrl) { mutableStateOf(aiConfig.customBaseUrl) }
    var modelInput by remember(aiConfig.customModelName) { mutableStateOf(aiConfig.customModelName) }
    var apiKeyDraft by remember { mutableStateOf("") }
    var revealKey by remember { mutableStateOf(false) }

    val endpointCheck = remember(baseUrlInput) {
        CustomEndpointValidator.validateAndNormalize(baseUrlInput)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = PixelWarmPeach.copy(alpha = 0.16f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier
                            .padding(9.dp)
                            .size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "AI Provider & Features",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Off by default — opt into Gemini or bring your own AI",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
            }

            // Provider Mode Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AiProviderMode.entries.forEach { mode ->
                    val selected = aiConfig.providerMode == mode
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) PixelWarmTaupeFill else PixelCardBlack,
                        border = BorderStroke(
                            1.2.dp,
                            if (selected) PixelWarmPeach else Color.White.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .clickable {
                                onUpdateAiConfig(aiConfig.withProviderMode(mode))
                            }
                            .testTag("ai_provider_${mode.name}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) PixelWarmPeach else Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Selected provider",
                                    tint = PixelWarmPeach,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Privacy assurance when AI is OFF
            AnimatedVisibility(visible = aiConfig.providerMode == AiProviderMode.OFF) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = PixelCardBlack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PrivacyTip,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "All AI features are disabled. Zero prompts or weather summaries are sent to any AI model. On-device Read Aloud still works privately using Android speech.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }
            }

            // Custom AI (BYOK) Configuration Card
            AnimatedVisibility(visible = aiConfig.providerMode == AiProviderMode.CUSTOM_OPENAI_COMPATIBLE) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Custom OpenAI-Compatible Provider",
                            style = MaterialTheme.typography.titleSmall,
                            color = PixelWarmPeach,
                            fontWeight = FontWeight.SemiBold
                        )

                        // Quick Provider Presets
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(CUSTOM_AI_PRESETS) { preset ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = PixelCardElevated,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            baseUrlInput = preset.baseUrl
                                            modelInput = preset.defaultModel
                                            onUpdateAiConfig(
                                                aiConfig.copy(
                                                    customBaseUrl = preset.baseUrl,
                                                    customModelName = preset.defaultModel
                                                )
                                            )
                                        }
                                        .testTag("custom_ai_preset_${preset.name}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = preset.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = baseUrlInput,
                            onValueChange = { baseUrlInput = it },
                            label = { Text("Base URL (HTTPS only)") },
                            placeholder = { Text("https://api.openai.com/v1") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PixelWarmPeach,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_ai_base_url_input")
                        )

                        if (endpointCheck is EndpointValidationResult.Invalid) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = PixelCoralAlert,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = endpointCheck.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PixelCoralAlert
                                )
                            }
                        }

                        OutlinedTextField(
                            value = modelInput,
                            onValueChange = { modelInput = it },
                            label = { Text("Model ID") },
                            placeholder = { Text("gpt-4o-mini") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PixelWarmPeach,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_ai_model_input")
                        )

                        Button(
                            onClick = {
                                if (endpointCheck is EndpointValidationResult.Valid && modelInput.isNotBlank()) {
                                    onUpdateAiConfig(
                                        aiConfig.copy(
                                            customBaseUrl = baseUrlInput.trim(),
                                            customModelName = modelInput.trim()
                                        )
                                    )
                                }
                            },
                            enabled = endpointCheck is EndpointValidationResult.Valid && modelInput.isNotBlank(),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PixelWarmSand,
                                contentColor = Color(0xFF1A120A)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_custom_ai_endpoint_button")
                        ) {
                            Text("Save Endpoint & Model", fontWeight = FontWeight.SemiBold)
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

                        // Encrypted API Key Entry
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (hasSavedCustomKey) {
                                    "API key encrypted on device (Android Keystore)"
                                } else {
                                    "API Key (stored encrypted on device only)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hasSavedCustomKey) PixelWarmPeach else Color.White.copy(alpha = 0.78f)
                            )
                        }

                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = { apiKeyDraft = it },
                            label = { Text(if (hasSavedCustomKey) "Replace API Key" else "Enter API Key") },
                            placeholder = { Text("Paste provider key") },
                            singleLine = true,
                            visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { revealKey = !revealKey }) {
                                    Icon(
                                        imageVector = if (revealKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (revealKey) "Hide API key" else "Show API key",
                                        tint = Color.White.copy(alpha = 0.75f)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PixelWarmPeach,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_ai_api_key_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (apiKeyDraft.isNotBlank()) {
                                        onSaveCustomApiKey(apiKeyDraft.trim())
                                        apiKeyDraft = ""
                                    }
                                },
                                enabled = apiKeyDraft.isNotBlank(),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PixelWarmPeach,
                                    contentColor = Color(0xFF1A120A)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_custom_api_key_button")
                            ) {
                                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Key", fontWeight = FontWeight.SemiBold)
                            }
                            if (hasSavedCustomKey) {
                                OutlinedButton(
                                    onClick = {
                                        apiKeyDraft = ""
                                        onClearCustomApiKey()
                                    },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("clear_custom_api_key_button")
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "Remove saved API key",
                                        tint = PixelCoralAlert,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Keys are encrypted with Android Keystore, excluded from cloud backups, and never logged.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.56f)
                        )
                    }
                }
            }

            // Individual AI Feature Switches (only active when provider != OFF)
            AnimatedVisibility(visible = aiConfig.isProviderEnabled) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Choose Active AI Features",
                            style = MaterialTheme.typography.titleSmall,
                            color = PixelWarmPeach,
                            fontWeight = FontWeight.SemiBold
                        )

                        AiFeatureToggleRow(
                            title = "Daily AI Weather Summary",
                            subtitle = "Short forecast briefing right under the temperature",
                            checked = aiConfig.dailySummaryEnabled,
                            onCheckedChange = { onUpdateAiConfig(aiConfig.copy(dailySummaryEnabled = it)) },
                            testTag = "ai_feature_daily_summary"
                        )

                        AiFeatureToggleRow(
                            title = "AI Meteorologist Chat & Station Dive",
                            subtitle = "Shows the Voice AI tab and station spread AI button",
                            checked = aiConfig.copilotChatEnabled,
                            onCheckedChange = { onUpdateAiConfig(aiConfig.copy(copilotChatEnabled = it)) },
                            testTag = "ai_feature_copilot_chat"
                        )

                        AiFeatureToggleRow(
                            title = "Voice AI Commands & Cloud Speech",
                            subtitle = if (aiConfig.providerMode == AiProviderMode.GEMINI) {
                                "Mic voice routing + Gemini narration (on-device TTS works without AI)"
                            } else {
                                "Voice transcription uses Built-in Gemini; Read Aloud stays local on device"
                            },
                            checked = aiConfig.voiceCommandsEnabled,
                            onCheckedChange = { onUpdateAiConfig(aiConfig.copy(voiceCommandsEnabled = it)) },
                            testTag = "ai_feature_voice_commands"
                        )

                        AiFeatureToggleRow(
                            title = "Radar Storm Cell AI Analysis",
                            subtitle = "Adds the AI storm-cell assessment button on Radar",
                            checked = aiConfig.radarAiAnalysisEnabled,
                            onCheckedChange = { onUpdateAiConfig(aiConfig.copy(radarAiAnalysisEnabled = it)) },
                            testTag = "ai_feature_radar_analysis"
                        )

                        AiFeatureToggleRow(
                            title = "Live Web Storm Watch",
                            subtitle = "Shows Live Search Storm Watch card on Alerts tab",
                            checked = aiConfig.liveStormSearchEnabled,
                            onCheckedChange = { onUpdateAiConfig(aiConfig.copy(liveStormSearchEnabled = it)) },
                            testTag = "ai_feature_live_storm_search"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiFeatureToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF1A120A),
                checkedTrackColor = PixelWarmPeach
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
