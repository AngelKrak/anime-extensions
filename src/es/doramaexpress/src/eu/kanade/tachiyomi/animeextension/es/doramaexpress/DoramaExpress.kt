package eu.kanade.tachiyomi.animeextension.es.doramaexpress

import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.abyssextractor.AbyssExtractor
import aniyomi.lib.byseplayer.BysePlayer
import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.luluextractor.LuluExtractor
import aniyomi.lib.mixdropextractor.MixDropExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.streamtapeextractor.StreamTapeExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.uqloadextractor.UqloadExtractor
import aniyomi.lib.vidguardextractor.VidGuardExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
import aniyomi.lib.vkextractor.VkExtractor
import aniyomi.lib.voeextractor.VoeExtractor
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import keiyoushi.annotation.Source
import keiyoushi.network.get
import keiyoushi.source.AniSource
import keiyoushi.source.model.SAnimeUpdate
import keiyoushi.utils.firstInstanceOrNull
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.useAsJsoup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document

@Source
abstract class DoramaExpress :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val preferences by getPreferencesLazy()

    override fun OkHttpClient.Builder.configureClient() = addInterceptor(BrowserCheckInterceptor())

    override val streamInterceptors = listOf(EarnvidStream)

    // ============================== Listings ==============================

    override suspend fun getPopularAnime(page: Int): AnimesPage = getListing("serie", page, order = "populares")

    override suspend fun getLatestUpdates(page: Int): AnimesPage = getListing("serie", page)

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        val link = query.toHttpUrlOrNull()
        if (link != null) return getLinkedAnime(link.encodedPath, link.host)

        val type = filters.firstInstanceOrNull<TypeFilter>()?.uriPart.orEmpty()
        val order = filters.firstInstanceOrNull<OrderFilter>()?.uriPart.orEmpty()
        val year = filters.firstInstanceOrNull<YearFilter>()?.uriPart.orEmpty()
        if (query.isNotBlank()) return getListing("", page, order, year, type, query.trim())

        val section = filters.filterIsInstance<SectionFilter>().firstOrNull { it.uriPart.isNotEmpty() }?.uriPart
        return when {
            section != null -> getListing(section, page, order, year, type)
            type == "pelicula" -> getListing("movies", page, order, year)
            else -> getListing("serie", page, order, year)
        }
    }

    private suspend fun getListing(
        path: String,
        page: Int,
        order: String = "",
        year: String = "",
        type: String = "",
        query: String = "",
    ): AnimesPage {
        val url = baseUrl.toHttpUrl().newBuilder().apply {
            if (path.isNotEmpty()) addPathSegments(path)
            if (page > 1) addPathSegments("page/$page")
            addPathSegment("")
            if (query.isNotEmpty()) addQueryParameter("s", query)
            if (type.isNotEmpty()) addQueryParameter("tipo", type)
            if (order.isNotEmpty()) addQueryParameter("orden", order)
            if (year.isNotEmpty()) addQueryParameter("anio", year)
        }.build()
        return client.get(url).useAsJsoup().toAnimesPage()
    }

    private suspend fun getLinkedAnime(path: String, host: String): AnimesPage {
        val isTitle = path.startsWith("/serie/") || path.isMovie()
        if (host != baseUrl.toHttpUrl().host || !isTitle) throw Exception("Enlace no admitido")
        val anime = fetchDocument(path).toAnimeDetails(path).apply { initialized = true }
        return AnimesPage(listOf(anime), false)
    }

    override fun getFilterList(): AnimeFilterList = buildFilterList()

    override fun homeSections() = buildHomeSections()

    // ========================= Details & Episodes =========================

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        if (!fetchDetails && !fetchEpisodes) return SAnimeUpdate(anime, episodes)
        val document = fetchDocument(anime.url)
        return SAnimeUpdate(
            anime = if (fetchDetails) document.toAnimeDetails(anime.url) else anime,
            episodes = when {
                !fetchEpisodes -> episodes
                anime.url.isMovie() -> listOf(movieEpisode(anime.url))
                else -> document.toEpisodeList()
            },
        )
    }

    private fun movieEpisode(animeUrl: String) = SEpisode.create().apply {
        url = animeUrl
        name = "Película"
        episode_number = 1F
    }

    private suspend fun fetchDocument(path: String): Document = client.get(baseUrl + path, CacheControl.FORCE_NETWORK).useAsJsoup()

    // ============================ Video Links =============================

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val document = fetchDocument(episode.url)
        val downloads = listOfNotNull(document.downloadPageHoster(baseUrl + episode.url))
        return document.serverHosters() + downloads
    }

    private fun Document.serverHosters(): List<Hoster> {
        val languages = languageLabels()
        // Members-only servers come without a url
        return select(".ypp-src[data-url]").mapNotNull { button ->
            val url = button.attr("data-url")
            val host = url.toHttpUrlOrNull()?.host ?: return@mapNotNull null
            val server = Server.fromUrl(url)
            val code = button.closest("[data-grid=server]")?.attr("data-lang").orEmpty()
            val language = languages[code] ?: code.uppercase()
            // Some entries are named after the language, as "Lat, vk"
            val name = button.attr("data-name").takeUnless { "," in it || it.isEmpty() }
                ?: server?.label
                ?: host.removePrefix("www.").substringBefore('.').replaceFirstChar(Char::uppercase)
            if (server == null) {
                webPageHoster(url, "$language $name (navegador)")
            } else {
                Hoster(hosterUrl = url, hosterName = "$language $name", internalData = server.name)
            }
        }
    }

    private fun Document.languageLabels(): Map<String, String> {
        val flow = selectFirst("#yan-flow") ?: return emptyMap()
        return generateSequence(0) { it + 1 }
            .takeWhile { flow.hasAttr("data-lang$it") }
            .associate { flow.attr("data-lang$it") to flow.attr("data-lang$it-label") }
    }

    // The site only hands out download links after its ad countdown, so they stay on the web page
    private fun Document.downloadPageHoster(pageUrl: String): Hoster? {
        val hosts = select("#yan-dl-preview .ypp-dlx-tag.is-srv").eachText().distinct()
        if (hosts.isEmpty()) return null
        return webPageHoster(pageUrl, "Descarga en la web: ${hosts.joinToString()}")
    }

    // Nothing to play: the app only offers to open the page
    private fun webPageHoster(url: String, name: String) = Hoster(
        hosterUrl = url,
        hosterName = name,
        videoList = emptyList(),
        internalData = WEB_PAGE,
    )

    private val okruExtractor by lazy { OkruExtractor(client, headers) }
    private val vkExtractor by lazy { VkExtractor(client, headers) }
    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val bysePlayer by lazy { BysePlayer("eu.kanade.tachiyomi.animeextension.es.doramaexpress") }
    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val vidHideExtractor by lazy { VidHideExtractor(client, headers) }
    private val doodExtractor by lazy { DoodExtractor(client) }
    private val abyssExtractor by lazy { AbyssExtractor(client, headers) }
    private val luluExtractor by lazy { LuluExtractor(client, headers) }
    private val mixDropExtractor by lazy { MixDropExtractor(client) }
    private val uqloadExtractor by lazy { UqloadExtractor(client) }
    private val vidGuardExtractor by lazy { VidGuardExtractor(client) }
    private val streamTapeExtractor by lazy { StreamTapeExtractor(client) }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> = withContext(Dispatchers.IO) {
        if (hoster.internalData == WEB_PAGE) return@withContext emptyList()
        val url = hoster.hosterUrl
        val name = hoster.hosterName
        val referer = "$baseUrl/"

        when (Server.valueOf(hoster.internalData)) {
            Server.OKRU -> okruExtractor.videosFromUrl(url, "$name ")
            Server.VK -> vkExtractor.videosFromUrl(url, "$name ")
            Server.VOE -> voeExtractor.videosFromUrl(url, "$name ")
            Server.BYSE -> bysePlayer.videosFromUrl(url, referer, "$name ")
            Server.STREAMWISH -> streamWishExtractor.videosFromUrl(url) { "$name - $it" }
            // dhtpre.com answers 404; its files are still served by this mirror
            Server.VIDHIDE -> vidHideExtractor.videosFromUrl(url.replace("dhtpre.com", "callistanise.com")) { "$name - $it" }
            // dsvplay.com no longer resolves, but doodstream.com redirects to the current domain
            Server.DOOD -> doodExtractor.videosFromUrl(url.replace("dsvplay.com", "doodstream.com"), name)
            Server.ABYSS -> abyssExtractor.videosFromUrl(url, referer).map { it.copy(videoTitle = "$name - ${it.videoTitle}") }
            // The same goes for luluvdo.com and lulustream.com
            Server.LULU -> luluExtractor.videosFromUrl("https://lulustream.com/e/${url.toHttpUrl().pathSegments.last()}", "$name ")
            Server.MIXDROP -> mixDropExtractor.videosFromUrl(url, prefix = "$name ")
            Server.UQLOAD -> uqloadExtractor.videosFromUrl(url, "$name ")
            Server.VIDGUARD -> vidGuardExtractor.videosFromUrl(url) { "$name - $it" }
            Server.STREAMTAPE -> streamTapeExtractor.videosFromUrl(url, name)
        }
    }

    override suspend fun fetchResolvedVideo(video: Video): Video? = if (bysePlayer.handles(video)) {
        bysePlayer.resolve(video)
    } else {
        video
    }

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val language = preferences.getString(PREF_LANGUAGE_KEY, PREF_LANGUAGE_DEFAULT)!!
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedWith(
            compareBy<Hoster> { it.internalData == WEB_PAGE }
                .thenByDescending { it.hosterName.startsWith(language) }
                .thenByDescending { it.internalData != WEB_PAGE && Server.valueOf(it.internalData).label == server },
        )
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        return sortedWith(
            compareByDescending<Video> { quality in it.videoTitle }
                .thenByDescending { QUALITY_REGEX.find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
        )
    }

    // ============================= Settings ===============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        screen.addListPreference(PREF_LANGUAGE_KEY, "Idioma preferido", LANGUAGE_LIST, PREF_LANGUAGE_DEFAULT)
        screen.addListPreference(PREF_QUALITY_KEY, "Calidad preferida", QUALITY_LIST, PREF_QUALITY_DEFAULT)
        screen.addListPreference(PREF_SERVER_KEY, "Servidor preferido", SERVER_LIST, PREF_SERVER_DEFAULT)
    }

    private fun PreferenceScreen.addListPreference(prefKey: String, prefTitle: String, values: Array<String>, default: String) {
        ListPreference(context).apply {
            key = prefKey
            title = prefTitle
            entries = values
            entryValues = values
            setDefaultValue(default)
            summary = "%s"
        }.also(::addPreference)
    }

    private companion object {
        const val WEB_PAGE = "web_page"

        const val PREF_LANGUAGE_KEY = "preferred_language"
        const val PREF_LANGUAGE_DEFAULT = "Latino"
        val LANGUAGE_LIST = arrayOf("Latino", "Castellano", "Subtitulado")

        const val PREF_QUALITY_KEY = "preferred_quality"
        const val PREF_QUALITY_DEFAULT = "1080"
        val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        const val PREF_SERVER_KEY = "preferred_server"
        const val PREF_SERVER_DEFAULT = "Ok.ru"
        val SERVER_LIST = Server.entries.map { it.label }.distinct().toTypedArray()

        val QUALITY_REGEX = Regex("""(\d{3,4})p""")
    }
}
