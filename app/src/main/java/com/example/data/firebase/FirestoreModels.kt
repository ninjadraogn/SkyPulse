package com.example.data.firebase

import androidx.annotation.Keep
import com.example.data.ai.AiChatMode
import com.example.data.ai.GroundingSource
import com.example.data.weather.GeoLocation
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class SavedLocationDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val region: String = "",
    val country: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toGeoLocation(): GeoLocation = GeoLocation(
        name = name,
        region = region,
        country = country,
        latitude = latitude,
        longitude = longitude
    )
}

@Keep
@IgnoreExtraProperties
data class ChatMessageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val mode: String = "FAST",
    val sourceTitles: List<String> = emptyList(),
    val sourceUris: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedMode(): AiChatMode =
        enumValues<AiChatMode>().firstOrNull { it.name == mode } ?: AiChatMode.FAST

    fun resolvedSources(): List<GroundingSource> {
        val count = minOf(sourceTitles.size, sourceUris.size)
        return (0 until count).mapNotNull { idx ->
            val uri = sourceUris[idx]
            if (uri.startsWith("https://")) {
                GroundingSource(title = sourceTitles[idx], uri = uri)
            } else null
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserPreferencesDoc(
    @DocumentId val id: String = "settings",
    val userId: String = "",
    val useFahrenheit: Boolean = true,
    val useMph: Boolean = true,
    val voiceAutoRead: Boolean = true,
    val alertLevel: String = "ALL",
    val portableProfileJson: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
