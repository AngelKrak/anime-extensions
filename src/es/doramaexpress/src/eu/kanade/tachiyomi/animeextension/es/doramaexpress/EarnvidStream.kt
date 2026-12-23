package eu.kanade.tachiyomi.animeextension.es.doramaexpress

import keiyoushi.source.stream.StreamInterceptor
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Earnvid's CDN sometimes leaves the access token off the segment urls of a playlist, and then answers
 * them with 403. The token is the one in the playlist's own url.
 */
object EarnvidStream : StreamInterceptor {
    override fun handles(url: HttpUrl) = url.host.endsWith(".dramiyos-cdn.com")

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
