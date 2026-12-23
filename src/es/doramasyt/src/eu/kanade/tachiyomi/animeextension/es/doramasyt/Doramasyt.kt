package eu.kanade.tachiyomi.animeextension.es.doramasyt

import android.util.Base64
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.byseplayer.BysePlayer
import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.luluextractor.LuluExtractor
import aniyomi.lib.mediafireextractor.MediaFireExtractor
import aniyomi.lib.megaextractor.MegaExtractor
import aniyomi.lib.mixdropextractor.MixDropExtractor
import aniyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.pixeldrainextractor.PixelDrainExtractor
import aniyomi.lib.streamsilkextractor.StreamSilkExtractor
import aniyomi.lib.streamtapeextractor.StreamTapeExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import aniyomi.lib.uqloadextractor.UqloadExtractor
import aniyomi.lib.vidguardextractor.VidGuardExtractor
import aniyomi.lib.voeextractor.VoeExtractor
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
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
import keiyoushi.source.AniSource
import keiyoushi.source.model.SAnimeUpdate
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parallelCatchingFlatMapBlocking
import keiyoushi.utils.parseAs
import keiyoushi.utils.useAsJsoup
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import kotlin.math.ceil

@Source
abstract class Doramasyt :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val preferences by getPreferencesLazy()

    companion object {
        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "Voe"
        private val SERVER_LIST = arrayOf(
            "Voe",
            "StreamWish",
            "Okru",
            "Upload",
            "FileLions",
            "Filemoon",
            "DoodStream",
            "MixDrop",
            "Streamtape",
            "Mega",
            "Mp4Upload",
            "Lulu",
            "VidGuard",
            "PixelDrain",
            "MediaFire",
        )

        private const val ENCRYPTED_PLAYER = "encrypted"
        private const val DOWNLOAD_PAGE = "download_page"
        private const val SAVEFILES = "Savefiles"
    }

    private fun detailsParse(document: Document): SAnime {
        val animeDetails = SAnime.create().apply {
            title = document.selectFirst(".flex-column h1.text-capitalize")?.text() ?: ""
            description = document.selectFirst(".h-100 .mb-3 p")?.text()
            genre = document.select(".lh-lg span").joinToString { it.text() }
            thumbnail_url = document.selectFirst(".gap-3 img")?.getImageUrl()
            status = document.select(".lh-sm .ms-2").eachText().let { items ->
                when {
                    items.any { it.contains("Finalizado") } -> SAnime.COMPLETED
                    items.any { it.contains("Estreno") } -> SAnime.ONGOING
                    else -> SAnime.UNKNOWN
                }
            }
        }
        return animeDetails
    }

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        if (!fetchDetails && !fetchEpisodes) return SAnimeUpdate(anime, episodes)
        val document = client.newCall(GET("$baseUrl${anime.url}", headers)).awaitSuccess().use { it.asJsoup() }
        return SAnimeUpdate(
            anime = if (fetchDetails) detailsParse(document).apply { url = anime.url } else anime,
            episodes = if (fetchEpisodes) episodesFromDocument(document) else episodes,
        )
    }

    private fun popularRequest(page: Int) = GET("$baseUrl/doramas?p=$page", headers)

    override suspend fun getPopularAnime(page: Int): AnimesPage = client.newCall(popularRequest(page)).awaitSuccess().use(::popularParse)

    private fun popularParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val elements = document.select(".ficha_efecto a")
        val nextPage = document.select(".pagination [rel=\"next\"]").any()
        val animeList = elements.map { element ->
            SAnime.create().apply {
                title = element.selectFirst(".title_cap")!!.text()
                thumbnail_url = element.selectFirst("img")?.getImageUrl()
                setUrlWithoutDomain(element.attr("abs:href"))
            }
        }
        return AnimesPage(animeList, nextPage)
    }

    private fun latestParse(response: Response) = popularParse(response)

    private fun latestRequest(page: Int) = GET("$baseUrl/emision?p=$page", headers)

    override suspend fun getLatestUpdates(page: Int): AnimesPage = client.newCall(latestRequest(page)).awaitSuccess().use(::latestParse)

    private fun searchRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val params = DoramasytFilters.getSearchParameters(filters)
        return when {
            query.isNotBlank() -> GET(searchUrl(page, query), headers)
            params.filter.isNotBlank() -> GET("$baseUrl/doramas${params.getQuery()}&p=$page", headers)
            else -> popularRequest(page)
        }
    }

    private fun searchUrl(page: Int, query: String) = "$baseUrl/buscar".toHttpUrl().newBuilder()
        .addQueryParameter("q", query)
        .addQueryParameter("p", page.toString())
        .build()

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        val link = query.trim().toHttpUrlOrNull()
        if (link != null && link.host.removePrefix("www.") == baseUrl.toHttpUrl().host.removePrefix("www.")) {
            return AnimesPage(listOf(animeFromLink(link)), false)
        }
        return client.newCall(searchRequest(page, query, filters)).awaitSuccess().use(::searchParse)
    }

    private suspend fun animeFromLink(link: HttpUrl): SAnime {
        var document = client.newCall(GET(link, headers)).awaitSuccess().use { it.asJsoup() }
        if (link.pathSegments.first() == "ver") {
            val seriesUrl = document.selectFirst("a[href*=/dorama/]")?.absUrl("href") ?: throw Exception("Enlace no soportado")
            document = client.newCall(GET(seriesUrl, headers)).awaitSuccess().use { it.asJsoup() }
        } else if (link.pathSegments.first() != "dorama") {
            throw Exception("Enlace no soportado")
        }
        return detailsParse(document).apply {
            setUrlWithoutDomain(document.location())
            initialized = true
        }
    }

    override fun homeSections() = DoramasytFilters.homeSections()

    private fun searchParse(response: Response) = popularParse(response)

    private fun episodesFromDocument(document: Document): List<SEpisode> {
        val token = document.select("meta[name='csrf-token']").attr("content")
        val capListLink = document.select(".caplist").attr("data-ajax")
        val referer = document.location()

        val detail = getEpisodeDetails(capListLink, token, referer)
        val total = detail.eps.size
        val perPage = detail.perpage ?: return emptyList()
        val pages = (total / perPage).ceilPage()

        return (1..pages).parallelCatchingFlatMapBlocking {
            getEpisodePage(detail.paginateUrl ?: "", it, token, referer).caps.mapIndexed { idx, ep ->
                val episodeNumber = (ep.episodio ?: (idx + 1))
                SEpisode.create().apply {
                    name = "Capítulo $episodeNumber"
                    episode_number = episodeNumber.toFloat()
                    setUrlWithoutDomain(ep.url ?: "")
                }
            }
        }.reversed()
    }

    private fun getEpisodeDetails(capListLink: String, token: String, referer: String): EpisodesDto {
        val formBody = FormBody.Builder().add("_token", token).build()
        val request = Request.Builder()
            .url(capListLink)
            .post(formBody)
            .header("accept", "application/json, text/javascript, */*; q=0.01")
            .header("accept-language", "es-419,es;q=0.8")
            .header("content-type", "application/x-www-form-urlencoded; charset=UTF-8")
            .header("origin", baseUrl)
            .header("referer", referer)
            .header("x-requested-with", "XMLHttpRequest")
            .build()

        return client.newCall(request).execute().parseAs<EpisodesDto>()
    }

    private suspend fun getEpisodePage(paginateUrl: String, page: Int, token: String, referer: String): EpisodeInfoDto {
        val formBodyEp = FormBody.Builder()
            .add("_token", token)
            .add("p", "$page")
            .build()
        val requestEp = Request.Builder()
            .url(paginateUrl)
            .post(formBodyEp)
            .header("accept", "application/json, text/javascript, */*; q=0.01")
            .header("accept-language", "es-419,es;q=0.8")
            .header("content-type", "application/x-www-form-urlencoded; charset=UTF-8")
            .header("origin", baseUrl)
            .header("referer", referer)
            .header("x-requested-with", "XMLHttpRequest")
            .build()

        return client.newCall(requestEp).awaitSuccess().parseAs<EpisodeInfoDto>()
    }

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val document = client.newCall(GET("$baseUrl${episode.url}", headers)).awaitSuccess().asJsoup()
        val playerPage = document.selectFirst(".player[data-key]")?.absUrl("data-key").orEmpty()
        val players = document.select("button[data-player]").mapNotNull { playerHoster(it, playerPage) }
        return players + downloadHosters(document, players)
    }

    // Newer buttons hold an encrypted link, which the site's player page turns into the embed.
    private fun playerHoster(button: Element, playerPage: String): Hoster? {
        val player = button.attr("data-player")
        val name = button.text().replaceFirstChar(Char::uppercase)
        if (button.attr("data-usa-api") == "1") {
            val url = (playerPage.toHttpUrlOrNull() ?: return null).newBuilder()
                .setQueryParameter("video", player)
                .addQueryParameter("player", button.text())
                .build()
            return if (name == SAVEFILES) browserHoster(url.toString()) else Hoster(hosterUrl = url.toString(), hosterName = name, internalData = ENCRYPTED_PLAYER)
        }
        val embedUrl = String(Base64.decode(player, Base64.DEFAULT))
        return when {
            // A failed upload
            "embed-undef" in embedUrl -> null
            "savefiles.com" in embedUrl -> browserHoster(embedUrl)
            else -> Hoster(hosterUrl = embedUrl, hosterName = name)
        }
    }

    // Downloads from the players' own hosts repeat the file already listed above.
    private fun downloadHosters(document: Document, players: List<Hoster>): List<Hoster> {
        val hasMegaPlayer = players.any { it.hosterName.equals("mega", true) }
        return document.select("a[href]").mapNotNull { link ->
            // Old posts append the file name to the link
            val (url, fileName) = link.attr("href").trim().let { it.substringBefore(' ') to it.substringAfter(' ', "") }
            val host = url.toHttpUrlOrNull()?.host?.removePrefix("www.") ?: return@mapNotNull null
            when (host) {
                "pixeldrain.com" -> if (fileName.endsWith(".rar")) downloadPage(url, "PixelDrain") else Hoster(hosterUrl = url, hosterName = "PixelDrain (descarga)")
                "mediafire.com" -> Hoster(hosterUrl = url, hosterName = "MediaFire (descarga)")
                "mega.nz", "mega.co.nz" -> Hoster(hosterUrl = url, hosterName = "Mega (descarga)").takeUnless { hasMegaPlayer }
                // These make the user wait on their page, so the app can only open them in the browser
                "gofile.io" -> downloadPage(url, "Gofile")
                "1cloudfile.com" -> downloadPage(url, "1CloudFile")
                "1fichier.com" -> downloadPage(url, "1fichier")
                else -> null
            }
        }.distinctBy { it.hosterName }
    }

    // SaveFiles only answers to a browser that passes Cloudflare's challenge
    private fun browserHoster(url: String) = Hoster(
        hosterUrl = url,
        hosterName = "$SAVEFILES (navegador)",
        videoList = emptyList(),
        internalData = DOWNLOAD_PAGE,
    )

    private fun downloadPage(url: String, server: String) = Hoster(
        hosterUrl = url,
        hosterName = "$server (descarga)",
        videoList = emptyList(),
        internalData = DOWNLOAD_PAGE,
    )

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> {
        if (hoster.internalData == DOWNLOAD_PAGE) return emptyList()
        val embedUrl = if (hoster.internalData == ENCRYPTED_PLAYER) {
            client.newCall(GET(hoster.hosterUrl, headers)).awaitSuccess().useAsJsoup()
                .selectFirst("iframe[src]")!!
                .absUrl("src")
        } else {
            hoster.hosterUrl
        }
        return serverVideoResolver(embedUrl).sortVideos()
    }

    override fun getFilterList(): AnimeFilterList = DoramasytFilters.FILTER_LIST

    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val streamwishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val bysePlayer by lazy { BysePlayer("eu.kanade.tachiyomi.animeextension.es.doramasyt") }
    private val mixdropExtractor by lazy { MixDropExtractor(client) }
    private val doodExtractor by lazy { DoodExtractor(client) }
    private val streamTapeExtractor by lazy { StreamTapeExtractor(client) }
    private val uqloadExtractor by lazy { UqloadExtractor(client) }
    private val okruExtractor by lazy { OkruExtractor(client) }
    private val universalExtractor by lazy { UniversalExtractor(client) }
    private val megaExtractor by lazy { MegaExtractor(client, headers) }
    private val mp4uploadExtractor by lazy { Mp4uploadExtractor(client) }
    private val luluExtractor by lazy { LuluExtractor(client, headers) }
    private val vidGuardExtractor by lazy { VidGuardExtractor(client) }
    private val pixelDrainExtractor by lazy { PixelDrainExtractor() }
    private val streamSilkExtractor by lazy { StreamSilkExtractor(client) }
    private val mediaFireExtractor by lazy { MediaFireExtractor(client, headers) }

    private suspend fun serverVideoResolver(url: String): List<Video> {
        val embedUrl = url.toHttpUrl().host
        return when {
            embedUrl.contains("pixeldrain") -> pixelDrainExtractor.videosFromUrl(url)
            embedUrl.contains("mediafire") -> mediaFireExtractor.videosFromUrl(url)
            embedUrl.contains("listeamed") -> vidGuardExtractor.videosFromUrl(url, prefix = "")
            embedUrl.contains("streamsilk") -> streamSilkExtractor.videosFromUrl(url)
            // hgplus is a StreamWish front whose files are served by hanerix.com
            embedUrl.contains("hgplus") -> streamwishExtractor.videosFromUrl("https://hanerix.com/e/${url.substringAfterLast("/")}", videoNameGen = { "StreamWish:$it" })
            embedUrl.contains("mega.") -> megaExtractor.videosFromUrl(url)
            embedUrl.contains("mp4upload") -> mp4uploadExtractor.videosFromUrl(url, headers)
            // Most of Lulu's domains no longer resolve, but lulustream.com redirects to the current one
            embedUrl.contains("lulu") -> luluExtractor.videosFromUrl("https://lulustream.com/e/${url.toHttpUrl().pathSegments.last()}", prefix = "")
            embedUrl.contains("voe") -> voeExtractor.videosFromUrl(url)
            embedUrl.contains("uqload") -> uqloadExtractor.videosFromUrl(url)
            embedUrl.contains("ok.ru") || embedUrl.contains("okru") -> okruExtractor.videosFromUrl(url)
            embedUrl.contains("filemoon") || embedUrl.contains("moonplayer") || embedUrl.contains("byse") -> bysePlayer.videosFromUrl(url, "$baseUrl/", "Filemoon: ")
            embedUrl.contains("wishembed") || embedUrl.contains("streamwish") || embedUrl.contains("strwish") || embedUrl.contains("wish") || embedUrl.contains("wishfast") -> streamwishExtractor.videosFromUrl(url, videoNameGen = { "StreamWish:$it" })
            embedUrl.contains("streamtape") || embedUrl.contains("stp") || embedUrl.contains("stape") -> streamTapeExtractor.videosFromUrl(url)
            embedUrl.contains("doodstream") || embedUrl.contains("dood.") || embedUrl.contains("ds2play") || embedUrl.contains("dsvplay") || embedUrl.contains("vide0") || embedUrl.contains("doods.") -> doodExtractor.videosFromUrl(url.replace("dsvplay.com", "doodstream.com"))
            embedUrl.contains("filelions") || embedUrl.contains("lion") -> streamwishExtractor.videosFromUrl(url, videoNameGen = { "FileLions:$it" })
            embedUrl.contains("mix") || embedUrl.contains("mxdrop") -> mixdropExtractor.videosFromUrl(url)
            else -> universalExtractor.videosFromUrl(url, headers)
        }
    }

    override suspend fun fetchResolvedVideo(video: Video): Video? = if (bysePlayer.handles(video)) bysePlayer.resolve(video) else video

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return this.sortedWith(
            compareBy(
                { it.videoTitle.contains(server, true) },
                { it.videoTitle.contains(quality) },
                { Regex("""(\d+)p""").find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            ),
        ).reversed()
    }

    private fun Element.getImageUrl(): String? = when {
        isValidUrl("data-src") -> attr("abs:data-src")
        isValidUrl("data-lazy-src") -> attr("abs:data-lazy-src")
        isValidUrl("srcset") -> attr("abs:srcset").substringBefore(" ")
        isValidUrl("src") -> attr("abs:src")
        else -> ""
    }

    private fun Element.isValidUrl(attrName: String): Boolean {
        if (!hasAttr(attrName)) return false
        return !attr(attrName).contains("anime.png")
    }

    private fun Double.ceilPage(): Int = if (this % 1 == 0.0) this.toInt() else ceil(this).toInt()

    // Hosters are named after the site's buttons, which is what the preferred server matches.
    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedWith(
            compareByDescending<Hoster> { it.hosterName.contains(server, true) }
                // Preloads and downloads take the first server that works, and Filemoon opens a window
                .thenBy { it.hosterName.contains("Filemoon", true) },
        )
    }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        ListPreference(screen.context).apply {
            key = PREF_SERVER_KEY
            title = "Preferred server"
            entries = SERVER_LIST
            entryValues = SERVER_LIST
            setDefaultValue(PREF_SERVER_DEFAULT)
            summary = "%s"

            setOnPreferenceChangeListener { _, newValue ->
                val selected = newValue as String
                val index = findIndexOfValue(selected)
                val entry = entryValues[index] as String
                preferences.edit().putString(key, entry).commit()
            }
        }.also(screen::addPreference)

        ListPreference(screen.context).apply {
            key = PREF_QUALITY_KEY
            title = "Preferred quality"
            entries = QUALITY_LIST
            entryValues = QUALITY_LIST
            setDefaultValue(PREF_QUALITY_DEFAULT)
            summary = "%s"

            setOnPreferenceChangeListener { _, newValue ->
                val selected = newValue as String
                val index = findIndexOfValue(selected)
                val entry = entryValues[index] as String
                preferences.edit().putString(key, entry).commit()
            }
        }.also(screen::addPreference)
    }
}
