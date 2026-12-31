package com.example.ui.voice

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.AiChatMode
import com.example.data.ai.AiFeatureConfig
import com.example.data.ai.AiProviderMode
import com.example.data.ai.GroundingSource
import com.example.data.firebase.ChatMessageDoc
import com.example.ui.FirestoreListState
import com.example.ui.VoiceStatusUi
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceCopilotScreen(
    chatState: FirestoreListState<List<ChatMessageDoc>>,
    selectedMode: AiChatMode,
    isAiGenerating: Boolean,
    streamingReply: String,
    streamingSources: List<GroundingSource>,
    aiError: String?,
    voiceStatus: VoiceStatusUi,
    micAmplitude: Float,
    aiConfig: AiFeatureConfig = AiFeatureConfig(),
    onOpenAiSettings: () -> Unit = {},
    onSelectMode: (AiChatMode) -> Unit,
    onSendMessage: (String) -> Unit,
    onToggleVoiceCapture: () -> Unit,
    onReadTextAloud: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onClearHistory: () -> Unit
) {
    var draftText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val messages = (chatState as? FirestoreListState.Success)?.data.orEmpty()
    val availableModes = remember(aiConfig.providerMode) {
        if (aiConfig.providerMode == AiProviderMode.GEMINI) AiChatMode.entries else listOf(AiChatMode.FAST)
    }

    LaunchedEffect(messages.size, streamingReply.length) {
        val total = messages.size + (if (streamingReply.isNotBlank()) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPad = if (maxWidth >= 720.dp) 24.dp else 16.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp)
                .padding(horizontal = horizontalPad, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        // Active AI Provider Pill (taps into AI Provider & Features sheet)
        Surface(
            shape = RoundedCornerShape(100.dp),
            color = PixelCardBlack.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenAiSettings)
                .testTag("copilot_provider_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = when (aiConfig.providerMode) {
                            AiProviderMode.GEMINI -> "Built-in Gemini"
                            AiProviderMode.CUSTOM_OPENAI_COMPATIBLE -> "Custom AI • ${aiConfig.customModelName}"
                            AiProviderMode.OFF -> "AI Off"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "Configure AI provider and features",
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Configure",
                        style = MaterialTheme.typography.labelMedium,
                        color = PixelWarmPeach
                    )
                }
            }
        }

        // Mode Selector + Clear History Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(availableModes) { mode ->
                    val icon = when (mode) {
                        AiChatMode.FAST -> Icons.Filled.Bolt
                        AiChatMode.SEARCH -> Icons.Filled.Public
                        AiChatMode.DEEP_THINKING -> Icons.Filled.Psychology
                    }
                    FilterChip(
                        selected = selectedMode == mode || availableModes.size == 1,
                        onClick = { onSelectMode(mode) },
                        shape = RoundedCornerShape(50),
                        leadingIcon = {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(
                                if (aiConfig.providerMode == AiProviderMode.CUSTOM_OPENAI_COMPATIBLE) {
                                    "Custom Chat"
                                } else {
                                    mode.label
                                }
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = PixelCardBlack.copy(alpha = 0.85f),
                            labelColor = Color.White.copy(alpha = 0.78f),
                            iconColor = Color.White.copy(alpha = 0.78f),
                            selectedContainerColor = PixelWarmTaupeFill,
                            selectedLabelColor = PixelWarmPeach,
                            selectedLeadingIconColor = PixelWarmPeach
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedMode == mode || availableModes.size == 1,
                            borderColor = Color.White.copy(alpha = 0.16f),
                            selectedBorderColor = PixelWarmPeach.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.testTag("ai_mode_${mode.name}")
                    )
                }
            }
            if (messages.isNotEmpty()) {
                IconButton(
                    onClick = onClearHistory,
                    modifier = Modifier.testTag("clear_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = "Clear conversation history",
                        tint = Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }

        // Interactive Voice Command & Transcription Deck (only if Voice Commands feature enabled)
        if (aiConfig.isVoiceCommandsActive) {
            VoiceCommandDeck(
                voiceStatus = voiceStatus,
                micAmplitude = micAmplitude,
                onToggleVoiceCapture = onToggleVoiceCapture,
                onStopSpeaking = onStopSpeaking
            )
        }

        // Quick Voice/Chat Weather & Hands-Free Commands
        val quickPrompts = remember(aiConfig.providerMode) {
            buildList {
                add("Read current conditions")
                add("Check air quality")
                add("Open radar map")
                add("Switch to Seattle")
                add("Compare METAR & model stations")
                if (aiConfig.providerMode == AiProviderMode.GEMINI) {
                    add("Any severe storm news nearby?")
                }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(quickPrompts) { prompt ->
                SuggestionChip(
                    onClick = { onSendMessage(prompt) },
                    shape = RoundedCornerShape(50),
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = PixelCardBlack.copy(alpha = 0.88f),
                        labelColor = Color.White.copy(alpha = 0.90f)
                    ),
                    border = SuggestionChipDefaults.suggestionChipBorder(
                        enabled = true,
                        borderColor = Color.White.copy(alpha = 0.16f)
                    ),
                    label = { Text(prompt, style = MaterialTheme.typography.bodySmall) }
                )
            }
        }

        // Multi-Turn Chat Thread
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (chatState) {
                is FirestoreListState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is FirestoreListState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = chatState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is FirestoreListState.Success -> {
                    if (messages.isEmpty() && !isAiGenerating) {
                        EmptyCopilotCard(selectedMode = selectedMode)
                    } else {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                ChatBubble(
                                    isUser = msg.role == "user",
                                    text = msg.text,
                                    modeLabel = msg.resolvedMode().label,
                                    sources = msg.resolvedSources(),
                                    isSpeaking = voiceStatus.isSpeaking,
                                    onReadAloud = {
                                        if (voiceStatus.isSpeaking) onStopSpeaking()
                                        else onReadTextAloud(msg.text)
                                    }
                                )
                            }
                            if (isAiGenerating) {
                                item(key = "streaming_bubble") {
                                    ChatBubble(
                                        isUser = false,
                                        text = streamingReply.ifBlank {
                                            when (selectedMode) {
                                                AiChatMode.DEEP_THINKING -> "Analyzing multi-station atmospheric divergence (High Thinking)..."
                                                AiChatMode.SEARCH -> "Searching live weather bulletins..."
                                                AiChatMode.FAST -> "Synthesizing telemetry..."
                                            }
                                        },
                                        modeLabel = selectedMode.label,
                                        sources = streamingSources,
                                        isSpeaking = false,
                                        isStreaming = true,
                                        onReadAloud = {}
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (aiError != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = aiError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Composer Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draftText,
                onValueChange = { draftText = it },
                placeholder = { Text("Ask Chief Meteorologist...", color = Color.White.copy(alpha = 0.55f)) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = PixelCardBlack,
                    unfocusedContainerColor = PixelCardBlack,
                    focusedBorderColor = PixelWarmPeach,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = PixelWarmPeach
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (draftText.isNotBlank() && !isAiGenerating) {
                            onSendMessage(draftText)
                            draftText = ""
                        }
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_prompt_input")
            )

            Surface(
                shape = CircleShape,
                color = if (draftText.isNotBlank() && !isAiGenerating) PixelWarmPeach else PixelCardElevated
            ) {
                IconButton(
                    onClick = {
                        if (draftText.isNotBlank() && !isAiGenerating) {
                            onSendMessage(draftText)
                            draftText = ""
                        }
                    },
                    enabled = draftText.isNotBlank() && !isAiGenerating,
                    modifier = Modifier.testTag("chat_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send weather question",
                        tint = if (draftText.isNotBlank() && !isAiGenerating) Color(0xFF1A120A) else Color.White.copy(alpha = 0.45f)
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun VoiceCommandDeck(
    voiceStatus: VoiceStatusUi,
    micAmplitude: Float,
    onToggleVoiceCapture: () -> Unit,
    onStopSpeaking: () -> Unit
) {
    val accent = when {
        voiceStatus.isListening -> PixelCoralAlert
        voiceStatus.isSpeaking -> PixelWarmSand
        else -> PixelWarmPeach
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent,
                modifier = Modifier.size(54.dp)
            ) {
                IconButton(
                    onClick = {
                        if (voiceStatus.isSpeaking) onStopSpeaking() else onToggleVoiceCapture()
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("voice_deck_mic_button")
                ) {
                    Icon(
                        imageVector = when {
                            voiceStatus.isListening || voiceStatus.isSpeaking -> Icons.Filled.Stop
                            else -> Icons.Filled.Mic
                        },
                        contentDescription = if (voiceStatus.isListening) "Stop listening" else "Start voice command",
                        tint = Color(0xFF1A120A),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = voiceStatus.lastStatusLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
                if (voiceStatus.isListening) {
                    AudioWaveformBars(
                        amplitude = micAmplitude,
                        barColor = accent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                    )
                } else if (voiceStatus.lastTranscript.isNotBlank()) {
                    Text(
                        text = "\"${voiceStatus.lastTranscript}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 2
                    )
                } else {
                    Text(
                        text = stringResource(R.string.voice_hint_prompt),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 2
                    )
                }
                if (voiceStatus.errorMessage != null) {
                    Text(
                        text = voiceStatus.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = PixelCoralAlert
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioWaveformBars(
    amplitude: Float,
    barColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val bars = 18
        val gap = 4.dp.toPx()
        val barWidth = (size.width - gap * (bars - 1)) / bars
        val activeAmp = amplitude.coerceIn(0.12f, 1f)
        for (i in 0 until bars) {
            val wave = 0.35f + 0.65f * kotlin.math.abs(sin((i + 1) * 0.7f))
            val barH = (size.height * activeAmp * wave).coerceAtLeast(4.dp.toPx())
            val x = i * (barWidth + gap)
            val y = (size.height - barH) / 2f
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubble(
    isUser: Boolean,
    text: String,
    modeLabel: String,
    sources: List<GroundingSource>,
    isSpeaking: Boolean,
    isStreaming: Boolean = false,
    onReadAloud: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 24.dp,
                topEnd = 24.dp,
                bottomStart = if (isUser) 24.dp else 8.dp,
                bottomEnd = if (isUser) 8.dp else 24.dp
            ),
            color = if (isUser) PixelWarmTaupeFill else PixelCardBlack,
            border = BorderStroke(
                1.dp,
                if (isUser) PixelWarmPeach.copy(alpha = 0.40f)
                else Color.White.copy(alpha = 0.08f)
            ),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "CHIEF METEOROLOGIST • $modeLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = PixelWarmPeach
                            )
                        }
                        if (!isStreaming) {
                            IconButton(onClick = onReadAloud) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Read response aloud",
                                    tint = PixelWarmPeach,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.94f)
                )

                if (sources.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sources.forEach { src ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = PixelCardElevated,
                                modifier = Modifier.clickable {
                                    if (src.uri.startsWith("https://")) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(src.uri))
                                            )
                                        }
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        tint = PixelWarmPeach,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = src.title.take(28),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PixelWarmPeach
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCopilotCard(selectedMode: AiChatMode) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = PixelCardBlack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            .padding(14.dp)
                            .size(28.dp)
                    )
                }
                Text(
                    text = "AI Meteorologist Ready",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${selectedMode.label}: ${selectedMode.subtitle}. Tap the microphone above to switch cities, open Radar or Alerts, or ask any weather question.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f)
                )
            }
        }
    }
}
