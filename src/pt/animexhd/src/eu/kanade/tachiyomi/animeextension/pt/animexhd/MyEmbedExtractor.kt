package eu.kanade.tachiyomi.animeextension.pt.animexhd

import aniyomi.lib.bloggerextractor.BloggerExtractor
import aniyomi.lib.fireplayerextractor.FireplayerExtractor
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.asJsoup
import keiyoushi.utils.parseAs
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

internal class MyEmbedExtractor(private val client: OkHttpClient, private val headers: Headers) {
    private val blogger = BloggerExtractor(client)
    private val fireplayer = FireplayerExtractor(client, headers)
    private val playerHeaders by lazy { headers.newBuilder().set("Referer", PLAYER_URL).build() }
    private val superflix by lazy { SuperflixExtractor(client, playerHeaders) }
    private val vidrift by lazy { VidriftExtractor(client, playerHeaders) }

    /** Lists the servers of a MyEmbed [frame]. The slower ones only load on their own when there's nothing else. */
    suspend fun hostersFromUrl(frame: String): List<Hoster> {
        if (frame.toHttpUrlOrNull()?.host != "myembed.biz") return emptyList()
        val player = fetchPlayerUrl(frame) ?: return emptyList()
        val (vidrift, fast) = fetchOptions(player).mapNotNull { option ->
            val server = option.embed.toHttpUrlOrNull()?.let(Server::find) ?: return@mapNotNull null
            server to option
        }.distinctBy { (_, option) -> option.embed }.partition { (server, _) -> server == Server.VIDRIFT }

        val hosters = fast.map { (server, option) ->
            Hoster(hosterUrl = option.embed, hosterName = "${option.language} - ${server.label}", internalData = server.name)
        }.ifEmpty { listOfNotNull(superflixHoster(player)) }
        return hosters + vidrift.map { (server, option) ->
            Hoster(
                hosterUrl = option.embed,
                hosterName = "Áudio original - ${server.label}",
                internalData = server.name,
                lazy = fast.isNotEmpty(),
            )
        }
    }

    // Playerflix doesn't always list Superflix, which uses the same paths
    private suspend fun superflixHoster(player: HttpUrl): Hoster? = try {
        superflix.videosFromUrl(SUPERFLIX_URL + player.encodedPath)
            .takeIf { it.isNotEmpty() }
            ?.let { Hoster(hosterName = "Superflix", videoList = it) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AnimeXHD.videoDebug("Superflix failed type=${e.javaClass.simpleName}")
        null
    }

    suspend fun videosFromHoster(hoster: Hoster): List<Video> {
        val url = hoster.hosterUrl
        val prefix = "${hoster.hosterName} - "
        return when (Server.valueOf(hoster.internalData)) {
            Server.BLOGGER -> bloggerVideos(url, prefix)
            Server.FIREPLAYER -> fireplayer.videosFromUrl(url, siteUrl = PLAYER_URL, prefix = prefix)
            Server.VIDRIFT -> vidrift.videosFromUrl(url, prefix)
        }
    }

    private suspend fun bloggerVideos(url: String, prefix: String): List<Video> {
        val mediaHeaders = headers.newBuilder().set("Referer", "https://www.blogger.com/").build()
        return blogger.videosFromUrl(url, mediaHeaders).mapNotNull { video ->
            val media = video.videoUrl.toHttpUrlOrNull() ?: return@mapNotNull null
            if (!media.host.endsWith(".googlevideo.com") || media.encodedPath != "/videoplayback") return@mapNotNull null
            val quality = when (media.queryParameter("itag")) {
                "18" -> "360p"
                "22" -> "720p"
                "37" -> "1080p"
                "59", "78" -> "480p"
                null -> if (media.queryParameter("mime") == "video/mp4") "Unknown" else return@mapNotNull null
                else -> return@mapNotNull null
            }
            Video(videoUrl = video.videoUrl, videoTitle = "$prefix$quality", headers = mediaHeaders)
        }
    }

    private suspend fun fetchPlayerUrl(frame: String): HttpUrl? {
        // MyEmbed serves an unrelated landing page unless it's opened in an iframe.
        val frameHeaders = headers.newBuilder().set("Sec-Fetch-Dest", "iframe").build()
        val doc = client.newCall(GET(frame, frameHeaders)).awaitSuccess().use { it.asJsoup() }
        return doc.selectFirst("iframe#video-player[src]")?.absUrl("src")?.toHttpUrlOrNull()
    }

    private suspend fun fetchOptions(player: HttpUrl): List<Option> {
        val path = player.pathSegments.filter(String::isNotEmpty)
        val type = when (path.firstOrNull()) {
            "serie" -> "tv"
            "filme" -> "movie"
            else -> return emptyList()
        }
        val id = path.getOrNull(1) ?: return emptyList()
        val api = player.resolve("/inc/Ajax.php")!!.newBuilder()
            .addQueryParameter("type", type).addQueryParameter("id", id).apply {
                if (type == "tv") {
                    addQueryParameter("season", path.getOrNull(2) ?: return emptyList())
                    addQueryParameter("episode", path.getOrNull(3) ?: return emptyList())
                }
            }.build()
        val apiHeaders = headers.newBuilder().set("Referer", player.toString())
            .set("X-Requested-With", "XMLHttpRequest").build()
        val response = client.newCall(GET(api, apiHeaders)).awaitSuccess().parseAs<PlayerResponse>()
        if (!response.status) return emptyList()
        val options = response.data?.options.orEmpty()
        AnimeXHD.videoDebug("options=${options.size} hosts=${options.mapNotNull { it.embed.toHttpUrlOrNull()?.host }.distinct().joinToString()}")
        return options
    }

    private enum class Server(val label: String) {
        BLOGGER("Blogger"),
        FIREPLAYER("FirePlayer"),
        VIDRIFT("VidRift"),
        ;

        companion object {
            fun find(url: HttpUrl) = when {
                url.host.removePrefix("www.") == "blogger.com" -> BLOGGER
                FireplayerExtractor.isFireplayerUrl(url.toString()) -> FIREPLAYER
                url.host == "embed.vidrift.net" -> VIDRIFT
                else -> null
            }
        }
    }

    @Serializable private class PlayerResponse(val status: Boolean = false, val data: PlayerData? = null)

    @Serializable private class PlayerData(val options: List<Option> = emptyList())

    @Serializable private class Option(val embed: String, private val lang: String = "") {
        val language get() = when (lang.lowercase()) {
            "pt-br" -> "Dublado"
            "en-us" -> "Legendado" // Same mapping used by Playerflix's renderOptions().
            else -> "Idioma não informado"
        }
    }

    private companion object {
        const val PLAYER_URL = "https://playerflix.ink/"
        const val SUPERFLIX_URL = "https://superflixapi.my"
    }
}
