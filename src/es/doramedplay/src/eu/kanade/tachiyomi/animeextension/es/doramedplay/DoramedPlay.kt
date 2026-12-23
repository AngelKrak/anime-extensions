package eu.kanade.tachiyomi.animeextension.es.doramedplay

import androidx.preference.PreferenceScreen
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import eu.kanade.tachiyomi.animeextension.es.doramedplay.DoramedPlayFilters.ORDER_POPULAR
import eu.kanade.tachiyomi.animeextension.es.doramedplay.DoramedPlayFilters.ORDER_RECENT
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
import keiyoushi.source.model.Related
import keiyoushi.source.model.SAnimeUpdate
import keiyoushi.utils.addListPreference
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parseAs
import keiyoushi.utils.toJsonString
import keiyoushi.utils.useAsJsoup
import okhttp3.CacheControl
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document

@Source
abstract class DoramedPlay :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    override val hasRelatedAnime = true

    private val preferences by getPreferencesLazy()

    override fun headersBuilder(): Headers.Builder = super.headersBuilder().add("Referer", "$baseUrl/")

    private val okruExtractor by lazy { OkruExtractor(client, headers) }
    private val doramedExtractor by lazy { DoramedExtractor(client, headers) }
    private val universalExtractor by lazy { UniversalExtractor(client) }

    // ============================== Listings ==============================

    override suspend fun getPopularAnime(page: Int): AnimesPage = catalog(page, "", CatalogQuery(order = ORDER_POPULAR))

    override suspend fun getLatestUpdates(page: Int): AnimesPage = catalog(page, "", CatalogQuery(order = ORDER_RECENT))

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        val link = query.toHttpUrlOrNull()
        if (link != null && link.host == baseUrl.toHttpUrl().host) return AnimesPage(listOf(animeFromLink(link.encodedPath)), false)

        val topTenType = DoramedPlayFilters.topTenType(filters)
        if (topTenType != null) {
            val home = getDocument("$baseUrl/explorar/")
            return AnimesPage(DoramedPlayParser.topTen(home, topTenType), false)
        }
        return catalog(page, query.trim(), DoramedPlayFilters.catalogQuery(filters))
    }

    private suspend fun catalog(page: Int, query: String, catalogQuery: CatalogQuery): AnimesPage {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("s", query)
            .addQueryParameter("tipo", catalogQuery.type)
            .addQueryParameter("orden", catalogQuery.order)
            .addQueryParameter("genero", catalogQuery.genre)
            .addQueryParameter("pagina", page.toString())
            .build()
        val document = client.get(url).useAsJsoup()
        return AnimesPage(DoramedPlayParser.catalog(document), DoramedPlayParser.hasNextPage(document))
    }

    private suspend fun animeFromLink(path: String): SAnime {
        require(path.startsWith("/tvshows/") || path.startsWith("/movies/")) { "Enlace no compatible" }
        return DoramedPlayParser.details(getDocument(baseUrl + path), path)
    }

    override fun getFilterList(): AnimeFilterList = DoramedPlayFilters.filterList()

    override fun homeSections() = DoramedPlayFilters.homeSections()

    // =========================== Anime Details ============================

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        if (!fetchDetails && !fetchEpisodes) return SAnimeUpdate(anime, episodes)
        val document = getDocument(baseUrl + anime.url)
        return SAnimeUpdate(
            anime = if (fetchDetails) DoramedPlayParser.details(document, anime.url) else anime,
            episodes = if (fetchEpisodes) parseEpisodes(document, anime.url) else episodes,
        )
    }

    private fun parseEpisodes(document: Document, animeUrl: String) = if (animeUrl.startsWith("/movies/")) {
        DoramedPlayParser.movieEpisodes(document)
    } else {
        DoramedPlayParser.seriesEpisodes(document)
    }

    override suspend fun fetchRelatedAnime(anime: SAnime): List<Related> {
        val similar = DoramedPlayParser.similar(client.get(baseUrl + anime.url).useAsJsoup())
        return if (similar.isEmpty()) emptyList() else listOf(Related("Similares", similar))
    }

    // Never cached: what a page offers depends on the account logged in through WebView.
    private suspend fun getDocument(url: String): Document = client.get(url, CacheControl.FORCE_NETWORK).useAsJsoup()

    // ============================ Video Links =============================

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        // The site only embeds the player for visitors who may watch the title.
        val playback = DoramedPlayParser.playback(getDocument(baseUrl + episode.url))
            ?: throw Exception("Episodio VIP o sin reproductor: inicia sesión con tu cuenta de Doramed Play en WebView e inténtalo de nuevo")

        return playback.sources.mapNotNull { it.toHoster(playback) }
    }

    private fun PlaybackSourceDto.toHoster(playback: PlaybackDto): Hoster? {
        val server = Server.from(provider, type)
        val hosterData = if (server == Server.DORAMED) {
            val api = playback.doramedPlayer ?: return null
            DoramedTicketDto(api, PlayerLinkRequestDto(playback.postId, index)).toJsonString()
        } else {
            server.name
        }
        val label = listOf(language, server.label, name).filter { it.isNotBlank() }.joinToString(" ")
        return Hoster(hosterUrl = value, hosterName = label, internalData = hosterData)
    }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> {
        val prefix = hoster.hosterName
        val videos = when (hoster.internalData) {
            Server.OKRU.name -> okruExtractor.videosFromUrl(hoster.hosterUrl, prefix)
            Server.MP4.name -> listOf(Video(videoUrl = hoster.hosterUrl, videoTitle = prefix, headers = headers))
            Server.EMBED.name -> universalExtractor.videosFromUrl(hoster.hosterUrl, headers, prefix = "$prefix ")
            else -> doramedExtractor.videosFromTicket(hoster.internalData.parseAs(), prefix)
        }
        return videos.sortVideos()
    }

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedByDescending { it.hosterName.contains(server) }
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        return sortedWith(
            compareByDescending<Video> { it.videoTitle.contains("${quality}p") }
                .thenByDescending { QUALITY_REGEX.find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
        )
    }

    private enum class Server(val label: String) {
        DORAMED("Doramed"),
        OKRU("OK.ru"),
        MP4("MP4"),
        EMBED("Externo"),
        ;

        companion object {
            fun from(provider: String, type: String) = when {
                provider == "doramed_video" -> DORAMED
                provider == "okru" -> OKRU
                type == "mp4" -> MP4
                else -> EMBED
            }
        }
    }

    // ============================ Preferences =============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        screen.addListPreference(
            key = PREF_QUALITY_KEY,
            title = "Calidad preferida",
            entries = QUALITY_LIST.map { "${it}p" },
            entryValues = QUALITY_LIST,
            default = PREF_QUALITY_DEFAULT,
            summary = "%s",
        )

        val servers = Server.entries.map { it.label }
        screen.addListPreference(
            key = PREF_SERVER_KEY,
            title = "Servidor preferido",
            entries = servers,
            entryValues = servers,
            default = PREF_SERVER_DEFAULT,
            summary = "%s",
        )
    }

    companion object {
        private val QUALITY_REGEX = Regex("""(\d+)p""")

        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = listOf("1080", "720", "480", "360")

        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "Doramed"
    }
}
