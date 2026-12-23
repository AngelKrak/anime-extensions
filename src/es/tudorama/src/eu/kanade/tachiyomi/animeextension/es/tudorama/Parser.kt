package eu.kanade.tachiyomi.animeextension.es.tudorama

import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** A season's episode, before it gets its number within the whole series. */
class Episode(
    val season: Int,
    val number: Int,
    val title: String?,
    val url: String,
)

class Season(
    val number: Int,
    val seriesId: String,
)

/** The post id and nonce that the theme's `admin-ajax.php` actions ask for. */
class AjaxTarget(
    val id: String,
    val nonce: String,
)

fun Document.toAnimesPage(): AnimesPage {
    val animes = select("article.ipst").map { card ->
        SAnime.create().apply {
            val link = card.selectFirst(".ipst__title a")!!
            url = link.absUrl("href").toHttpUrl().encodedPath
            title = link.text()
            thumbnail_url = card.selectFirst(".ipst__image img")?.posterUrl()
        }
    }
    return AnimesPage(animes, selectFirst("a.next.page-numbers") != null)
}

fun Document.toAnimeDetails(path: String) = SAnime.create().apply {
    val hero = selectFirst(".hero--serie, .hero--movie")!!
    val details = select(".details__item").associate {
        it.selectFirst(".col-name")!!.text() to it.select(".details__col").last()!!.text()
    }

    url = path
    title = hero.selectFirst("h1")!!.text()
    thumbnail_url = hero.selectFirst(".hero__poster img")?.posterUrl()
    genre = hero.select(".hero__genres a").joinToString { it.text() }.ifEmpty { null }
    author = creditNames("director").ifEmpty { creditNames("creator") }.ifEmpty { null }
    status = parseStatus(details["Estado"], path)
    description = buildDescription(hero, details)
    initialized = true
}

private fun Document.buildDescription(hero: Element, details: Map<String, String>) = buildString {
    hero.selectFirst(".synopsis p")?.text()?.let(::appendLine)
    appendLine()
    listOf("Nombre original", "Títulos alternativos", "Año", "Duración").forEach { field ->
        details[field]?.takeIf { it.isNotEmpty() }?.let { appendLine("$field: $it") }
    }
    val cast = creditNames("cast")
    if (cast.isNotEmpty()) appendLine("Reparto: $cast")
}.trim()

private fun Document.creditNames(role: String) = select(".cod--$role .cod__item a")
    .take(MAX_CREDITS)
    .joinToString { it.attr("title").substringBefore("/").trim() }

private fun parseStatus(status: String?, path: String): Int {
    val value = status?.lowercase().orEmpty()
    return when {
        path.startsWith(MOVIE_PATH) || "finalizado" in value -> SAnime.COMPLETED
        "emisi" in value -> SAnime.ONGOING
        else -> SAnime.UNKNOWN
    }
}

fun Document.listedEpisodes(): List<Episode> = select("li.lep").map {
    Episode(
        season = it.attr("data-season").toInt(),
        number = it.attr("data-episode").toInt(),
        title = it.selectFirst(".lep__title")?.text(),
        url = it.selectFirst("a[href]")!!.absUrl("href"),
    )
}

fun Document.seasons(): List<Season> = select(".eps-ssns button[data-season]").map {
    Season(it.attr("data-season").toInt(), it.attr("data-series-id"))
}

/** The id and nonce of the first element matching [selector] that has both. */
fun Document.ajaxTarget(selector: String): AjaxTarget? = select(selector)
    .firstOrNull { it.hasAttr("data-id") && it.hasAttr("data-nonce") }
    ?.let { AjaxTarget(it.attr("data-id"), it.attr("data-nonce")) }

fun Document.downloadTableLinks(): List<PlayerLink> = select(".downloads__table tbody tr").mapNotNull { row ->
    val url = row.selectFirst("a[href^=http]")?.attr("href") ?: return@mapNotNull null
    val name = row.selectFirst("td")!!.text()
    PlayerLink(Server.unwrap(url, name), Language.from(null, name))
}

// TMDB posters are linked in a thumbnail size
private fun Element.posterUrl() = absUrl("src").replace("/t/p/w342/", "/t/p/w500/").ifEmpty { null }

const val MOVIE_PATH = "/pelicula/"
private const val MAX_CREDITS = 8
