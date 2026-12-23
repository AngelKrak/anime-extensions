package eu.kanade.tachiyomi.animeextension.es.doramaslatinox

import androidx.preference.PreferenceScreen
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
import keiyoushi.utils.parallelCatchingMapNotNull
import keiyoushi.utils.parseAs
import keiyoushi.utils.useAsJsoup
import okhttp3.CacheControl
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

@Source
abstract class DoramasLatinoX :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    override val hasRelatedAnime = true

    private val preferences by getPreferencesLazy()

    private val serverExtractor by lazy { ServerExtractor(client, headers) }

    // ============================== Listings ==============================

    override suspend fun getPopularAnime(page: Int): AnimesPage = listing("tendencias", page)

    override suspend fun getLatestUpdates(page: Int): AnimesPage = listing("series", page)

    private suspend fun listing(path: String, page: Int): AnimesPage {
        val pagePath = if (page > 1) "page/$page/" else ""
        return Pages.listing(document("$baseUrl/$path/$pagePath"))
    }

    // =============================== Search ===============================

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        val link = query.toHttpUrlOrNull()
        if (link != null && link.host == baseUrl.toHttpUrl().host) {
            return AnimesPage(listOf(Pages.details(document(query))), false)
        }
        if (query.isNotBlank()) return search(query.trim(), page)

        DoramasLatinoXFilters.listingPath(filters)?.let { return listing(it, page) }
        val genreId = DoramasLatinoXFilters.genreId(filters) ?: return getPopularAnime(page)
        return genreListing(genreId, page)
    }

    // The site's search page is mostly single episodes and its live search stops at six results,
    // so this asks WordPress for the titles.
    private suspend fun search(query: String, page: Int): AnimesPage {
        val url = "$baseUrl/wp-json/wp/v2/search".toHttpUrl().newBuilder()
            .addQueryParameter("search", query)
            .addQueryParameter("subtype", "tvshows,movies")
            .addQueryParameter("_fields", "url")
        return apiListing<SearchResultDto>(url, page) { it.url }
    }

    private suspend fun genreListing(genreId: Int, page: Int): AnimesPage {
        val url = "$baseUrl/wp-json/wp/v2/tvshows".toHttpUrl().newBuilder()
            .addQueryParameter("genres", genreId.toString())
            .addQueryParameter("_fields", "link")
        return apiListing<PostDto>(url, page) { it.link }
    }

    // The API carries no cover, so each result is read from its own page.
    private suspend inline fun <reified T> apiListing(url: HttpUrl.Builder, page: Int, crossinline linkOf: (T) -> String): AnimesPage {
        url.addQueryParameter("per_page", API_PAGE_SIZE.toString())
            .addQueryParameter("page", page.toString())
        val response = client.get(url.build())
        val pageCount = response.header("X-WP-TotalPages")?.toIntOrNull() ?: 0
        val animes = response.parseAs<List<T>>()
            .parallelCatchingMapNotNull { Pages.details(document(linkOf(it))) }
        return AnimesPage(animes, page < pageCount)
    }

    override fun getFilterList(): AnimeFilterList = DoramasLatinoXFilters.filterList()

    override fun homeSections() = DoramasLatinoXFilters.homeSections()

    // =========================== Anime Details ============================

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        if (!fetchDetails && !fetchEpisodes) return SAnimeUpdate(anime, episodes)

        val document = document(getAnimeUrl(anime), CacheControl.FORCE_NETWORK)
        return SAnimeUpdate(
            anime = if (fetchDetails) Pages.details(document) else anime,
            episodes = if (fetchEpisodes) Pages.episodes(document) else episodes,
        )
    }

    override suspend fun fetchRelatedAnime(anime: SAnime): List<Related> {
        val related = Pages.related(document(getAnimeUrl(anime)))
        return if (related.isEmpty()) emptyList() else listOf(Related("Relacionados", related))
    }

    // ============================ Video Links =============================

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val document = document(getEpisodeUrl(episode), CacheControl.FORCE_NETWORK)
        return playerHosters(document) + downloadHosters(document)
    }

    private suspend fun playerHosters(document: Document): List<Hoster> = document
        .select("li.dooplay_player_option[data-post]:not([data-nume=trailer])")
        .toList()
        .parallelCatchingMapNotNull { option -> playerHoster(option, document.location()) }
        .distinctBy { it.hosterUrl }

    private suspend fun playerHoster(option: Element, pageUrl: String): Hoster? {
        val api = "$baseUrl/wp-json/dooplayer/v2/${option.attr("data-post")}/${option.attr("data-type")}/${option.attr("data-nume")}"
        val apiHeaders = headers.newBuilder().set("Referer", pageUrl).build()
        val embed = client.get(api, apiHeaders, CacheControl.FORCE_NETWORK).parseAs<PlayerDto>().embedUrl
        // Besides a bare address, the player can be a whole block of HTML around its iframe.
        val url = if ("<iframe" in embed) {
            Jsoup.parse(embed).selectFirst("iframe")?.attr("src")?.trim() ?: return null
        } else {
            embed.trim()
        }
        val language = option.selectFirst(".flag img")?.let { Pages.flagLanguage(it.attr("src")) }
        val server = Server.of(url)
            ?: return browserHoster(url, listOfNotNull(option.selectFirst(".title")?.text(), language))
        return Hoster(
            hosterUrl = url,
            hosterName = listOfNotNull(server.label, language).joinToString(" · "),
            internalData = pageUrl,
        )
    }

    // Nothing to play: the app only offers to open the page
    private fun browserHoster(url: String, nameParts: List<String>) = Hoster(
        hosterUrl = url,
        hosterName = "${nameParts.joinToString(" · ")} (navegador)",
        videoList = emptyList(),
    )

    // Download links behind ad shorteners ask for a captcha, so those are left for the browser
    private fun downloadHosters(document: Document): List<Hoster> = document
        .select("#download tbody tr")
        .mapNotNull { row ->
            val link = row.selectFirst("a[href*=/links/]") ?: return@mapNotNull null
            val domain = row.selectFirst("img[src*=domain=]")?.attr("src")?.substringAfter("domain=")
            val server = Server.of("https://$domain/")
            val details = row.select("td").drop(1).take(2).map { it.text() }
            if (server == null) {
                return@mapNotNull browserHoster(link.absUrl("href"), listOfNotNull("Descarga", domain) + details)
            }
            Hoster(
                hosterUrl = link.absUrl("href"),
                hosterName = (listOf("Descarga", server.label) + details).joinToString(" · "),
                internalData = document.location(),
                lazy = true,
            )
        }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> {
        val url = if ("/links/" in hoster.hosterUrl) {
            document(hoster.hosterUrl, CacheControl.FORCE_NETWORK).selectFirst("a#link")?.absUrl("href")
                ?: return emptyList()
        } else {
            hoster.hosterUrl
        }
        return serverExtractor.videosFromUrl(url, referer = hoster.internalData).sortVideos()
    }

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        val language = preferences.getString(PREF_LANGUAGE_KEY, PREF_LANGUAGE_DEFAULT)!!
        return sortedWith(
            compareBy<Hoster> { it.videoList?.isEmpty() == true }
                .thenBy { it.lazy }
                .thenByDescending { language in it.hosterName }
                .thenByDescending { server in it.hosterName },
        )
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        return sortedByDescending { quality in it.videoTitle }
    }

    // ============================= Utilities ==============================

    private suspend fun document(url: String, cacheControl: CacheControl? = null): Document = when (cacheControl) {
        null -> client.get(url)
        else -> client.get(url, cacheControl = cacheControl)
    }.useAsJsoup()

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        screen.addListPreference(
            key = PREF_LANGUAGE_KEY,
            title = "Idioma preferido",
            entries = LANGUAGES,
            entryValues = LANGUAGES,
            default = PREF_LANGUAGE_DEFAULT,
            summary = "%s",
        )
        screen.addListPreference(
            key = PREF_SERVER_KEY,
            title = "Servidor preferido",
            entries = Server.entries.map { it.label },
            entryValues = Server.entries.map { it.label },
            default = PREF_SERVER_DEFAULT,
            summary = "%s",
        )
        screen.addListPreference(
            key = PREF_QUALITY_KEY,
            title = "Calidad preferida",
            entries = QUALITIES,
            entryValues = QUALITIES,
            default = PREF_QUALITY_DEFAULT,
            summary = "%s",
        )
    }

    companion object {
        private const val API_PAGE_SIZE = 12

        private const val PREF_LANGUAGE_KEY = "preferred_language"
        private const val PREF_LANGUAGE_DEFAULT = "Latino"
        private val LANGUAGES = listOf("Latino", "Subtitulado")

        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "Abyss"

        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITIES = listOf("1080", "720", "480", "360")
    }
}
