package eu.kanade.tachiyomi.animeextension.es.hentaila

import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.burstcloudextractor.BurstCloudExtractor
import aniyomi.lib.mediafireextractor.MediaFireExtractor
import aniyomi.lib.megaextractor.MegaExtractor
import aniyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import aniyomi.lib.sendvidextractor.SendvidExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
import aniyomi.lib.voeextractor.VoeExtractor
import aniyomi.lib.youruploadextractor.YourUploadExtractor
import eu.kanade.tachiyomi.animeextension.es.hentaila.extractors.FireLoadExtractor
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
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
import keiyoushi.utils.parseAs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response

@Source
abstract class Hentaila :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val preferences by getPreferencesLazy {
        val server = getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)

        if (server !in SERVER_LIST) {
            edit().also { editor ->
                editor.putString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)
            }.apply()
        }
    }

    companion object {
        private const val CDN_BASE_URL = "https://cdn.hentaila.com"
        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private const val PREF_SERVER_KEY = "preferred_server"
        private val SERVER_LIST = arrayOf(
            "VidHide",
            "YourUpload",
            "Mp4Upload",
            "Voe",
            "StreamWish",
            "Arc",
            "BurstCloud",
            "Sendvid",
            "MediaFire",
            "Mega",
            "FireLoad",
            "VIP",
        )
        private val PREF_SERVER_DEFAULT = SERVER_LIST.first()

        private val PLAYABLE_SERVERS = setOf(
            "vip",
            "streamwish",
            "mp4upload",
            "voe",
            "arc",
            "yupi",
            "yourupload",
            "burst",
            "sendvid",
            "mediafire",
            "mega",
            "fireload",
            "vidhide",
        )
    }

    override suspend fun getPopularAnime(page: Int): AnimesPage = client.newCall(popularRequest(page)).awaitSuccess().use(::popularParse)

    private fun popularRequest(page: Int) = GET(
        "$baseUrl/catalogo/__data.json?order=popular&page=$page",
        headers,
    )

    private fun popularParse(response: Response) = getAnimes(response)

    override suspend fun getLatestUpdates(page: Int): AnimesPage = client.newCall(latestRequest(page)).awaitSuccess().use(::latestParse)

    private fun latestRequest(page: Int) = GET(
        "$baseUrl/catalogo/__data.json?order=latest_released&page=$page",
        headers,
    )

    private fun latestParse(response: Response) = getAnimes(response)

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage = client.newCall(searchRequest(page, query, filters)).awaitSuccess().use(::searchParse)

    private fun searchRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val urlBuilder = "$baseUrl/catalogo/__data.json".toHttpUrl().newBuilder()
        urlBuilder.addQueryParameter("page", page.toString())

        if (query.isNotEmpty()) {
            urlBuilder.addQueryParameter("search", query)
        } else {
            val filterList = if (filters.isEmpty()) getFilterList() else filters

            filterList.forEach { filter ->
                when (filter) {
                    is GenreFilter -> urlBuilder.addQueryParameter("genre", filter.toUriPart())

                    is OrderFilter -> urlBuilder.addQueryParameter("filter", filter.toUriPart())

                    is StatusOngoingFilter -> if (filter.state) {
                        urlBuilder.addQueryParameter("status", "emision")
                    }

                    is StatusCompletedFilter -> if (filter.state) {
                        urlBuilder.addQueryParameter("status", "finalizado")
                    }

                    is UncensoredFilter -> if (filter.state) {
                        urlBuilder.addQueryParameter("uncensored", "")
                    }

                    else -> {}
                }
            }
        }
        return GET(urlBuilder.build().toString(), headers)
    }

    private fun searchParse(response: Response) = getAnimes(response)

    private fun getAnimes(response: Response): AnimesPage {
        val document = response.parseAs<HentailaJsonDto>()

        for (doc in document.nodes) {
            if (doc?.uses?.searchParams != null) {
                val data = doc.data ?: continue
                val result = data.getOrNull(0)?.jsonObject ?: continue

                val resultsCode = result["results"]?.jsonPrimitive?.intOrNull ?: continue
                val animeIdJson = data.getOrNull(resultsCode)?.jsonArray ?: continue
                val animeIds = animeIdJson.map { it.jsonPrimitive.int }

                val paginationCode = result["pagination"]?.jsonPrimitive?.intOrNull ?: -1
                val pagination = data.getOrNull(paginationCode)?.jsonObject

                val currentPageCode = pagination?.get("currentPage")?.jsonPrimitive?.intOrNull ?: -1
                val currentPage = data.getOrNull(currentPageCode)?.jsonPrimitive?.intOrNull ?: -1

                val totalPageCode = pagination?.get("totalPages")?.jsonPrimitive?.intOrNull ?: -1
                val totalPage = data.getOrNull(totalPageCode)?.jsonPrimitive?.intOrNull ?: -1

                val animes = animeIds.mapNotNull { id ->
                    val currentAnimeDetails = data.getOrNull(id)?.jsonObject ?: return@mapNotNull null
                    val animeId = data.getString(currentAnimeDetails, "id")
                    val animeTitle = data.getString(currentAnimeDetails, "title") ?: return@mapNotNull null
                    val animeSynopsis = data.getString(currentAnimeDetails, "synopsis")
                    val animeSlug = data.getString(currentAnimeDetails, "slug") ?: return@mapNotNull null

                    SAnime.create().apply {
                        title = animeTitle
                        url = "/media/$animeSlug"
                        description = animeSynopsis
                        animeId?.let {
                            thumbnail_url = "$CDN_BASE_URL/covers/$it.jpg"
                        }
                        update_strategy = AnimeUpdateStrategy.ONLY_FETCH_ONCE
                    }
                }

                val hasNextPage = currentPage < totalPage
                return AnimesPage(animes, hasNextPage)
            }
        }
        return AnimesPage(emptyList(), false)
    }

    private fun detailsParse(response: Response): SAnime {
        val document = response.asJsoup()
        val statusData = document.select("div.flex.flex-wrap.items-center.text-sm span")

        val currentStatus = if (statusData.any { it.text() == "En emisión" }) {
            SAnime.ONGOING
        } else {
            SAnime.COMPLETED
        }

        return SAnime.create().apply {
            thumbnail_url = document.selectFirst("img.object-cover.w-full.aspect-poster")?.attr("src")
            title = document.selectFirst(".grid.items-start h1.text-lead")?.text()!!
            description = document.select(".entry.text-lead.text-sm p").text()
            genre = document.select(".flex-wrap.items-center .btn.btn-xs.rounded-full:not(.sm\\:w-auto)")
                .joinToString { it.text() }
            status = currentStatus
        }
    }

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        var updatedAnime = anime
        var updatedEpisodes = episodes
        if (fetchDetails) {
            updatedAnime = client.newCall(detailsRequest(anime)).awaitSuccess().use(::detailsParse).apply { url = anime.url }
        }
        if (fetchEpisodes) {
            updatedEpisodes = client.newCall(episodesRequest(anime)).awaitSuccess().use(::episodesParse)
        }
        return SAnimeUpdate(updatedAnime, updatedEpisodes)
    }

    private fun detailsRequest(anime: SAnime) = GET(baseUrl + anime.url, headers)

    private fun episodesRequest(anime: SAnime) = GET(baseUrl + anime.url, headers)

    private fun episodesParse(response: Response): List<SEpisode> {
        val episodes = mutableListOf<SEpisode>()
        val animeId = Regex("""media/([^/?#]+)""")
            .find(response.request.url.toString())?.groupValues?.get(1)?.lowercase() ?: ""
        val jsoup = response.asJsoup()

        jsoup.select("article.group\\/item").forEach {
            val epNum = it.select("div.bg-line.text-subs span").text()
            val episode = SEpisode.create().apply {
                episode_number = epNum.toFloatOrNull() ?: return@forEach
                name = "Episodio $epNum"
                url = "/media/$animeId/$epNum"
            }
            episodes.add(episode)
        }
        return episodes.reversed()
    }

    private fun JsonArray.getString(obj: JsonObject, key: String): String? {
        val code = obj[key]?.jsonPrimitive?.intOrNull ?: return null
        return this.getOrNull(code)?.jsonPrimitive?.content
    }

    /*--------------------------------Video extractors------------------------------------*/
    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val mp4uploadExtractor by lazy { Mp4uploadExtractor(client) }
    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val yourUploadExtractor by lazy { YourUploadExtractor(client) }
    private val burstCloudExtractor by lazy { BurstCloudExtractor(client) }
    private val sendvidExtractor by lazy { SendvidExtractor(client, headers) }
    private val mediaFireExtractor by lazy { MediaFireExtractor(client, headers) }
    private val fireLoadExtractor by lazy { FireLoadExtractor(client) }
    private val vidhideExtractor by lazy { VidHideExtractor(client, headers) }
    private val megaExtractor by lazy { MegaExtractor(client, headers) }

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val document = client.newCall(videoRequest(episode)).awaitSuccess().parseAs<HentailaJsonDto>()
        val servers = document.nodes.flatMap { node ->
            val data = node?.takeIf { it.uses?.params?.firstOrNull() == "number" }?.data ?: return@flatMap emptyList()
            val groups = data.firstOrNull()?.jsonObject ?: return@flatMap emptyList()
            // MediaFire is only listed as a download
            data.subServers(groups["embeds"]) + data.subServers(groups["downloads"]).filter { it.name.equals("MediaFire", ignoreCase = true) }
        }
        return servers.filter { it.name.lowercase() in PLAYABLE_SERVERS }
            .map { Hoster(hosterUrl = it.url, hosterName = it.name, internalData = it.name.lowercase()) }
    }

    private fun videoRequest(episode: SEpisode): Request {
        val url = "$baseUrl${episode.url}/__data.json"
        return GET(url, headers)
    }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> {
        val url = hoster.hosterUrl
        return when (hoster.internalData) {
            "vip" -> listOf(Video(videoUrl = url.replace("/play/", "/m3u8/"), videoTitle = "VIP", headers = headers))
            "streamwish" -> streamWishExtractor.videosFromUrl(url, videoNameGen = { "StreamWish:$it" })
            "mp4upload" -> mp4uploadExtractor.videosFromUrl(url, headers = headers)
            "voe" -> voeExtractor.videosFromUrl(url)
            "arc" -> listOf(Video(videoUrl = url.substringAfter("#"), videoTitle = "Arc"))
            "yupi", "yourupload" -> yourUploadExtractor.videoFromUrl(url, headers = headers)
            "burst" -> burstCloudExtractor.videoFromUrl(url, headers = headers)
            "sendvid" -> sendvidExtractor.videosFromUrl(url)
            "mediafire" -> mediaFireExtractor.videosFromUrl(url)
            "mega" -> megaExtractor.videosFromUrl(url)
            "fireload" -> fireLoadExtractor.getVideoFromUrl(url)
            "vidhide" -> vidhideExtractor.videosFromUrl(url)
            else -> emptyList()
        }
    }

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT).orEmpty()
        return sortedByDescending { it.hosterName.equals(server, ignoreCase = true) }
    }

    /** Reads the subtitled servers of a link group; the page data stores every value as an index into this list. */
    private fun List<JsonElement>.subServers(groupIndex: JsonElement?): List<VideoData> {
        fun resolve(index: JsonElement?) = index?.jsonPrimitive?.intOrNull?.let(::getOrNull)

        val servers = resolve(resolve(groupIndex)?.jsonObject?.get("SUB"))?.jsonArray.orEmpty()
        return servers.mapNotNull { index ->
            val server = resolve(index)?.jsonObject ?: return@mapNotNull null
            val name = resolve(server["server"])?.jsonPrimitive?.content ?: return@mapNotNull null
            val url = resolve(server["url"])?.jsonPrimitive?.content ?: return@mapNotNull null
            VideoData(name, url)
        }
    }

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT).orEmpty()
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT).orEmpty()

        return sortedWith(
            compareBy<Video> { it.videoTitle.contains(server, ignoreCase = true) }
                .thenBy { it.videoTitle.contains(quality) }
                .thenBy { Regex("""(\d+)p""").find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
        ).reversed()
    }

    override fun getFilterList(): AnimeFilterList = AnimeFilterList(
        AnimeFilter.Header("La búsqueda por texto ignora el filtro"),
        GenreFilter(),
        AnimeFilter.Separator(),
        OrderFilter(),
        AnimeFilter.Separator(),
        StatusOngoingFilter(),
        StatusCompletedFilter(),
        AnimeFilter.Separator(),
        UncensoredFilter(),
    )

    private class StatusOngoingFilter : AnimeFilter.CheckBox("En Emisión")
    private class StatusCompletedFilter : AnimeFilter.CheckBox("Finalizado")
    private class UncensoredFilter : AnimeFilter.CheckBox("Sin Censura")

    private class OrderFilter :
        UriPartFilter(
            "Ordenar por",
            arrayOf(
                "<Seleccionar>" to "",
                "Populares" to "popular",
                "Recientes" to "recent",
            ),
        )

    private class GenreFilter :
        UriPartFilter(
            "Géneros",
            arrayOf(
                "<Seleccionar>" to "",
                "3D" to "3d",
                "Ahegao" to "ahegao",
                "Anal" to "anal",
                "Casadas" to "casadas",
                "Chikan" to "chikan",
                "Ecchi" to "ecchi",
                "Enfermeras" to "enfermeras",
                "Futanari" to "futanari",
                "Escolares" to "escolares",
                "Gore" to "gore",
                "Hardcore" to "hardcore",
                "Harem" to "harem",
                "Incesto" to "incesto",
                "Juegos Sexuales" to "juegos-sexuales",
                "Milfs" to "milfs",
                "Maids" to "maids",
                "Netorare" to "netorare",
                "Ninfomanía" to "ninfomania",
                "Ninjas" to "ninjas",
                "Orgías" to "orgias",
                "Romance" to "romance",
                "Shota" to "shota",
                "Softcore" to "softcore",
                "Succubus" to "succubus",
                "Teacher" to "teacher",
                "Tentáculos" to "tentaculos",
                "Tetonas" to "tetonas",
                "Vanilla" to "vanilla",
                "Violación" to "violacion",
                "Vírgenes" to "virgenes",
                "Yaoi" to "yaoi",
                "Yuri" to "yuri",
                "Bondage" to "bondage",
                "Elfas" to "elfas",
                "Petit" to "petit",
                "Threesome" to "threesome",
                "Paizuri" to "paizuri",
                "Gal" to "gal",
                "Oyakodon" to "oyakodon",
            ),
        )

    private open class UriPartFilter(
        displayName: String,
        private val vals: Array<Pair<String, String>>,
    ) : AnimeFilter.Select<String>(displayName, vals.map { it.first }.toTypedArray()) {
        fun toUriPart() = vals[state].second
    }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        ListPreference(screen.context).apply {
            key = PREF_SERVER_KEY
            title = "Preferred server"
            entries = SERVER_LIST
            entryValues = SERVER_LIST
            setDefaultValue(PREF_SERVER_DEFAULT)
            summary = "%s"
        }.also(screen::addPreference)

        ListPreference(screen.context).apply {
            key = PREF_QUALITY_KEY
            title = "Preferred quality"
            entries = QUALITY_LIST
            entryValues = QUALITY_LIST
            setDefaultValue(PREF_QUALITY_DEFAULT)
            summary = "%s"
        }.also(screen::addPreference)
    }
}
