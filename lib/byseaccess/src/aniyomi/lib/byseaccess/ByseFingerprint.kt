package aniyomi.lib.byseaccess

import java.security.SecureRandom

internal class FingerprintHashes(
    val canvasHash: String,
    val audioHash: String,
    val webglParamsHash: String,
    val fontsHash: String,
    val codecsHash: String,
) {
    fun isComplete(): Boolean = listOf(canvasHash, audioHash, webglParamsHash, fontsHash, codecsHash).all { it.isNotEmpty() }
}

/**
 * Browser identity declared in the access attestation. Byse rejects attestations without it, so every
 * request must send [USER_AGENT] and the fingerprint must describe the same Chrome build.
 * The hashes are random per installation and stay stable for each host, as `canvas.toDataURL()` and
 * friends would in a real browser.
 */
internal object ByseFingerprint {
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/145.0.0.0 Safari/537.36"
    const val ENTROPY = "high"

    private const val APP_VERSION = "5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/145.0.0.0 Safari/537.36"

    private val brandVersions = listOf(
        BrandVersionDto("Chromium", "145.0.0.0"),
        BrandVersionDto("Google Chrome", "145.0.0.0"),
        BrandVersionDto("Not_A Brand", "24.0.0.0"),
    )

    private val languages = listOf("en-US", "en")

    fun newHashes(): FingerprintHashes {
        val random = SecureRandom()
        fun randomHash(): String = ByteArray(32)
            .also(random::nextBytes)
            .let(ByseCrypto::encodeBase64Url)

        return FingerprintHashes(
            canvasHash = randomHash(),
            audioHash = randomHash(),
            webglParamsHash = randomHash(),
            fontsHash = randomHash(),
            codecsHash = randomHash(),
        )
    }

    fun build(hashes: FingerprintHashes): ClientFingerprintDto = ClientFingerprintDto(
        userAgent = USER_AGENT,
        architecture = "x86",
        bitness = "64",
        platform = "Windows",
        platformVersion = "10.0.0",
        uaFullVersion = "145.0.0.0",
        brandFullVersions = brandVersions,
        pixelRatio = 1,
        screenWidth = 1920,
        screenHeight = 1080,
        colorDepth = 24,
        languages = languages,
        timezone = "America/New_York",
        hardwareConcurrency = 8,
        deviceMemory = 8,
        touchPoints = 0,
        webglVendor = "Google Inc. (Intel)",
        webglRenderer = "ANGLE (Intel, Intel(R) UHD Graphics 630, OpenGL 4.5)",
        canvasHash = hashes.canvasHash,
        audioHash = hashes.audioHash,
        webglParamsHash = hashes.webglParamsHash,
        fontsHash = hashes.fontsHash,
        codecsHash = hashes.codecsHash,
        mediaDevices = "ai0ao0vi0",
        pointerType = "fine,hover",
        extra = mapOf("vendor" to "Google Inc.", "appVersion" to APP_VERSION),
        environment = EnvironmentDto(
            wd = "missing",
            gl = 0,
            pt = 0,
            pf = "Win32",
            ow = 1920,
            oh = 1080,
            av = true,
            sc = true,
            wk = FrameworkDto(ua = "", pf = ""),
        ),
    )

    /** Storage values the player reports for an identity it already knows, empty for a first visit. */
    fun storage(viewerId: String, deviceId: String): Map<String, String> {
        if (viewerId.isEmpty() && deviceId.isEmpty()) return emptyMap()

        val identity = "$viewerId:$deviceId"
        return mapOf(
            "cookie" to viewerId,
            "local_storage" to viewerId,
            "indexed_db" to identity,
            "cache_storage" to identity,
        )
    }
}
