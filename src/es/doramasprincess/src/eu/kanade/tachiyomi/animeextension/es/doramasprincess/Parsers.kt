package eu.kanade.tachiyomi.animeextension.es.doramasprincess

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

private val SEASON_ID_REGEX = Regex("""season-(\d+)""")
private val EPISODE_NUMBER_REGEX = Regex("""(\d+)\.Episodio""")

private fun Element.path(): String = absUrl("href").toHttpUrl().encodedPath

/** Cards of a listing or search page. */
fun Document.toAnimeList(): List<SAnime> = select("div.list-movie").mapNotNull { card ->
    val link = card.selectFirst("a.list-media") ?: return@mapNotNull null
    SAnime.create().apply {
        url = link.path()
        title = card.selectFirst("a.list-title")!!.text()
        thumbnail_url = card.selectFirst(".media-cover")?.absUrl("data-src")
    }
}

fun Document.hasPageLink(page: Int): Boolean = selectFirst("ul.pagination a[href$=page=$page]") != null

/** Series or movie details from its page. */
fun Document.toAnimeDetails(): SAnime = SAnime.create().apply {
    val detail = selectFirst("div.app-detail")!!
    title = detail.selectFirst("h1")!!.text()
    thumbnail_url = detail.selectFirst("div.media-cover")?.absUrl("data-src")
    genre = detail.select("div.categories a").joinToString { it.text() }
    artist = detail.select("a[href*=/actor/]").joinToString { it.text() }
    description = buildString {
        detail.selectFirst("div.text-content")?.let { appendLine(it.text()).appendLine() }
        detail.selectFirst("h2")?.text()
            ?.takeIf { it.isNotEmpty() && it != title }
            ?.let { appendLine("Título original: $it") }
        detail.select("div.featured-box div.featured-attr").forEach {
            val label = it.selectFirst(".attr")?.text() ?: return@forEach
            val value = it.selectFirst(".text")?.text().orEmpty()
            if (value.isNotEmpty()) appendLine("$label: $value")
        }
    }.trim()
    status = SAnime.UNKNOWN
}

/** Episodes of a series page, newest first. */
fun Document.toEpisodeList(): List<SEpisode> = select("div.episodes div.tab-pane[id^=season-]")
    .flatMap { pane ->
        val season = SEASON_ID_REGEX.find(pane.id())!!.groupValues[1].toInt()
        pane.select("a[href]").map { link ->
            val number = EPISODE_NUMBER_REGEX.find(link.select(".episode").text())?.groupValues?.get(1)?.toInt() ?: 0
            val title = link.select(".name").text().takeUnless { it == "Episodio $number" }.orEmpty()
            season to SEpisode.create().apply {
                url = link.path()
                episode_number = number.toFloat()
                name = listOf("T$season - Episodio $number", title).filter { it.isNotEmpty() }.joinToString(": ")
            }
        }
    }
    .sortedWith(compareByDescending<Pair<Int, SEpisode>> { it.first }.thenByDescending { it.second.episode_number })
    .map { it.second }
