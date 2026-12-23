package eu.kanade.tachiyomi.animeextension.es.tudorama

import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.abyssextractor.AbyssExtractor
import aniyomi.lib.byseplayer.BysePlayer
import aniyomi.lib.pixeldrainextractor.PixelDrainExtractor
import aniyomi.lib.playlisttoken.PlaylistTokenStream
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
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
import keiyoushi.network.post
import keiyoushi.source.AniSource
import keiyoushi.source.model.SAnimeUpdate
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parseAs
import keiyoushi.utils.useAsJsoup
import kotlinx.coroutines.CancellationException
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MultipartBody
import okhttp3.Response
import org.jsoup.nodes.Document

@Source
abstract class TuDorama :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val preferences by getPreferencesLazy()

    override val streamInterceptors = listOf(PlaylistTokenStream)

    // ============================== Catalog ===============================

    override suspend fun getPopularAnime(page: Int): AnimesPage = getListing(Filters.SERIES, page)

    override suspend fun getLatestUpdates(page: Int): AnimesPage = getListing(Filters.AIRING, page)

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        val link = query.toHttpUrlOrNull()
        if (link != null && link.host == baseUrl.toHttpUrl().host) {
            val path = link.encodedPath
            return AnimesPage(listOf(getDocument(path).toAnimeDetails(path)), false)
        }
        if (query.isBlank()) return getListing(Filters.listingPath(filters), page)

        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegments(pageSuffix(page))
            .addQueryParameter("s", query.trim())
            .build()
        return client.get(url).useAsJsoup().toAnimesPage()
    }

    private suspend fun getListing(path: String, page: Int): AnimesPage = client.get("$baseUrl/$path/${pageSuffix(page)}").useAsJsoup().toAnimesPage()

    private fun pageSuffix(page: Int) = if (page > 1) "page/$page/" else ""

    override fun getFilterList(): AnimeFilterList = Filters.filterList()

    override fun homeSections() = Filters.homeSections()

    // ========================= Details / Episodes =========================

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        if (!fetchDetails && !fetchEpisodes) return SAnimeUpdate(anime, episodes)
        val document = getDocument(anime.url)
        return SAnimeUpdate(
            anime = if (fetchDetails) document.toAnimeDetails(anime.url) else anime,
            episodes = if (fetchEpisodes) document.toEpisodeList(anime.url) else episodes,
        )
    }

    private suspend fun getDocument(path: String): Document = client.get(baseUrl + path, CacheControl.FORCE_NETWORK).useAsJsoup()

    private suspend fun Document.toEpisodeList(path: String): List<SEpisode> {
        if (path.startsWith(MOVIE_PATH)) {
            return listOf(
                SEpisode.create().apply {
                    url = path
                    name = "Película"
                    episode_number = 1F
                },
            )
        }

        val episodes = allEpisodes(path).sortedWith(compareBy({ it.season }, { it.number }))
        val hasSeveralSeasons = episodes.distinctBy { it.season }.size > 1
        return episodes.mapIndexed { index, episode ->
            SEpisode.create().apply {
                setUrlWithoutDomain(episode.url)
                name = "T${episode.season} - E${episode.number}"
                episode_number = if (hasSeveralSeasons) index + 1F else episode.number.toFloat()
            }
        }.reversed()
    }

    // The page only lists the latest episodes of one season; the rest come from the theme's AJAX action
    private suspend fun Document.allEpisodes(path: String): List<Episode> {
        val list = selectFirst(".eps") ?: return listedEpisodes()
        val seasons = seasons()
        val hasMore = selectFirst("button#load-eps:not([disabled])") != null
        if (seasons.size < 2 && !hasMore) return listedEpisodes()

        val listed = Season(list.attr("data-season-number").toInt(), list.attr("data-tmdb-id"))
        return seasons.ifEmpty { listOf(listed) }.flatMap { season -> fetchSeason(path, list.attr("data-nonce"), season) }
    }

    private suspend fun fetchSeason(path: String, nonce: String, season: Season): List<Episode> {
        val episodes = mutableListOf<Episode>()
        do {
            val page = postAjax(
                path,
                "corvus_get_episodes",
                "nonce" to nonce,
                "post_id" to season.seriesId,
                "season" to season.number.toString(),
                "results" to EPISODES_PER_REQUEST.toString(),
                "offset" to episodes.size.toString(),
                "order" to "DESC",
            ).parseAs<EpisodesResponse>().data ?: break
            episodes += page.results.map { it.toEpisode() }
        } while (page.hasMore && page.results.isNotEmpty())
        return episodes
    }

    private suspend fun postAjax(path: String, action: String, vararg fields: Pair<String, String>): Response {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("action", action)
        fields.forEach { (name, value) -> body.addFormDataPart(name, value) }
        val ajaxHeaders = headers.newBuilder()
            .set("Origin", baseUrl)
            .set("Referer", baseUrl + path)
            .build()
        return client.post("$baseUrl/wp-admin/admin-ajax.php", ajaxHeaders, body.build())
    }

    // ============================== Hosters ===============================

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val document = getDocument(episode.url)
        val servers = runCatching { document.ajaxLinks(episode.url, ".ep__dropdown, .servers", "corvus_get_servers") }
        val downloads = runCatching {
            document.downloadTableLinks().ifEmpty {
                document.ajaxLinks(episode.url, "#open-download-list", "corvus_get_downloads")
            }
        }

        val links = (servers.getOrDefault(emptyList()) + downloads.getOrDefault(emptyList()))
            .distinctBy { it.fileKey }
        if (links.isEmpty()) {
            val failure = servers.exceptionOrNull() ?: downloads.exceptionOrNull()
            if (failure is CancellationException) throw failure
            if (failure != null) throw Exception("TuDorama no entregó los servidores. Ábrelo en WebView e inténtalo de nuevo.", failure)
        }

        return links.map {
            Hoster(hosterUrl = it.playerUrl, hosterName = it.label, internalData = if (it.isDirect) DIRECT else "")
        }
    }

    private suspend fun Document.ajaxLinks(path: String, selector: String, action: String): List<PlayerLink> {
        val target = ajaxTarget(selector) ?: return emptyList()
        return postAjax(path, action, "nonce" to target.nonce, "post_id" to target.id)
            .parseAs<List<LinkDto>>()
            .mapNotNull { it.toPlayerLink() }
    }

    // =============================== Videos ===============================

    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val bysePlayer by lazy { BysePlayer("eu.kanade.tachiyomi.animeextension.es.tudorama") }
    private val vidHideExtractor by lazy { VidHideExtractor(client, headers) }
    private val pixelDrainExtractor by lazy { PixelDrainExtractor() }
    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val abyssExtractor by lazy { AbyssExtractor(client, headers) }
    private val universalExtractor by lazy { UniversalExtractor(client) }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> {
        val url = hoster.hosterUrl
        val label = hoster.hosterName
        if (hoster.internalData == DIRECT) return listOf(Video(videoUrl = url, videoTitle = label, headers = headers))

        return when (Server.fromUrl(url)) {
            Server.STREAMHG -> streamWishExtractor.videosFromUrl(url) { "$label - $it" }
            Server.FILEMOON -> bysePlayer.videosFromUrl(url, "$baseUrl/", "$label - ")
            Server.EARNVIDS -> vidHideExtractor.videosFromUrl(url) { "$label - $it" }
            Server.PIXELDRAIN -> pixelDrainExtractor.videosFromUrl(url, "$label ")
            Server.VOE -> voeExtractor.videosFromUrl(url, "$label ")
            Server.ABYSS -> abyssExtractor.videosFromUrl(url, "$baseUrl/")
            null -> universalExtractor.videosFromUrl(url, headers, prefix = "$label ")
        }
    }

    override suspend fun fetchResolvedVideo(video: Video): Video? = if (bysePlayer.handles(video)) bysePlayer.resolve(video) else video

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val language = preferences.getString(PREF_LANGUAGE_KEY, PREF_LANGUAGE_DEFAULT)!!
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedWith(
            compareByDescending<Hoster> { it.hosterName.startsWith(language) }
                .thenByDescending { it.hosterName.endsWith(server) }
                // Preloads and downloads take the first server that works, and Filemoon opens a window
                .thenBy { it.hosterName.endsWith(Server.FILEMOON.label) },
        )
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        return sortedWith(
            compareByDescending<Video> { it.videoTitle.contains("${quality}p") }
                .thenByDescending { QUALITY_REGEX.find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
        )
    }

    // ============================ Preferences =============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        screen.addListPreference(PREF_LANGUAGE_KEY, "Idioma preferido", listOf(Language.LATINO, Language.SUBTITLED).map { it.label }, PREF_LANGUAGE_DEFAULT)
        screen.addListPreference(PREF_SERVER_KEY, "Servidor preferido", Server.entries.map { it.label }, PREF_SERVER_DEFAULT)
        screen.addListPreference(PREF_QUALITY_KEY, "Calidad preferida", QUALITIES, PREF_QUALITY_DEFAULT)
    }

    private fun PreferenceScreen.addListPreference(key: String, title: String, options: List<String>, default: String) {
        ListPreference(context).apply {
            this.key = key
            this.title = title
            entries = options.toTypedArray()
            entryValues = options.toTypedArray()
            setDefaultValue(default)
            summary = "%s"
        }.also(::addPreference)
    }

    companion object {
        private const val EPISODES_PER_REQUEST = 20
        private const val DIRECT = "direct"

        private val QUALITY_REGEX = Regex("""(\d+)p""")

        private const val PREF_LANGUAGE_KEY = "preferred_language"
        private val PREF_LANGUAGE_DEFAULT = Language.LATINO.label
        private const val PREF_SERVER_KEY = "preferred_server"
        private val PREF_SERVER_DEFAULT = Server.STREAMHG.label
        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITIES = listOf("1080", "720", "480", "360")
    }
}
