package com.example.data.mesh

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection

data class MediumDispatchOutcome(
    val mediumName: String,
    val succeeded: Boolean,
    val detail: String
)

data class TransportHealthCheck(
    val mediumName: String,
    val isReachable: Boolean,
    val isEnabled: Boolean,
    val latencyMs: Long? = null,
    val detail: String
)

/**
 * Reticulum-inspired multi-medium transport layer that carries the exact same compact
 * `SKYPULSE2.` AES-256-GCM encrypted packet simultaneously across any enabled medium:
 *
 * 1. Open HTTPS Pub-Sub Relay (e.g., `https://ntfy.sh` or self-hosted HTTPS server) — zero account.
 * 2. Reticulum LAN UDP Multicast (`239.255.77.83:42420`) — zero internet, zero account.
 * 3. Reticulum TCP/HDLC Transport Node (`rnsd`, default port 4242) — bridges LoRa RNode, packet radio, I2P.
 * 4. Meshtastic LoRa TCP Node (default port 4403) — broadcasts `<228 B` encrypted packets over LoRa radio.
 *
 * Security Invariants:
 * - Public relays strictly enforce HTTPS (`usesCleartextTraffic="false"` app-wide).
 * - Payloads are always verified through AES-256-GCM + AAD + strict allowlists before entering UI state.
 * - Zero user identifiers, emails, device IDs, or exact GPS coordinates ever leave the device.
 */
class DecentralizedMeshTransports(context: Context) {

    private val appContext = context.applicationContext
    private val seenPacketHashes = ConcurrentHashMap.newKeySet<String>()

    companion object {
        const val RETICULUM_LAN_GROUP = "239.255.77.83"
        const val RETICULUM_LAN_PORT = 42420
        const val RETICULUM_LAN_PREFIX = "RNS_SP2:"
        private const val OPEN_RELAY_POLL_INTERVAL_MS = 45_000L
        private const val MAX_HTTP_BODY_BYTES = 16_384
        private const val MAX_UDP_PACKET_BYTES = 1024
        private const val MAX_MESHTASTIC_TEXT_BYTES = 228
        private const val CONNECT_TIMEOUT_MS = 6_000
        private const val READ_TIMEOUT_MS = 6_000

        // HDLC framing bytes used by Reticulum TCPInterface
        private const val HDLC_FLAG = 0x7E
        private const val HDLC_ESC = 0x7D
        private const val HDLC_ESC_MASK = 0x20

        // Meshtastic stream framing header
        private const val MESH_START1 = 0x94
        private const val MESH_START2 = 0xC3
        private const val MESHTASTIC_BROADCAST_NODE = 0xFFFFFFFFL
        private const val MESHTASTIC_TEXT_MESSAGE_APP = 1
    }

    // -------------------------------------------------------------------------
    // 1. Open HTTPS Pub-Sub Relay (ntfy.sh-compatible, zero account)
    // -------------------------------------------------------------------------

    suspend fun publishToOpenRelay(
        baseUrl: String,
        topic: String,
        compactPacket: String
    ): MediumDispatchOutcome = withContext(Dispatchers.IO) {
        val safeBase = MeshSharingConfig.sanitizeHttpsBaseUrl(baseUrl)
            ?: return@withContext MediumDispatchOutcome("HTTPS Relay", false, "HTTPS required")
        val safeTopic = topic.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(64)
        if (safeTopic.isBlank() || !compactPacket.startsWith(EncryptedWeatherMeshCrypto.COMPACT_PREFIX)) {
            return@withContext MediumDispatchOutcome("HTTPS Relay", false, "Invalid packet/topic")
        }

        var conn: HttpsURLConnection? = null
        try {
            val url = URL("$safeBase/$safeTopic")
            conn = (url.openConnection() as? HttpsURLConnection)
                ?: return@withContext MediumDispatchOutcome("HTTPS Relay", false, "Non-HTTPS connection blocked")
            conn.requestMethod = "POST"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.doOutput = true
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            conn.setRequestProperty("Title", "SP2")
            conn.setRequestProperty("Priority", "low")
            val payloadBytes = compactPacket.toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(payloadBytes.size)
            conn.outputStream.use { out -> out.write(payloadBytes) }
            val code = conn.responseCode
            if (code in 200..299) {
                MediumDispatchOutcome("HTTPS Relay", true, "Posted (${payloadBytes.size} B)")
            } else {
                MediumDispatchOutcome("HTTPS Relay", false, "HTTP $code")
            }
        } catch (e: Exception) {
            MediumDispatchOutcome("HTTPS Relay", false, e.localizedMessage?.take(48) ?: "Relay unreachable")
        } finally {
            conn?.disconnect()
        }
    }

    fun observeOpenRelay(
        baseUrl: String,
        topic: String,
        expectedLat: Double,
        expectedLon: Double,
        config: MeshSharingConfig,
        circlePassphrase: String?,
        onRawPacketReceived: ((compactPacket: String, sourceTransport: String) -> Unit)? = null
    ): Flow<List<EncryptedWeatherMeshCrypto.DecryptedRegionalReport>> = flow {
        val safeBase = MeshSharingConfig.sanitizeHttpsBaseUrl(baseUrl) ?: return@flow
        val safeTopic = topic.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(64)
        if (safeTopic.isBlank()) return@flow

        val sinceSeconds = config.reportLifetime.durationMillis / 1000L
        while (currentCoroutineContext().isActive) {
            val fetched = fetchOpenRelayPackets(
                safeBase = safeBase,
                safeTopic = safeTopic,
                sinceSeconds = sinceSeconds
            )
            if (fetched.isNotEmpty()) {
                val decrypted = fetched.mapNotNull { rawPacket ->
                    val parsed = EncryptedWeatherMeshCrypto.importPortablePacket(
                        rawInput = rawPacket,
                        expectedLatitude = expectedLat,
                        expectedLongitude = expectedLon,
                        circlePassphrase = circlePassphrase,
                        expectedConfig = config,
                        sourceTransport = "HTTPS Relay"
                    )
                    if (parsed != null) {
                        val token = Regex("SKYPULSE2\\.[A-Za-z0-9_\\-=]+").find(rawPacket)?.value
                        if (token != null) onRawPacketReceived?.invoke(token, "HTTPS Relay")
                    }
                    parsed
                }.distinctBy { it.reportId }
                if (decrypted.isNotEmpty()) {
                    emit(decrypted)
                }
            }
            delay(OPEN_RELAY_POLL_INTERVAL_MS)
        }
    }.flowOn(Dispatchers.IO)

    private fun fetchOpenRelayPackets(
        safeBase: String,
        safeTopic: String,
        sinceSeconds: Long
    ): List<String> {
        var conn: HttpsURLConnection? = null
        return try {
            val sinceParam = sinceSeconds.coerceIn(300L, 21_600L)
            val url = URL("$safeBase/$safeTopic/json?poll=1&since=${sinceParam}s")
            conn = (url.openConnection() as? HttpsURLConnection) ?: return emptyList()
            conn.requestMethod = "GET"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.instanceFollowRedirects = false
            if (conn.responseCode !in 200..299) return emptyList()

            val body = readBoundedString(conn.inputStream, MAX_HTTP_BODY_BYTES)
            body.lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("{") && it.endsWith("}") }
                .mapNotNull { line ->
                    runCatching {
                        val obj = JSONObject(line)
                        if (obj.optString("event") == "message") {
                            obj.optString("message", "").takeIf {
                                it.contains(EncryptedWeatherMeshCrypto.COMPACT_PREFIX)
                            }
                        } else null
                    }.getOrNull()
                }
                .take(40)
                .toList()
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    // -------------------------------------------------------------------------
    // 2. Reticulum LAN UDP Multicast (zero internet, zero account)
    // -------------------------------------------------------------------------

    suspend fun broadcastReticulumLanUdp(compactPacket: String): MediumDispatchOutcome =
        withContext(Dispatchers.IO) {
            if (!compactPacket.startsWith(EncryptedWeatherMeshCrypto.COMPACT_PREFIX)) {
                return@withContext MediumDispatchOutcome("LAN UDP", false, "Invalid packet")
            }
            val lock = acquireMulticastLock()
            var socket: MulticastSocket? = null
            try {
                val frame = "$RETICULUM_LAN_PREFIX$compactPacket".toByteArray(Charsets.UTF_8)
                if (frame.size > MAX_UDP_PACKET_BYTES) {
                    return@withContext MediumDispatchOutcome("LAN UDP", false, "Frame too large")
                }
                val group = InetAddress.getByName(RETICULUM_LAN_GROUP)
                socket = MulticastSocket().apply {
                    timeToLive = 2
                    soTimeout = 2000
                }
                socket.send(DatagramPacket(frame, frame.size, group, RETICULUM_LAN_PORT))
                MediumDispatchOutcome("LAN UDP", true, "Multicast (${frame.size} B)")
            } catch (e: Exception) {
                MediumDispatchOutcome("LAN UDP", false, e.localizedMessage?.take(48) ?: "Wi-Fi unavailable")
            } finally {
                runCatching { socket?.close() }
                runCatching { if (lock?.isHeld == true) lock.release() }
            }
        }

    fun observeReticulumLanUdp(
        expectedLat: Double,
        expectedLon: Double,
        config: MeshSharingConfig,
        circlePassphrase: String?,
        onRawPacketReceived: ((compactPacket: String, sourceTransport: String) -> Unit)? = null
    ): Flow<EncryptedWeatherMeshCrypto.DecryptedRegionalReport> = flow {
        val lock = acquireMulticastLock()
        var socket: MulticastSocket? = null
        try {
            val group = InetAddress.getByName(RETICULUM_LAN_GROUP)
            socket = MulticastSocket(RETICULUM_LAN_PORT).apply {
                reuseAddress = true
                soTimeout = 2500
                joinGroup(group)
            }
            val buf = ByteArray(MAX_UDP_PACKET_BYTES)
            while (currentCoroutineContext().isActive) {
                try {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val text = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                    if (text.startsWith(RETICULUM_LAN_PREFIX)) {
                        val token = text.removePrefix(RETICULUM_LAN_PREFIX).trim()
                        val report = EncryptedWeatherMeshCrypto.importPortablePacket(
                            rawInput = token,
                            expectedLatitude = expectedLat,
                            expectedLongitude = expectedLon,
                            circlePassphrase = circlePassphrase,
                            expectedConfig = config,
                            sourceTransport = "RNS LAN UDP"
                        )
                        if (report != null && seenPacketHashes.add(report.reportId)) {
                            onRawPacketReceived?.invoke(token, "RNS LAN UDP")
                            pruneSeenCacheIfNeeded()
                            emit(report)
                        }
                    }
                } catch (_: java.net.SocketTimeoutException) {
                    // Normal periodic wake-up to honor coroutine cancellation
                }
            }
        } catch (_: Exception) {
            // Gracefully stop if device has no multicast interface active
        } finally {
            runCatching {
                socket?.leaveGroup(InetAddress.getByName(RETICULUM_LAN_GROUP))
            }
            runCatching { socket?.close() }
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
    }.flowOn(Dispatchers.IO)

    // -------------------------------------------------------------------------
    // 3. Reticulum TCP/HDLC Transport Node (rnsd) — bridges LoRa/Radio/I2P
    // -------------------------------------------------------------------------

    suspend fun publishToReticulumTcpNode(
        host: String,
        port: Int,
        compactPacket: String
    ): MediumDispatchOutcome = withContext(Dispatchers.IO) {
        val safeHost = MeshSharingConfig.sanitizeHost(host)
        if (safeHost.isBlank()) {
            return@withContext MediumDispatchOutcome("RNS TCP", false, "No host set")
        }
        val safePort = port.coerceIn(1, 65535)
        var socket: Socket? = null
        try {
            val payload = "$RETICULUM_LAN_PREFIX$compactPacket".toByteArray(Charsets.UTF_8)
            val hdlcFrame = encodeHdlcFrame(payload)
            socket = Socket()
            socket.connect(InetSocketAddress(safeHost, safePort), CONNECT_TIMEOUT_MS)
            socket.soTimeout = READ_TIMEOUT_MS
            socket.getOutputStream().use { out ->
                out.write(hdlcFrame)
                out.flush()
            }
            MediumDispatchOutcome("RNS TCP", true, "Sent to $safeHost:$safePort")
        } catch (e: Exception) {
            MediumDispatchOutcome("RNS TCP", false, e.localizedMessage?.take(48) ?: "Node unreachable")
        } finally {
            runCatching { socket?.close() }
        }
    }

    fun observeReticulumTcpNode(
        host: String,
        port: Int,
        expectedLat: Double,
        expectedLon: Double,
        config: MeshSharingConfig,
        circlePassphrase: String?,
        onRawPacketReceived: ((compactPacket: String, sourceTransport: String) -> Unit)? = null
    ): Flow<EncryptedWeatherMeshCrypto.DecryptedRegionalReport> = flow {
        val safeHost = MeshSharingConfig.sanitizeHost(host)
        if (safeHost.isBlank()) return@flow
        val safePort = port.coerceIn(1, 65535)

        while (currentCoroutineContext().isActive) {
            var socket: Socket? = null
            try {
                socket = Socket()
                socket.connect(InetSocketAddress(safeHost, safePort), CONNECT_TIMEOUT_MS)
                socket.soTimeout = 3000
                val input = socket.getInputStream()
                val frameBuf = ByteArrayOutputStream()
                var escaping = false
                while (currentCoroutineContext().isActive) {
                    val b = try {
                        input.read()
                    } catch (_: java.net.SocketTimeoutException) {
                        continue
                    }
                    if (b == -1) break
                    when {
                        b == HDLC_FLAG -> {
                            if (frameBuf.size() > 0) {
                                val text = String(frameBuf.toByteArray(), Charsets.UTF_8)
                                frameBuf.reset()
                                if (text.contains(EncryptedWeatherMeshCrypto.COMPACT_PREFIX)) {
                                    val report = EncryptedWeatherMeshCrypto.importPortablePacket(
                                        rawInput = text,
                                        expectedLatitude = expectedLat,
                                        expectedLongitude = expectedLon,
                                        circlePassphrase = circlePassphrase,
                                        expectedConfig = config,
                                        sourceTransport = "RNS TCP"
                                    )
                                    if (report != null && seenPacketHashes.add(report.reportId)) {
                                        val token = Regex("SKYPULSE2\\.[A-Za-z0-9_\\-=]+").find(text)?.value
                                        if (token != null) onRawPacketReceived?.invoke(token, "RNS TCP")
                                        pruneSeenCacheIfNeeded()
                                        emit(report)
                                    }
                                }
                            }
                        }
                        b == HDLC_ESC -> escaping = true
                        frameBuf.size() < MAX_UDP_PACKET_BYTES -> {
                            frameBuf.write(if (escaping) b xor HDLC_ESC_MASK else b)
                            escaping = false
                        }
                        else -> {
                            frameBuf.reset()
                            escaping = false
                        }
                    }
                }
            } catch (_: Exception) {
                // Retry calmly when node is temporarily offline
            } finally {
                runCatching { socket?.close() }
            }
            delay(15_000L)
        }
    }.flowOn(Dispatchers.IO)

    // -------------------------------------------------------------------------
    // 4. Meshtastic LoRa TCP Node (default port 4403, <228 B broadcast)
    // -------------------------------------------------------------------------

    suspend fun publishToMeshtasticTcpNode(
        host: String,
        port: Int,
        compactPacket: String
    ): MediumDispatchOutcome = withContext(Dispatchers.IO) {
        val safeHost = MeshSharingConfig.sanitizeHost(host)
        if (safeHost.isBlank()) {
            return@withContext MediumDispatchOutcome("LoRa", false, "No host set")
        }
        val textBytes = compactPacket.toByteArray(Charsets.UTF_8)
        if (textBytes.size > MAX_MESHTASTIC_TEXT_BYTES) {
            return@withContext MediumDispatchOutcome("LoRa", false, "Packet ${textBytes.size}B > 228B")
        }
        val safePort = port.coerceIn(1, 65535)
        var socket: Socket? = null
        try {
            val protoPayload = buildMeshtasticToRadioTextPacket(textBytes)
            val framed = frameMeshtasticStream(protoPayload)
            socket = Socket()
            socket.connect(InetSocketAddress(safeHost, safePort), CONNECT_TIMEOUT_MS)
            socket.soTimeout = READ_TIMEOUT_MS
            socket.getOutputStream().use { out ->
                out.write(framed)
                out.flush()
            }
            MediumDispatchOutcome("LoRa", true, "Broadcast (${textBytes.size} B)")
        } catch (e: Exception) {
            MediumDispatchOutcome("LoRa", false, e.localizedMessage?.take(48) ?: "Radio unreachable")
        } finally {
            runCatching { socket?.close() }
        }
    }

    fun observeMeshtasticTcpNode(
        host: String,
        port: Int,
        expectedLat: Double,
        expectedLon: Double,
        config: MeshSharingConfig,
        circlePassphrase: String?,
        onRawPacketReceived: ((compactPacket: String, sourceTransport: String) -> Unit)? = null
    ): Flow<EncryptedWeatherMeshCrypto.DecryptedRegionalReport> = flow {
        val safeHost = MeshSharingConfig.sanitizeHost(host)
        if (safeHost.isBlank()) return@flow
        val safePort = port.coerceIn(1, 65535)

        while (currentCoroutineContext().isActive) {
            var socket: Socket? = null
            try {
                socket = Socket()
                socket.connect(InetSocketAddress(safeHost, safePort), CONNECT_TIMEOUT_MS)
                socket.soTimeout = 3000
                val input = socket.getInputStream()
                while (currentCoroutineContext().isActive) {
                    val b1 = try {
                        input.read()
                    } catch (_: java.net.SocketTimeoutException) {
                        continue
                    }
                    if (b1 == -1) break
                    if (b1 != MESH_START1) continue
                    val b2 = input.read()
                    if (b2 != MESH_START2) continue
                    val lenHi = input.read()
                    val lenLo = input.read()
                    if (lenHi < 0 || lenLo < 0) break
                    val frameLen = (lenHi shl 8) or lenLo
                    if (frameLen !in 1..512) continue
                    val frame = ByteArray(frameLen)
                    var read = 0
                    while (read < frameLen) {
                        val n = input.read(frame, read, frameLen - read)
                        if (n <= 0) break
                        read += n
                    }
                    if (read == frameLen) {
                        val text = String(frame, Charsets.UTF_8)
                        if (text.contains(EncryptedWeatherMeshCrypto.COMPACT_PREFIX)) {
                            val report = EncryptedWeatherMeshCrypto.importPortablePacket(
                                rawInput = text,
                                expectedLatitude = expectedLat,
                                expectedLongitude = expectedLon,
                                circlePassphrase = circlePassphrase,
                                expectedConfig = config,
                                sourceTransport = "Meshtastic LoRa"
                            )
                            if (report != null && seenPacketHashes.add(report.reportId)) {
                                val token = Regex("SKYPULSE2\\.[A-Za-z0-9_\\-=]+").find(text)?.value
                                if (token != null) onRawPacketReceived?.invoke(token, "Meshtastic LoRa")
                                pruneSeenCacheIfNeeded()
                                emit(report)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Retry calmly if LoRa bridge is offline
            } finally {
                runCatching { socket?.close() }
            }
            delay(15_000L)
        }
    }.flowOn(Dispatchers.IO)

    // -------------------------------------------------------------------------
    // 5. Live Transport Diagnostics & Health Monitor
    // -------------------------------------------------------------------------

    suspend fun runTransportDiagnostics(
        config: MeshSharingConfig,
        isSignedIn: Boolean
    ): List<TransportHealthCheck> = withContext(Dispatchers.IO) {
        val safe = config.normalized()
        buildList {
            add(probeOpenHttpsRelay(safe))
            add(probeLanMulticast(safe))
            add(
                probeTcpNode(
                    mediumName = "Reticulum TCP Node",
                    enabled = safe.reticulumTcpEnabled,
                    host = safe.reticulumTcpHost,
                    port = safe.reticulumTcpPort
                )
            )
            add(
                probeTcpNode(
                    mediumName = "Meshtastic LoRa TCP",
                    enabled = safe.meshtasticTcpEnabled,
                    host = safe.meshtasticTcpHost,
                    port = safe.meshtasticTcpPort
                )
            )
            add(
                TransportHealthCheck(
                    mediumName = "Google Cloud Relay",
                    isEnabled = safe.googleCloudRelayEnabled && isSignedIn,
                    isReachable = safe.googleCloudRelayEnabled && isSignedIn,
                    latencyMs = null,
                    detail = when {
                        safe.googleCloudRelayEnabled && isSignedIn -> "Signed in & armed"
                        safe.googleCloudRelayEnabled -> "Sign in required"
                        else -> "Disabled (optional)"
                    }
                )
            )
        }
    }

    private fun probeOpenHttpsRelay(config: MeshSharingConfig): TransportHealthCheck {
        if (!config.openRelayEnabled) {
            return TransportHealthCheck("HTTPS Relay", false, false, null, "Disabled")
        }
        val safeBase = MeshSharingConfig.sanitizeHttpsBaseUrl(config.openRelayBaseUrl)
            ?: return TransportHealthCheck("HTTPS Relay", false, true, null, "HTTPS URL invalid")
        var conn: HttpsURLConnection? = null
        val start = System.currentTimeMillis()
        return try {
            val url = URL("$safeBase/v1/health")
            conn = (url.openConnection() as? HttpsURLConnection)
                ?: return TransportHealthCheck("HTTPS Relay", false, true, null, "Blocked non-HTTPS")
            conn.requestMethod = "GET"
            conn.connectTimeout = 4_000
            conn.readTimeout = 4_000
            conn.instanceFollowRedirects = false
            val code = conn.responseCode
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            val reachable = code in 200..499
            TransportHealthCheck(
                mediumName = "HTTPS Relay",
                isReachable = reachable,
                isEnabled = true,
                latencyMs = latency,
                detail = if (reachable) "TLS OK (HTTP $code • ${latency}ms)" else "HTTP $code"
            )
        } catch (e: Exception) {
            TransportHealthCheck(
                mediumName = "HTTPS Relay",
                isReachable = false,
                isEnabled = true,
                latencyMs = null,
                detail = e.localizedMessage?.take(38) ?: "Unreachable"
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun probeLanMulticast(config: MeshSharingConfig): TransportHealthCheck {
        if (!config.reticulumLanEnabled) {
            return TransportHealthCheck("RNS LAN UDP", false, false, null, "Disabled")
        }
        val lock = acquireMulticastLock()
        var socket: MulticastSocket? = null
        val start = System.currentTimeMillis()
        return try {
            val group = InetAddress.getByName(RETICULUM_LAN_GROUP)
            socket = MulticastSocket().apply {
                reuseAddress = true
                soTimeout = 1000
                joinGroup(group)
                leaveGroup(group)
            }
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            TransportHealthCheck("RNS LAN UDP", true, true, latency, "Multicast ready (${latency}ms)")
        } catch (e: Exception) {
            TransportHealthCheck(
                "RNS LAN UDP",
                false,
                true,
                null,
                e.localizedMessage?.take(38) ?: "No multicast interface"
            )
        } finally {
            runCatching { socket?.close() }
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
    }

    private fun probeTcpNode(
        mediumName: String,
        enabled: Boolean,
        host: String,
        port: Int
    ): TransportHealthCheck {
        if (!enabled || host.isBlank()) {
            return TransportHealthCheck(mediumName, false, false, null, "Not configured")
        }
        val safeHost = MeshSharingConfig.sanitizeHost(host)
        if (safeHost.isBlank()) {
            return TransportHealthCheck(mediumName, false, true, null, "Invalid host")
        }
        val safePort = port.coerceIn(1, 65535)
        var socket: Socket? = null
        val start = System.currentTimeMillis()
        return try {
            socket = Socket()
            socket.connect(InetSocketAddress(safeHost, safePort), 4_000)
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            TransportHealthCheck(mediumName, true, true, latency, "TCP OK ($safeHost:$safePort • ${latency}ms)")
        } catch (e: Exception) {
            TransportHealthCheck(
                mediumName,
                false,
                true,
                null,
                e.localizedMessage?.take(38) ?: "Offline ($safeHost:$safePort)"
            )
        } finally {
            runCatching { socket?.close() }
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun acquireMulticastLock(): WifiManager.MulticastLock? {
        return runCatching {
            val wifi = appContext.getSystemService(WifiManager::class.java) ?: return null
            wifi.createMulticastLock("skypulse_rns_lan").apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()
    }

    private fun pruneSeenCacheIfNeeded() {
        if (seenPacketHashes.size > 400) {
            seenPacketHashes.clear()
        }
    }

    private fun readBoundedString(stream: InputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        var total = 0
        while (total < maxBytes) {
            val n = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (n <= 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun encodeHdlcFrame(payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(payload.size + 8)
        out.write(HDLC_FLAG)
        for (b in payload) {
            val v = b.toInt() and 0xFF
            if (v == HDLC_FLAG || v == HDLC_ESC) {
                out.write(HDLC_ESC)
                out.write(v xor HDLC_ESC_MASK)
            } else {
                out.write(v)
            }
        }
        out.write(HDLC_FLAG)
        return out.toByteArray()
    }

    /**
     * Minimal Protobuf encoder for Meshtastic `ToRadio { packet: MeshPacket { to, decoded: Data { portnum, payload } } }`.
     */
    private fun buildMeshtasticToRadioTextPacket(textBytes: ByteArray): ByteArray {
        val dataBytes = ByteArrayOutputStream().apply {
            // field 1: portnum = TEXT_MESSAGE_APP (1)
            writeVarintTag(1, 0)
            writeVarint(MESHTASTIC_TEXT_MESSAGE_APP.toLong())
            // field 2: payload bytes
            writeVarintTag(2, 2)
            writeVarint(textBytes.size.toLong())
            write(textBytes)
        }.toByteArray()

        val meshPacketBytes = ByteArrayOutputStream().apply {
            // field 2: to = broadcast (0xFFFFFFFF fixed32, wire type 5)
            writeVarintTag(2, 5)
            val bcast = MESHTASTIC_BROADCAST_NODE
            write((bcast and 0xFF).toInt())
            write(((bcast shr 8) and 0xFF).toInt())
            write(((bcast shr 16) and 0xFF).toInt())
            write(((bcast shr 24) and 0xFF).toInt())
            // field 4: decoded (Data submessage)
            writeVarintTag(4, 2)
            writeVarint(dataBytes.size.toLong())
            write(dataBytes)
            // field 10: want_ack = false
            writeVarintTag(10, 0)
            writeVarint(0)
        }.toByteArray()

        return ByteArrayOutputStream().apply {
            // ToRadio field 1: packet (MeshPacket submessage)
            writeVarintTag(1, 2)
            writeVarint(meshPacketBytes.size.toLong())
            write(meshPacketBytes)
        }.toByteArray()
    }

    private fun frameMeshtasticStream(protoPayload: ByteArray): ByteArray {
        val out = ByteArray(protoPayload.size + 4)
        out[0] = MESH_START1.toByte()
        out[1] = MESH_START2.toByte()
        out[2] = ((protoPayload.size ushr 8) and 0xFF).toByte()
        out[3] = (protoPayload.size and 0xFF).toByte()
        System.arraycopy(protoPayload, 0, out, 4, protoPayload.size)
        return out
    }

    private fun ByteArrayOutputStream.writeVarintTag(fieldNumber: Int, wireType: Int) {
        writeVarint(((fieldNumber shl 3) or wireType).toLong())
    }

    private fun ByteArrayOutputStream.writeVarint(value: Long) {
        var v = value
        while ((v and 0x7FL.inv()) != 0L) {
            write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        write((v and 0x7FL).toInt())
    }
}
