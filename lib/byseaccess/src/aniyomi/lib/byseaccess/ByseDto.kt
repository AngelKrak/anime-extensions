package aniyomi.lib.byseaccess

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class ChallengeRequestDto

@Serializable
internal class ChallengeDto(
    @SerialName("challenge_id") val challengeId: String,
    val nonce: String,
)

@Serializable
internal class BrandVersionDto(
    val brand: String,
    val version: String,
)

@Serializable
internal class FrameworkDto(
    val ua: String,
    val pf: String,
)

@Serializable
internal class EnvironmentDto(
    val wd: String,
    val gl: Int,
    val pt: Int,
    val pf: String,
    val ow: Int,
    val oh: Int,
    val av: Boolean,
    val sc: Boolean,
    val wk: FrameworkDto,
)

@Serializable
internal class EcJwkDto(
    val alg: String,
    val crv: String,
    val ext: Boolean,
    @SerialName("key_ops") val keyOps: List<String>,
    val kty: String,
    val x: String,
    val y: String,
)

@Serializable
internal class ClientFingerprintDto(
    @SerialName("user_agent") val userAgent: String,
    val architecture: String,
    val bitness: String,
    val platform: String,
    @SerialName("platform_version") val platformVersion: String,
    @SerialName("ua_full_version") val uaFullVersion: String,
    @SerialName("brand_full_versions") val brandFullVersions: List<BrandVersionDto>,
    @SerialName("pixel_ratio") val pixelRatio: Int,
    @SerialName("screen_width") val screenWidth: Int,
    @SerialName("screen_height") val screenHeight: Int,
    @SerialName("color_depth") val colorDepth: Int,
    val languages: List<String>,
    val timezone: String,
    @SerialName("hardware_concurrency") val hardwareConcurrency: Int,
    @SerialName("device_memory") val deviceMemory: Int,
    @SerialName("touch_points") val touchPoints: Int,
    @SerialName("webgl_vendor") val webglVendor: String,
    @SerialName("webgl_renderer") val webglRenderer: String,
    @SerialName("canvas_hash") val canvasHash: String,
    @SerialName("audio_hash") val audioHash: String,
    @SerialName("webgl_params_hash") val webglParamsHash: String,
    @SerialName("fonts_hash") val fontsHash: String,
    @SerialName("codecs_hash") val codecsHash: String,
    @SerialName("media_devices") val mediaDevices: String,
    @SerialName("pointer_type") val pointerType: String,
    val extra: Map<String, String>,
    val environment: EnvironmentDto,
)

@Serializable
internal class AttestRequestDto(
    @SerialName("viewer_id") val viewerId: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("challenge_id") val challengeId: String,
    val nonce: String,
    val signature: String,
    @SerialName("public_key") val publicKey: EcJwkDto,
    val client: ClientFingerprintDto,
    val storage: Map<String, String>,
    val attributes: Map<String, String>,
)

@Serializable
internal class AttestResponseDto(
    val token: String,
    @SerialName("viewer_id") val viewerId: String,
    @SerialName("device_id") val deviceId: String,
    val confidence: Double,
    @SerialName("expires_at") val expiresAt: String? = null,
)

@Serializable
internal class TokenPayloadDto(
    val exp: Long? = null,
)

@Serializable
internal class FingerprintDto(
    val token: String,
    @SerialName("viewer_id") val viewerId: String,
    @SerialName("device_id") val deviceId: String,
    val confidence: Double,
)

@Serializable
internal class FingerprintRequestDto(
    val fingerprint: FingerprintDto,
)

@Serializable
internal class CaptchaDto(
    @SerialName("pow_nonce") val powNonce: String? = null,
    @SerialName("pow_difficulty") val powDifficulty: Int? = null,
    @SerialName("pow_token") val powToken: String? = null,
)

@Serializable
internal class VerifyRequestDto(
    @SerialName("pow_token") val powToken: String,
    val solution: String,
    val fingerprint: FingerprintDto,
)

@Serializable
internal class VerifyResponseDto(
    val status: String? = null,
    val token: String? = null,
)

@Serializable
internal class PlaybackResponseDto(
    val sources: List<PlaybackSourceDto>? = null,
    val playback: EncryptedPlaybackDto? = null,
)

@Serializable
internal class EncryptedPlaybackDto(
    val iv: String,
    @SerialName("key_parts") val keyParts: List<String>,
    val payload: String,
    val version: String? = null,
)

@Serializable
internal class PlaybackConfigDto(
    val sources: List<PlaybackSourceDto>? = null,
    val tracks: List<PlaybackTrackDto>? = null,
)

@Serializable
internal class PlaybackSourceDto(
    val url: String? = null,
    val file: String? = null,
    val label: String? = null,
    val quality: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
)

@Serializable
internal class PlaybackTrackDto(
    val url: String? = null,
    val label: String? = null,
    val title: String? = null,
    val language: String? = null,
)

@Serializable
internal class EmbedDetailsDto(
    @SerialName("embed_frame_url") val embedFrameUrl: String? = null,
)
