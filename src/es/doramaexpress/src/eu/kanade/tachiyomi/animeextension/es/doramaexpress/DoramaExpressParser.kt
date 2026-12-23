package eu.kanade.tachiyomi.animeextension.es.doramaexpress

import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import keiyoushi.utils.tryParse
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.text.SimpleDateFormat
import java.util.Locale

private val EPISODE_DATE_FORMAT = SimpleDateFormat("dd MMM yyyy", Locale.US)

private val ONGOING_STATES = listOf("emision", "en-emision", "estreno")
private val FINISHED_STATES = listOf("finalizado", "estrenada")

fun String.isMovie() = startsWith("/movies/")

private fun String.path() = toHttpUrl().encodedPath

fun Document.toAnimesPage() = AnimesPage(
    select("main article.yc-card").map { it.toSAnime() },
    selectFirst(".yan-pager a.next") != null,
)

private fun Element.toSAnime() = SAnime.create().apply {
    val link = selectFirst(".yc-title a")!!
    url = link.absUrl("href").path()
    title = link.text()
    thumbnail_url = selectFirst("img")?.absUrl("src")
}

fun Document.toAnimeDetails(animeUrl: String) = SAnime.create().apply {
    url = animeUrl
    title = selectFirst("h1.ypp-hero-title")!!.text()
    thumbnail_url = selectFirst(".yan-ficha-poster img")?.absUrl("src")
    genre = select(".yan-ficha .yan-tags a[href*=/genre/]").joinToString { it.text() }.ifEmpty { null }
    author = factLinks("Creator").ifEmpty { factLinks("Director") }.ifEmpty { null }
    status = if (animeUrl.isMovie()) SAnime.COMPLETED else parseStatus()
    description = buildDescription()
}

private fun Document.factLinks(label: String) = select(".yan-fact:has(> dt:matchesOwn(^$label)) dd a").joinToString { it.text() }

private fun Document.parseStatus(): Int {
    val states = select(".yan-fact a[href*=/estado/]").map { it.attr("href").trimEnd('/').substringAfterLast("/") }
    return when {
        states.any { state -> ONGOING_STATES.any { state.endsWith(it) } } -> SAnime.ONGOING
        states.any { it in FINISHED_STATES } -> SAnime.COMPLETED
        else -> SAnime.UNKNOWN
    }
}

private fun Document.buildDescription(): String? {
    val synopsis = selectFirst("p.ypp-syn")?.text().orEmpty()
    val facts = select(".yan-ficha .yan-facts:not(.is-more) .yan-fact").map { fact ->
        "${fact.selectFirst("dt")!!.text()}: ${fact.select("dd").text()}"
    }
    val cast = select(".yan-person-name").take(8).joinToString { it.text() }
    val castLine = if (cast.isEmpty()) "" else "Reparto: $cast"

    return listOf(synopsis, facts.joinToString("\n"), castLine)
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")
        .ifEmpty { null }
}

/** Episodes of every season, newest first. */
fun Document.toEpisodeList(): List<SEpisode> = select("[data-grid=episodes]")
    .sortedBy { it.attr("data-season").toIntOrNull() ?: 0 }
    .flatMap { season ->
        season.select("button.ypp-ep[data-url]")
            .sortedBy { it.attr("data-ep-num").toFloatOrNull() ?: 0F }
            .map { button -> season.attr("data-season") to button }
    }
    .mapIndexed { index, (season, button) ->
        SEpisode.create().apply {
            url = button.absUrl("data-url").path()
            name = "T$season - E${button.attr("data-ep-num")}"
            episode_number = index + 1F
            date_upload = EPISODE_DATE_FORMAT.tryParse(button.selectFirst(".ypp-card-s")?.text())
        }
    }
    .reversed()
