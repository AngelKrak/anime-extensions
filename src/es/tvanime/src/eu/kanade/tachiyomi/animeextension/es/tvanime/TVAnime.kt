package eu.kanade.tachiyomi.animeextension.es.tvanime

import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.megaextractor.MegaExtractor
import aniyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
import aniyomi.lib.voeextractor.VoeExtractor
import aniyomi.lib.youruploadextractor.YourUploadExtractor
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.asJsoup
import keiyoushi.annotation.Source
import keiyoushi.network.rateLimit
import keiyoushi.source.AniSource
import keiyoushi.source.model.SAnimeUpdate
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Response
import org.jsoup.nodes.Document

@Source
abstract class TVAnime : AniSource() {

    override val supportsLatest = true

    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder = rateLimit(3)

    override suspend fun getPopularAnime(page: Int): AnimesPage = fetchListing("$baseUrl/directorio?sort=rating&page=$page")

    override suspend fun getLatestUpdates(page: Int): AnimesPage = fetchListing("$baseUrl/directorio?sort=newest&page=$page")

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        val url = if (query.isBlank()) "$baseUrl/directorio?page=$page" else "$baseUrl/directorio?q=${query.urlEncoded()}&page=$page"
        return fetchListing(url)
    }

    private suspend fun fetchListing(url: String): AnimesPage = client.newCall(GET(url, headers)).awaitSuccess().use { response ->
        val document = response.asJsoup()
        val entries = document.select("a[href*='/anime/']")
            .filter { it.absUrl("href").removePrefix(baseUrl).trimEnd('/').count { char -> char == '/' } == 2 }
            .distinctBy { it.absUrl("href") }
            .mapNotNull { anchor ->
                val title = anchor.attr("title").ifBlank { anchor.selectFirst("h2, h3, .title")?.text().orEmpty() }.ifBlank { anchor.text() }
                val image = anchor.selectFirst("img")?.let { it.imageUrl() }
                anchor.absUrl("href").takeIf { title.isNotBlank() }?.let { anime(it, title, image) }
            }
        AnimesPage(entries, document.select("a[rel=next], .pagination a.next, a[href*='page=${pageFrom(url) + 1}']").isNotEmpty())
    }

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        if (!fetchDetails && !fetchEpisodes) return SAnimeUpdate(anime, episodes)
        val page = client.newCall(GET(absoluteUrl(anime.url), headers)).awaitSuccess().use(Response::asJsoup)
        val updatedAnime = if (fetchDetails) {
            anime.apply {
                title = page.selectFirst("h1")?.text()?.trim().orEmpty().ifBlank { title }
                thumbnail_url = page.selectFirst(".anime-poster img, .poster img, .anime-cover img, main img")?.let { it.imageUrl() } ?: thumbnail_url
                description = page.selectFirst(".synopsis, .description, [class*=synopsis]")?.text()?.trim()
                genre = page.select("a[href*='/genero/'], a[href*='/genre/']").joinToString { it.text() }.ifBlank { genre }
            }
        } else {
            anime
        }
        val episodeList = if (fetchEpisodes) {
            episodePages(anime, page).flatMap { it.select("a[href*='/episodio/']") }.distinctBy { it.absUrl("href").substringBefore('?').trimEnd('/') }.mapIndexedNotNull { index, link ->
                val url = link.absUrl("href")
                if (url.isBlank()) return@mapIndexedNotNull null
                val label = link.text().trim().ifBlank { link.attr("aria-label") }
                val number = Regex("(?i)(?:episodio|ep)\\s*(\\d+(?:\\.\\d+)?)").find(label)?.groupValues?.get(1)?.toFloatOrNull() ?: (index + 1f)
                SEpisode.create().apply {
                    name = label.ifBlank { "Episodio ${number.toInt()}" }
                    episode_number = number
                    setUrlWithoutDomain(url)
                }
            }.distinctBy { it.episode_number }.sortedByDescending { it.episode_number }
        } else {
            episodes
        }
        return SAnimeUpdate(updatedAnime, episodeList)
    }

    /** Long series list their episodes in ranges of 50; the first range comes with the detail page and the rest are fetched here. */
    private suspend fun episodePages(anime: SAnime, firstPage: Document): List<Document> {
        val extraPages = firstPage.select("select[data-episode-range] option")
            .mapNotNull { it.attr("value").toIntOrNull() }
            .filter { it > 1 }
        val seriesUrl = absoluteUrl(anime.url).trimEnd('/')
        return listOf(firstPage) + extraPages.map { rangePage ->
            client.newCall(GET("$seriesUrl/episodes/$rangePage", headers)).awaitSuccess().use(Response::asJsoup)
        }
    }

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val pageUrl = absoluteUrl(episode.url)
        val document = client.newCall(GET(pageUrl, headers)).awaitSuccess().use(Response::asJsoup)
        val links = linkedSetOf<String>()
        document.select("iframe[src], iframe[data-src], video[src], video source[src], [data-embed], [data-server-url], a[href]").forEach { element ->
            listOf("src", "data-src", "data-embed", "data-server-url", "href").forEach { attr ->
                val value = element.attr(attr)
                if (value.startsWith("http", true)) {
                    links += value
                } else if (attr == "data-server-url" && element.attr("data-server-name").isNotBlank()) {
                    links += value
                }
            }
        }
        Regex("https?:\\\\?/\\\\?/[^\\\"'\\s<>]+", RegexOption.IGNORE_CASE).findAll(document.html()).forEach {
            links += it.value.replace("\\/", "/").replace("\\u0026", "&").trimEnd(')', ',')
        }
        return links.filter { resolverFor(it) != null }.map { url ->
            val serverName = document.select("[data-server-url]")
                .firstOrNull { it.attr("data-server-url") == url }
                ?.attr("data-server-name")
                .orEmpty()
            Hoster(hosterUrl = url, hosterName = serverName.ifBlank { url.toHttpUrlOrNull()?.host.orEmpty() }, internalData = url)
        }
    }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> {
        val url = hoster.internalData.ifBlank { hoster.hosterUrl }
        return resolverFor(url)?.invoke().orEmpty().distinctBy { it.videoUrl }
    }

    private fun HttpUrl.isHost(vararg domains: String) = domains.any { host == it || host.endsWith(".$it") }

    // Mirror domains of these hosts change often, so they are matched by name inside the hostname only.
    private fun HttpUrl.hostHas(vararg names: String) = names.any { it in host }

    private fun HttpUrl.isDirectMedia() = encodedPath.endsWith(".m3u8", true) || encodedPath.endsWith(".mp4", true)

    private fun resolverFor(url: String): (suspend () -> List<Video>)? {
        val httpUrl = url.toHttpUrlOrNull() ?: return null
        return when {
            httpUrl.hostHas("voe") -> suspend { VoeExtractor(client, headers).videosFromUrl(url) }
            httpUrl.isHost("mp4upload.com") -> suspend { Mp4uploadExtractor(client).videosFromUrl(url, headers) }
            httpUrl.isHost("mega.nz", "mega.co.nz") -> suspend { MegaExtractor(client, headers).videosFromUrl(url) }
            httpUrl.isHost("transfer.it") -> suspend { MegaExtractor(client, headers).videosFromTransferUrl(url) }
            httpUrl.hostHas("streamwish", "wish") -> suspend { StreamWishExtractor(client, headers).videosFromUrl(url) }
            httpUrl.hostHas("dood") -> suspend { DoodExtractor(client).videosFromUrl(url) }
            httpUrl.hostHas("vidhide", "streamhide") -> suspend { VidHideExtractor(client, headers).videosFromUrl(url) }
            httpUrl.isHost("yourupload.com") -> suspend { YourUploadExtractor(client).videoFromUrl(url, headers = headers) }
            httpUrl.isDirectMedia() -> suspend { listOf(Video(videoUrl = url, videoTitle = "${if (httpUrl.encodedPath.endsWith(".m3u8", true)) "HLS" else "MP4"} · TVAnime", headers = headers)) }
            else -> null
        }
    }

    private fun anime(url: String, title: String, thumbnail: String?) = SAnime.create().apply {
        setUrlWithoutDomain(url)
        this.title = title.trim()
        thumbnail_url = thumbnail
    }

    private fun org.jsoup.nodes.Element.imageUrl(): String = listOf("src", "data-src", "data-lazy-src", "data-original")
        .firstNotNullOfOrNull { key -> absUrl(key).takeIf { it.isNotBlank() } }
        ?: attr("srcset").ifBlank { attr("data-srcset") }.substringBefore(',').substringBefore(' ').let { candidate ->
            if (candidate.startsWith("//")) "https:$candidate" else candidate
        }

    private fun absoluteUrl(path: String): String = if (path.startsWith("http")) path else "$baseUrl/${path.trimStart('/')}"

    private fun pageFrom(url: String) = Regex("[?&]page=(\\d+)").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 1

    private fun String.urlEncoded() = java.net.URLEncoder.encode(this, "UTF-8")
}
