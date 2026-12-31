package com.example.data.mesh

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

@Keep
@IgnoreExtraProperties
data class EncryptedWeatherReportDoc(
    @DocumentId val id: String = "",
    val protocolVersion: Int = EncryptedWeatherMeshCrypto.PROTOCOL_VERSION,
    val cellHash: String = "",
    val timeBucket: String = "",
    val ciphertextB64: String = "",
    val ivB64: String = "",
    val saltB64: String = "",
    val ephemeralAuthorHash: String = "",
    val createdAt: Timestamp? = null
)

data class RegionalMeshSnapshot(
    val gridCell: EncryptedWeatherMeshCrypto.RegionalGridCell,
    val blindCellTagPreview: String,
    val activeEpochBucket: String,
    val isPrivateCircle: Boolean,
    val reports: List<EncryptedWeatherMeshCrypto.DecryptedRegionalReport>,
    val rejectedCiphertextCount: Int = 0
) {
    val totalRecentCount: Int get() = reports.size
    val otherUsersCount: Int get() = reports.count { !it.isOwnReport }
    val ownActiveReport: EncryptedWeatherMeshCrypto.DecryptedRegionalReport?
        get() = reports.firstOrNull { it.isOwnReport }

    /** Condition counts sorted from most-reported to least-reported. */
    val conditionBreakdown: List<Pair<String, Int>>
        get() = reports
            .groupingBy { it.conditionLabel }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

    val topCondition: String?
        get() = conditionBreakdown.firstOrNull()?.first
}

/**
 * Zero-knowledge Firestore relay for Opt-In End-to-End Encrypted Regional Weather Reports.
 *
 * All encryption, key derivation, and AES-256-GCM authentication happen strictly on-device.
 * Firestore receives ONLY opaque Base64 ciphertexts under blind HMAC-SHA256 ~11 km grid tags
 * and verifies rotating SHA-256 author commitments without ever storing plaintext user IDs.
 */
class EncryptedWeatherMeshRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireSignedInUid(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In is required to join the encrypted weather mesh.")
    }

    /**
     * Streams and decrypts recent (<= 3 hour) E2EE weather reports for the coarse ~11 km cell
     * containing [latitude]/[longitude]. Unauthenticated callers or non-opted-in users should
     * never invoke this stream.
     */
    fun observeRegionalReports(
        latitude: Double,
        longitude: Double,
        circlePassphrase: String?,
        config: MeshSharingConfig = MeshSharingConfig()
    ): Flow<RegionalMeshSnapshot> = flow {
        val uid = requireSignedInUid()
        val cell = EncryptedWeatherMeshCrypto.toRegionalGridCell(latitude, longitude, config.zonePrecision)
        val cellHash = EncryptedWeatherMeshCrypto.computeBlindCellHash(cell, circlePassphrase)
        val path = "weather_cells/$cellHash/reports"

        // Matches firestore.rules allow list 1:1 (cellHash + protocolVersion + limit <= 30)
        val query = db.collection("weather_cells")
            .document(cellHash)
            .collection("reports")
            .whereEqualTo("cellHash", cellHash)
            .whereEqualTo("protocolVersion", EncryptedWeatherMeshCrypto.PROTOCOL_VERSION)
            .limit(30)

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    val docs = snapshot.toObjects(
                        EncryptedWeatherReportDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    withContext(Dispatchers.Default) {
                        val nowMs = System.currentTimeMillis()
                        val ttlMs = config.reportLifetime.durationMillis
                        val minValidEpochSec = (nowMs - ttlMs) / 1000L
                        val validBuckets = setOf(
                            EncryptedWeatherMeshCrypto.currentTimeBucket(nowMs),
                            EncryptedWeatherMeshCrypto.previousTimeBucket(nowMs)
                        )
                        var rejected = 0
                        val decrypted = mutableListOf<EncryptedWeatherMeshCrypto.DecryptedRegionalReport>()

                        for (doc in docs) {
                            if (doc.timeBucket !in validBuckets) continue
                            val createdMs = doc.createdAt?.toDate()?.time
                            if (createdMs != null && (nowMs - createdMs) > ttlMs) {
                                continue
                            }

                            val envelope = EncryptedWeatherMeshCrypto.EncryptedReportEnvelope(
                                protocolVersion = doc.protocolVersion,
                                cellHash = doc.cellHash,
                                timeBucket = doc.timeBucket,
                                ciphertextB64 = doc.ciphertextB64,
                                ivB64 = doc.ivB64,
                                saltB64 = doc.saltB64,
                                ephemeralAuthorHash = doc.ephemeralAuthorHash,
                                zonePrecision = config.zonePrecision
                            )
                            val plain = EncryptedWeatherMeshCrypto.decryptReport(
                                reportId = doc.id,
                                envelope = envelope,
                                expectedCell = cell,
                                circlePassphrase = circlePassphrase,
                                currentUid = uid,
                                sourceTransport = "Cloud Mesh"
                            )
                            if (plain != null && plain.roundedEpochSec >= minValidEpochSec) {
                                decrypted.add(plain)
                            } else {
                                rejected++
                            }
                        }

                        // Keep only the newest report per ephemeral author commitment to prevent flood bias
                        val deduplicated = decrypted
                            .sortedByDescending { it.roundedEpochSec }
                            .distinctBy { doc ->
                                docs.firstOrNull { it.id == doc.reportId }?.ephemeralAuthorHash ?: doc.reportId
                            }

                        RegionalMeshSnapshot(
                            gridCell = cell,
                            blindCellTagPreview = "${cellHash.take(8)}…${cellHash.takeLast(6)}",
                            activeEpochBucket = EncryptedWeatherMeshCrypto.currentTimeBucket(nowMs),
                            isPrivateCircle = !circlePassphrase.isNullOrBlank(),
                            reports = deduplicated,
                            rejectedCiphertextCount = rejected
                        )
                    }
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

    /**
     * Encrypts and broadcasts a zero-PII regional weather observation to the configured zone cell.
     * Returns the created document ID + blind cellHash so the author can later revoke it.
     */
    suspend fun broadcastEncryptedReport(
        latitude: Double,
        longitude: Double,
        conditionLabel: String,
        tempFeelDelta: String,
        circlePassphrase: String?,
        config: MeshSharingConfig = MeshSharingConfig(),
        windEstimate: String? = null,
        visibilityEstimate: String? = null,
        previousReportToRevoke: Pair<String, String>? = null
    ): Result<Pair<String, String>> {
        var docPath = "weather_cells/unknown/reports"
        return try {
            val uid = requireSignedInUid()
            val envelope = withContext(Dispatchers.Default) {
                EncryptedWeatherMeshCrypto.encryptReport(
                    uid = uid,
                    latitude = latitude,
                    longitude = longitude,
                    conditionLabel = conditionLabel,
                    tempFeelDelta = tempFeelDelta,
                    circlePassphrase = circlePassphrase,
                    config = config,
                    windEstimate = windEstimate,
                    visibilityEstimate = visibilityEstimate
                )
            }

            // Revoke previous report in same cell if replacing
            if (previousReportToRevoke != null) {
                val (prevCellHash, prevReportId) = previousReportToRevoke
                if (prevCellHash.length == 64 && prevReportId.isNotBlank()) {
                    runCatching {
                        db.collection("weather_cells")
                            .document(prevCellHash)
                            .collection("reports")
                            .document(prevReportId)
                            .delete()
                            .await()
                    }
                }
            }

            val docRef = db.collection("weather_cells")
                .document(envelope.cellHash)
                .collection("reports")
                .document()
            docPath = docRef.path

            val payload = mapOf(
                "protocolVersion" to envelope.protocolVersion,
                "cellHash" to envelope.cellHash,
                "timeBucket" to envelope.timeBucket,
                "ciphertextB64" to envelope.ciphertextB64,
                "ivB64" to envelope.ivB64,
                "saltB64" to envelope.saltB64,
                "ephemeralAuthorHash" to envelope.ephemeralAuthorHash,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(envelope.cellHash to docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Revokes/deletes the current user's previously broadcast encrypted report.
     * Verified server-side via rotating SHA-256 author commitment in firestore.rules.
     */
    suspend fun revokeEncryptedReport(cellHash: String, reportId: String): Result<Unit> {
        val docPath = "weather_cells/$cellHash/reports/$reportId"
        return try {
            requireSignedInUid()
            require(cellHash.length == 64 && reportId.isNotBlank()) { "Invalid report reference." }
            db.collection("weather_cells")
                .document(cellHash)
                .collection("reports")
                .document(reportId)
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
}
