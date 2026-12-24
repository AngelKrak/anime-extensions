package aniyomi.lib.playlisttoken

import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

/**
 * Serves the HLS playlists that carry an access token in their url with that token on every segment.
 *
 * The CDNs behind StreamWish and VidHide (EarnVids) sometimes leave it off, and then answer those segments
 * with 403. It can't be checked beforehand: the same playlist comes complete in one request and not in another.
 */
fun List<Video>.withPlaylistToken(client: OkHttpClient): List<Video> = map { video ->
    val headers = video.headers ?: Headers.headersOf()
    fun serve(url: String): String {
        val playlist = url.toHttpUrlOrNull()?.takeIf { it.isPlaylist() && it.encodedQuery != null } ?: return url
        return PlaylistTokenServer.register(client, playlist, headers)
    }
    video.copy(videoUrl = serve(video.videoUrl), audioTracks = video.audioTracks.map { it.copy(url = serve(it.url)) })
}

internal fun HttpUrl.isPlaylist() = encodedPath.endsWith(".m3u8")

private val URI_ATTRIBUTE = Regex("""URI="([^"]+)"""")

/**
 * Makes the urls of [playlist] absolute, with the token of [playlistUrl] on those without one.
 * [serve] gives the url to use for each playlist listed in it.
 */
internal fun addPlaylistToken(playlist: String, playlistUrl: HttpUrl, serve: (HttpUrl) -> String): String {
    fun withToken(raw: String): String {
        val resolved = playlistUrl.resolve(raw) ?: return raw
        val url = if (resolved.encodedQuery == null) {
            resolved.newBuilder().encodedQuery(playlistUrl.encodedQuery).build()
        } else {
            resolved
        }
        return if (url.isPlaylist()) serve(url) else url.toString()
    }
    return playlist.lineSequence().joinToString("\n") { line ->
        when {
            line.isBlank() -> line
            line.startsWith("#") -> URI_ATTRIBUTE.replace(line) { """URI="${withToken(it.groupValues[1])}"""" }
            else -> withToken(line.trim())
        }
    }
}
