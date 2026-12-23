package eu.kanade.tachiyomi.animeextension.es.doramaslatinox

import aniyomi.lib.abyssextractor.AbyssExtractor
import aniyomi.lib.dailymotionextractor.DailymotionExtractor
import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import eu.kanade.tachiyomi.animesource.model.Video
import keiyoushi.network.get
import keiyoushi.utils.parseAs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

/**
 * Hosts the app can play. The site's other players and downloads (VidGuard, Getducked, P2PPlay,
 * Listeamed, ad shorteners) are only offered to open in the browser.
 */
enum class Server(val label: String) {
    ABYSS("Abyss"),
    DOOD("Doodstream"),
    OKRU("Ok.ru"),
    DAILYMOTION("Dailymotion"),
    ARCHIVE("Archive"),
    STREAMWISH("StreamWish"),
    ;

    companion object {
        private val DOOD_HOSTS = listOf("dood", "d000d", "d0000d", "do0od", "dooodster", "ds2play", "dsvplay", "doply", "playmogo", "my3cloud")

        fun of(url: String): Server? {
            val httpUrl = url.toHttpUrlOrNull() ?: return null
            val host = httpUrl.host
            return when {
                "abyssplayer" in host -> ABYSS
                DOOD_HOSTS.any { it in host } -> DOOD
                host == "ok.ru" -> OKRU
                // The site's playlist embeds are private, only single videos play.
                host.endsWith("dailymotion.com") -> DAILYMOTION.takeIf { "playlist" !in httpUrl.pathSegments }
                host == "archive.org" -> ARCHIVE
                "wish" in host -> STREAMWISH
                else -> null
            }
        }
    }
}

class ServerExtractor(private val client: OkHttpClient, private val headers: Headers) {
    private val abyssExtractor by lazy { AbyssExtractor(client, headers) }
    private val doodExtractor by lazy { DoodExtractor(client) }
    private val okruExtractor by lazy { OkruExtractor(client, headers) }
    private val dailymotionExtractor by lazy { DailymotionExtractor(client, headers) }
    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }

    suspend fun videosFromUrl(url: String, referer: String): List<Video> = withContext(Dispatchers.IO) {
        when (Server.of(url)) {
            Server.ABYSS -> abyssExtractor.videosFromUrl(url, referer)
            // dsvplay.com no longer resolves, but doodstream.com redirects to the current domain
            Server.DOOD -> doodExtractor.videosFromUrl(url.replace("/d/", "/e/").replace("dsvplay.com", "doodstream.com"))
            Server.OKRU -> okruExtractor.videosFromUrl(url)
            Server.DAILYMOTION -> dailymotionExtractor.videosFromUrl(url)
            Server.ARCHIVE -> archiveVideos(url.toHttpUrl())
            // The extractor only tries its mirrors for "/e/<id>" addresses.
            Server.STREAMWISH -> streamWishExtractor.videosFromUrl(url.toHttpUrl().run { "https://$host/e/${pathSegments.last()}" })
            null -> emptyList()
        }
    }

    private suspend fun archiveVideos(embedUrl: HttpUrl): List<Video> {
        val item = embedUrl.pathSegments.getOrNull(1) ?: return emptyList()
        val files = client.get("https://archive.org/metadata/$item", headers).parseAs<ArchiveItemDto>().files
        return files.filter { it.name.endsWith(".mp4", true) || it.name.endsWith(".mkv", true) }
            .map { file ->
                val fileUrl = "https://archive.org/download/$item".toHttpUrl().newBuilder()
                    .addPathSegments(file.name)
                    .build()
                Video(
                    videoUrl = fileUrl.toString(),
                    videoTitle = "Archive - ${file.height?.let { "${it}p" } ?: "Video"}",
                    headers = headers,
                )
            }
    }
}
