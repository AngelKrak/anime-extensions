package eu.kanade.tachiyomi.animeextension.es.doramedplay

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import keiyoushi.utils.parseAs
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** Reads the pages of the `doramedplay-design` WordPress plugin. */
object DoramedPlayParser {
    private const val TITLE_CARD = "article.dmp-card > a[href~=/(tvshows|movies)/]"
    private const val LOCKED_PATH = "/vip/"
    private const val PLAYBACK_VARIABLE = "var DMP_PLAYBACK = "

    fun catalog(document: Document): List<SAnime> = document.select("main .dmp-grid $TITLE_CARD").map(::card)

    fun topTen(document: Document, type: String): List<SAnime> = document.select("section[data-top-type=$type] $TITLE_CARD").map(::card)

    fun similar(document: Document): List<SAnime> = document.select("#similares $TITLE_CARD").map(::card)

    fun hasNextPage(document: Document): Boolean = document.selectFirst("nav.dmp-pagination a.next") != null

    private fun card(link: Element) = SAnime.create().apply {
        url = link.absUrl("href").toHttpUrl().encodedPath
        title = link.selectFirst("strong")!!.text()
        thumbnail_url = link.selectFirst("img")?.absUrl("src")
    }

    fun details(document: Document, url: String) = SAnime.create().apply {
        val header = document.selectFirst(".dmp-feature-copy")!!
        val genres = header.select(".dmp-chips a[href*=/genre/]")
        val year = header.selectFirst(".dmp-chips span")?.text()

        this.url = url
        title = header.selectFirst("h1")!!.text()
        thumbnail_url = document.selectFirst("meta[property=og:image]")?.attr("content")
        genre = genres.joinToString { it.text() }.ifEmpty { null }
        artist = document.select("#reparto .dmp-person strong").take(8).joinToString { it.text() }.ifEmpty { null }
        status = when {
            url.startsWith("/movies/") -> SAnime.COMPLETED
            genres.any { it.attr("href").contains("/genre/emision") } -> SAnime.ONGOING
            else -> SAnime.UNKNOWN
        }
        description = listOfNotNull(
            header.selectFirst("> p")?.text(),
            year?.let { "Año: $it" },
        ).joinToString("\n\n")
        initialized = true
    }

    fun seriesEpisodes(document: Document): List<SEpisode> {
        val links = document.select("a.dmp-episode")
        val isSingleSeason = links.distinctBy { it.attr("data-season") }.size <= 1
        return links.mapIndexed { index, link ->
            val label = link.selectFirst("strong")!!.text()
            episode(link, label).apply {
                episode_number = label.substringAfterLast('E').toFloatOrNull()
                    ?.takeIf { isSingleSeason }
                    ?: (index + 1f)
            }
        }.reversed()
    }

    fun movieEpisodes(document: Document): List<SEpisode> {
        val playLink = document.selectFirst(".dmp-actions a.dmp-primary") ?: return emptyList()
        return listOf(episode(playLink, "Película").apply { episode_number = 1f })
    }

    /** Locked titles link to the login page, which carries the real address in `redirect_to`. */
    private fun episode(link: Element, label: String) = SEpisode.create().apply {
        val target = link.absUrl("href").toHttpUrl()
        val isLocked = target.encodedPath == LOCKED_PATH
        val address = if (isLocked) target.queryParameter("redirect_to")!!.toHttpUrl() else target
        url = address.encodedPath + address.encodedQuery?.let { "?$it" }.orEmpty()
        name = if (isLocked) "$label 🔒" else label
        scanlator = if (isLocked) "VIP" else null
    }

    fun playback(document: Document): PlaybackDto? = document.selectFirst("script:containsData($PLAYBACK_VARIABLE)")
        ?.data()
        ?.substringAfter(PLAYBACK_VARIABLE)
        ?.substringBeforeLast("};")
        ?.let { "$it}".parseAs<PlaybackDto>() }
}
