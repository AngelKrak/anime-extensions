package eu.kanade.tachiyomi.animeextension.es.tioanimeh

import androidx.preference.PreferenceScreen
import aniyomi.lib.mediafireextractor.MediaFireExtractor
import aniyomi.lib.megaextractor.MegaExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.voeextractor.VoeExtractor
import aniyomi.lib.youruploadextractor.YourUploadExtractor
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
import keiyoushi.utils.addListPreference
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parseAs
import keiyoushi.utils.string
import keiyoushi.utils.useAsJsoup
import kotlinx.serialization.json.JsonArray
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

@Source
abstract class TioanimeH :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val origen: TioAnimeHFilters.TioAnimeHFiltersData.ORIGEN
        get() = when (name) {
            "TioAnime" -> TioAnimeHFilters.TioAnimeHFiltersData.ORIGEN.ANIME
            else -> TioAnimeHFilters.TioAnimeHFiltersData.ORIGEN.HENTAI
        }

    private val preferences by getPreferencesLazy()

    companion object {
        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = listOf("1080", "720", "480", "360")

        private const val PREF_SERVER_KEY = "preferred_server"
        private val PREF_SERVER_DEFAULT = Server.YOURUPLOAD.label

        private val PLAYERS_REGEX = Regex("""var videos = (\[.*?]);""")
        private val RESOLUTION_REGEX = Regex("""(\d+)p""")
    }

    // ============================== Popular ===============================
    override suspend fun getPopularAnime(page: Int): AnimesPage = client.newCall(popularRequest(page)).awaitSuccess().use(::popularParse)

    private fun popularRequest(page: Int): Request = GET("$baseUrl/directorio?p=$page")

    private fun popularParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        return AnimesPage(
            document.select(popularAnimeSelector()).map(::popularAnimeFromElement),
            document.select(popularAnimeNextPageSelector()).any(),
        )
    }

    private fun popularAnimeSelector(): String = "ul.animes.list-unstyled.row li.col-6.col-sm-4.col-md-3.col-xl-2"

    private fun popularAnimeFromElement(element: Element): SAnime = SAnime.create().apply {
        url = element.select("article a").attr("href")
        title = element.select("article a h3").text()
        thumbnail_url = baseUrl + element.select("article a div figure img").attr("src")
    }

    private fun popularAnimeNextPageSelector(): String = ".pagination .active ~ li:not(.disabled)"

    // =========================== Anime Details ============================
    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        if (!fetchDetails && !fetchEpisodes) return SAnimeUpdate(anime, episodes)
        return client.newCall(GET(baseUrl + anime.url, headers)).awaitSuccess().use { response ->
            val document = response.asJsoup()
            SAnimeUpdate(
                anime = if (fetchDetails) detailsParse(document).apply { url = anime.url } else anime,
                episodes = if (fetchEpisodes) episodesParse(document) else episodes,
            )
        }
    }

    // ============================== Episodes ==============================
    private fun episodesParse(document: Document): List<SEpisode> {
        val epInfoScript = document.selectFirst("script:containsData(var episodes = )")!!.data()

        if (epInfoScript.substringAfter("episodes = [").substringBefore("];").isEmpty()) {
            return emptyList()
        }

        val epNumList = epInfoScript.substringAfter("episodes = [").substringBefore("];").split(",")
        val epSlug = epInfoScript.substringAfter("anime_info = [").substringBefore("];").replace("\"", "").split(",")[1]

        return epNumList.map {
            SEpisode.create().apply {
                name = "Episodio $it"
                url = "/ver/$epSlug-$it"
                episode_number = it.toFloat()
            }
        }
    }

    // ============================ Video Links =============================
    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val document = client.newCall(GET(baseUrl + episode.url, headers)).awaitSuccess().useAsJsoup()
        val players = document.selectFirst("script:containsData(var videos =)")?.data()
            ?.let { PLAYERS_REGEX.find(it) }
            ?.groupValues?.get(1)?.parseAs<List<JsonArray>>().orEmpty()
            .map { it[1].string }
        // The other downloads are the same MEGA file as the player, or dead Zippyshare links
        val downloads = document.select("a.btn-download[href*=mediafire.com]").map { it.absUrl("href") }

        return (players + downloads).mapNotNull { url ->
            val server = Server.from(url) ?: return@mapNotNull null
            Hoster(hosterUrl = url, hosterName = server.label, internalData = server.name)
        }
    }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> {
        val url = hoster.hosterUrl
        return when (Server.valueOf(hoster.internalData)) {
            Server.YOURUPLOAD -> YourUploadExtractor(client).videoFromUrl(url, headers)
            Server.VOE -> VoeExtractor(client, headers).videosFromUrl(url)
            // The site writes the links as /embed/!id!key, an old form of /#!id!key
            Server.MEGA -> MegaExtractor(client, headers).videosFromUrl(url.replace("/embed/!", "/#!"))
            Server.MEDIAFIRE -> MediaFireExtractor(client, headers).videosFromUrl(url)
            Server.OKRU -> OkruExtractor(client).videosFromUrl(url)
        }
    }

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val preferredServer = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedWith(
            compareByDescending<Hoster> { it.hosterName == preferredServer }
                .thenBy { Server.valueOf(it.internalData).ordinal },
        )
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        return sortedWith(
            compareByDescending<Video> { it.videoTitle.contains(quality) }
                .thenByDescending { RESOLUTION_REGEX.find(it.videoTitle)?.groupValues?.get(1)?.toInt() ?: 0 },
        )
    }

    // =============================== Search ===============================
    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage = client.newCall(searchRequest(page, query, filters)).awaitSuccess().use(::searchParse)

    private fun searchRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val params = TioAnimeHFilters.getSearchParameters(filters, origen)

        return when {
            query.isNotBlank() -> GET("$baseUrl/directorio?q=$query&p=$page", headers)
            params.filter.isNotBlank() -> GET("$baseUrl/directorio${params.getQuery()}&p=$page")
            else -> popularRequest(page)
        }
    }

    private fun searchParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        return AnimesPage(
            document.select(searchAnimeSelector()).map(::searchAnimeFromElement),
            document.select(searchAnimeNextPageSelector()).any(),
        )
    }

    private fun searchAnimeFromElement(element: Element): SAnime = popularAnimeFromElement(element)

    private fun searchAnimeNextPageSelector(): String = popularAnimeNextPageSelector()

    private fun searchAnimeSelector(): String = popularAnimeSelector()

    private fun detailsParse(document: Document): SAnime = SAnime.create().apply {
        title = document.select("h1.title").text()
        description = document.selectFirst("p.sinopsis")!!.ownText()
        genre = document.select("p.genres span.btn.btn-sm.btn-primary.rounded-pill a").joinToString { it.text() }
        thumbnail_url = document.select(".thumb img").attr("abs:src")
        status = parseStatus(document.select("a.status").text())
    }

    private fun parseStatus(statusString: String): Int = when {
        statusString.contains("En emision") -> SAnime.ONGOING
        statusString.contains("Finalizado") -> SAnime.COMPLETED
        else -> SAnime.UNKNOWN
    }

    // =============================== Latest ===============================
    override suspend fun getLatestUpdates(page: Int): AnimesPage = client.newCall(latestRequest(page)).awaitSuccess().use(::latestParse)

    private fun latestRequest(page: Int) = GET(baseUrl)

    private fun latestParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        return AnimesPage(
            document.select(latestUpdatesSelector()).map(::latestUpdatesFromElement),
            document.select(latestUpdatesNextPageSelector()).any(),
        )
    }

    private fun latestUpdatesNextPageSelector() = popularAnimeNextPageSelector()

    private fun latestUpdatesFromElement(element: Element): SAnime = SAnime.create().apply {
        title = element.select("article a h3").text()
        thumbnail_url = baseUrl + element.select("article a div figure img").attr("src")
        val slug = if (baseUrl.contains("hentai")) "/hentai/" else "/anime/"
        val fixUrl = element.select("article a").attr("href").split("-").toTypedArray()
        val realUrl = fixUrl.copyOf(fixUrl.size - 1).joinToString("-").replace("/ver/", slug)
        setUrlWithoutDomain(realUrl)
    }

    private fun latestUpdatesSelector() = ".episodes li"

    override fun getFilterList(): AnimeFilterList = TioAnimeHFilters.getFilterList(origen)

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        screen.addListPreference(
            key = PREF_QUALITY_KEY,
            default = PREF_QUALITY_DEFAULT,
            title = "Calidad preferida",
            summary = "%s",
            entries = QUALITY_LIST.map { "${it}p" },
            entryValues = QUALITY_LIST,
        )

        val servers = Server.entries.map { it.label }
        screen.addListPreference(
            key = PREF_SERVER_KEY,
            default = PREF_SERVER_DEFAULT,
            title = "Servidor preferido",
            summary = "%s",
            entries = servers,
            entryValues = servers,
        )
    }
}
