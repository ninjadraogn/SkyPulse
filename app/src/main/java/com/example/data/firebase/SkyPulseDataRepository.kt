package com.example.data.firebase

import android.content.Context
import com.example.data.ai.AiChatMode
import com.example.data.ai.GroundingSource
import com.example.data.weather.GeoLocation
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Common data persistence contract implemented by both:
 * 1. [LocalPrivateDataRepository] — default 100% on-device private mode (no sign-in, zero cloud sync)
 * 2. [SkyPulseFirestoreRepository] — optional Google Account cloud sync when the user explicitly signs in
 */
interface SkyPulseDataRepository {
    fun observeSavedLocations(userId: String): Flow<List<SavedLocationDoc>>
    suspend fun saveLocation(userId: String, location: GeoLocation, pinned: Boolean = false): Result<String>
    suspend fun setLocationPinned(userId: String, locationId: String, pinned: Boolean): Result<Unit>
    suspend fun deleteLocation(userId: String, locationId: String): Result<Unit>
    fun observeChatMessages(userId: String): Flow<List<ChatMessageDoc>>
    suspend fun addChatMessage(
        userId: String,
        role: String,
        text: String,
        mode: AiChatMode,
        sources: List<GroundingSource> = emptyList()
    ): Result<Unit>
    suspend fun clearChatHistory(userId: String, messageIds: List<String>): Result<Unit>
    fun observePreferences(userId: String): Flow<UserPreferencesDoc>
    suspend fun savePreferences(
        userId: String,
        useFahrenheit: Boolean,
        useMph: Boolean,
        voiceAutoRead: Boolean,
        alertLevel: String
    ): Result<Unit>
    suspend fun savePortableSettingsProfile(userId: String, profileJson: String): Result<Unit>
}

private const val LOCAL_USER_PREFS = "skypulse_private_local_data"
private const val KEY_LOCAL_LOCATIONS = "saved_locations_json"
private const val KEY_LOCAL_PREFS = "user_preferences_json"
private const val KEY_LOCAL_CHAT = "chat_messages_json"
const val LOCAL_PRIVATE_USER_ID = "local_device_only"

/**
 * 100% on-device private repository — zero account sign-in, zero cloud sync, zero data leaving the device.
 */
class LocalPrivateDataRepository(context: Context) : SkyPulseDataRepository {
    private val prefs = context.applicationContext.getSharedPreferences(LOCAL_USER_PREFS, Context.MODE_PRIVATE)

    private val locationsFlow = MutableStateFlow(loadLocationsFromDisk())
    private val preferencesFlow = MutableStateFlow(loadPreferencesFromDisk())
    private val chatFlow = MutableStateFlow(loadChatFromDisk())

    override fun observeSavedLocations(userId: String): Flow<List<SavedLocationDoc>> = locationsFlow.asStateFlow()

    override suspend fun saveLocation(userId: String, location: GeoLocation, pinned: Boolean): Result<String> {
        return try {
            val safeName = location.name.trim().take(100)
            require(safeName.isNotEmpty()) { "Location name must not be blank." }
            require(location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0) {
                "Invalid coordinates."
            }
            val id = "loc_${UUID.randomUUID().toString().take(12)}"
            val now = Timestamp.now()
            val newDoc = SavedLocationDoc(
                id = id,
                userId = LOCAL_PRIVATE_USER_ID,
                name = safeName,
                region = location.region.trim().take(100),
                country = location.country.trim().take(100),
                latitude = location.latitude,
                longitude = location.longitude,
                pinned = pinned,
                createdAt = now,
                updatedAt = now
            )
            val updated = (locationsFlow.value + newDoc).sortedWith(
                compareByDescending<SavedLocationDoc> { it.pinned }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
            persistLocations(updated)
            locationsFlow.value = updated
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setLocationPinned(userId: String, locationId: String, pinned: Boolean): Result<Unit> {
        val updated = locationsFlow.value.map { doc ->
            if (doc.id == locationId) doc.copy(pinned = pinned, updatedAt = Timestamp.now()) else doc
        }.sortedWith(
            compareByDescending<SavedLocationDoc> { it.pinned }
                .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
        )
        persistLocations(updated)
        locationsFlow.value = updated
        return Result.success(Unit)
    }

    override suspend fun deleteLocation(userId: String, locationId: String): Result<Unit> {
        val updated = locationsFlow.value.filterNot { it.id == locationId }
        persistLocations(updated)
        locationsFlow.value = updated
        return Result.success(Unit)
    }

    override fun observeChatMessages(userId: String): Flow<List<ChatMessageDoc>> = chatFlow.asStateFlow()

    override suspend fun addChatMessage(
        userId: String,
        role: String,
        text: String,
        mode: AiChatMode,
        sources: List<GroundingSource>
    ): Result<Unit> {
        val safeRole = if (role == "model") "model" else "user"
        val safeText = text.trim().take(8000)
        if (safeText.isEmpty()) return Result.failure(IllegalArgumentException("Message must not be blank."))
        val validSources = sources.filter { it.uri.startsWith("https://") }.take(8)
        val doc = ChatMessageDoc(
            id = "msg_${UUID.randomUUID().toString().take(12)}",
            userId = LOCAL_PRIVATE_USER_ID,
            role = safeRole,
            text = safeText,
            mode = mode.name,
            sourceTitles = validSources.map { it.title.take(120) },
            sourceUris = validSources.map { it.uri.take(500) },
            createdAt = Timestamp.now()
        )
        val updated = (chatFlow.value + doc).takeLast(60)
        persistChat(updated)
        chatFlow.value = updated
        return Result.success(Unit)
    }

    override suspend fun clearChatHistory(userId: String, messageIds: List<String>): Result<Unit> {
        val removeSet = messageIds.toSet()
        val updated = chatFlow.value.filterNot { it.id in removeSet }
        persistChat(updated)
        chatFlow.value = updated
        return Result.success(Unit)
    }

    override fun observePreferences(userId: String): Flow<UserPreferencesDoc> = preferencesFlow.asStateFlow()

    override suspend fun savePreferences(
        userId: String,
        useFahrenheit: Boolean,
        useMph: Boolean,
        voiceAutoRead: Boolean,
        alertLevel: String
    ): Result<Unit> {
        val safeLevel = if (alertLevel in setOf("ALL", "MODERATE", "SEVERE", "EXTREME")) alertLevel else "ALL"
        val existingProfile = preferencesFlow.value.portableProfileJson
        val updated = UserPreferencesDoc(
            userId = LOCAL_PRIVATE_USER_ID,
            useFahrenheit = useFahrenheit,
            useMph = useMph,
            voiceAutoRead = voiceAutoRead,
            alertLevel = safeLevel,
            portableProfileJson = existingProfile,
            updatedAt = Timestamp.now()
        )
        persistPreferences(updated)
        preferencesFlow.value = updated
        return Result.success(Unit)
    }

    override suspend fun savePortableSettingsProfile(userId: String, profileJson: String): Result<Unit> {
        if (profileJson.length > 32_768) {
            return Result.failure(IllegalArgumentException("Portable profile exceeds 32 KB limit."))
        }
        val current = preferencesFlow.value
        val updated = current.copy(
            portableProfileJson = profileJson,
            updatedAt = Timestamp.now()
        )
        persistPreferences(updated)
        preferencesFlow.value = updated
        return Result.success(Unit)
    }

    private fun persistPreferences(updated: UserPreferencesDoc) {
        val obj = JSONObject()
            .put("useFahrenheit", updated.useFahrenheit)
            .put("useMph", updated.useMph)
            .put("voiceAutoRead", updated.voiceAutoRead)
            .put("alertLevel", updated.alertLevel)
            .put("portableProfileJson", updated.portableProfileJson)
        prefs.edit().putString(KEY_LOCAL_PREFS, obj.toString()).apply()
    }

    private fun loadLocationsFromDisk(): List<SavedLocationDoc> {
        val raw = prefs.getString(KEY_LOCAL_LOCATIONS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isBlank() || name.isBlank()) continue
                    val createdSec = obj.optLong("createdSec", 0L)
                    add(
                        SavedLocationDoc(
                            id = id,
                            userId = LOCAL_PRIVATE_USER_ID,
                            name = name,
                            region = obj.optString("region"),
                            country = obj.optString("country"),
                            latitude = obj.optDouble("lat", 0.0),
                            longitude = obj.optDouble("lon", 0.0),
                            pinned = obj.optBoolean("pinned", false),
                            createdAt = Timestamp(createdSec, 0),
                            updatedAt = Timestamp(createdSec, 0)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistLocations(list: List<SavedLocationDoc>) {
        val arr = JSONArray()
        list.take(30).forEach { doc ->
            arr.put(
                JSONObject()
                    .put("id", doc.id)
                    .put("name", doc.name)
                    .put("region", doc.region)
                    .put("country", doc.country)
                    .put("lat", doc.latitude)
                    .put("lon", doc.longitude)
                    .put("pinned", doc.pinned)
                    .put("createdSec", doc.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L))
            )
        }
        prefs.edit().putString(KEY_LOCAL_LOCATIONS, arr.toString()).apply()
    }

    private fun loadPreferencesFromDisk(): UserPreferencesDoc {
        val raw = prefs.getString(KEY_LOCAL_PREFS, null) ?: return UserPreferencesDoc(userId = LOCAL_PRIVATE_USER_ID)
        return try {
            val obj = JSONObject(raw)
            UserPreferencesDoc(
                userId = LOCAL_PRIVATE_USER_ID,
                useFahrenheit = obj.optBoolean("useFahrenheit", true),
                useMph = obj.optBoolean("useMph", true),
                voiceAutoRead = obj.optBoolean("voiceAutoRead", false),
                alertLevel = obj.optString("alertLevel", "ALL"),
                portableProfileJson = obj.optString("portableProfileJson", "")
            )
        } catch (_: Exception) {
            UserPreferencesDoc(userId = LOCAL_PRIVATE_USER_ID)
        }
    }

    private fun loadChatFromDisk(): List<ChatMessageDoc> {
        val raw = prefs.getString(KEY_LOCAL_CHAT, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val text = obj.optString("text")
                    if (id.isBlank() || text.isBlank()) continue
                    val titles = obj.optJSONArray("titles")?.let { a ->
                        List(a.length()) { idx -> a.optString(idx) }
                    }.orEmpty()
                    val uris = obj.optJSONArray("uris")?.let { a ->
                        List(a.length()) { idx -> a.optString(idx) }
                    }.orEmpty()
                    add(
                        ChatMessageDoc(
                            id = id,
                            userId = LOCAL_PRIVATE_USER_ID,
                            role = obj.optString("role", "user"),
                            text = text,
                            mode = obj.optString("mode", AiChatMode.FAST.name),
                            sourceTitles = titles,
                            sourceUris = uris,
                            createdAt = Timestamp(obj.optLong("createdSec", 0L), 0)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistChat(list: List<ChatMessageDoc>) {
        val arr = JSONArray()
        list.takeLast(60).forEach { msg ->
            arr.put(
                JSONObject()
                    .put("id", msg.id)
                    .put("role", msg.role)
                    .put("text", msg.text)
                    .put("mode", msg.mode)
                    .put("titles", JSONArray(msg.sourceTitles))
                    .put("uris", JSONArray(msg.sourceUris))
                    .put("createdSec", msg.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L))
            )
        }
        prefs.edit().putString(KEY_LOCAL_CHAT, arr.toString()).apply()
    }

    fun clearAllLocalData() {
        prefs.edit().clear().apply()
        locationsFlow.value = emptyList()
        preferencesFlow.value = UserPreferencesDoc(userId = LOCAL_PRIVATE_USER_ID)
        chatFlow.value = emptyList()
    }
}
