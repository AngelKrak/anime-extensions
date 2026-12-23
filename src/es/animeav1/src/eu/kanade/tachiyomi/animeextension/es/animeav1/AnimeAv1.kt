package eu.kanade.tachiyomi.animeextension.es.animeav1

import android.content.SharedPreferences
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import aniyomi.lib.byseplayer.BysePlayer
import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.megaextractor.MegaExtractor
import aniyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import aniyomi.lib.pixeldrainextractor.PixelDrainExtractor
import aniyomi.lib.streamtapeextractor.StreamTapeExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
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
import keiyoushi.annotation.Source
import keiyoushi.source.AniSource
import keiyoushi.source.model.SAnimeUpdate
import keiyoushi.utils.addSwitchPreference
import keiyoushi.utils.getPreferencesLazy
import keiyoushi.utils.parallelCatchingMapNotNull
import keiyoushi.utils.parseAs
import keiyoushi.utils.toJsonString
import keiyoushi.utils.tryParse
import keiyoushi.utils.useAsJsoup
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Source
abstract class AnimeAv1 :
    AniSource(),
    ConfigurableAnimeSource {

    override val supportsLatest = true

    private val preferences: SharedPreferences by getPreferencesLazy()

    companion object {
        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private const val PREF_MEGA_SOFTWARE_DECODING_KEY = "mega_software_decoding"

        private const val PREF_LANG_KEY = "preferred_language"
        private const val PREF_LANG_DEFAULT = "SUB"
        private val PREF_LANG_ENTRIES = arrayOf("SUB", "All", "DUB")
        private val PREF_LANG_VALUES = arrayOf("SUB", "", "DUB")

        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "Voe"
        private val SERVER_LIST = arrayOf(
            "Voe",
            "Byse",
            "UPNShare",
            "Mega",
            "TransferIt",
            "HLS",
            "StreamWish",
            "MP4Upload",
            "YourUpload",
            "DoodStream",
            "FileLions",
            "VidHide",
            "StreamTape",
        )

        private val MEGA_HOSTS = listOf("mega.nz", "mega.co.nz")

        // Download links the player can stream; the rest of the downloads are file hosts.
        private val STREAMABLE_DOWNLOAD_HOSTS = MEGA_HOSTS + "transfer.it"

        private val QUALITY_REGEX = Regex("""(\d+)p""")
        private val SERVER_REGEX = Regex("""\{\s*server\s*:\s*"([^"]*)"\s*,\s*url\s*:\s*"([^"]*)"\s*\}""")
        private val SUB_REGEX = Regex("""SUB\s*:\s*\[([^]]*)]""")
        private val DUB_REGEX = Regex("""DUB\s*:\s*\[([^]]*)]""")
        private val EPISODE_PATH_REGEX = Regex("""(?:https?://[^/]+)?/media/[^/]+/\d+/?""")
        private val EPISODE_LIST_REGEX = Regex("""episodes\s*:\s*\[([^]]*)]""")
        private val EPISODE_REGEX = Regex("""\{\s*id\s*:\s*([0-9]+(?:\.[0-9]+)?)\s*,\s*number\s*:\s*([0-9]+(?:\.[0-9]+)?)\s*\}""")
        private val CREATED_AT_REGEX = Regex("""createdAt\s*:\s*"([^"]+)"""")
        private val PUBLISHED_AT_REGEX = Regex("""publishedAt\s*:\s*"([^"]+)"""")
        private val START_DATE_REGEX = Regex("""startDate\s*:\s*"([^"]+)"""")
        private val WAIT_DAYS_REGEX = Regex("""waitDays\s*:\s*(\d+)""")
        private const val DATED_EPISODES = 12
        private const val DEFAULT_WAIT_DAYS = 7
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

        private val DATE_FORMAT = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeUpdate {
        if (!fetchDetails && !fetchEpisodes) return SAnimeUpdate(anime, episodes)
        val document = client.newCall(GET(baseUrl + anime.url, headers)).awaitSuccess().useAsJsoup()
        return SAnimeUpdate(
            anime = if (fetchDetails) detailsParse(document).apply { url = anime.url } else anime,
            episodes = if (fetchEpisodes) episodesParse(document) else episodes,
        )
    }

    private fun detailsParse(doc: Document): SAnime {
        val animeDetails = SAnime.create().apply {
            doc.selectFirst("h1.line-clamp-2")?.text()?.let { title = it }
            description = doc.selectFirst(".entry > p")?.text()
            genre = doc.select("header > .items-center > a").joinToString { it.text() }
            thumbnail_url = doc.selectFirst("img.object-cover")?.attr("abs:src")
        }
        doc.select("header > .items-center.text-sm span").eachText().forEach {
            when {
                it.contains("Finalizado") -> animeDetails.status = SAnime.COMPLETED
                it.contains("En emisión") -> animeDetails.status = SAnime.ONGOING
            }
        }
        return animeDetails
    }

    private fun popularRequest(page: Int) = GET("$baseUrl/catalogo?order=popular&page=$page", headers)

    override suspend fun getPopularAnime(page: Int): AnimesPage = client.newCall(popularRequest(page)).awaitSuccess().use(::popularParse)

    private fun popularParse(response: Response): AnimesPage {
        val document = response.useAsJsoup()
        val elements = document.select("article[class*=\"group/item\"]")
        val nextPage = document.select(".pointer-events-none:not([class*=\"max-sm:hidden\"]) ~ a").any()
        // Anime pages reuse these cards for their episodes, which the app's website suggestions
        // would otherwise list as untitled anime.
        val animeList = elements
            .filterNot { it.selectFirst("a")?.attr("href").orEmpty().matches(EPISODE_PATH_REGEX) }
            .map { element ->
                SAnime.create().apply {
                    setUrlWithoutDomain(element.selectFirst("a")?.attr("abs:href").orEmpty())
                    title = element.select("header h3").text()
                    thumbnail_url = element.selectFirst(".bg-current img")?.attr("abs:src")
                }
            }
        return AnimesPage(animeList, nextPage)
    }

    override suspend fun getLatestUpdates(page: Int): AnimesPage = client
        .newCall(GET("$baseUrl/catalogo?order=latest_released&page=$page", headers))
        .awaitSuccess()
        .use(::popularParse)

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage = client
        .newCall(searchRequest(page, query, filters))
        .awaitSuccess()
        .use(::searchParse)

    private fun searchRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val params = AnimeAv1Filters.getSearchParameters(filters)
        return when {
            query.isNotBlank() -> GET("$baseUrl/catalogo?search=$query&page=$page", headers)
            AnimeAv1Filters.isRecentEpisodes(filters) -> GET(baseUrl, headers)
            params.filter.isNotBlank() -> GET("$baseUrl/catalogo${params.getQuery().run { if (isNotBlank()) "$this&page=$page" else this }}", headers)
            else -> popularRequest(page)
        }
    }

    private fun searchParse(response: Response): AnimesPage = if (response.request.url.encodedPath == "/") {
        recentEpisodesParse(response)
    } else {
        popularParse(response)
    }

    // The home page lists the latest episodes, several of them can belong to the same anime.
    private fun recentEpisodesParse(response: Response): AnimesPage {
        val animeList = response.useAsJsoup()
            .select("article:has(a[href~=^/media/[^/]+/\\d+$])")
            .map { card ->
                SAnime.create().apply {
                    val episodeUrl = card.selectFirst("a[href^=/media/]")!!.attr("abs:href")
                    setUrlWithoutDomain(episodeUrl.substringBeforeLast("/"))
                    title = card.select("header").text()
                    thumbnail_url = card.selectFirst("img")?.attr("abs:src")?.replace("/thumbnails/", "/covers/")
                }
            }
            .distinctBy { it.url }
        return AnimesPage(animeList, false)
    }

    private suspend fun episodesParse(doc: Document): List<SEpisode> {
        val script = doc.selectFirst("script:containsData(node_ids)")?.data().orEmpty()
        val baseUrl = doc.location().substringBefore("?").substringBefore("#")
        val episodes = EPISODE_LIST_REGEX.find(script)?.let {
            EPISODE_REGEX.findAll(it.groupValues[1]).map { match ->
                val number = match.groupValues[2]
                SEpisode.create().apply {
                    name = "Episodio $number"
                    episode_number = number.toFloatOrNull() ?: 0F
                    setUrlWithoutDomain("$baseUrl/$number")
                }
            }.toList()
        }.orEmpty()

        setEpisodeDates(episodes.takeLast(DATED_EPISODES))
        estimateOlderEpisodeDates(episodes, script)

        return episodes.reversed()
    }

    // The anime page only lists episode numbers; the upload date is on each episode page, so it is
    // only fetched for the newest episodes.
    private suspend fun setEpisodeDates(episodes: List<SEpisode>) {
        val dates = episodes.parallelCatchingMapNotNull { episode ->
            val script = client.newCall(GET(baseUrl + episode.url, headers)).awaitSuccess()
                .useAsJsoup()
                .selectFirst("script:containsData(node_ids)")?.data()
                ?: return@parallelCatchingMapNotNull null
            val episodeData = script.substringAfter("episode:{", "")
            val date = PUBLISHED_AT_REGEX.find(episodeData) ?: CREATED_AT_REGEX.find(episodeData)
            date?.let { episode to it.groupValues[1] }
        }
        dates.forEach { (episode, date) ->
            parseDate(date).takeIf { it != 0L }?.let { episode.date_upload = it }
        }
    }

    // The rest are estimated from the premiere and the airing interval, without going past the
    // oldest real date so the list keeps its order.
    private fun estimateOlderEpisodeDates(episodes: List<SEpisode>, script: String) {
        val mediaData = script.substringBefore("episodes:")
        val startDate = parseDate(START_DATE_REGEX.find(mediaData)?.groupValues?.get(1))
            .takeIf { it != 0L }
            ?: parseDate(CREATED_AT_REGEX.find(mediaData)?.groupValues?.get(1))
        if (startDate == 0L) return

        val waitDays = WAIT_DAYS_REGEX.find(mediaData)?.groupValues?.get(1)?.toIntOrNull()
            ?.takeIf { it > 0 }
            ?: DEFAULT_WAIT_DAYS
        val latestAllowed = episodes.filter { it.date_upload != 0L }.minOfOrNull { it.date_upload }
            ?: System.currentTimeMillis()

        episodes.filter { it.date_upload == 0L }.forEach { episode ->
            val episodeIndex = (episode.episode_number.toLong() - 1).coerceAtLeast(0)
            episode.date_upload = (startDate + episodeIndex * waitDays * DAY_MILLIS).coerceAtMost(latestAllowed)
        }
    }

    // Accepts both "2026-10-13" and timestamps like "2026-10-13 16:02:57.898+00" or "...T16:02:57...".
    private fun parseDate(date: String?): Long {
        val normalized = date?.replace('T', ' ')?.padEnd(19, ' ')?.let {
            if (it.length > 10 && it[11] == ' ') it.take(10) + " 00:00:00" else it
        }
        return DATE_FORMAT.tryParse(normalized)
    }

    override fun getFilterList(): AnimeFilterList = AnimeAv1Filters.FILTER_LIST

    override fun homeSections() = AnimeAv1Filters.homeSections()

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val doc = client.newCall(GET(baseUrl + episode.url, headers)).awaitSuccess().useAsJsoup()
        val script = doc.selectFirst("script:containsData(node_ids)")?.data() ?: return emptyList()

        val embeds = script.substringAfter("embeds:", "").substringBefore("downloads:")
        val downloads = script.substringAfter("downloads:", "")

        fun processMatches(block: String, regex: Regex, type: String): List<Triple<String, String, String>> = regex.findAll(block)
            .flatMap { SERVER_REGEX.findAll(it.groupValues[1]) }
            .map {
                val url = it.groupValues[2]
                Triple(
                    if (url.toHttpUrlOrNull()?.host in MEGA_HOSTS) url else url.substringBefore("?embed"),
                    it.groupValues[1],
                    type,
                )
            }
            .distinctBy { it.first }.toList()

        fun servers(type: String, regex: Regex) = processMatches(embeds, regex, type) +
            processMatches(downloads, regex, type).filter { (url, _, _) ->
                url.toHttpUrlOrNull()?.host in STREAMABLE_DOWNLOAD_HOSTS
            }

        val dubServers = servers("DUB", DUB_REGEX)
        val subServers = servers("SUB", SUB_REGEX)

        return (dubServers + subServers).distinctBy { it.first to it.third }.map { (url, server, type) ->
            val matched = findServer(url.toHttpUrlOrNull()?.host.orEmpty().lowercase(Locale.ROOT))
                ?: findServer(server.lowercase(Locale.ROOT))
            val name = when (matched) {
                "uns" -> "UPNShare"
                "player.zilla" -> "HLS"
                else -> SERVER_LIST.firstOrNull { it.equals(matched, true) } ?: server
            }
            Hoster(hosterUrl = url, hosterName = "$type $name", internalData = HosterData(server, type).toJsonString())
        }
    }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> {
        val data = hoster.internalData.parseAs<HosterData>()
        return serverVideoResolver(hoster.hosterUrl, data.language, data.server).sortVideos()
    }

    override suspend fun fetchResolvedVideo(video: Video): Video? = if (bysePlayer.handles(video)) {
        bysePlayer.resolve(video)
    } else {
        video
    }

    override fun List<Hoster>.sortHosters(): List<Hoster> {
        val server = preferredServer { name -> any { it.hosterName.contains(name, true) } }
        val language = preferences.getString(PREF_LANG_KEY, PREF_LANG_DEFAULT)!!
        return sortedWith(
            compareByDescending<Hoster> { it.hosterName.contains(language, true) }
                .thenByDescending { it.hosterName.contains(server, true) }
                // Preloads and downloads take the first server that works, and Byse opens a window
                .thenBy { it.hosterName.contains("Byse", true) },
        )
    }

    @Serializable
    private class HosterData(val server: String, val language: String)

    /*--------------------------------Video extractors------------------------------------*/
    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val pixelDrainExtractor by lazy { PixelDrainExtractor() }
    private val mp4uploadExtractor by lazy { Mp4uploadExtractor(client) }
    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val vidHideExtractor by lazy { VidHideExtractor(client, headers) }
    private val yourUploadExtractor by lazy { YourUploadExtractor(client) }
    private val doodExtractor by lazy { DoodExtractor(client) }
    private val universalExtractor by lazy { UniversalExtractor(client) }

    private val megaExtractor by lazy { MegaExtractor(client, headers) }
    private val unsExtractor by lazy { UnsExtractor(client, headers) }
    private val streamTapeExtractor by lazy { StreamTapeExtractor(client) }
    private val bysePlayer by lazy { BysePlayer("eu.kanade.tachiyomi.animeextension.es.animeav1") }

    private suspend fun serverVideoResolver(url: String, prefix: String, serverName: String): List<Video> {
        val host = url.toHttpUrlOrNull()?.host.orEmpty().lowercase(Locale.ROOT)
        val matched = findServer(host) ?: findServer(serverName.lowercase(Locale.ROOT))
        return when (matched) {
            "mega" -> megaExtractor.videosFromUrl(url, "$prefix ").map { it.withMegaDecoding() }
            "transferit" -> megaExtractor.videosFromTransferUrl(url, "$prefix ").map { it.withMegaDecoding() }
            "uns" -> unsExtractor.videosFromUrl(url, "$prefix ")
            "voe" -> voeExtractor.videosFromUrl(url, "$prefix ")
            "byse" -> bysePlayer.videosFromUrl(url, "$baseUrl/", "$prefix ")
            "pixeldrain" -> pixelDrainExtractor.videosFromUrl(url, "$prefix ")
            "mp4upload" -> mp4uploadExtractor.videosFromUrl(url, headers, prefix = "$prefix ")
            "streamwish" -> streamWishExtractor.videosFromUrl(url, videoNameGen = { "$prefix StreamWish:$it" })
            "filelions" -> streamWishExtractor.videosFromUrl(url, videoNameGen = { "$prefix FileLions:$it" })
            "doodstream" -> doodExtractor.videosFromUrl(url, prefix)
            "streamtape" -> streamTapeExtractor.videosFromUrl(url, "$prefix StreamTape")
            "vidhide" -> {
                val name = if (host.contains("streamhide") || host.contains("streamvid")) "StreamHideVid" else "VidHide"
                vidHideExtractor.videosFromUrl(url, videoNameGen = { "$prefix $name:$it" })
            }
            "yourupload" -> yourUploadExtractor.videoFromUrl(url, headers = headers, prefix = "$prefix ")
            "player.zilla" -> {
                val m3u = url.replace("play/", "m3u8/")
                // Its parts are only served to requests that look like the site's own player
                val playerHeaders = headers.newBuilder()
                    .set("Referer", "https://${url.toHttpUrl().host}/")
                    .set("Sec-Fetch-Site", "same-origin")
                    .set("Sec-Fetch-Mode", "cors")
                    .set("Sec-Fetch-Dest", "empty")
                    .build()
                listOf(Video(videoUrl = m3u, videoTitle = "$prefix HLS", headers = playerHeaders))
            }
            else -> universalExtractor.videosFromUrl(url, headers, prefix = "$prefix ")
        }
    }

    // Transfer.it is served by MEGA too, so the same decoding preference applies.
    private fun Video.withMegaDecoding(): Video = if (preferences.getBoolean(PREF_MEGA_SOFTWARE_DECODING_KEY, true)) {
        copy(mpvArgs = mpvArgs.filterNot { it.first == "hwdec" } + ("hwdec" to "no"))
    } else {
        this
    }

    private fun findServer(source: String): String? = if (source == "mega" || source in MEGA_HOSTS) {
        "mega"
    } else {
        conventions.firstOrNull { (_, names) ->
            names.any { it.lowercase(Locale.ROOT) in source }
        }?.first
    }

    private val conventions = listOf(
        "uns" to listOf("uns.bio", "upnshare"),
        "byse" to listOf("byse"),
        "transferit" to listOf("transfer.it", "transferit"),
        "streamtape" to listOf("streamtape", "strtape", "shavetape", "streamadblock"),
        "voe" to listOf("voe", "tubelessceliolymph", "simpulumlamerop", "urochsunloath", "nathanfromsubject", "yip.", "metagnathtuggers", "donaldlineelse"),
        "mp4upload" to listOf("mp4upload"),
        "pixeldrain" to listOf("pixeldrain"),
        "player.zilla" to listOf("player.zilla"),
        "streamwish" to listOf("wishembed", "streamwish", "strwish", "wish", "Kswplayer", "Swhoi", "Multimovies", "Uqloads", "neko-stream", "swdyu", "iplayerhls", "streamgg"),
        "filelions" to listOf("filelions", "lion", "fviplions"),
        "doodstream" to listOf("doodstream", "dood.", "ds2play", "doods.", "ds2video", "dooood", "d000d", "d0000d"),
        "yourupload" to listOf("yourupload", "upload"),
        "vidhide" to listOf("ahvsh", "streamhide", "guccihide", "streamvid", "vidhide", "kinoger", "smoothpre", "dhtpre", "peytonepre", "earnvids", "ryderjet"),
    )

    override fun List<Video>.sortVideos(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        val server = preferredServer { name -> any { it.videoTitle.contains(name, true) } }
        val langPref = preferences.getString(PREF_LANG_KEY, PREF_LANG_DEFAULT)!!
        return this.sortedWith(
            compareBy(
                { it.videoTitle.contains(langPref, true) },
                { it.videoTitle.contains(server, true) },
                { it.videoTitle.contains(quality) },
                { QUALITY_REGEX.find(it.videoTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            ),
        ).reversed()
    }

    // A saved server the episode doesn't offer (e.g. the retired PixelDrain) would leave the page
    // order in place, so the default server is preferred instead.
    private fun preferredServer(isOffered: (String) -> Boolean): String {
        val saved = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return if (isOffered(saved)) saved else PREF_SERVER_DEFAULT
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
            key = PREF_LANG_KEY
            title = "Preferred Language"
            entries = PREF_LANG_ENTRIES
            entryValues = PREF_LANG_VALUES
            setDefaultValue(PREF_LANG_DEFAULT)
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

        screen.addSwitchPreference(
            key = PREF_MEGA_SOFTWARE_DECODING_KEY,
            default = true,
            title = "Use software decoding for Mega",
            summary = "Uses software decoding in the built-in player to avoid green lines. Turn off to use your player's decoder setting.",
        )
    }
}
