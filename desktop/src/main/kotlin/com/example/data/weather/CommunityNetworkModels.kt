package com.example.data.weather

import com.example.desktop.platform.WindowsDpapiSecretStore
import org.json.JSONObject

private const val KEY_COMMUNITY_DPAPI_PREFIX = "community_net_"

enum class CommunityNetworkId(
    val displayName: String,
    val shortLabel: String,
    val accessBadge: String,
    val requiresAccount: Boolean,
    val isPaidOrCreditBased: Boolean,
    val defaultEnabled: Boolean,
    val coverageSummary: String,
    val portalUrlLabel: String,
    val primaryKeyLabel: String = "",
    val primaryPlaceholder: String = "",
    val secondaryKeyLabel: String = "",
    val secondaryPlaceholder: String = "",
    val setupSteps: List<String> = emptyList()
) {
    SENSOR_COMMUNITY(
        displayName = "Sensor.Community",
        shortLabel = "Sensor.Comm",
        accessBadge = "Free • No Key",
        requiresAccount = false,
        isPaidOrCreditBased = false,
        defaultEnabled = true,
        coverageSummary = "Volunteer outdoor sensors worldwide (temp, humidity, pressure, PM2.5).",
        portalUrlLabel = "sensor.community"
    ),
    NOAA_AVIATION_METAR(
        displayName = "NOAA Global METAR",
        shortLabel = "Global METAR",
        accessBadge = "Free • No Key",
        requiresAccount = false,
        isPaidOrCreditBased = false,
        defaultEnabled = true,
        coverageSummary = "Official airport and surface stations worldwide via Aviation Weather Center.",
        portalUrlLabel = "aviationweather.gov"
    ),
    SYNOPTIC_CWOP(
        displayName = "CWOP & MesoWest (Synoptic)",
        shortLabel = "Synoptic/CWOP",
        accessBadge = "Free Account",
        requiresAccount = true,
        isPaidOrCreditBased = false,
        defaultEnabled = false,
        coverageSummary = "Citizen CWOP, MesoWest, RAWS wildfire, and DOT road weather stations.",
        portalUrlLabel = "synopticdata.com",
        primaryKeyLabel = "Synoptic API Token",
        primaryPlaceholder = "Paste your public token",
        setupSteps = listOf(
            "Visit synopticdata.com and register for a free developer/public account.",
            "Open the Customer Console → API Tokens and create or copy your public API token.",
            "Paste the token below and tap Save & Test to blend CWOP & MesoWest stations."
        )
    ),
    NETATMO_PUBLIC(
        displayName = "Netatmo Weathermap",
        shortLabel = "Netatmo",
        accessBadge = "Free Account",
        requiresAccount = true,
        isPaidOrCreditBased = false,
        defaultEnabled = false,
        coverageSummary = "Public neighborhood Netatmo outdoor modules (temp, humidity, pressure).",
        portalUrlLabel = "dev.netatmo.com",
        primaryKeyLabel = "OAuth Access Token",
        primaryPlaceholder = "Paste Bearer access token",
        setupSteps = listOf(
            "Sign in at dev.netatmo.com and create a free app under My Apps.",
            "Use the Token Generator inside your app page with the read_station scope.",
            "Copy the generated Access Token, paste it below, and tap Save & Test."
        )
    ),
    XWEATHER_PWSWEATHER(
        displayName = "PWSweather (Xweather)",
        shortLabel = "PWSweather",
        accessBadge = "Free for Owners",
        requiresAccount = true,
        isPaidOrCreditBased = false,
        defaultEnabled = false,
        coverageSummary = "Global PWSweather community stations and nearby surface observations.",
        portalUrlLabel = "xweather.com",
        primaryKeyLabel = "Xweather Client ID",
        primaryPlaceholder = "Paste Client ID",
        secondaryKeyLabel = "Xweather Client Secret",
        secondaryPlaceholder = "Paste Client Secret",
        setupSteps = listOf(
            "Log into pwsweather.com (free API access if you share a station) or xweather.com.",
            "Open your Xweather Account → Apps and create or copy your Client ID and Client Secret.",
            "Paste both credentials below and tap Save & Test."
        )
    ),
    PURPLEAIR(
        displayName = "PurpleAir Outdoor Sensors",
        shortLabel = "PurpleAir",
        accessBadge = "Paid API Credits",
        requiresAccount = true,
        isPaidOrCreditBased = true,
        defaultEnabled = false,
        coverageSummary = "Dense backyard outdoor sensors for temperature, humidity, pressure, and PM2.5.",
        portalUrlLabel = "develop.purpleair.com",
        primaryKeyLabel = "PurpleAir Read API Key",
        primaryPlaceholder = "Paste X-API-Key read key",
        setupSteps = listOf(
            "Sign in at develop.purpleair.com and add API credits (read requests are billed per call).",
            "Create a new Read Key under API Keys in your PurpleAir developer dashboard.",
            "Paste the Read Key below and tap Save & Test (only outdoor sensors are queried)."
        )
    );

    val requiresSecondaryKey: Boolean
        get() = secondaryKeyLabel.isNotBlank()

    companion object {
        val defaultEnabledSet: Set<CommunityNetworkId>
            get() = entries.filter { it.defaultEnabled }.toSet()
    }
}

data class CommunityNetworkCredentials(
    val primaryKey: String = "",
    val secondaryKey: String = ""
) {
    val hasPrimary: Boolean get() = primaryKey.isNotBlank()
    val hasSecondary: Boolean get() = secondaryKey.isNotBlank()

    fun isCompleteFor(network: CommunityNetworkId): Boolean {
        if (!network.requiresAccount) return true
        return if (network.requiresSecondaryKey) hasPrimary && hasSecondary else hasPrimary
    }
}

sealed interface CommunityNetworkTestState {
    data object Idle : CommunityNetworkTestState
    data object Testing : CommunityNetworkTestState
    data class Success(val stationCount: Int) : CommunityNetworkTestState
    data class Error(val message: String) : CommunityNetworkTestState
}

data class UnavailableNetworkInfo(
    val name: String,
    val badge: String,
    val reason: String
)

val UNAVAILABLE_PUBLIC_NETWORKS: List<UnavailableNetworkInfo> = listOf(
    UnavailableNetworkInfo(
        name = "Weather Underground (Neighbors)",
        badge = "Closed Public API",
        reason = "Third-party access to other people's stations is closed. Your own WU station is supported under Personal Weather Station."
    ),
    UnavailableNetworkInfo(
        name = "Ambient / Ecowitt / Tempest (Neighbors)",
        badge = "Owner Keys Only",
        reason = "Their official APIs only expose stations tied to the account owner's keys. Connect your own station under Personal Weather Station."
    ),
    UnavailableNetworkInfo(
        name = "Weathercloud",
        badge = "No Public Pull API",
        reason = "Official API only supports uploading your own data; reading other stations requires private web-dashboard cookies."
    ),
    UnavailableNetworkInfo(
        name = "AWEKAS",
        badge = "Restricted Access",
        reason = "No open public API is offered for apps to automatically pull nearby neighborhood stations."
    )
)

/**
 * Validates user-entered API keys, tokens, and client credentials before storing or sending them.
 */
object CommunityNetworkKeyValidator {
    private val SAFE_TOKEN_REGEX = Regex("^[A-Za-z0-9._~:/+\\-=|]{6,512}$")

    fun validate(raw: String, label: String, required: Boolean = true): Result<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return if (required) Result.failure(IllegalArgumentException("Enter your $label."))
            else Result.success("")
        }
        if (trimmed.length > 512) {
            return Result.failure(IllegalArgumentException("$label is too long (max 512 characters)."))
        }
        if (trimmed.any { it.isWhitespace() || it.code < 33 || it.code > 126 } || !SAFE_TOKEN_REGEX.matches(trimmed)) {
            return Result.failure(IllegalArgumentException("$label contains invalid spaces or characters."))
        }
        return Result.success(trimmed)
    }

    fun validateForNetwork(
        network: CommunityNetworkId,
        primaryRaw: String,
        secondaryRaw: String = ""
    ): Result<CommunityNetworkCredentials> {
        if (!network.requiresAccount) return Result.success(CommunityNetworkCredentials())
        val primary = validate(primaryRaw, network.primaryKeyLabel, required = true)
            .getOrElse { return Result.failure(it) }
        val secondary = if (network.requiresSecondaryKey) {
            validate(secondaryRaw, network.secondaryKeyLabel, required = true)
                .getOrElse { return Result.failure(it) }
        } else {
            ""
        }
        return Result.success(CommunityNetworkCredentials(primaryKey = primary, secondaryKey = secondary))
    }
}

/**
 * Encrypts per-network public weather API tokens & client credentials at rest using
 * Windows DPAPI (CurrentUser scope) via [WindowsDpapiSecretStore].
 * Never writes plaintext secrets to JSON or Windows Registry.
 */
class SecureCommunityCredentialStore(private val secrets: WindowsDpapiSecretStore) {

    fun saveCredentials(network: CommunityNetworkId, credentials: CommunityNetworkCredentials): Boolean {
        val cleanPrimary = credentials.primaryKey.trim()
        val cleanSecondary = credentials.secondaryKey.trim()
        if (cleanPrimary.isEmpty() && cleanSecondary.isEmpty()) {
            clearNetwork(network)
            return true
        }
        val payload = JSONObject()
            .put("primary", cleanPrimary)
            .put("secondary", cleanSecondary)
            .toString()
        return secrets.putSecret("$KEY_COMMUNITY_DPAPI_PREFIX${network.name}", payload)
    }

    fun loadCredentials(network: CommunityNetworkId): CommunityNetworkCredentials? {
        val raw = secrets.getSecret("$KEY_COMMUNITY_DPAPI_PREFIX${network.name}") ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val creds = CommunityNetworkCredentials(
                primaryKey = json.optString("primary", "").trim(),
                secondaryKey = json.optString("secondary", "").trim()
            )
            creds.takeIf { it.isCompleteFor(network) }
        }.getOrNull()
    }

    fun loadAllCredentials(): Map<CommunityNetworkId, CommunityNetworkCredentials> {
        val result = mutableMapOf<CommunityNetworkId, CommunityNetworkCredentials>()
        for (id in CommunityNetworkId.entries) {
            if (!id.requiresAccount) continue
            loadCredentials(id)?.let { result[id] = it }
        }
        return result
    }

    fun configuredNetworkIds(): Set<CommunityNetworkId> {
        return CommunityNetworkId.entries
            .filter { id -> id.requiresAccount && secrets.hasSecret("$KEY_COMMUNITY_DPAPI_PREFIX${id.name}") }
            .toSet()
    }

    fun hasCredentials(network: CommunityNetworkId): Boolean = network in configuredNetworkIds()

    fun clearNetwork(network: CommunityNetworkId) {
        secrets.removeSecret("$KEY_COMMUNITY_DPAPI_PREFIX${network.name}")
    }

    fun clearAll() {
        CommunityNetworkId.entries.forEach { clearNetwork(it) }
    }
}
