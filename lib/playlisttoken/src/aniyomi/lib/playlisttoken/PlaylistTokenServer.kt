package aniyomi.lib.playlisttoken

import eu.kanade.tachiyomi.network.GET
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.nanohttpd.protocols.http.IHTTPSession
import org.nanohttpd.protocols.http.NanoHTTPD
import org.nanohttpd.protocols.http.response.Response
import org.nanohttpd.protocols.http.response.Response.newFixedLengthResponse
import org.nanohttpd.protocols.http.response.Status
import java.util.UUID

/** Serves the fixed playlists over loopback. The player still fetches the segments from the CDN itself. */
internal object PlaylistTokenServer : NanoHTTPD("127.0.0.1", 0) {
    private const val MAX_PLAYLISTS = 128
    private const val HLS_MIME_TYPE = "application/vnd.apple.mpegurl"

    private class Playlist(val client: OkHttpClient, val url: HttpUrl, val headers: Headers)

    // Only registered playlists are served, so the port can't be used to fetch arbitrary urls
    private val playlists = object : LinkedHashMap<String, Playlist>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Playlist>?) = size > MAX_PLAYLISTS
    }

    @Synchronized
    fun register(client: OkHttpClient, url: HttpUrl, headers: Headers): String {
        if (!isAlive) start()
        val id = UUID.nameUUIDFromBytes(url.toString().toByteArray()).toString()
        playlists[id] = Playlist(client, url, headers)
        return "http://127.0.0.1:$listeningPort/$id.m3u8"
    }

    @Synchronized
    private fun find(id: String): Playlist? = playlists[id]

    override fun handle(session: IHTTPSession): Response {
        val playlist = find(session.uri.trim('/').removeSuffix(".m3u8"))
            ?: return newFixedLengthResponse(Status.NOT_FOUND, MIME_PLAINTEXT, "Not Found")
        return try {
            playlist.client.newCall(GET(playlist.url, playlist.headers)).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code} for the playlist" }
                val fixed = addPlaylistToken(response.body.string(), playlist.url) { register(playlist.client, it, playlist.headers) }
                newFixedLengthResponse(Status.OK, HLS_MIME_TYPE, fixed)
            }
        } catch (e: Exception) {
            newFixedLengthResponse(Status.INTERNAL_ERROR, MIME_PLAINTEXT, e.toString())
        }
    }
}
