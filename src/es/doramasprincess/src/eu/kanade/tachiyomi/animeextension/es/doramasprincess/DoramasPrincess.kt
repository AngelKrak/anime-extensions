package eu.kanade.tachiyomi.animeextension.es.doramasprincess

import androidx.preference.PreferenceScreen
import aniyomi.lib.playlisttoken.PlaylistTokenStream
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
import keiyoushi.network.rateLimit
import keiyoushi.source.AniSource
import keiyoushi.source.model.SAnimeUpdate
import keiyoushi.utils.addListPreference
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.useAsJsoup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

@Source
abstract class DoramasPrincess :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    override val streamInterceptors = listOf(PlaylistTokenStream)

    private val preferences by getPreferencesLazy()

    private val videoResolver by lazy { VideoResolver(client, headers) }

    // The site bans an IP that requests too fast, answering every page with a redirect to banned.php.
    override fun OkHttpClient.Builder.configureClient() = rateLimit(1, 1.seconds) { it.host == baseUrl.toHttpUrl().host }
        .addInterceptor { chain ->
            val response = chain.proceed(chain.request())
            if (response.request.url.host != baseUrl.toHttpUrl().host) return@addInterceptor response

            val start = response.peekBody(PAGE_PEEK).string()
            val error = when {
                "/pages/banned.php" in start -> "DoramasPrincess bloqueó temporalmente tu IP. Espera un rato antes de reintentar."
                // The user passes the check in the app's WebView, which shares its cookies with the client
                "<title>One moment, please" in start -> "Abre la fuente en WebView para pasar la verificación del sitio y vuelve a intentarlo"
                else -> return@addInterceptor response
            }
            response.close()
            throw IOException(error)
        }

    // ============================== Listings ==============================

    override suspend fun getPopularAnime(page: Int): AnimesPage = getListing("discovery", page)

    override suspend fun getLatestUpdates(page: Int): AnimesPage = getListing("series", page)

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        val url = query.toHttpUrlOrNull()
        if (url != null) return getAnimeByUrl(url)

        if (query.isNotBlank()) {
            val searchUrl = baseUrl.toHttpUrl().newBuilder()
                .addPathSegment("search")
                .addPathSegment(query.replace(UNSAFE_QUERY_CHARS, " ").trim())
                .build()
            return AnimesPage(client.get(searchUrl).useAsJsoup().toAnimeList(), false)
        }

        val search = filters.ifEmpty { getFilterList() }
        return getListing(DoramasPrincessFilters.section(search), page)
    }

    private suspend fun getListing(section: String, page: Int): AnimesPage {
        // Same urls as the site's page links
        val url = if (page == 1) "$baseUrl/$section" else "$baseUrl/$section?filter=null&page=$page"
        val document = client.get(url).useAsJsoup()
        return AnimesPage(document.toAnimeList(), document.hasPageLink(page + 1))
    }

    private suspend fun getAnimeByUrl(url: HttpUrl): AnimesPage {
        val (type, slug) = url.pathSegments.takeIf { url.host == baseUrl.toHttpUrl().host && it.size >= 2 && it[0] in TITLE_TYPES }
            ?: throw Exception("Enlace no soportado")
        val path = "/$type/${slug.replace(EPISODE_SLUG_SUFFIX, "")}"
        val anime = fetchDetails(path).apply {
            this.url = path
            initialized = true
        }
        return AnimesPage(listOf(anime), false)
    }

    override fun getFilterList() = DoramasPrincessFilters.filterList()

    override fun homeSections() = DoramasPrincessFilters.homeSections()

    // ========================= Details & Episodes =========================

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ) = SAnimeUpdate(
        anime = if (fetchDetails) fetchDetails(anime.url) else anime,
        episodes = if (fetchEpisodes) fetchEpisodes(anime.url) else episodes,
    )

    private suspend fun fetchDetails(path: String): SAnime = client.get(baseUrl + path).useAsJsoup().toAnimeDetails()

    private suspend fun fetchEpisodes(path: String): List<SEpisode> {
        if (path.startsWith("/movie/")) {
            return listOf(
                SEpisode.create().apply {
                    url = path
                    name = "Película"
                    episode_number = 1F
                },
            )
        }
        return client.get(baseUrl + path, CacheControl.FORCE_NETWORK).useAsJsoup().toEpisodeList()
    }

    // ============================ Video Links =============================

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val pageUrl = baseUrl + episode.url
        return client.get(pageUrl, CacheControl.FORCE_NETWORK).useAsJsoup().toHosters(pageUrl)
    }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> = withContext(Dispatchers.IO) {
        val embedUrl = fetchEmbedUrl(hoster) ?: return@withContext emptyList()
        videoResolver.videosFrom(embedUrl, hoster.hosterName.substringBefore(" "))
    }

    private suspend fun fetchEmbedUrl(hoster: Hoster): String? {
        val ajaxHeaders = headers.newBuilder()
            .set("Referer", hoster.hosterUrl)
            .set("X-Requested-With", "XMLHttpRequest")
            .build()
        val body = FormBody.Builder().add("id", hoster.internalData).build()
        return client.post("$baseUrl/ajax/embed", ajaxHeaders, body).useAsJsoup()
            .selectFirst("iframe[src]")
            ?.absUrl("src")
            ?.ifEmpty { null }
    }

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val lang = preferences.getString(PREF_LANGUAGE_KEY, PREF_LANGUAGE_DEFAULT)!!
        return sortedByDescending { it.hosterName.startsWith(lang) }
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        return sortedWith(
            compareByDescending<Video> { it.videoTitle.contains(quality) }
                .thenByDescending { QUALITY_REGEX.find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
        )
    }

    // ============================ Preferences =============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        screen.addListPreference(
            key = PREF_LANGUAGE_KEY,
            title = "Idioma preferido",
            entries = LANGUAGE_LIST,
            entryValues = LANGUAGE_LIST,
            default = PREF_LANGUAGE_DEFAULT,
            summary = "%s",
        )
        screen.addListPreference(
            key = PREF_QUALITY_KEY,
            title = "Calidad preferida",
            entries = QUALITY_LIST,
            entryValues = QUALITY_LIST,
            default = PREF_QUALITY_DEFAULT,
            summary = "%s",
        )
    }

    companion object {
        private const val PAGE_PEEK = 2048L
        private val TITLE_TYPES = setOf("serie", "movie")

        // The site's firewall bans the IP when a url looks like an SQL injection
        private val UNSAFE_QUERY_CHARS = Regex("""[^\p{L}\p{N}]+""")

        private val EPISODE_SLUG_SUFFIX = Regex("""-\d+-season-\d+-episode$""")
        private val QUALITY_REGEX = Regex("""(\d+)p""")

        private const val PREF_LANGUAGE_KEY = "preferred_language"
        private const val PREF_LANGUAGE_DEFAULT = LANG_SUB
        private val LANGUAGE_LIST = listOf(LANG_SUB, LANG_LATINO, LANG_SPANISH)

        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = listOf("1080", "720", "480", "360")
    }
}
