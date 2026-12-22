package eu.kanade.tachiyomi.animeextension.es.legionanime

import androidx.preference.PreferenceScreen
import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.filemoonextractor.FilemoonExtractor
import aniyomi.lib.googledriveextractor.GoogleDriveExtractor
import aniyomi.lib.mediafireextractor.MediaFireExtractor
import aniyomi.lib.megaextractor.MegaExtractor
import aniyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import aniyomi.lib.okruextractor.OkruExtractor
import aniyomi.lib.streamtapeextractor.StreamTapeExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.uqloadextractor.UqloadExtractor
import aniyomi.lib.youruploadextractor.YourUploadExtractor
import eu.kanade.tachiyomi.animeextension.es.legionanime.extractors.JkanimeExtractor
import eu.kanade.tachiyomi.animeextension.es.legionanime.extractors.MailRuExtractor
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.asJsoup
import keiyoushi.annotation.Source
import keiyoushi.source.AniSource
import keiyoushi.source.model.HomeSection
import keiyoushi.source.model.SAnimeUpdate
import keiyoushi.utils.addListPreference
import keiyoushi.utils.addSwitchPreference
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parseAs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.Request
import okhttp3.Response
import uy.kohesive.injekt.injectLazy
import java.text.SimpleDateFormat
import java.util.Locale

@Source
abstract class LegionAnime :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val json: Json by injectLazy()

    private val preferences by getPreferencesLazy()

    private val headers1 = headersBuilder().add("json", JSON_STRING).add("User-Agent", "android l3gi0n4N1mE %E6%9C%AC%E7%89%A9").build()

    private fun detailsParse(animeResponse: JsonObject): SAnime {
        val anime = animeResponse["anime"]!!.jsonObject
        val studioIds = anime["studios"]!!.jsonPrimitive.content.split(",")
        val studio = studioIds.mapNotNull { it.toIntOrNull() }
            .mapNotNull { id -> STUDIOS_MAP.filter { it.value == id }.keys.firstOrNull() }
        val coverPath = anime["img_extra"]?.jsonPrimitive?.contentOrNull

        return SAnime.create().apply {
            title = anime["name"]!!.jsonPrimitive.content
            if (!coverPath.isNullOrEmpty()) {
                thumbnail_url = "https://cdn.myanimelist.net/images/anime/$coverPath"
            }
            description = anime["synopsis"]!!.jsonPrimitive.content
            genre = anime["genres"]!!.jsonPrimitive.content
            author = studio.joinToString { it }
            status = when (anime["status"]!!.jsonPrimitive.content) {
                "En emisión" -> SAnime.ONGOING
                "Finalizado" -> SAnime.COMPLETED
                else -> SAnime.UNKNOWN
            }
        }
    }

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        if (!fetchDetails && !fetchEpisodes) return SAnimeUpdate(anime, episodes)

        // Details and episodes come in the same response
        val animeResponse = client.newCall(GET(anime.url, headers1)).awaitSuccess().parseAs<JsonObject>()["response"]!!.jsonObject
        return SAnimeUpdate(
            anime = if (fetchDetails) detailsParse(animeResponse).apply { url = anime.url } else anime,
            episodes = if (fetchEpisodes) episodesParse(animeResponse) else episodes,
        )
    }

    private fun episodesParse(animeResponse: JsonObject): List<SEpisode> {
        val episodes = animeResponse["episodes"]!!.jsonArray

        return episodes.map {
            SEpisode.create().apply {
                name = "Episodio " + it.jsonObject["name"]!!.jsonPrimitive.content
                url = "$baseUrl/v2/episode_links/${it.jsonObject["id"]!!.jsonPrimitive.content}"
                date_upload = parseDate(it.jsonObject["release_date"]!!.jsonPrimitive.content)
            }
        }
    }

    override suspend fun getLatestUpdates(page: Int): AnimesPage = client.newCall(latestRequest(page)).awaitSuccess().use(::latestParse)

    // Sorted by date, the full list opens with dozens of unreleased anime without episodes.
    private fun latestRequest(page: Int): Request {
        val status = if (preferences.getBoolean(PREF_LATEST_AIRING_KEY, PREF_LATEST_AIRING_DEFAULT)) STATUS_AIRING else ""
        val body = FormBody.Builder().add("apyki", API_KEY).build()
        return POST(
            "$baseUrl/v2/directories?studio=0&not_genre=&year=&orderBy=2&language=&type=&duration=&search=&letter=0&limit=24&genre=&season=&page=${(page - 1) * 24}&status=$status",
            headers = headers1,
            body = body,
        )
    }

    private fun latestParse(response: Response): AnimesPage = popularParse(response)

    override suspend fun getPopularAnime(page: Int): AnimesPage = client.newCall(popularRequest(page)).awaitSuccess().use(::popularParse)

    private fun popularRequest(page: Int): Request {
        val body = FormBody.Builder().add("apyki", API_KEY).build()
        return POST(
            "$baseUrl/v2/directories?studio=0&not_genre=&year=&orderBy=4&language=&type=&duration=&search=&letter=0&limit=24&genre=&season=&page=${(page - 1) * 24}&status=",
            headers = headers1,
            body = body,
        )
    }

    private fun popularParse(response: Response): AnimesPage {
        val responseJson = json.decodeFromString<JsonObject>(response.asJsoup().body().text())
        try {
            val animeArray = responseJson["response"]!!.jsonArray
            return AnimesPage(
                animeArray.map {
                    val animeDetail = it.jsonObject
                    val animeId = animeDetail["id"]!!.jsonPrimitive.content
                    SAnime.create().apply {
                        title = animeDetail["nombre"]!!.jsonPrimitive.content
                        url = "$baseUrl/v1/episodes/$animeId"
                        thumbnail_url = AIP.random() + animeDetail["img_url"]!!.jsonPrimitive.content
                    }
                },
                true,
            )
        } catch (_: Exception) {
            return AnimesPage(emptyList(), false)
        }
    }

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage = client.newCall(searchRequest(page, query, filters)).awaitSuccess().use(::popularParse)

    private fun searchRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val requestBody = FormBody.Builder().add("apyki", API_KEY).build()

        val genreFilter = filters.getTagFilter()?.state ?: emptyList()
        val excludeGenreFilter = filters.getExcludeTagFilter()?.state ?: emptyList()
        val studioFilter = filters.getStudioFilter()?.state ?: emptyList()
        val stateFilter = filters.getStateFilter() ?: StateFilter()
        val orderByFilter = filters.getOrderByFilter() ?: OrderByFilter()

        val genre = genreFilter.filter { it.state }
            .map { GENRES[it.name] }
            .joinToString("%2C") { it.toString() }
            .takeIf { it.isNotEmpty() } ?: ""

        val excludeGenre = excludeGenreFilter.filter { it.state }
            .map { GENRES[it.name] }
            .joinToString("%2C") { it.toString() }
            .takeIf { it.isNotEmpty() } ?: ""

        val studio = studioFilter.filter { it.state }
            .map { STUDIOS_MAP[it.name] }
            .joinToString("%2C") { it.toString() }
            .takeIf { it.isNotEmpty() } ?: "0"

        val status = stateFilter.toUriPart()
        val orderBy = orderByFilter.toUriPart()

        val url = buildAnimeSearchUrl(query, page, genre, orderBy, excludeGenre, studio, status)

        return POST(
            url,
            headers = headers1,
            body = requestBody,
        )
    }

    private fun AnimeFilterList.getTagFilter() = find { it is TagFilter } as? TagFilter
    private fun AnimeFilterList.getExcludeTagFilter() = find { it is ExcludeTagFilter } as? ExcludeTagFilter
    private fun AnimeFilterList.getStudioFilter() = find { it is StudioFilter } as? StudioFilter
    private fun AnimeFilterList.getStateFilter() = find { it is StateFilter } as? StateFilter
    private fun AnimeFilterList.getOrderByFilter() = find { it is OrderByFilter } as? OrderByFilter

    private fun buildAnimeSearchUrl(
        query: String,
        page: Int,
        genre: String?,
        orderBy: String?,
        excludeGenre: String?,
        studio: String,
        status: String?,
    ): String {
        val itemsPerPage = 24
        return "$baseUrl/v2/directories?" +
            "studio=$studio&" +
            "not_genre=$excludeGenre&" +
            "year=&" +
            "orderBy=$orderBy&" +
            "language=&" +
            "type=&" +
            "duration=&" +
            "search=$query&" +
            "letter=0&" +
            "limit=$itemsPerPage&" +
            "genre=$genre&" +
            "season=&" +
            "page=${(page - 1) * itemsPerPage}&" +
            "status=$status"
    }

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val players = client.newCall(videoRequest(episode)).awaitSuccess().parseAs<EpisodeLinksDto>().response.players
        val linksByServer = players.map { it.url }.distinct().groupBy(Server::from)
        return linksByServer.flatMap { (server, links) ->
            if (server == null) return@flatMap emptyList()
            links.mapIndexed { index, link ->
                Hoster(
                    hosterUrl = link,
                    hosterName = if (index == 0) server.label else "${server.label} ${index + 1}",
                    internalData = server.name,
                )
            }
        }
    }

    private fun videoRequest(episode: SEpisode): Request {
        val body = FormBody.Builder().add("apyki", API_KEY).build()
        return POST(
            episode.url,
            headers1,
            body,
        )
    }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> {
        val url = hoster.hosterUrl
        val server = Server.valueOf(hoster.internalData)
        return when (server) {
            Server.STREAMWISH -> StreamWishExtractor(client, headers).videosFromUrl(url, prefix = server.label)
            Server.BYSE -> FilemoonExtractor(client).videosFromUrl(url, "${server.label}:", headers)
            Server.MEGA -> MegaExtractor(client, headers).videosFromUrl(url)
            Server.MP4UPLOAD -> Mp4uploadExtractor(client).videosFromUrl(url, headers)
            Server.YOURUPLOAD -> YourUploadExtractor(client).videoFromUrl(url, headers)
            Server.OKRU -> OkruExtractor(client).videosFromUrl(url)
            Server.UQLOAD -> UqloadExtractor(client).videosFromUrl(url)
            Server.STREAMTAPE -> StreamTapeExtractor(client).videosFromUrl(url, server.label)
            Server.MEDIAFIRE -> MediaFireExtractor(client, headers).videosFromUrl(url)
            Server.MAILRU -> MailRuExtractor(client, headers).videosFromUrl(url)
            Server.GOOGLE_DRIVE -> googleDriveVideos(url, server.label)
            Server.DOOD -> listOfNotNull(DoodExtractor(client).videoFromUrl(url))
            Server.DESU -> listOfNotNull(JkanimeExtractor(client).getDesuFromUrl(url))
            Server.AMAZON -> amazonVideos(url, server.label)
            Server.TIOANIME, Server.VIDEOFLV, Server.ANIMECEN -> listOf(Video(videoUrl = url, videoTitle = server.label))
        }
    }

    private fun googleDriveVideos(url: String, title: String): List<Video> {
        val fileId = url.substringAfter("/d/", "").substringBefore("/")
        return if (fileId.isEmpty()) emptyList() else GoogleDriveExtractor(client, headers).videosFromUrl(fileId, title)
    }

    private suspend fun amazonVideos(url: String, title: String): List<Video> {
        val videoUrl = JkanimeExtractor(client).amazonExtractor(url)
        return if (videoUrl.isBlank()) emptyList() else listOf(Video(videoUrl = videoUrl, videoTitle = title))
    }

    /* --FilterStuff-- */

    override fun getFilterList(): AnimeFilterList = AnimeFilterList(
        TagFilter("Generos", checkboxesFrom(GENRES)),
        OrderByFilter(),
        StateFilter(),
        StudioFilter("Estudio", checkboxesFrom(STUDIOS_MAP)),
        ExcludeTagFilter("Excluir Genero", checkboxesFrom(GENRES)),
    )

    override fun homeSections() = listOf(
        HomeSection("Próximos estrenos", filtersWith(ORDER_NEWEST, STATUS_UPCOMING)),
        HomeSection("Mejor calificados", filtersWith(ORDER_TOP_RATED)),
    )

    private fun filtersWith(order: String, status: String = "") = getFilterList().apply {
        getOrderByFilter()?.select(order)
        getStateFilter()?.select(status)
    }

    private class StateFilter :
        UriPartFilter(
            "Estado",
            arrayOf(
                Pair("<Seleccionar>", ""),
                Pair("Emision", "1"),
                Pair("Finalizado", "2"),
                Pair("Proximamente", "3"),
            ),
        )

    private class OrderByFilter :
        UriPartFilter(
            "Ordenar Por",
            arrayOf(
                Pair("<Seleccionar>", ""),
                Pair("Fecha (Menor a Mayor)", "0"),
                Pair("Recientemente vistos por otros", "1"),
                Pair("Fecha (Mayor a Menor)", "2"),
                Pair("A-Z", "3"),
                Pair("Más Visitado", "4"),
                Pair("Z-A", "5"),
                Pair("Mejor Calificación", "6"),
                Pair("Peor Calificación", "7"),
                Pair("Últimos Agregados en app", "8"),
                Pair("Primeros Agregados en app", "9"),
            ),
        )

    class TagCheckBox(tag: String) : AnimeFilter.CheckBox(tag, false)
    private fun checkboxesFrom(tagArray: Map<String, Int>): List<TagCheckBox> = tagArray.map { TagCheckBox(it.key) }
    class TagFilter(name: String, checkBoxes: List<TagCheckBox>) : AnimeFilter.Group<TagCheckBox>(name, checkBoxes)
    class StudioFilter(name: String, checkBoxes: List<TagCheckBox>) : AnimeFilter.Group<TagCheckBox>(name, checkBoxes)
    class ExcludeTagFilter(name: String, checkBoxes: List<TagCheckBox>) : AnimeFilter.Group<TagCheckBox>(name, checkBoxes)

    private open class UriPartFilter(displayName: String, val vals: Array<Pair<String, String>>) : AnimeFilter.Select<String>(displayName, vals.map { it.first }.toTypedArray()) {
        fun toUriPart() = vals[state].second

        fun select(value: String) {
            state = vals.indexOfFirst { it.second == value }
        }
    }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        val servers = Server.entries.map { it.label }
        screen.addListPreference(
            key = PREF_SERVER_KEY,
            default = PREF_SERVER_DEFAULT,
            title = "Servidor preferido",
            summary = "%s",
            entries = servers,
            entryValues = servers,
        )
        screen.addSwitchPreference(
            key = PREF_LATEST_AIRING_KEY,
            default = PREF_LATEST_AIRING_DEFAULT,
            title = "Mostrar solo anime en emisión en Latest",
            summary = "Desactívalo para ver todos, incluidos los próximos estrenos, que aún no tienen episodios",
        )
    }

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val preferredServer = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedWith(
            compareByDescending<Hoster> { Server.valueOf(it.internalData).label == preferredServer }
                .thenBy { Server.valueOf(it.internalData).ordinal },
        )
    }

    private fun parseDate(dateStr: String): Long = runCatching { DATE_FORMATTER.parse(dateStr)?.time }
        .getOrNull() ?: 0L
    companion object {
        private val DATE_FORMATTER by lazy {
            SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH)
        }

        private const val PREF_SERVER_KEY = "preferred_server"
        private val PREF_SERVER_DEFAULT = Server.BYSE.label

        private const val PREF_LATEST_AIRING_KEY = "latest_only_airing"
        private const val PREF_LATEST_AIRING_DEFAULT = true
        private const val STATUS_AIRING = "1"
        private const val STATUS_UPCOMING = "3"
        private const val ORDER_NEWEST = "2"
        private const val ORDER_TOP_RATED = "6"
    }
}
