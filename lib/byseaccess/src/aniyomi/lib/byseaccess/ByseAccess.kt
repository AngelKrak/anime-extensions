package aniyomi.lib.byseaccess

import aniyomi.lib.playlistutils.PlaylistUtils
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import keiyoushi.utils.parseAs
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.IOException

/**
 * Resolves streams from Byse embeds (the platform behind Filemoon and its rotating domains) without
 * any WebView or user interaction.
 *
 * The flow mirrors the web player: device attestation (`access/challenge` + `access/attest`), a
 * proof-of-work captcha per video, then an AES-GCM encrypted playback payload.
 */
class ByseAccess(private val client: OkHttpClient) {
    private val playlistUtils by lazy { PlaylistUtils(client) }
    private val sessions = ByseSessionStore(client)

    private val baseHeaders = Headers.Builder()
        .set("User-Agent", ByseFingerprint.USER_AGENT)
        .set("Accept", "*/*")
        .set("Accept-Language", "en-US,en;q=0.9")
        .set("Cache-Control", "no-cache")
        .set("Pragma", "no-cache")
        .build()

    /**
     * Extracts the videos of a Byse embed URL.
     *
     * @param url Embed URL; the host serving it is the one running the player (`.../e/<code>`,
     *     `.../d/<code>`, ...).
     * @param prefix Prefix added to every video title.
     * @param headers Only their `Referer` is used, when [referer] is not given. The rest is ignored
     *     because requests must match the browser identity declared in the attestation.
     * @param referer Page embedding the player, if known.
     * @return Available videos, empty if the video or its host is gone, or null if Byse is up but
     *     refused the check, which its web player may still pass.
     */
    fun videosFromUrl(
        url: String,
        prefix: String = "Filemoon - ",
        headers: Headers? = null,
        referer: String? = null,
    ): List<Video>? = try {
        resolve(url, prefix, referer ?: headers?.get("Referer"))
    } catch (e: IOException) {
        logError("Byse is not available at $url", e)
        emptyList()
    } catch (e: Exception) {
        logError("Failed to extract $url", e)
        null
    }

    private fun resolve(url: String, prefix: String, referer: String?): List<Video>? {
        val httpUrl = url.toHttpUrlOrNull() ?: run {
            logWarn("Invalid embed URL: $url")
            return emptyList()
        }
        val mediaCode = extractMediaId(httpUrl)
        if (mediaCode.isEmpty()) {
            logWarn("Could not extract media code from $url")
            return emptyList()
        }

        val embedUrl = fetchEmbedUrl(httpUrl.host, mediaCode, referer)?.takeIf { it.toHttpUrlOrNull() != null } ?: url
        val embedHttpUrl = embedUrl.toHttpUrl()
        val embedHost = embedHttpUrl.host
        val embedCode = extractMediaId(embedHttpUrl).ifEmpty { mediaCode }
        val origin = "https://$embedHost"
        val parentUrl = referer ?: embedUrl

        val apiHeaders = baseHeaders.newBuilder()
            .set("Origin", origin)
            .set("Referer", parentUrl)
            .build()
        val embedApiHeaders = embedApiHeaders(apiHeaders, parentUrl, url)

        val config = try {
            obtainPlaybackConfig(embedHost, origin, embedCode, apiHeaders, embedApiHeaders)
        } catch (e: ByseHttpException) {
            if (e.code == HTTP_NOT_FOUND) return emptyList()
            throw e
        }
        return buildVideos(config, prefix, origin)
    }

    private fun obtainPlaybackConfig(
        embedHost: String,
        origin: String,
        code: String,
        apiHeaders: Headers,
        embedApiHeaders: Headers,
    ): PlaybackConfigDto {
        repeat(MAX_ATTEMPTS - 1) { index ->
            try {
                return resolveOnce(origin, code, embedApiHeaders, fingerprint(embedHost, origin, apiHeaders))
            } catch (e: UnsupportedChallengeException) {
                throw e
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                if (e is ByseHttpException && e.code == HTTP_NOT_FOUND) throw e
                logWarn("Byse attempt ${index + 1}/$MAX_ATTEMPTS failed for $embedHost/$code: ${e.message}")
                sessions.invalidate(embedHost)
            }
        }
        return resolveOnce(origin, code, embedApiHeaders, fingerprint(embedHost, origin, apiHeaders))
    }

    private fun fingerprint(host: String, origin: String, headers: Headers) = sessions.attestation(host, origin, headers).toFingerprint()

    private fun resolveOnce(
        origin: String,
        code: String,
        embedHeaders: Headers,
        fingerprint: FingerprintDto,
    ): PlaybackConfigDto {
        val captcha = client.postJson<FingerprintRequestDto, CaptchaDto>(
            url = "$origin/api/videos/$code/embed/captcha",
            headers = embedHeaders,
            body = FingerprintRequestDto(fingerprint),
            label = "captcha",
        )
        val powNonce = captcha.powNonce
        val powDifficulty = captcha.powDifficulty
        val powToken = captcha.powToken
        if (powNonce.isNullOrEmpty() || powDifficulty == null || powToken.isNullOrEmpty()) {
            throw UnsupportedChallengeException("Byse returned a captcha without proof of work for $code")
        }

        val solution = BysePow.solve(powNonce, powDifficulty)
            ?: throw IllegalStateException("PoW not solved within timeout (difficulty $powDifficulty)")

        val verification = client.postJson<VerifyRequestDto, VerifyResponseDto>(
            url = "$origin/api/videos/$code/embed/captcha/verify",
            headers = embedHeaders,
            body = VerifyRequestDto(powToken, solution, fingerprint),
            label = "captcha verify",
        )
        val captchaToken = verification.token
        if (verification.status != "ok" || captchaToken.isNullOrEmpty()) {
            throw IllegalStateException("captcha rejected: status=${verification.status}")
        }

        val playback = client.postJson<FingerprintRequestDto, PlaybackResponseDto>(
            url = "$origin/api/videos/$code/embed/playback",
            headers = embedHeaders.newBuilder().set("X-Captcha-Token", captchaToken).build(),
            body = FingerprintRequestDto(fingerprint),
            label = "playback",
        )
        return readPlayback(playback)
    }

    private fun readPlayback(response: PlaybackResponseDto): PlaybackConfigDto {
        response.sources?.takeIf { it.isNotEmpty() }?.let { return PlaybackConfigDto(sources = it) }
        val encrypted = response.playback ?: throw IllegalStateException("playback response has no sources")
        return ByseCrypto.decrypt(encrypted).parseAs<PlaybackConfigDto>()
    }

    private fun buildVideos(config: PlaybackConfigDto, prefix: String, origin: String): List<Video> {
        val subtitleTracks = config.tracks.orEmpty().mapNotNull { track ->
            val trackUrl = track.url?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val trackName = track.label?.takeIf { it.isNotBlank() }
                ?: track.title?.takeIf { it.isNotBlank() }
                ?: track.language?.takeIf { it.isNotBlank() }
                ?: "Sub"
            Track(trackUrl, trackName)
        }
        val videoHeaders = baseHeaders.newBuilder()
            .set("Referer", "$origin/")
            .build()

        return config.sources.orEmpty().flatMap { source ->
            val streamUrl = (source.url ?: source.file)?.takeIf { it.isNotBlank() } ?: return@flatMap emptyList()
            val label = source.label?.takeIf { it.isNotBlank() } ?: "Video"
            val isHls = source.mimeType.orEmpty().contains("mpegurl", ignoreCase = true) ||
                streamUrl.contains(".m3u8", ignoreCase = true)

            if (isHls) {
                val hlsVideos = runCatching {
                    playlistUtils.extractFromHls(
                        playlistUrl = streamUrl,
                        referer = "$origin/",
                        masterHeaders = videoHeaders,
                        videoHeaders = videoHeaders,
                        videoNameGen = { "$prefix${it.replace("Video", label)}" },
                        subtitleList = subtitleTracks,
                    )
                }.onFailure { logError("Failed to read HLS playlist for $streamUrl", it) }
                    .getOrNull()
                    .orEmpty()
                hlsVideos.ifEmpty {
                    listOf(Video(videoUrl = streamUrl, videoTitle = "$prefix$label", headers = videoHeaders, subtitleTracks = subtitleTracks))
                }
            } else {
                listOf(Video(videoUrl = streamUrl, videoTitle = "$prefix$label", headers = videoHeaders, subtitleTracks = subtitleTracks))
            }
        }
    }

    private fun fetchEmbedUrl(host: String, code: String, referer: String?): String? = runCatching {
        val url = "https://$host/api/videos/$code/embed/details"
        // Some hosts reject this request without the page embedding the player
        val headers = baseHeaders.newBuilder().apply { referer?.let { set("Referer", it) } }.build()
        client.newCall(GET(url, headers)).execute().use { response ->
            if (!response.isSuccessful) return@use null
            response.parseAs<EmbedDetailsDto>().embedFrameUrl?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun embedApiHeaders(apiHeaders: Headers, parentUrl: String, frameUrl: String): Headers {
        val parent = parentUrl.toHttpUrlOrNull()
        val origin = apiHeaders["Origin"].orEmpty()
        val embedOrigin = parent?.host ?: origin.substringAfter("://")
        val parentReferer = parent?.let { "${it.scheme}://${it.host}/" } ?: "$origin/"
        return apiHeaders.newBuilder()
            .set("X-Embed-Origin", embedOrigin)
            .set("X-Embed-Referer", parentReferer)
            // The player runs in a second frame: videos limited to some domains are refused unless
            // this is the embed the site links to, not the site itself
            .set("X-Embed-Parent", frameUrl)
            .build()
    }

    private fun extractMediaId(httpUrl: HttpUrl): String {
        val segments = httpUrl.pathSegments.filter { it.isNotEmpty() }
        val first = segments.firstOrNull() ?: return ""
        if (segments.size > 1 && (first == "e" || first == "eyi" || first == "d" || first == "download" || first.startsWith("j"))) {
            return segments[1]
        }
        return segments.last()
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
        const val HTTP_NOT_FOUND = 404
    }
}

private class UnsupportedChallengeException(message: String) : Exception(message)
