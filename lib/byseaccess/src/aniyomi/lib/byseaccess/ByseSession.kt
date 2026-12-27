package aniyomi.lib.byseaccess

import android.content.Context
import android.content.SharedPreferences
import keiyoushi.utils.applicationContext
import keiyoushi.utils.parseAs
import keiyoushi.utils.toJsonString
import keiyoushi.utils.tryParse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import okhttp3.Headers
import okhttp3.OkHttpClient
import java.io.IOException
import java.security.PrivateKey
import java.security.interfaces.ECPublicKey
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

internal class ByseAttestation(
    val token: String,
    val viewerId: String,
    val deviceId: String,
    val confidence: Double,
) {
    fun toFingerprint() = FingerprintDto(token, viewerId, deviceId, confidence)
}

/**
 * Keeps the Byse device identity per host: viewer/device ids, EC key pair, fingerprint hashes and
 * the access token. The web player reuses all of them across visits and renews the token 30 s
 * before it expires; doing the same keeps the attestation confidence high and avoids a new
 * challenge for every video.
 */
internal class ByseSessionStore(private val client: OkHttpClient) {
    private val sessions = ConcurrentHashMap<String, HostSession>()
    private val locks = ConcurrentHashMap<String, Any>()
    private val preferences: SharedPreferences? by lazy {
        runCatching { applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }.getOrNull()
    }

    fun attestation(host: String, origin: String, headers: Headers): ByseAttestation = synchronized(lockFor(host)) {
        val stored = sessions.getOrPut(host) { load(host) }
        val session = if (stored.isFresh(System.currentTimeMillis())) stored else refresh(stored, origin, headers)
        if (session !== stored) {
            sessions[host] = session
            save(host, session)
        }
        session.toAttestation()
    }

    fun invalidate(host: String) {
        synchronized(lockFor(host)) {
            val session = sessions[host] ?: return@synchronized
            val cleared = session.withoutToken()
            sessions[host] = cleared
            save(host, cleared)
        }
    }

    private fun refresh(session: HostSession, origin: String, headers: Headers): HostSession {
        val challenge = try {
            client.postJson<ChallengeRequestDto, ChallengeDto>(
                url = "$origin/api/videos/access/challenge",
                headers = headers,
                body = ChallengeRequestDto(),
                label = "access challenge",
            )
        } catch (e: SerializationException) {
            // A parked or reused domain answers its own page to any url
            throw IOException("$origin is not a Byse host", e)
        }

        val (privateKey, publicJwk) = if (session.privateKey != null && session.jwk != null) {
            session.privateKey to session.jwk
        } else {
            val keyPair = ByseCrypto.generateKeyPair()
            (keyPair.private as PrivateKey) to ByseCrypto.toJwk(keyPair.public as ECPublicKey)
        }

        val response = client.postJson<AttestRequestDto, AttestResponseDto>(
            url = "$origin/api/videos/access/attest",
            headers = headers,
            body = AttestRequestDto(
                viewerId = session.viewerId,
                deviceId = session.deviceId,
                challengeId = challenge.challengeId,
                nonce = challenge.nonce,
                signature = ByseCrypto.sign(privateKey, challenge.nonce),
                publicKey = publicJwk,
                client = ByseFingerprint.build(session.hashes),
                storage = ByseFingerprint.storage(session.viewerId, session.deviceId),
                attributes = mapOf("entropy" to ByseFingerprint.ENTROPY),
            ),
            label = "access attest",
        )

        val expiresAt = parseExpiresAt(response.expiresAt, response.token)
            ?: (System.currentTimeMillis() + DEFAULT_TOKEN_TTL_MS)
        logDebug("Attested $origin with confidence ${response.confidence}")
        return HostSession(
            viewerId = response.viewerId,
            deviceId = response.deviceId,
            privateKey = privateKey,
            jwk = publicJwk,
            hashes = session.hashes,
            token = response.token,
            confidence = response.confidence,
            expiresAt = expiresAt,
        )
    }

    private fun load(host: String): HostSession {
        val stored = preferences?.getString(host, null)?.let { value ->
            runCatching { value.parseAs<StoredSession>() }.getOrNull()
        }
        val hashes = stored?.let {
            FingerprintHashes(it.canvasHash, it.audioHash, it.webglParamsHash, it.fontsHash, it.codecsHash)
        }?.takeIf(FingerprintHashes::isComplete) ?: ByseFingerprint.newHashes()

        val storedKey = stored?.privateKey?.takeIf { it.isNotEmpty() }?.let(ByseCrypto::decodePrivateKey)
        val storedJwk = stored?.jwk?.takeIf { storedKey != null }
        val privateKey = storedKey.takeIf { storedJwk != null }

        return HostSession(
            viewerId = stored?.viewerId.orEmpty(),
            deviceId = stored?.deviceId.orEmpty(),
            privateKey = privateKey,
            jwk = storedJwk,
            hashes = hashes,
            token = stored?.token.orEmpty(),
            confidence = stored?.confidence ?: 0.0,
            expiresAt = stored?.expiresAt ?: 0L,
        )
    }

    private fun save(host: String, session: HostSession) {
        val prefs = preferences ?: return
        val stored = StoredSession(
            viewerId = session.viewerId,
            deviceId = session.deviceId,
            privateKey = session.privateKey?.let(ByseCrypto::encodePrivateKey).orEmpty(),
            jwk = session.jwk,
            canvasHash = session.hashes.canvasHash,
            audioHash = session.hashes.audioHash,
            webglParamsHash = session.hashes.webglParamsHash,
            fontsHash = session.hashes.fontsHash,
            codecsHash = session.hashes.codecsHash,
            token = session.token,
            confidence = session.confidence,
            expiresAt = session.expiresAt,
        )
        runCatching { prefs.edit().putString(host, stored.toJsonString()).apply() }
            .onFailure { logWarn("Could not persist Byse session for $host: ${it.message}") }
    }

    private fun parseExpiresAt(value: String?, token: String): Long? {
        parseIsoTimestamp(value)?.let { return it }

        val payload = token.substringBefore('.').takeIf { '.' in token } ?: return null
        return runCatching {
            ByseCrypto.decodeBase64Url(payload).toString(Charsets.UTF_8)
                .parseAs<TokenPayloadDto>()
                .exp
                ?.times(1000L)
        }.getOrNull()
    }

    private fun parseIsoTimestamp(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        val trimmed = value.trim()
        trimmed.toLongOrNull()?.let { return if (it > EPOCH_MILLIS_THRESHOLD) it else it * 1000L }

        // The server sends up to nanoseconds; SimpleDateFormat only understands milliseconds.
        val normalized = ISO_FRACTION_REGEX.replace(trimmed) { match ->
            ".${match.groupValues[1].padEnd(3, '0').take(3)}"
        }
        for (pattern in ISO_PATTERNS) {
            val format = SimpleDateFormat(pattern, Locale.ROOT).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val millis = format.tryParse(normalized)
            if (millis > 0L) return millis
        }
        return null
    }

    private fun lockFor(host: String): Any = locks.computeIfAbsent(host) { Any() }

    private class HostSession(
        val viewerId: String,
        val deviceId: String,
        val privateKey: PrivateKey?,
        val jwk: EcJwkDto?,
        val hashes: FingerprintHashes,
        val token: String,
        val confidence: Double,
        val expiresAt: Long,
    ) {
        fun isFresh(now: Long): Boolean = token.isNotEmpty() && expiresAt - TOKEN_REFRESH_MARGIN_MS > now

        fun toAttestation() = ByseAttestation(token, viewerId, deviceId, confidence)

        fun withoutToken() = HostSession(viewerId, deviceId, privateKey, jwk, hashes, "", 0.0, 0L)
    }

    @Serializable
    private class StoredSession(
        @SerialName("viewer_id") val viewerId: String = "",
        @SerialName("device_id") val deviceId: String = "",
        @SerialName("private_key") val privateKey: String = "",
        val jwk: EcJwkDto? = null,
        @SerialName("canvas_hash") val canvasHash: String = "",
        @SerialName("audio_hash") val audioHash: String = "",
        @SerialName("webgl_params_hash") val webglParamsHash: String = "",
        @SerialName("fonts_hash") val fontsHash: String = "",
        @SerialName("codecs_hash") val codecsHash: String = "",
        val token: String = "",
        val confidence: Double = 0.0,
        @SerialName("expires_at") val expiresAt: Long = 0L,
    )

    private companion object {
        const val PREFS_NAME = "byse_access"
        const val TOKEN_REFRESH_MARGIN_MS = 30_000L
        const val DEFAULT_TOKEN_TTL_MS = 5 * 60_000L
        const val EPOCH_MILLIS_THRESHOLD = 10_000_000_000L
        val ISO_FRACTION_REGEX = Regex("""\.(\d+)""")
        val ISO_PATTERNS = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
        )
    }
}
