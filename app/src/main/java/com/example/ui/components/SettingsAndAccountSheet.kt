package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiFeatureConfig
import com.example.data.alerts.AlertScheduleConfig
import com.example.data.alerts.BackgroundHealthLevel
import com.example.data.alerts.BackgroundUsageConfig
import com.example.data.alerts.OsBackgroundHealthSnapshot
import com.example.data.alerts.RadarStormAlertAudioConfig
import com.example.data.firebase.UserPreferencesDoc
import com.example.data.mesh.MeshSharingConfig
import com.example.data.security.PublicRepoPrivacyChecker
import com.example.data.weather.PersonalStationConfig
import com.example.data.weather.PwsSyncState
import com.example.data.weather.RadarColorPaletteConfig
import com.example.data.weather.CardVisibilityMode
import com.example.data.weather.SmartCardVisibilityConfig
import com.example.data.weather.SummaryTone
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach

/**
 * Extracted from LocationAndSettingsSheets.kt for maintainability.
 * Provides searchable, category-filtered settings, reusable nav cards, privacy audit export,
 * and one-tap wipe-all-local-data controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAndAccountSheet(
    isSignedIn: Boolean,
    userDisplayName: String,
    preferences: UserPreferencesDoc,
    localNotificationsEnabled: Boolean,
    aiConfig: AiFeatureConfig = AiFeatureConfig(),
    radarAlertAudioConfig: RadarStormAlertAudioConfig = RadarStormAlertAudioConfig(),
    radarPaletteConfig: RadarColorPaletteConfig = RadarColorPaletteConfig(),
    backgroundUsageConfig: BackgroundUsageConfig = BackgroundUsageConfig(),
    backgroundHealthSnapshot: OsBackgroundHealthSnapshot? = null,
    personalStationConfig: PersonalStationConfig = PersonalStationConfig(),
    pwsState: PwsSyncState = PwsSyncState.Disconnected,
    summaryTone: SummaryTone = SummaryTone.FRIENDLY,
    onSelectSummaryTone: (SummaryTone) -> Unit = {},
    onUpdateUnits: (useFahrenheit: Boolean, useMph: Boolean) -> Unit,
    onToggleVoiceAutoRead: (Boolean) -> Unit,
    onToggleLocalNotifications: (Boolean) -> Unit,
    showHelpIcons: Boolean = true,
    onToggleShowHelpIcons: (Boolean) -> Unit = {},
    oledTrueBlack: Boolean = false,
    onToggleOledTrueBlack: (Boolean) -> Unit = {},
    encryptedMeshEnabled: Boolean = false,
    meshSharingConfig: MeshSharingConfig = MeshSharingConfig(),
    hasCirclePassphrase: Boolean = false,
    cachedForecastCount: Int = 0,
    pendingRelayPacketCount: Int = 0,
    onReopenOnboarding: () -> Unit = {},
    onWipeAllLocalData: () -> Unit = {},
    onOpenEncryptedSharingSettings: () -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onOpenStormAudioSettings: () -> Unit = {},
    onOpenRadarPaletteSettings: () -> Unit = {},
    onOpenBackgroundUsageSettings: () -> Unit = {},
    onOpenPwsSettings: () -> Unit = {},
    communityEnabledCount: Int = 2,
    communityConnectedKeyCount: Int = 0,
    onOpenCommunityNetworks: () -> Unit = {},
    onOpenWidgetGallery: () -> Unit = {},
    onOpenLayoutCustomizer: () -> Unit = {},
    smartCardVisibilityConfig: SmartCardVisibilityConfig = SmartCardVisibilityConfig(),
    onOpenSmartCardsSettings: () -> Unit = {},
    alertScheduleConfig: AlertScheduleConfig = AlertScheduleConfig(),
    onOpenBriefingSettings: () -> Unit = {},
    autoDownweightOutliers: Boolean = true,
    onToggleAutoDownweightOutliers: (Boolean) -> Unit = {},
    outlierStationCount: Int = 0,
    onOpenSettingsProfile: () -> Unit = {},
    selectedAppIcon: AppIconVariant = AppIconVariant.DARK,
    onSelectAppIcon: (AppIconVariant) -> Unit = {},
    onOpenDebugLog: () -> Unit,
    onSignInWithGoogle: () -> Unit = {},
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(SettingsCategory.ALL) }
    val normalizedQuery = searchQuery.trim().lowercase()

    fun matches(category: SettingsCategory, keywords: String): Boolean {
        val catMatch = selectedCategory == SettingsCategory.ALL || selectedCategory == category
        val queryMatch = normalizedQuery.isEmpty() || keywords.lowercase().contains(normalizedQuery)
        return catMatch && queryMatch
    }

    val privacyAudit = remember(isSignedIn, encryptedMeshEnabled, meshSharingConfig, hasCirclePassphrase, aiConfig) {
        PublicRepoPrivacyChecker.evaluate(
            isSignedIn = isSignedIn,
            encryptedMeshEnabled = encryptedMeshEnabled,
            meshConfig = meshSharingConfig,
            hasCirclePassphrase = hasCirclePassphrase,
            aiConfig = aiConfig
        )
    }

    val showAccountCard = matches(SettingsCategory.PRIVACY_MESH, "google cloud sync account sign in private mode device")
    val showEncryptedMeshCard = matches(SettingsCategory.PRIVACY_MESH, "encrypted weather sharing e2ee reticulum meshtastic lora relay radio mesh zone passphrase privacy qr")
    val showAiCard = matches(SettingsCategory.AI_STATIONS, "ai provider features gemini openai custom key model copilot")
    val showStormAudioCard = matches(SettingsCategory.ALERTS_BATTERY, "radar storm audio vibration sound siren alert")
    val showRadarPaletteCard = matches(SettingsCategory.ALERTS_BATTERY, "radar storm color palette colorblind accessibility theme")
    val showWidgetCard = matches(SettingsCategory.UNITS_DISPLAY, "home screen widgets pin gallery compact hourly telemetry")
    val showBackgroundCard = matches(SettingsCategory.ALERTS_BATTERY, "background usage battery doze sync refresh power mode")
    val showPwsCard = matches(SettingsCategory.AI_STATIONS, "personal weather station pws tempest ambient ecowitt acurite vevor sensor")
    val showCommunityNetworksCard = matches(SettingsCategory.AI_STATIONS, "neighborhood public community station networks sensor.community metar cwop synoptic mesowest netatmo pwsweather xweather purpleair awekas weathercloud")
    val showSummaryTone = aiConfig.isDailySummaryActive && matches(SettingsCategory.AI_STATIONS, "forecast summary tone friendly technical concise ai")
    val showFahrenheit = matches(SettingsCategory.UNITS_DISPLAY, "fahrenheit celsius temperature units display")
    val showWindMph = matches(SettingsCategory.UNITS_DISPLAY, "wind speed mph kmh units velocity")
    val showAutoRead = aiConfig.isCopilotTabVisible && matches(SettingsCategory.AI_STATIONS, "auto read voice ai responses narrate tts")
    val showLocalNotif = matches(SettingsCategory.ALERTS_BATTERY, "local severe alert notifications nws status push")
    val showBriefingCard = matches(SettingsCategory.ALERTS_BATTERY, "morning briefing daily summary quiet hours do not disturb sleep schedule alerts")
    val showHelpToggle = matches(SettingsCategory.UNITS_DISPLAY, "show help buttons guide icons tooltips")
    val showOledToggle = matches(SettingsCategory.UNITS_DISPLAY, "pure oled true black dark mode battery gradient display")
    val showLayoutButton = matches(SettingsCategory.UNITS_DISPLAY, "customize forecast layout cards reorder")
    val showSmartCardsCard = matches(SettingsCategory.UNITS_DISPLAY, "smart contextual cards dynamic auto hide rain wind uv aqi fog pollen")
    val showAutoDownweight = matches(SettingsCategory.AI_STATIONS, "outlier auto downweight station quality faulty sensor consensus")
    val showAppIconPicker = matches(SettingsCategory.UNITS_DISPLAY, "app icon launcher dark light switch theme home screen")
    val showSettingsProfileCard = matches(SettingsCategory.DATA_SECURITY, "export import settings profile json backup restore portable non-pii")
    val showAuditAndWipe = matches(SettingsCategory.DATA_SECURITY, "privacy audit local data wipe delete reset backup keystore onboarding guide security github export")
    val showDebugLogButton = matches(SettingsCategory.DATA_SECURITY, "diagnostic debug log errors scrub redaction")

    val anySettingVisible = showAccountCard || showEncryptedMeshCard || showAiCard ||
        showStormAudioCard || showRadarPaletteCard || showWidgetCard || showBackgroundCard ||
        showPwsCard || showCommunityNetworksCard || showSummaryTone || showFahrenheit || showWindMph || showAutoRead ||
        showLocalNotif || showBriefingCard || showHelpToggle || showOledToggle || showLayoutButton || showSmartCardsCard ||
        showAutoDownweight || showAppIconPicker || showSettingsProfileCard || showAuditAndWipe || showDebugLogButton

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated,
        sheetMaxWidth = 760.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "SkyPulse Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )

            SettingsSearchAndFilterHeader(
                query = searchQuery,
                selectedCategory = selectedCategory,
                onQueryChange = { searchQuery = it },
                onSelectCategory = { selectedCategory = it }
            )

            if (!anySettingVisible) {
                Text(
                    text = "No settings match \"$searchQuery\". Try searching for \"LoRa\", \"units\", \"radar\", or \"wipe\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }

            if (showAccountCard) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(
                        1.dp,
                        if (isSignedIn) PixelWarmPeach.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isSignedIn) Icons.Filled.CloudQueue else Icons.Filled.Lock,
                                contentDescription = null,
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isSignedIn) "Google Cloud Sync Active" else "Private On-Device Mode",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isSignedIn) "Signed in as $userDisplayName"
                                    else "No account needed — saved cities & preferences stay strictly on this device",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.70f)
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                if (isSignedIn) onSignOut() else onSignInWithGoogle()
                            },
                            shape = RoundedCornerShape(100.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag(if (isSignedIn) "sign_out_button" else "optional_google_sign_in_button")
                        ) {
                            Icon(
                                imageVector = if (isSignedIn) Icons.AutoMirrored.Filled.Logout else Icons.Filled.CloudQueue,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isSignedIn) "Sign Out to Private Mode" else "Optional: Sign in with Google to Sync")
                        }
                    }
                }
            }

            if (showAiCard) {
                SettingsNavCard(
                    icon = if (aiConfig.isProviderEnabled) Icons.Filled.AutoAwesome else Icons.Filled.CloudOff,
                    tint = PixelWarmPeach,
                    borderColor = PixelWarmPeach.copy(alpha = 0.35f),
                    title = "AI Provider & Features",
                    subtitle = aiConfig.statusBadgeLabel(),
                    subtitleColor = PixelWarmPeach,
                    contentDesc = "Configure AI provider",
                    testTag = "settings_ai_provider_button",
                    onClick = { onDismiss(); onOpenAiSettings() }
                )
            }

            if (showStormAudioCard) {
                SettingsNavCard(
                    icon = Icons.Filled.NotificationsActive,
                    tint = PixelWarmPeach,
                    borderColor = PixelWarmPeach.copy(alpha = 0.30f),
                    title = "Radar Storm Audio & Vibration",
                    subtitle = radarAlertAudioConfig.summaryBadge(),
                    subtitleColor = PixelWarmPeach,
                    contentDesc = "Configure storm alert audio and vibration",
                    testTag = "settings_storm_audio_button",
                    onClick = { onDismiss(); onOpenStormAudioSettings() }
                )
            }

            if (showRadarPaletteCard) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDismiss(); onOpenRadarPaletteSettings() }
                        .testTag("settings_radar_palette_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Palette, contentDescription = null, tint = PixelWarmPeach, modifier = Modifier.size(20.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Radar & Storm Color Palette", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .width(56.dp)
                                            .height(7.dp)
                                            .background(
                                                brush = Brush.horizontalGradient(radarPaletteConfig.radarStopsArgb.map { Color(it) }),
                                                shape = RoundedCornerShape(50)
                                            )
                                    )
                                    Text(radarPaletteConfig.statusBadge(), style = MaterialTheme.typography.bodySmall, color = PixelWarmPeach)
                                }
                            }
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Customize radar and storm color palette", tint = Color.White.copy(alpha = 0.7f))
                    }
                }
            }

            if (showAppIconPicker) {
                AppIconPickerCard(
                    selectedIcon = selectedAppIcon,
                    onSelectIcon = onSelectAppIcon
                )
            }

            if (showWidgetCard) {
                SettingsNavCard(
                    icon = Icons.Filled.Widgets,
                    tint = PixelWarmPeach,
                    borderColor = PixelWarmPeach.copy(alpha = 0.30f),
                    title = "Home Screen Widgets (5)",
                    subtitle = "Severe Alerts, Hourly, Compact, Detailed Telemetry & Current",
                    subtitleColor = PixelWarmPeach,
                    contentDesc = "Browse and pin home screen widgets",
                    testTag = "settings_widget_gallery_button",
                    onClick = { onDismiss(); onOpenWidgetGallery() }
                )
            }

            if (showSmartCardsCard) {
                val smartCount = SmartCardVisibilityConfig.SMART_ELIGIBLE_CARDS.count {
                    smartCardVisibilityConfig.modeFor(it) == CardVisibilityMode.SMART
                }
                val smartBadge = if (smartCardVisibilityConfig.masterEnabled) {
                    "Active • $smartCount card(s) adapt to live rain, wind, UV, air & fog"
                } else {
                    "Paused • All enabled cards stay visible"
                }
                SettingsNavCard(
                    icon = Icons.Filled.AutoAwesome,
                    tint = PixelWarmPeach,
                    borderColor = if (smartCardVisibilityConfig.masterEnabled) {
                        PixelWarmPeach.copy(alpha = 0.36f)
                    } else {
                        Color.White.copy(alpha = 0.14f)
                    },
                    title = "Smart Contextual Cards",
                    subtitle = smartBadge,
                    subtitleColor = if (smartCardVisibilityConfig.masterEnabled) PixelWarmPeach else Color.White.copy(alpha = 0.68f),
                    contentDesc = "Configure smart contextual card visibility rules",
                    testTag = "settings_smart_cards_button",
                    onClick = { onDismiss(); onOpenSmartCardsSettings() }
                )
            }

            if (showBackgroundCard) {
                val bgAccent = when (backgroundHealthSnapshot?.healthLevel) {
                    BackgroundHealthLevel.RESTRICTED -> PixelCoralAlert
                    BackgroundHealthLevel.LIMITED -> PixelWarmPeach
                    else -> Color(0xFF34D399)
                }
                val bgStatus = buildString {
                    append(backgroundUsageConfig.powerMode.label)
                    append(" • ")
                    append(
                        when (backgroundHealthSnapshot?.healthLevel) {
                            BackgroundHealthLevel.RESTRICTED -> "OS Restricted (Fix)"
                            BackgroundHealthLevel.LIMITED -> "OS Limited"
                            else -> "Doze-Batched & Healthy"
                        }
                    )
                }
                SettingsNavCard(
                    icon = Icons.Filled.BatteryChargingFull,
                    tint = bgAccent,
                    borderColor = bgAccent.copy(alpha = 0.36f),
                    title = "Background Usage & Battery",
                    subtitle = bgStatus,
                    subtitleColor = bgAccent,
                    contentDesc = "Manage background app usage and battery settings",
                    testTag = "settings_background_usage_button",
                    onClick = { onDismiss(); onOpenBackgroundUsageSettings() }
                )
            }

            if (showBriefingCard) {
                val scheduleSummary = buildList {
                    if (alertScheduleConfig.dailyBriefingEnabled) {
                        add("Briefing ${alertScheduleConfig.formattedBriefingTime()}")
                    }
                    if (alertScheduleConfig.quietHoursEnabled) {
                        add("Quiet ${alertScheduleConfig.formattedQuietWindow()}")
                    }
                }.joinToString(" • ").ifBlank { "Tap to schedule daily briefing or quiet hours" }
                val scheduleActive = alertScheduleConfig.dailyBriefingEnabled || alertScheduleConfig.quietHoursEnabled
                SettingsNavCard(
                    icon = Icons.Filled.WbTwilight,
                    tint = PixelWarmPeach,
                    borderColor = if (scheduleActive) PixelWarmPeach.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.14f),
                    title = "Morning Briefing & Quiet Hours",
                    subtitle = scheduleSummary,
                    subtitleColor = if (scheduleActive) PixelWarmPeach else Color.White.copy(alpha = 0.72f),
                    contentDesc = "Configure daily morning weather briefing and quiet hours",
                    testTag = "settings_briefing_quiet_button",
                    onClick = { onDismiss(); onOpenBriefingSettings() }
                )
            }

            if (showPwsCard) {
                val pwsConnected = pwsState is PwsSyncState.Connected
                val pwsBadge = when (pwsState) {
                    is PwsSyncState.Connected -> "${pwsState.observation.stationName} • ${pwsState.observation.extraSensorCount} extra sensors"
                    is PwsSyncState.Syncing -> "Syncing ${personalStationConfig.resolvedName}..."
                    is PwsSyncState.Error -> "${personalStationConfig.resolvedName} • Needs attention"
                    is PwsSyncState.Disconnected -> if (personalStationConfig.enabled) personalStationConfig.resolvedName
                    else "Connect Tempest, Ambient, Ecowitt, AcuRite, VEVOR"
                }
                SettingsNavCard(
                    icon = Icons.Filled.SettingsInputAntenna,
                    tint = Color(0xFF34D399),
                    borderColor = if (pwsConnected) Color(0xFF34D399).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.16f),
                    title = "Personal Weather Station",
                    subtitle = pwsBadge,
                    subtitleColor = if (pwsConnected) Color(0xFF34D399) else Color.White.copy(alpha = 0.72f),
                    contentDesc = "Configure personal weather station",
                    testTag = "settings_pws_button",
                    onClick = { onDismiss(); onOpenPwsSettings() }
                )
            }

            if (showCommunityNetworksCard) {
                val netSummary = buildString {
                    append("$communityEnabledCount active")
                    if (communityConnectedKeyCount > 0) append(" • $communityConnectedKeyCount key-backed")
                    append(" • Sensor.Community, METAR, CWOP, Netatmo, Xweather, PurpleAir")
                }
                SettingsNavCard(
                    icon = Icons.Filled.Public,
                    tint = Color(0xFF5EEAD4),
                    borderColor = Color(0xFF5EEAD4).copy(alpha = 0.42f),
                    title = "Neighborhood Station Networks",
                    subtitle = netSummary,
                    subtitleColor = Color(0xFF5EEAD4),
                    contentDesc = "Configure public neighborhood weather station networks and setup guides",
                    testTag = "settings_community_networks_button",
                    onClick = { onDismiss(); onOpenCommunityNetworks() }
                )
            }

            if (showEncryptedMeshCard) {
                val activeMediums = meshSharingConfig.activeMediumBadges(isSignedIn)
                val zoneShort = meshSharingConfig.zonePrecision.shortLabel
                val meshStatusText = when {
                    encryptedMeshEnabled && activeMediums.isNotEmpty() && hasCirclePassphrase ->
                        "Active ($zoneShort) • Private Circle • ${activeMediums.joinToString(" + ")}"
                    encryptedMeshEnabled && activeMediums.isNotEmpty() ->
                        "Active ($zoneShort) • ${activeMediums.joinToString(" + ")}"
                    encryptedMeshEnabled ->
                        "Armed ($zoneShort) • Select a medium (Reticulum / Meshtastic / Relay)"
                    else ->
                        "Off (Private only) • Reticulum, Meshtastic, QR & 1–25 km zones"
                }
                val meshAccent = if (encryptedMeshEnabled && activeMediums.isNotEmpty()) Color(0xFF34D399) else PixelWarmPeach
                SettingsNavCard(
                    icon = Icons.Filled.Shield,
                    tint = meshAccent,
                    borderColor = meshAccent.copy(alpha = 0.42f),
                    title = "Encrypted Weather Sharing (E2EE)",
                    subtitle = meshStatusText,
                    subtitleColor = meshAccent,
                    contentDesc = "Configure end-to-end encrypted weather sharing",
                    testTag = "settings_encrypted_sharing_button",
                    onClick = { onDismiss(); onOpenEncryptedSharingSettings() }
                )
            }

            if (showSummaryTone) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Forecast Summary Tone", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text(summaryTone.subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.68f))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SummaryTone.entries.forEach { tone ->
                            val isSelected = tone == summaryTone
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = if (isSelected) PixelWarmPeach else PixelCardBlack,
                                border = BorderStroke(1.dp, if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { onSelectSummaryTone(tone) }
                                    .testTag("pref_summary_tone_${tone.name}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = tone.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) Color(0xFF28180C) else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showFahrenheit || showWindMph || showAutoRead || showLocalNotif || showHelpToggle || showOledToggle || showAutoDownweight) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            }

            if (showFahrenheit) {
                SettingsToggleRow(
                    title = "Fahrenheit (°F)",
                    subtitle = if (preferences.useFahrenheit) "Showing temperatures in °F" else "Showing temperatures in °C",
                    checked = preferences.useFahrenheit,
                    onCheckedChange = { onUpdateUnits(it, preferences.useMph) },
                    testTag = "pref_fahrenheit_switch"
                )
            }
            if (showWindMph) {
                SettingsToggleRow(
                    title = "Wind Speed in mph",
                    subtitle = if (preferences.useMph) "Showing wind velocity in mph" else "Showing wind velocity in km/h",
                    checked = preferences.useMph,
                    onCheckedChange = { onUpdateUnits(preferences.useFahrenheit, it) },
                    testTag = "pref_mph_switch"
                )
            }
            if (showAutoRead) {
                SettingsToggleRow(
                    title = "Auto-Read AI Responses",
                    subtitle = "Automatically narrate AI meteorologist answers aloud",
                    checked = preferences.voiceAutoRead,
                    onCheckedChange = onToggleVoiceAutoRead,
                    testTag = "pref_autoread_switch"
                )
            }
            if (showLocalNotif) {
                SettingsToggleRow(
                    title = "Local Severe Alert Notifications",
                    subtitle = "Send Android status notifications when new NWS severe weather alerts arrive",
                    checked = localNotificationsEnabled,
                    onCheckedChange = onToggleLocalNotifications,
                    testTag = "pref_local_notifications_switch"
                )
            }
            if (showHelpToggle) {
                SettingsToggleRow(
                    title = "Show Help Buttons (?)",
                    subtitle = "Display ? guide icons next to technical weather tools and radar controls",
                    checked = showHelpIcons,
                    onCheckedChange = onToggleShowHelpIcons,
                    testTag = "pref_show_help_icons_switch"
                )
            }
            if (showOledToggle) {
                SettingsToggleRow(
                    title = "Pure OLED True-Black Mode",
                    subtitle = "Use pure #000000 black background instead of live sky gradients to save OLED battery",
                    checked = oledTrueBlack,
                    onCheckedChange = onToggleOledTrueBlack,
                    testTag = "pref_oled_true_black_switch"
                )
            }

            if (showAutoDownweight) {
                SettingsToggleRow(
                    title = "Auto-Downweight Outlier Stations",
                    subtitle = if (outlierStationCount > 0) {
                        "$outlierStationCount outlier(s) currently downweighted"
                    } else {
                        "Reduces influence of sun-baked or faulty sensor readings"
                    },
                    checked = autoDownweightOutliers,
                    onCheckedChange = onToggleAutoDownweightOutliers,
                    testTag = "pref_auto_downweight_switch"
                )
            }

            if (showSettingsProfileCard || showAuditAndWipe || showLayoutButton || showDebugLogButton) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            }

            if (showSettingsProfileCard) {
                SettingsNavCard(
                    icon = Icons.Filled.ImportExport,
                    tint = Color(0xFF34D399),
                    borderColor = Color(0xFF34D399).copy(alpha = 0.36f),
                    title = "Export / Import Settings",
                    subtitle = "Portable JSON • Strips keys, passphrases & locations",
                    subtitleColor = Color(0xFF34D399),
                    contentDesc = "Export or import non-PII settings profile",
                    testTag = "settings_export_import_button",
                    onClick = { onDismiss(); onOpenSettingsProfile() }
                )
            }

            if (showAuditAndWipe) {
                SecurityAuditAndWipeCard(
                    cachedForecastCount = cachedForecastCount,
                    pendingRelayPacketCount = pendingRelayPacketCount,
                    hasCirclePassphrase = hasCirclePassphrase,
                    onReopenOnboarding = { onDismiss(); onReopenOnboarding() },
                    onWipeAllLocalData = { onDismiss(); onWipeAllLocalData() }
                )

                OutlinedButton(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "SkyPulse Privacy & Security Check")
                            putExtra(Intent.EXTRA_TEXT, privacyAudit.toShareableSummaryText())
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Export Zero-PII Privacy Report"))
                    },
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_export_privacy_report_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export Zero-PII Privacy Report (${privacyAudit.passCount}/${privacyAudit.items.size} Pass)")
                }
            }

            if (showLayoutButton) {
                OutlinedButton(
                    onClick = { onDismiss(); onOpenLayoutCustomizer() },
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("settings_customize_layout_button")
                ) {
                    Icon(Icons.Filled.DashboardCustomize, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Customize Forecast Layout")
                }
            }

            if (showDebugLogButton) {
                OutlinedButton(
                    onClick = { onDismiss(); onOpenDebugLog() },
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("settings_open_debug_log_button")
                ) {
                    Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Diagnostic Debug Log")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsNavCard(
    icon: ImageVector,
    tint: Color,
    borderColor: Color,
    title: String,
    subtitle: String,
    subtitleColor: Color,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = subtitleColor)
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = contentDesc, tint = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun SettingsToggleRow(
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
            Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.68f))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(testTag))
    }
}
