package com.example.data.mesh

import java.net.URI
import java.util.Locale

/**
 * Spatial anonymization grid radius.
 * Smaller zones (e.g. ~1 km) provide block-level microclimate precision; larger zones protect
 * location privacy more strongly. Using ~1 km is best paired with a Private Circle Passphrase.
 */
enum class MeshZonePrecision(
    val wireCode: Byte,
    val gridStepDeg: Double,
    val shortLabel: String,
    val detailLabel: String,
    val privacyNote: String
) {
    KM_1(
        wireCode = 1,
        gridStepDeg = 0.01,
        shortLabel = "~1 km",
        detailLabel = "Neighborhood (~1 km / 0.01°)",
        privacyNote = "Higher location detail — best with a Private Circle Passphrase."
    ),
    KM_5(
        wireCode = 2,
        gridStepDeg = 0.05,
        shortLabel = "~5 km",
        detailLabel = "Town / District (~5 km / 0.05°)",
        privacyNote = "Strong neighborhood privacy with useful local rain/wind detail."
    ),
    KM_11(
        wireCode = 3,
        gridStepDeg = 0.1,
        shortLabel = "~11 km",
        detailLabel = "City / Metro (~11 km / 0.1°)",
        privacyNote = "Balanced default — hides street & block while helping nearby users."
    ),
    KM_25(
        wireCode = 4,
        gridStepDeg = 0.25,
        shortLabel = "~25 km",
        detailLabel = "County / Region (~25 km / 0.25°)",
        privacyNote = "Maximum spatial anonymity for rural or sensitive locations."
    );

    companion object {
        fun fromWireCode(code: Byte): MeshZonePrecision =
            entries.firstOrNull { it.wireCode == code } ?: KM_11
    }
}

/**
 * Temporal rounding interval applied to observation timestamps before encryption
 * to prevent submit-second timing correlation.
 */
enum class MeshTimeFuzzing(
    val intervalMinutes: Int,
    val shortLabel: String
) {
    MIN_5(5, "5 min"),
    MIN_15(15, "15 min"),
    MIN_30(30, "30 min");

    val intervalSeconds: Long get() = intervalMinutes * 60L
}

/**
 * How long received encrypted peer observations remain visible in SkyPulse before expiring.
 */
enum class MeshReportLifetime(
    val hours: Int,
    val shortLabel: String
) {
    HOURS_1(1, "1 hr"),
    HOURS_3(3, "3 hrs"),
    HOURS_6(6, "6 hrs");

    val durationMillis: Long get() = hours * 3600L * 1000L
}

/**
 * Supported transport mediums carrying the exact same compact AES-256-GCM packet.
 */
enum class MeshTransportType(
    val displayName: String,
    val shortBadge: String,
    val requiresAccount: Boolean
) {
    OPEN_HTTPS_RELAY("Open HTTPS Pub-Sub Relay", "HTTPS Relay", false),
    RETICULUM_LAN_UDP("Reticulum LAN UDP Multicast", "LAN UDP", false),
    RETICULUM_TCP_HDLC("Reticulum TCP/HDLC Node (rnsd)", "RNS TCP", false),
    MESHTASTIC_LORA_TCP("Meshtastic LoRa TCP Node", "LoRa", false),
    GOOGLE_CLOUD_RELAY("Google Cloud Firestore Relay", "Cloud Mesh", true)
}

/**
 * User-configurable privacy, payload, and multi-medium transport settings for E2EE sharing.
 * All mediums are account-free except the optional Google Cloud Firestore Relay.
 */
data class MeshSharingConfig(
    val zonePrecision: MeshZonePrecision = MeshZonePrecision.KM_11,
    val timeFuzzing: MeshTimeFuzzing = MeshTimeFuzzing.MIN_5,
    val reportLifetime: MeshReportLifetime = MeshReportLifetime.HOURS_3,
    val shareTempFeel: Boolean = true,
    val shareWindEstimate: Boolean = false,
    val shareVisibilityEstimate: Boolean = false,
    val openRelayEnabled: Boolean = true,
    val openRelayBaseUrl: String = DEFAULT_OPEN_RELAY_URL,
    val reticulumLanEnabled: Boolean = true,
    val reticulumTcpEnabled: Boolean = false,
    val reticulumTcpHost: String = "",
    val reticulumTcpPort: Int = DEFAULT_RETICULUM_TCP_PORT,
    val meshtasticTcpEnabled: Boolean = false,
    val meshtasticTcpHost: String = "",
    val meshtasticTcpPort: Int = DEFAULT_MESHTASTIC_TCP_PORT,
    val googleCloudRelayEnabled: Boolean = false
) {
    fun normalized(): MeshSharingConfig {
        val cleanRelayUrl = sanitizeHttpsBaseUrl(openRelayBaseUrl) ?: DEFAULT_OPEN_RELAY_URL
        val cleanRnsHost = sanitizeHost(reticulumTcpHost)
        val cleanMeshHost = sanitizeHost(meshtasticTcpHost)
        return copy(
            openRelayBaseUrl = cleanRelayUrl,
            reticulumTcpHost = cleanRnsHost,
            reticulumTcpPort = reticulumTcpPort.coerceIn(1, 65535),
            reticulumTcpEnabled = reticulumTcpEnabled && cleanRnsHost.isNotBlank(),
            meshtasticTcpHost = cleanMeshHost,
            meshtasticTcpPort = meshtasticTcpPort.coerceIn(1, 65535),
            meshtasticTcpEnabled = meshtasticTcpEnabled && cleanMeshHost.isNotBlank()
        )
    }

    fun hasAnyAccountFreeMedium(): Boolean {
        val safe = normalized()
        return safe.openRelayEnabled ||
            safe.reticulumLanEnabled ||
            safe.reticulumTcpEnabled ||
            safe.meshtasticTcpEnabled
    }

    fun activeMediumBadges(isSignedIn: Boolean): List<String> {
        val safe = normalized()
        return buildList {
            if (safe.openRelayEnabled) add(MeshTransportType.OPEN_HTTPS_RELAY.shortBadge)
            if (safe.reticulumLanEnabled) add(MeshTransportType.RETICULUM_LAN_UDP.shortBadge)
            if (safe.reticulumTcpEnabled) add(MeshTransportType.RETICULUM_TCP_HDLC.shortBadge)
            if (safe.meshtasticTcpEnabled) add(MeshTransportType.MESHTASTIC_LORA_TCP.shortBadge)
            if (safe.googleCloudRelayEnabled && isSignedIn) add(MeshTransportType.GOOGLE_CLOUD_RELAY.shortBadge)
            if (isEmpty()) add("Share Packets")
        }
    }

    fun sharedFieldsSummary(): String {
        return buildList {
            add("Condition")
            if (shareTempFeel) add("Temp Feel")
            if (shareWindEstimate) add("Wind")
            if (shareVisibilityEstimate) add("Visibility")
        }.joinToString(", ")
    }

    companion object {
        const val DEFAULT_OPEN_RELAY_URL = "https://ntfy.sh"
        const val DEFAULT_RETICULUM_TCP_PORT = 4242
        const val DEFAULT_MESHTASTIC_TCP_PORT = 4403

        /**
         * Strictly permits HTTPS base URLs without embedded credentials, query strings, or fragments.
         * Returns null on any invalid or cleartext HTTP input so cleartext traffic is never attempted.
         */
        fun sanitizeHttpsBaseUrl(raw: String): String? {
            val trimmed = raw.trim().trimEnd('/').take(200)
            if (trimmed.isEmpty()) return null
            if (!trimmed.lowercase(Locale.US).startsWith("https://")) return null
            return try {
                val uri = URI(trimmed)
                val host = uri.host?.trim().orEmpty()
                if (host.isEmpty() || uri.userInfo != null || uri.query != null || uri.fragment != null) {
                    null
                } else {
                    val portPart = if (uri.port != -1 && uri.port != 443) ":${uri.port}" else ""
                    val pathPart = uri.path?.trimEnd('/').orEmpty()
                    "https://$host$portPart$pathPart"
                }
            } catch (_: Exception) {
                null
            }
        }

        /**
         * Allows only safe hostnames, IPv4 addresses, or bracketed IPv6 literals (no schemes/paths).
         */
        fun sanitizeHost(raw: String): String {
            val trimmed = raw.trim().take(128)
            if (trimmed.isEmpty()) return ""
            val cleaned = trimmed
                .removePrefix("tcp://")
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore('/')
                .trim()
            val allowedPattern = Regex("^[A-Za-z0-9.:\\-\\[\\]]+$")
            return if (allowedPattern.matches(cleaned)) cleaned else ""
        }
    }
}
