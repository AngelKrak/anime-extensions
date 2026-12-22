package eu.kanade.tachiyomi.animeextension.es.pandrama

import androidx.preference.PreferenceScreen
import aniyomi.lib.filemoonextractor.FilemoonExtractor
import aniyomi.lib.luluextractor.LuluExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import aniyomi.lib.vidaraextractor.VidaraExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
import aniyomi.lib.vidmolyextractor.VidMolyExtractor
import aniyomi.lib.vimeosextractor.VimeosExtractor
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
import keiyoushi.network.post
import keiyoushi.source.AniSource
import keiyoushi.source.model.SAnimeUpdate
import keiyoushi.utils.addListPreference
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parseAs
import keiyoushi.utils.useAsJsoup
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

@Source
abstract class Pandrama :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    override val streamInterceptors = listOf(VimeosExtractor.VimeosStream)

    private val preferences by getPreferencesLazy()

    private val site get() = PandramaSite.selected(baseUrl)

    // ============================== Catalog ===============================

    override suspend fun getPopularAnime(page: Int): AnimesPage = catalog(site, site.popularUrl(page))

    override suspend fun getLatestUpdates(page: Int): AnimesPage = catalog(site, site.latestUrl(page))

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage = catalog(site, site.searchUrl(page, query, filters))

    override fun getFilterList(): AnimeFilterList = site.filters

    private suspend fun catalog(site: PandramaSite, url: String) = site.parseCatalog(client.get(url).useAsJsoup())

    // ============================== Details ===============================

    override fun getAnimeUrl(anime: SAnime): String = (PandramaSite.owning(anime.url) ?: site).url + anime.url

    override fun getEpisodeUrl(episode: SEpisode): String = (PandramaSite.owning(episode.url) ?: site).url + episode.url

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        val animeSite = PandramaSite.owning(anime.url) ?: site
        val document = client.get(getAnimeUrl(anime)).useAsJsoup()
        return SAnimeUpdate(
            anime = if (fetchDetails) animeSite.parseDetails(document).apply { url = anime.url } else anime,
            episodes = if (fetchEpisodes) animeSite.parseEpisodes(document, anime.url) else episodes,
        )
    }

    // =============================== Videos ===============================

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val episodeSite = PandramaSite.owning(episode.url) ?: site
        return episodeSite.parseHosters(client.get(getEpisodeUrl(episode)).useAsJsoup())
    }

    private val filemoonExtractor by lazy { FilemoonExtractor(client) }
    private val luluExtractor by lazy { LuluExtractor(client, headers) }
    private val okruExtractor by lazy { OkruExtractor(client) }
    private val universalExtractor by lazy { UniversalExtractor(client) }
    private val vidaraExtractor by lazy { VidaraExtractor(client, headers) }
    private val vidHideExtractor by lazy { VidHideExtractor(client, headers) }
    private val vidMolyExtractor by lazy { VidMolyExtractor(client, headers) }
    private val vimeosExtractor by lazy { VimeosExtractor(client, headers) }
    private val vkExtractor by lazy { VkExtractor(client, headers) }
    private val voeExtractor by lazy { VoeExtractor(client, headers) }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> {
        val hosterUrl = hoster.hosterUrl.toHttpUrl()
        val embedUrl = if (hosterUrl.encodedPath == PandramaEu.PLAYER_PATH) requestEmbed(hosterUrl) else hosterUrl
        val url = embedUrl.toString()
        val language = hoster.hosterName.substringBefore(' ')
        val prefix = "$language "
        return when (Server.from(embedUrl.host)) {
            Server.VK -> vkExtractor.videosFromUrl(url, "${prefix}Vk:")
            Server.OKRU -> okruExtractor.videosFromUrl(url, language)
            Server.BYSE -> filemoonExtractor.videosFromUrl(url, "${prefix}Byse:", headers)
            Server.VIDHIDE -> vidHideExtractor.videosFromUrl(url) { "${prefix}VidHide:$it" }
            Server.VIDARA -> vidaraExtractor.videosFromUrl(url) { "${prefix}Vidara:$it" }
            Server.VIDMOLY -> vidMolyExtractor.videosFromUrl(url, language)
            Server.VIMEOS -> vimeosExtractor.videosFromUrl(url, referer = "${PandramaAt.url}/", prefix = "${prefix}Vimeos")
            Server.VOE -> voeExtractor.videosFromUrl(url, language)
            Server.LULU -> luluExtractor.videosFromUrl(url, prefix)
            Server.PANDRAMA -> {
                val playlistUrl = embedUrl.queryParameter("source") ?: return emptyList()
                listOf(Video(videoUrl = playlistUrl, videoTitle = "${prefix}Pandrama", headers = headers))
            }
            null -> universalExtractor.videosFromUrl(url, headers, prefix = prefix)
        }
    }

    private suspend fun requestEmbed(playerUrl: HttpUrl): HttpUrl {
        val form = FormBody.Builder().apply {
            playerUrl.queryParameterNames.forEach { add(it, playerUrl.queryParameter(it).orEmpty()) }
        }.build()
        val endpoint = playerUrl.newBuilder().query(null).build()
        return client.post(endpoint, headers, form).parseAs<PlayerDto>().embedUrl.toHttpUrl()
    }

    @Serializable
    private class PlayerDto(@SerialName("embed_url") val embedUrl: String)

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val language = preferences.getString(PREF_LANGUAGE_KEY, PREF_LANGUAGE_DEFAULT)!!
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedWith(
            compareByDescending<Hoster> { it.hosterName.startsWith(language) }
                .thenByDescending { it.hosterName.endsWith(server, ignoreCase = true) },
        )
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        return sortedWith(
            compareByDescending<Video> { it.videoTitle.contains(quality) }
                .thenByDescending { QUALITY_REGEX.find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
        )
    }

    // ============================== Settings ==============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        screen.addListPreference(
            key = PREF_LANGUAGE_KEY,
            default = PREF_LANGUAGE_DEFAULT,
            title = "Idioma preferido",
            summary = "%s",
            entries = listOf("Subtitulado", "Latino", "Castellano"),
            entryValues = listOf("SUB", "LAT", "CAST"),
        )
        screen.addListPreference(
            key = PREF_SERVER_KEY,
            default = PREF_SERVER_DEFAULT,
            title = "Servidor preferido",
            summary = "%s",
            entries = Server.entries.map { it.label },
            entryValues = Server.entries.map { it.label },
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

    companion object {
        private const val PREF_LANGUAGE_KEY = "preferred_language"
        private const val PREF_LANGUAGE_DEFAULT = "SUB"
        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "Vk"
        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITIES = listOf("1080", "720", "480", "360")
        private val QUALITY_REGEX = Regex("""(\d+)p""")
    }
}
