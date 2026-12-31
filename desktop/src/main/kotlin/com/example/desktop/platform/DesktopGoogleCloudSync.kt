package com.example.desktop.platform

import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.example.data.weather.GeoLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.awt.Desktop
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DesktopCloudSyncConfig(
    val googleClientId: String = "",
    val firebaseWebApiKey: String = "",
    val firebaseProjectId: String = "",
    val firestoreDatabaseId: String = "(default)"
) {
    val isConfigured: Boolean
        get() = googleClientId.isNotBlank() &&
            firebaseWebApiKey.isNotBlank() &&
            firebaseProjectId.isNotBlank()

    fun normalized(): DesktopCloudSyncConfig = copy(
        googleClientId = googleClientId.trim(),
        firebaseWebApiKey = firebaseWebApiKey.trim(),
        firebaseProjectId = firebaseProjectId.trim(),
        firestoreDatabaseId = firestoreDatabaseId.trim().ifBlank { "(default)" }
    )
}

data class DesktopAuthSession(
    val uid: String,
    val idToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long,
    val accountLabel: String = "Google Account"
) {
    val isExpired: Boolean
        get() = System.currentTimeMillis() >= (expiresAtMillis - 60_000L)
}

data class CloudSyncedPreferences(
    val useFahrenheit: Boolean = true,
    val useMph: Boolean = true,
    val voiceAutoRead: Boolean = false,
    val alertLevel: String = "ALL"
)

data class CloudSyncResult(
    val mergedLocations: List<GeoLocation>,
    val preferences: CloudSyncedPreferences?,
    val pushedLocations: Int,
    val pulledLocations: Int,
    val syncedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Encrypted at-rest session store for desktop Google Sign-In tokens.
 * Uses Windows DPAPI on Windows and AES-256-GCM fallback on Linux.
 * Never logs or persists plaintext refresh tokens in JSON settings files.
 */
class SecureDesktopAuthStore(private val secrets: WindowsDpapiSecretStore) {
    private val keySession = "google_auth_session_v1"
    private val keyConfig = "google_cloud_sync_config_v1"

    fun saveConfig(config: DesktopCloudSyncConfig): Boolean {
        val norm = config.normalized()
        val json = JSONObject()
            .put("clientId", norm.googleClientId)
            .put("apiKey", norm.firebaseWebApiKey)
            .put("projectId", norm.firebaseProjectId)
            .put("databaseId", norm.firestoreDatabaseId)
            .toString()
        return secrets.putSecret(keyConfig, json)
    }

    fun loadConfig(): DesktopCloudSyncConfig {
        val raw = secrets.getSecret(keyConfig) ?: return DesktopCloudSyncConfig()
        return runCatching {
            val o = JSONObject(raw)
            DesktopCloudSyncConfig(
                googleClientId = o.optString("clientId", ""),
                firebaseWebApiKey = o.optString("apiKey", ""),
                firebaseProjectId = o.optString("projectId", ""),
                firestoreDatabaseId = o.optString("databaseId", "(default)")
            ).normalized()
        }.getOrDefault(DesktopCloudSyncConfig())
    }

    fun saveSession(session: DesktopAuthSession): Boolean {
        val json = JSONObject()
            .put("uid", session.uid)
            .put("idToken", session.idToken)
            .put("refreshToken", session.refreshToken)
            .put("expiresAt", session.expiresAtMillis)
            .put("label", session.accountLabel)
            .toString()
        return secrets.putSecret(keySession, json)
    }

    fun loadSession(): DesktopAuthSession? {
        val raw = secrets.getSecret(keySession) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            val uid = o.optString("uid", "").trim()
            val idToken = o.optString("idToken", "").trim()
            val refreshToken = o.optString("refreshToken", "").trim()
            if (uid.isEmpty() || idToken.isEmpty() || refreshToken.isEmpty()) return@runCatching null
            DesktopAuthSession(
                uid = uid,
                idToken = idToken,
                refreshToken = refreshToken,
                expiresAtMillis = o.optLong("expiresAt", 0L),
                accountLabel = o.optString("label", "Google Account")
            )
        }.getOrNull()
    }

    fun clearSession() = secrets.removeSecret(keySession)

    fun clearAll() {
        secrets.removeSecret(keySession)
        secrets.removeSecret(keyConfig)
    }
}

/**
 * Cross-platform (Windows & Linux) Google OAuth 2.0 + PKCE sign-in client for installed desktop apps,
 * exchanging the Google ID token with Firebase Auth REST API so desktop shares the EXACT same UID
 * and Firestore documents as the Android app.
 *
 * Security properties:
 * - Zero embedded client secrets or API keys.
 * - Loopback listener bound strictly to `127.0.0.1` with ephemeral port and CSRF `state` verification.
 * - All outbound OAuth / Firebase / Firestore calls strictly HTTPS with redirects disabled.
 */
object DesktopGoogleAuthClient {
    private val ALLOWED_AUTH_HOSTS = setOf(
        "oauth2.googleapis.com",
        "identitytoolkit.googleapis.com",
        "securetoken.googleapis.com"
    )
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val secureRandom = SecureRandom()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps || req.url.host.lowercase(Locale.US) !in ALLOWED_AUTH_HOSTS) {
                throw IOException("Blocked disallowed auth request")
            }
            chain.proceed(req)
        }
        .build()

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun computeCodeChallengeS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun generateState(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun buildAuthorizationUrl(
        clientId: String,
        redirectUri: String,
        codeChallenge: String,
        state: String
    ): String {
        fun enc(v: String) = URLEncoder.encode(v, Charsets.UTF_8.name())
        return "https://accounts.google.com/o/oauth2/v2/auth" +
            "?client_id=${enc(clientId)}" +
            "&redirect_uri=${enc(redirectUri)}" +
            "&response_type=code" +
            "&scope=${enc("openid profile email")}" +
            "&code_challenge=${enc(codeChallenge)}" +
            "&code_challenge_method=S256" +
            "&state=${enc(state)}" +
            "&access_type=offline" +
            "&prompt=select_account"
    }

    suspend fun signInInteractive(config: DesktopCloudSyncConfig): Result<DesktopAuthSession> =
        withContext(Dispatchers.IO) {
            val norm = config.normalized()
            if (!norm.isConfigured) {
                return@withContext Result.failure(
                    IllegalArgumentException("Enter Google OAuth Client ID, Firebase Web API Key, and Project ID first.")
                )
            }

            try {
                val verifier = generateCodeVerifier()
                val challenge = computeCodeChallengeS256(verifier)
                val expectedState = generateState()

                val serverSocket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
                serverSocket.soTimeout = 120_000 // 2 minute interactive timeout
                val redirectUri = "http://127.0.0.1:${serverSocket.localPort}/callback"
                val authUrl = buildAuthorizationUrl(norm.googleClientId, redirectUri, challenge, expectedState)

                serverSocket.use { socket ->
                    // Open system browser (Windows / Linux)
                    val opened = runCatching {
                        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                            Desktop.getDesktop().browse(URI(authUrl))
                            true
                        } else {
                            // Linux fallback via xdg-open
                            ProcessBuilder("xdg-open", authUrl).start()
                            true
                        }
                    }.getOrDefault(false)

                    if (!opened) {
                        return@withContext Result.failure(IOException("Could not open browser for Google Sign-In."))
                    }

                    val client = socket.accept()
                    client.use { c ->
                        val requestLine = c.getInputStream().bufferedReader().readLine().orEmpty()
                        val params = parseCallbackQuery(requestLine)
                        val returnedState = params["state"].orEmpty()
                        val code = params["code"].orEmpty()
                        val err = params["error"].orEmpty()

                        val ok = err.isEmpty() && code.isNotBlank() && returnedState == expectedState
                        val html = if (ok) {
                            "<html><body style='font-family:sans-serif;background:#0a0c10;color:#f5f6f8;text-align:center;padding:48px'><h2>SkyPulse Sign-In Complete</h2><p>You can close this browser tab and return to SkyPulse.</p></body></html>"
                        } else {
                            "<html><body style='font-family:sans-serif;background:#0a0c10;color:#ff7a59;text-align:center;padding:48px'><h2>Sign-In Cancelled or Failed</h2><p>Please return to SkyPulse and try again.</p></body></html>"
                        }
                        val resp = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nConnection: close\r\n\r\n$html"
                        c.getOutputStream().write(resp.toByteArray(Charsets.UTF_8))
                        c.getOutputStream().flush()

                        if (err.isNotEmpty()) {
                            return@withContext Result.failure(IllegalStateException("Google Sign-In error: $err"))
                        }
                        if (returnedState != expectedState) {
                            return@withContext Result.failure(SecurityException("OAuth state mismatch — possible CSRF."))
                        }
                        if (code.isBlank()) {
                            return@withContext Result.failure(IllegalStateException("Missing OAuth authorization code."))
                        }

                        val googleIdToken = exchangeCodeForGoogleIdToken(norm.googleClientId, code, verifier, redirectUri)
                        val session = exchangeGoogleIdTokenForFirebase(norm.firebaseWebApiKey, googleIdToken, redirectUri)
                        AppDebugLogger.info(DebugCategory.FIRESTORE, "Google Sign-In completed for cross-device sync")
                        Result.success(session)
                    }
                }
            } catch (e: Exception) {
                AppDebugLogger.warn(DebugCategory.FIRESTORE, "Google Sign-In failed: ${e.javaClass.simpleName}")
                Result.failure(e)
            }
        }

    suspend fun refreshSession(
        config: DesktopCloudSyncConfig,
        session: DesktopAuthSession
    ): Result<DesktopAuthSession> = withContext(Dispatchers.IO) {
        val norm = config.normalized()
        if (norm.firebaseWebApiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Firebase Web API Key missing."))
        }
        try {
            val form = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", session.refreshToken)
                .build()
            val req = Request.Builder()
                .url("https://securetoken.googleapis.com/v1/token?key=${URLEncoder.encode(norm.firebaseWebApiKey, Charsets.UTF_8.name())}")
                .post(form)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException("Token refresh failed (HTTP ${resp.code})."))
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val expiresSec = json.optString("expires_in", "3600").toLongOrNull() ?: 3600L
                Result.success(
                    session.copy(
                        idToken = json.getString("id_token"),
                        refreshToken = json.optString("refresh_token", session.refreshToken),
                        expiresAtMillis = System.currentTimeMillis() + expiresSec * 1000L
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun exchangeCodeForGoogleIdToken(
        clientId: String,
        code: String,
        codeVerifier: String,
        redirectUri: String
    ): String {
        val form = FormBody.Builder()
            .add("client_id", clientId)
            .add("code", code)
            .add("code_verifier", codeVerifier)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", redirectUri)
            .build()
        val req = Request.Builder()
            .url("https://oauth2.googleapis.com/token")
            .post(form)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Google token exchange failed (HTTP ${resp.code}).")
            val json = JSONObject(resp.body?.string().orEmpty())
            return json.optString("id_token", "").takeIf { it.isNotBlank() }
                ?: throw IOException("Google did not return an ID token.")
        }
    }

    private fun exchangeGoogleIdTokenForFirebase(
        firebaseWebApiKey: String,
        googleIdToken: String,
        requestUri: String
    ): DesktopAuthSession {
        val bodyJson = JSONObject()
            .put("postBody", "id_token=${URLEncoder.encode(googleIdToken, Charsets.UTF_8.name())}&providerId=google.com")
            .put("requestUri", requestUri)
            .put("returnIdpCredential", true)
            .put("returnSecureToken", true)
            .toString()
        val req = Request.Builder()
            .url("https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=${URLEncoder.encode(firebaseWebApiKey, Charsets.UTF_8.name())}")
            .post(bodyJson.toRequestBody(JSON_MEDIA))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Firebase Auth sign-in failed (HTTP ${resp.code}).")
            val json = JSONObject(resp.body?.string().orEmpty())
            val uid = json.getString("localId")
            val idToken = json.getString("idToken")
            val refreshToken = json.getString("refreshToken")
            val expiresSec = json.optString("expiresIn", "3600").toLongOrNull() ?: 3600L
            // Zero-PII display label — never log raw email
            val displayLabel = json.optString("firstName", "").ifBlank { "Google Account" }
            return DesktopAuthSession(
                uid = uid,
                idToken = idToken,
                refreshToken = refreshToken,
                expiresAtMillis = System.currentTimeMillis() + expiresSec * 1000L,
                accountLabel = displayLabel
            )
        }
    }

    internal fun parseCallbackQuery(requestLine: String): Map<String, String> {
        val path = requestLine.split(" ").getOrNull(1) ?: return emptyMap()
        val query = path.substringAfter("?", "")
        if (query.isEmpty()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else URLDecoder.decode(pair.substring(0, idx), Charsets.UTF_8.name()) to
                URLDecoder.decode(pair.substring(idx + 1), Charsets.UTF_8.name())
        }.toMap()
    }
}

/**
 * Firestore REST API client for cross-device sync (Android <-> Windows <-> Linux).
 * Matches the exact document schemas enforced by `firestore.rules`:
 * - `/users/{uid}/saved_locations/{locationId}`
 * - `/users/{uid}/preferences/settings`
 */
object DesktopFirestoreSyncClient {
    private const val FIRESTORE_HOST = "firestore.googleapis.com"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps || !req.url.host.equals(FIRESTORE_HOST, ignoreCase = true)) {
                throw IOException("Blocked disallowed Firestore sync request")
            }
            chain.proceed(req)
        }
        .build()

    private fun baseUrl(config: DesktopCloudSyncConfig, uid: String): String {
        val db = URLEncoder.encode(config.firestoreDatabaseId, Charsets.UTF_8.name())
        return "https://$FIRESTORE_HOST/v1/projects/${config.firebaseProjectId}/databases/$db/documents/users/$uid"
    }

    suspend fun syncAll(
        config: DesktopCloudSyncConfig,
        session: DesktopAuthSession,
        localLocations: List<GeoLocation>,
        localPreferences: CloudSyncedPreferences
    ): Result<CloudSyncResult> = withContext(Dispatchers.IO) {
        try {
            val base = baseUrl(config.normalized(), session.uid)
            val remotePrefs = pullPreferences(base, session.idToken)
            val prefsToUse = if (remotePrefs != null) {
                remotePrefs
            } else {
                pushPreferences(base, session.uid, session.idToken, localPreferences)
                localPreferences
            }

            val remoteLocations = pullSavedLocations(base, session.idToken)
            val merged = mergeLocations(localLocations, remoteLocations)
            var pushed = 0
            localLocations.forEach { local ->
                val existsRemotely = remoteLocations.any { sameCity(it, local) }
                if (!existsRemotely) {
                    if (pushSavedLocation(base, session.uid, session.idToken, local)) pushed++
                }
            }
            val pulled = remoteLocations.count { remote -> localLocations.none { sameCity(it, remote) } }

            AppDebugLogger.info(DebugCategory.FIRESTORE, "Synced $pulled pulled / $pushed pushed locations")
            Result.success(
                CloudSyncResult(
                    mergedLocations = merged,
                    preferences = prefsToUse,
                    pushedLocations = pushed,
                    pulledLocations = pulled
                )
            )
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.FIRESTORE, "Cloud sync failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        }
    }

    suspend fun pushPreferencesOnly(
        config: DesktopCloudSyncConfig,
        session: DesktopAuthSession,
        prefs: CloudSyncedPreferences
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(config.normalized(), session.uid)
            pushPreferences(base, session.uid, session.idToken, prefs)
        }.getOrDefault(false)
    }

    private fun pullPreferences(base: String, idToken: String): CloudSyncedPreferences? {
        val req = Request.Builder()
            .url("$base/preferences/settings")
            .header("Authorization", "Bearer $idToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val fields = JSONObject(resp.body?.string().orEmpty()).optJSONObject("fields") ?: return null
            return parsePreferencesFields(fields)
        }
    }

    private fun pushPreferences(
        base: String,
        uid: String,
        idToken: String,
        prefs: CloudSyncedPreferences
    ): Boolean {
        val body = encodePreferencesDocument(uid, prefs).toString()
        val req = Request.Builder()
            .url("$base/preferences/settings")
            .header("Authorization", "Bearer $idToken")
            .patch(body.toRequestBody(JSON_MEDIA))
            .build()
        httpClient.newCall(req).execute().use { resp -> return resp.isSuccessful }
    }

    private fun pullSavedLocations(base: String, idToken: String): List<GeoLocation> {
        val req = Request.Builder()
            .url("$base/saved_locations?pageSize=50")
            .header("Authorization", "Bearer $idToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val docs = JSONObject(resp.body?.string().orEmpty()).optJSONArray("documents") ?: JSONArray()
            return buildList {
                for (i in 0 until docs.length()) {
                    val fields = docs.optJSONObject(i)?.optJSONObject("fields") ?: continue
                    parseLocationFields(fields)?.let(::add)
                }
            }
        }
    }

    private fun pushSavedLocation(
        base: String,
        uid: String,
        idToken: String,
        location: GeoLocation
    ): Boolean {
        val docId = safeLocationDocId(location)
        val body = encodeLocationDocument(uid, location).toString()
        val req = Request.Builder()
            .url("$base/saved_locations/$docId")
            .header("Authorization", "Bearer $idToken")
            .patch(body.toRequestBody(JSON_MEDIA))
            .build()
        httpClient.newCall(req).execute().use { resp -> return resp.isSuccessful }
    }

    internal fun encodePreferencesDocument(uid: String, prefs: CloudSyncedPreferences): JSONObject {
        val nowIso = Instant.now().toString()
        val safeLevel = if (prefs.alertLevel in setOf("ALL", "MODERATE", "SEVERE", "EXTREME")) prefs.alertLevel else "ALL"
        return JSONObject().put(
            "fields",
            JSONObject()
                .put("userId", JSONObject().put("stringValue", uid))
                .put("useFahrenheit", JSONObject().put("booleanValue", prefs.useFahrenheit))
                .put("useMph", JSONObject().put("booleanValue", prefs.useMph))
                .put("voiceAutoRead", JSONObject().put("booleanValue", prefs.voiceAutoRead))
                .put("alertLevel", JSONObject().put("stringValue", safeLevel))
                .put("createdAt", JSONObject().put("timestampValue", nowIso))
                .put("updatedAt", JSONObject().put("timestampValue", nowIso))
        )
    }

    internal fun parsePreferencesFields(fields: JSONObject): CloudSyncedPreferences = CloudSyncedPreferences(
        useFahrenheit = fields.optJSONObject("useFahrenheit")?.optBoolean("booleanValue", true) ?: true,
        useMph = fields.optJSONObject("useMph")?.optBoolean("booleanValue", true) ?: true,
        voiceAutoRead = fields.optJSONObject("voiceAutoRead")?.optBoolean("booleanValue", false) ?: false,
        alertLevel = fields.optJSONObject("alertLevel")?.optString("stringValue", "ALL") ?: "ALL"
    )

    internal fun encodeLocationDocument(uid: String, loc: GeoLocation): JSONObject {
        val nowIso = Instant.now().toString()
        return JSONObject().put(
            "fields",
            JSONObject()
                .put("userId", JSONObject().put("stringValue", uid))
                .put("name", JSONObject().put("stringValue", loc.name.trim().take(100)))
                .put("region", JSONObject().put("stringValue", loc.region.trim().take(100)))
                .put("country", JSONObject().put("stringValue", loc.country.trim().take(100)))
                .put("latitude", JSONObject().put("doubleValue", loc.latitude.coerceIn(-90.0, 90.0)))
                .put("longitude", JSONObject().put("doubleValue", loc.longitude.coerceIn(-180.0, 180.0)))
                .put("pinned", JSONObject().put("booleanValue", false))
                .put("createdAt", JSONObject().put("timestampValue", nowIso))
                .put("updatedAt", JSONObject().put("timestampValue", nowIso))
        )
    }

    internal fun parseLocationFields(fields: JSONObject): GeoLocation? {
        val name = fields.optJSONObject("name")?.optString("stringValue", "")?.trim().orEmpty()
        if (name.isEmpty()) return null
        val lat = fields.optJSONObject("latitude")?.let {
            if (it.has("doubleValue")) it.optDouble("doubleValue") else it.optLong("integerValue").toDouble()
        } ?: return null
        val lon = fields.optJSONObject("longitude")?.let {
            if (it.has("doubleValue")) it.optDouble("doubleValue") else it.optLong("integerValue").toDouble()
        } ?: return null
        return GeoLocation(
            name = name,
            region = fields.optJSONObject("region")?.optString("stringValue", "").orEmpty(),
            country = fields.optJSONObject("country")?.optString("stringValue", "").orEmpty(),
            latitude = lat,
            longitude = lon
        )
    }

    internal fun safeLocationDocId(loc: GeoLocation): String {
        val raw = "${loc.name}_${loc.region}".lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_\\-]+"), "_")
            .trim('_')
            .take(64)
        return raw.ifBlank { "loc_${Math.abs(loc.hashCode())}" }
    }

    private fun sameCity(a: GeoLocation, b: GeoLocation): Boolean =
        a.name.equals(b.name, ignoreCase = true) && a.region.equals(b.region, ignoreCase = true)

    private fun mergeLocations(local: List<GeoLocation>, remote: List<GeoLocation>): List<GeoLocation> {
        val out = local.toMutableList()
        remote.forEach { r ->
            if (out.none { sameCity(it, r) }) out.add(r)
        }
        return out.take(12)
    }
}
