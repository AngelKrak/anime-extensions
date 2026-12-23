package aniyomi.lib.playlisttoken

import keiyoushi.source.stream.StreamInterceptor
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * The CDNs behind VidHide (Earnvid) and StreamWish sometimes leave the access token off the segment urls
 * of a playlist, and then answer them with 403. The token is the one in the playlist's own url.
 */
object PlaylistTokenStream : StreamInterceptor {
    private val CDN_DOMAINS = listOf(".dramiyos-cdn.com", ".cdn-centaurus.com", ".premilkyway.com")

    override fun handles(url: HttpUrl) = CDN_DOMAINS.any { url.host.endsWith(it) }

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val url = chain.request().url
        val token = url.encodedQuery
        if (!response.isSuccessful || token == null || !url.encodedPath.endsWith(".m3u8")) return response

        val body = response.body
        val playlist = body.string().lineSequence().joinToString("\n") { line ->
            if (line.isBlank() || line.startsWith("#") || '?' in line) line else "${line.trim()}?$token"
        }
        return response.newBuilder().body(playlist.toResponseBody(body.contentType())).build()
    }
}
