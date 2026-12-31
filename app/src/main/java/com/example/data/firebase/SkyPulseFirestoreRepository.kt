package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.ai.AiChatMode
import com.example.data.ai.GroundingSource
import com.example.data.weather.GeoLocation
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val SETTINGS_DOC_ID = "settings"

class SkyPulseFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : SkyPulseDataRepository {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user operation." }
        }
        return uid
    }

    override fun observeSavedLocations(userId: String): Flow<List<SavedLocationDoc>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/saved_locations"
        emitAll(
            db.collection("users").document(uid).collection("saved_locations")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedLocationDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<SavedLocationDoc> { it.pinned }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun saveLocation(userId: String, location: GeoLocation, pinned: Boolean): Result<String> {
        var docPath = "users/$userId/saved_locations"
        return try {
            val uid = requireUserId(userId)
            val safeName = location.name.trim().take(100)
            require(safeName.isNotEmpty()) { "Location name must not be blank." }
            require(location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0) {
                "Invalid coordinates."
            }
            val docRef = db.collection("users").document(uid).collection("saved_locations").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to safeName,
                "region" to location.region.trim().take(100),
                "country" to location.country.trim().take(100),
                "latitude" to location.latitude,
                "longitude" to location.longitude,
                "pinned" to pinned,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun setLocationPinned(userId: String, locationId: String, pinned: Boolean): Result<Unit> {
        val docPath = "users/$userId/saved_locations/$locationId"
        return try {
            val uid = requireUserId(userId)
            require(locationId.isNotBlank()) { "Location ID must not be blank." }
            db.collection("users").document(uid)
                .collection("saved_locations").document(locationId)
                .update(
                    mapOf(
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteLocation(userId: String, locationId: String): Result<Unit> {
        val docPath = "users/$userId/saved_locations/$locationId"
        return try {
            val uid = requireUserId(userId)
            require(locationId.isNotBlank()) { "Location ID must not be blank." }
            db.collection("users").document(uid)
                .collection("saved_locations").document(locationId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override fun observeChatMessages(userId: String): Flow<List<ChatMessageDoc>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/chat_messages"
        emitAll(
            db.collection("users").document(uid).collection("chat_messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessageDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun addChatMessage(
        userId: String,
        role: String,
        text: String,
        mode: AiChatMode,
        sources: List<GroundingSource>
    ): Result<Unit> {
        var docPath = "users/$userId/chat_messages"
        return try {
            val uid = requireUserId(userId)
            val safeRole = if (role == "model") "model" else "user"
            val safeText = text.trim().take(8000)
            require(safeText.isNotEmpty()) { "Chat message must not be blank." }

            val validSources = sources.filter { it.uri.startsWith("https://") }.take(8)
            val docRef = db.collection("users").document(uid).collection("chat_messages").document()
            docPath = docRef.path

            val rawMap = mutableMapOf<String, Any?>(
                "userId" to uid,
                "role" to safeRole,
                "text" to safeText,
                "mode" to mode.name,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (validSources.isNotEmpty()) {
                rawMap["sourceTitles"] = validSources.map { it.title.take(120) }
                rawMap["sourceUris"] = validSources.map { it.uri.take(500) }
            }
            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun clearChatHistory(userId: String, messageIds: List<String>): Result<Unit> {
        val path = "users/$userId/chat_messages"
        return try {
            val uid = requireUserId(userId)
            val col = db.collection("users").document(uid).collection("chat_messages")
            messageIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.filter { it.isNotBlank() }.forEach { id ->
                    batch.delete(col.document(id))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override fun observePreferences(userId: String): Flow<UserPreferencesDoc> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/preferences/$SETTINGS_DOC_ID"
        emitAll(
            db.collection("users").document(uid)
                .collection("preferences").document(SETTINGS_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserPreferencesDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: UserPreferencesDoc(userId = uid)
                    } else {
                        UserPreferencesDoc(userId = uid)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun savePreferences(
        userId: String,
        useFahrenheit: Boolean,
        useMph: Boolean,
        voiceAutoRead: Boolean,
        alertLevel: String
    ): Result<Unit> {
        val path = "users/$userId/preferences/$SETTINGS_DOC_ID"
        return try {
            val uid = requireUserId(userId)
            val safeLevel = if (alertLevel in setOf("ALL", "MODERATE", "SEVERE", "EXTREME")) {
                alertLevel
            } else {
                "ALL"
            }
            val docRef = db.collection("users").document(uid)
                .collection("preferences").document(SETTINGS_DOC_ID)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "useFahrenheit" to useFahrenheit,
                        "useMph" to useMph,
                        "voiceAutoRead" to voiceAutoRead,
                        "alertLevel" to safeLevel,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "useFahrenheit" to useFahrenheit,
                        "useMph" to useMph,
                        "voiceAutoRead" to voiceAutoRead,
                        "alertLevel" to safeLevel,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun savePortableSettingsProfile(userId: String, profileJson: String): Result<Unit> {
        val path = "users/$userId/preferences/$SETTINGS_DOC_ID"
        return try {
            val uid = requireUserId(userId)
            require(profileJson.length <= 32_768) {
                "Portable settings profile exceeds 32 KB Firestore rule limit."
            }
            val docRef = db.collection("users").document(uid)
                .collection("preferences").document(SETTINGS_DOC_ID)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "portableProfileJson" to profileJson,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "useFahrenheit" to true,
                        "useMph" to true,
                        "voiceAutoRead" to true,
                        "alertLevel" to "ALL",
                        "portableProfileJson" to profileJson,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
