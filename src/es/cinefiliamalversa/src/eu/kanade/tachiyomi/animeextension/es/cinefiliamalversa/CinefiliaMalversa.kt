package eu.kanade.tachiyomi.animeextension.es.cinefiliamalversa

import androidx.preference.PreferenceScreen
import aniyomi.lib.byseplayer.BysePlayer
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import keiyoushi.annotation.Source
import keiyoushi.network.get
import keiyoushi.network.rateLimit
import keiyoushi.source.AniSource
import keiyoushi.source.model.SAnimeUpdate
import keiyoushi.utils.addListPreference
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.useAsJsoup
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.text.Normalizer

@Source
abstract class CinefiliaMalversa :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = false

    override fun OkHttpClient.Builder.configureClient() = rateLimit(2) { it.host == "ok.ru" }

    private val preferences by getPreferencesLazy()

    private val feed by lazy { GroupFeed(client, { headers }, { baseUrl }) }

    // ============================== Catalog ===============================

    override suspend fun getPopularAnime(page: Int): AnimesPage {
        if (page == 1) feed.refresh()
        val feedPage = feed.page(page)
        return AnimesPage(feedPage.posts.map { it.toSAnime() }, feedPage.hasNextPage)
    }

    override suspend fun getLatestUpdates(page: Int): AnimesPage = throw UnsupportedOperationException()

    // =============================== Search ===============================

    private var nextSearchPage = 1

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        query.toHttpUrlOrNull()?.let { return searchByUrl(it) }
        if (query.isBlank()) return getPopularAnime(page)

        // The site has no search inside a group for visitors, so the topic list is read and filtered
        val words = query.folded().split(' ').filter(String::isNotEmpty)
        var feedNumber = if (page == 1) 1 else nextSearchPage
        var scanned = 0
        var matches = emptyList<FeedPost>()
        var hasNextPage = true
        while (matches.isEmpty() && hasNextPage && scanned < MAX_SEARCH_PAGES) {
            val feedPage = feed.page(feedNumber++)
            matches = feedPage.posts.filter { post ->
                val title = post.title.full.folded()
                words.all { it in title }
            }
            hasNextPage = feedPage.hasNextPage
            scanned++
        }
        nextSearchPage = feedNumber
        return AnimesPage(matches.map { it.toSAnime() }, hasNextPage)
    }

    private suspend fun searchByUrl(url: HttpUrl): AnimesPage {
        val segments = url.pathSegments
        val topicId = segments.getOrNull(segments.indexOf("topic") + 1)
            ?.takeIf { url.host.endsWith("ok.ru") && "topic" in segments && it.isNotEmpty() }
            ?: throw Exception("URL no soportada")
        val path = "/topic/$topicId"
        val anime = topic(path).details().apply {
            this.url = path
            initialized = true
        }
        return AnimesPage(listOf(anime), false)
    }

    private fun String.folded() = Normalizer.normalize(this, Normalizer.Form.NFKD)
        .replace(DIACRITICS, "")
        .lowercase()

    private fun FeedPost.toSAnime() = SAnime.create().also {
        it.url = "/topic/$topicId"
        it.title = title.name
        it.thumbnail_url = cover
    }

    // ============================== Details ===============================

    private suspend fun topic(path: String) = TopicPage(client.get(baseUrl + path).useAsJsoup())

    override fun getEpisodeUrl(episode: SEpisode): String = baseUrl + episode.url.substringBefore('#')

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        val page = topic(anime.url)
        return SAnimeUpdate(
            anime = if (fetchDetails) page.details().apply { url = anime.url } else anime,
            episodes = if (fetchEpisodes) page.toSEpisodes(anime.url) else episodes,
        )
    }

    private fun TopicPage.toSEpisodes(animeUrl: String): List<SEpisode> = episodes().reversed().map { episode ->
        SEpisode.create().apply {
            url = "$animeUrl#${episode.key}"
            name = episode.name
            episode_number = episode.number
            date_upload = datePublished
        }
    }

    // =============================== Videos ===============================

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val key = episode.url.substringAfter('#')
        val videos = topic(episode.url.substringBefore('#')).episodes().firstOrNull { it.key == key }?.videos.orEmpty()
        return videos.map { it.toHoster() }
    }

    private fun TopicVideo.toHoster(): Hoster = if (server == Server.WEB) {
        Hoster(
            hosterUrl = url,
            hosterName = "${url.toHttpUrl().host.removePrefix("www.")} (navegador)",
            videoList = emptyList(),
            internalData = DOWNLOAD_PAGE,
        )
    } else {
        Hoster(hosterUrl = url, hosterName = server.label, internalData = server.name)
    }

    private val okruExtractor by lazy { OkruExtractor(client, headers) }
    private val vidHideExtractor by lazy { VidHideExtractor(client, headers) }
    private val bysePlayer by lazy { BysePlayer("eu.kanade.tachiyomi.animeextension.es.cinefiliamalversa") }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> = when (Server.entries.firstOrNull { it.name == hoster.internalData }) {
        Server.OKRU -> okruExtractor.videosFromUrl(hoster.hosterUrl)
        Server.VIDHIDE -> vidHideExtractor.videosFromUrl(hoster.hosterUrl) { "VidHide:$it" }
        Server.BYSE -> bysePlayer.videosFromUrl(hoster.hosterUrl, "https://ok.ru/")
        Server.WEB, null -> emptyList()
    }

    override suspend fun fetchResolvedVideo(video: Video): Video? = if (bysePlayer.handles(video)) {
        bysePlayer.resolve(video)
    } else {
        video
    }

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedByDescending { it.internalData == server }
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        return sortedWith(
            compareByDescending<Video> { it.videoTitle.contains("${quality}p") }
                .thenByDescending { QUALITY_REGEX.find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
        )
    }

    // ============================== Settings ==============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        screen.addListPreference(
            key = PREF_SERVER_KEY,
            default = PREF_SERVER_DEFAULT,
            title = "Servidor preferido",
            summary = "%s",
            entries = PLAYABLE_SERVERS.map { it.label },
            entryValues = PLAYABLE_SERVERS.map { it.name },
        )
        screen.addListPreference(
            key = PREF_QUALITY_KEY,
            default = PREF_QUALITY_DEFAULT,
            title = "Calidad preferida",
            summary = "%s",
            entries = QUALITIES.map { "${it}p" },
            entryValues = QUALITIES,
        )
    }

    private companion object {
        const val DOWNLOAD_PAGE = "download_page"
        val PLAYABLE_SERVERS = Server.entries - Server.WEB
        const val PREF_SERVER_KEY = "preferred_server"
        val PREF_SERVER_DEFAULT = Server.OKRU.name
        const val PREF_QUALITY_KEY = "preferred_quality"
        const val PREF_QUALITY_DEFAULT = "1080"
        val QUALITIES = listOf("1080", "720", "480", "360")
        val QUALITY_REGEX = Regex("""(\d+)p""")
        val DIACRITICS = Regex("""\p{Mn}+""")

        /** About a thousand topics: how far one search request goes before giving up. */
        const val MAX_SEARCH_PAGES = 50
    }
}
