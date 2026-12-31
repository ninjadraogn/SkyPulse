package com.example.data.alerts

enum class StormAudioToneProfile(
    val label: String,
    val description: String
) {
    NOAA_SAME_ALERT(
        label = "NOAA EAS Tone",
        description = "Dual-tone 853/960 Hz weather radio attention cadence"
    ),
    DOPPLER_SONAR_PING(
        label = "Doppler Ping",
        description = "Crisp three-step ascending radar sweep chime"
    ),
    TORNADO_SIREN_PULSE(
        label = "Storm Siren",
        description = "Urgent dual-sweep severe weather warning siren"
    ),
    CHIME_SUBTLE(
        label = "Warm Chime",
        description = "Calm two-note harmonic bell alert"
    ),
    SILENT(
        label = "Muted",
        description = "Visual notification only"
    )
}

enum class RadarAlertMinSeverity(val label: String) {
    EXTREME_ONLY("Extreme Only"),
    SEVERE_AND_ABOVE("Severe & Extreme"),
    MODERATE_AND_ABOVE("Moderate & Above"),
    ALL_ALERTS("All Alerts")
}

data class RadarStormAlertAudioConfig(
    val enabled: Boolean = false,
    val toneProfile: StormAudioToneProfile = StormAudioToneProfile.DOPPLER_SONAR_PING,
    val minSeverity: RadarAlertMinSeverity = RadarAlertMinSeverity.SEVERE_AND_ABOVE,
    val speakAlertsAloud: Boolean = false
)
