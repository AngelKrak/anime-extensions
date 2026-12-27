package aniyomi.lib.byseaccess

import android.util.Base64
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object ByseCrypto {
    private const val KEY_FACTORY_ALGORITHM = "EC"
    private const val CURVE = "secp256r1"
    private const val MAX_KEY_VERSION = 20
    private const val KEY_PART_SUM = 31

    fun generateKeyPair(): KeyPair = KeyPairGenerator.getInstance(KEY_FACTORY_ALGORITHM).apply {
        initialize(ECGenParameterSpec(CURVE), SecureRandom())
    }.generateKeyPair()

    fun toJwk(publicKey: ECPublicKey): EcJwkDto = EcJwkDto(
        alg = "ES256",
        crv = "P-256",
        ext = true,
        keyOps = listOf("verify"),
        kty = "EC",
        x = encodeBase64Url(publicKey.w.affineX.toFixed32()),
        y = encodeBase64Url(publicKey.w.affineY.toFixed32()),
    )

    fun sign(privateKey: PrivateKey, nonce: String): String {
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(privateKey)
        signer.update(nonce.toByteArray(Charsets.UTF_8))
        return encodeBase64Url(signer.sign())
    }

    fun decodePrivateKey(encoded: String): PrivateKey? = runCatching {
        KeyFactory.getInstance(KEY_FACTORY_ALGORITHM)
            .generatePrivate(PKCS8EncodedKeySpec(Base64.decode(encoded, Base64.DEFAULT)))
    }.getOrNull()

    fun encodePrivateKey(privateKey: PrivateKey): String = Base64.encodeToString(privateKey.encoded, Base64.NO_WRAP)

    fun encodeBase64Url(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    fun decodeBase64Url(value: String): ByteArray {
        val normalized = value.replace('-', '+').replace('_', '/')
        val padding = (4 - normalized.length % 4) % 4
        return Base64.decode(normalized + "=".repeat(padding), Base64.DEFAULT)
    }

    /**
     * Decrypts an AES-GCM playback payload. The key is made of two entries of [EncryptedPlaybackDto.keyParts]
     * selected by version ([version - 1] and [31 - version], 1-indexed); without a valid version all parts are
     * concatenated, as the web player does.
     */
    fun decrypt(playback: EncryptedPlaybackDto): String {
        val keyBytes = selectKeyParts(playback).fold(ByteArray(0)) { acc, part ->
            acc + decodeBase64Url(part)
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            GCMParameterSpec(128, decodeBase64Url(playback.iv)),
        )
        return String(cipher.doFinal(decodeBase64Url(playback.payload)), Charsets.UTF_8)
    }

    private fun selectKeyParts(playback: EncryptedPlaybackDto): List<String> {
        val parts = playback.keyParts
        val version = playback.version?.trim()?.toIntOrNull()
        val selected = if (version != null && version in 1..MAX_KEY_VERSION) {
            val first = version
            val second = KEY_PART_SUM - version
            if (first in 1..parts.size && second in 1..parts.size) {
                listOf(parts[first - 1], parts[second - 1])
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }
        return selected.filter { it.isNotEmpty() }.ifEmpty { parts }
    }

    private fun BigInteger.toFixed32(): ByteArray {
        val bytes = toByteArray()
        val trimmed = if (bytes.size > 32) bytes.copyOfRange(bytes.size - 32, bytes.size) else bytes
        return if (trimmed.size == 32) trimmed else ByteArray(32 - trimmed.size) + trimmed
    }
}
