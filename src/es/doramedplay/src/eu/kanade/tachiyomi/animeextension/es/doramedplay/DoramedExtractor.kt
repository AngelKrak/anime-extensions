package eu.kanade.tachiyomi.animeextension.es.doramedplay

import aniyomi.lib.playlistutils.PlaylistUtils
import eu.kanade.tachiyomi.animesource.model.Video
import keiyoushi.network.get
import keiyoushi.network.post
import keiyoushi.utils.parseAs
import keiyoushi.utils.toJsonRequestBody
import okhttp3.CacheControl
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/** Extracts the streams of the site's own player (play.doramed.tv). */
class DoramedExtractor(private val client: OkHttpClient, private val headers: Headers) {
    private val playlistUtils by lazy { PlaylistUtils(client, headers) }

    suspend fun videosFromTicket(ticket: DoramedTicketDto, prefix: String): List<Video> {
        val apiHeaders = headers.newBuilder().set("X-WP-Nonce", ticket.api.nonce).build()
        val playerUrl = client.post(ticket.api.endpoint, apiHeaders, ticket.request.toJsonRequestBody())
            .parseAs<PlayerLinkDto>().url.toHttpUrl()

        val sessionUrl = playerUrl.withPlayerPath("session", playerUrl.queryParameter("token")!!)
        val session = client.get(sessionUrl, headers, CacheControl.FORCE_NETWORK).parseAs<PlayerSessionDto>().session

        return playlistUtils.extractFromHls(
            playerUrl.withPlayerPath("hls-manifest", session).toString(),
            referer = "${playerUrl.scheme}://${playerUrl.host}/",
            videoNameGen = { "$prefix:$it" },
        )
    }

    private fun HttpUrl.withPlayerPath(endpoint: String, token: String) = newBuilder()
        .encodedPath("/api/player/$endpoint")
        .query(null)
        .addQueryParameter("token", token)
        .build()
}
