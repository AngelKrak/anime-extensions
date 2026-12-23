package eu.kanade.tachiyomi.animeextension.es.doramaslatinox

import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/** Readers of the site's HTML pages. */
object Pages {
    private val PAGE_COUNT_REGEX = Regex("""(\d+) de (\d+)""")

    fun listing(document: Document): AnimesPage {
        // Sliders and featured rows repeat on every page, only the plain grid is the listing.
        val animes = document.select("div.items.normal > article.item").mapNotNull { item ->
            val link = item.selectFirst(".data h3 a") ?: return@mapNotNull null
            SAnime.create().apply {
                url = link.absUrl("href").path()
                title = link.text()
                thumbnail_url = item.selectFirst(".poster img")?.absUrl("src")
            }
        }
        val pages = document.selectFirst(".pagination > span")?.text()?.let(PAGE_COUNT_REGEX::find)
        val hasNextPage = pages != null && pages.groupValues[1].toInt() < pages.groupValues[2].toInt()
        return AnimesPage(animes, hasNextPage)
    }

    fun details(document: Document): SAnime = SAnime.create().apply {
        url = document.location().path()
        title = document.selectFirst(".sheader .data h1")!!.text()
        thumbnail_url = document.selectFirst(".sheader .poster img")?.absUrl("src")
        genre = document.select(".sheader .sgeneros a").eachText().joinToString()
        author = document.crew("director") ?: document.crew("creator")
            ?: document.select("#info a[href*=/studio/]").eachText().joinToString().ifEmpty { null }
        artist = document.select("[itemprop=actor] .data .name a").eachText().take(5).joinToString().ifEmpty { null }
        description = document.synopsis()
        if (isMovie(document.location())) {
            status = SAnime.COMPLETED
            update_strategy = AnimeUpdateStrategy.ONLY_FETCH_ONCE
        } else {
            status = when (document.selectFirst("#info .datav3")?.text()) {
                "Completo" -> SAnime.COMPLETED
                "Emisión" -> SAnime.ONGOING
                else -> SAnime.UNKNOWN
            }
        }
        initialized = true
    }

    fun episodes(document: Document): List<SEpisode> {
        if (isMovie(document.location())) {
            val movie = SEpisode.create().apply {
                url = document.location().path()
                name = "Película"
                episode_number = 1F
            }
            return listOf(movie)
        }

        val seasons = document.select("#seasons .se-c")
        return seasons.flatMap { season ->
            season.select("ul.episodios > a").map { link ->
                // "2 - 5": season and episode.
                val numbering = link.selectFirst(".numerando")?.text().orEmpty()
                val seasonNumber = numbering.substringBefore("-").trim()
                val number = numbering.substringAfter("-").trim()
                val label = link.selectFirst(".episodiotitle")?.ownText().orEmpty().ifEmpty { "Episodio $number" }
                SEpisode.create().apply {
                    url = link.absUrl("href").path()
                    name = if (seasons.size > 1) "T$seasonNumber E$number - $label" else label
                    scanlator = link.select(".date img").mapNotNull { flagLanguage(it.absUrl("src")) }
                        .distinct()
                        .joinToString()
                        .ifEmpty { null }
                }
            }
        }
            .onEachIndexed { index, episode -> episode.episode_number = index + 1F }
            .reversed()
    }

    fun related(document: Document): List<SAnime> = document.select("#single_relacionados article a").mapNotNull { link ->
        val img = link.selectFirst("img") ?: return@mapNotNull null
        SAnime.create().apply {
            url = link.absUrl("href").path()
            title = img.attr("alt")
            thumbnail_url = img.absUrl("src")
        }
    }

    /** Audio of a flag icon: the site marks subtitled videos with the `ar` flag. */
    fun flagLanguage(flagUrl: String): String? = when (flagUrl.substringAfterLast('/').substringBefore('.')) {
        "mx" -> "Latino"
        "ar" -> "Subtitulado"
        else -> null
    }

    private fun String.path() = toHttpUrl().encodedPath

    private fun isMovie(url: String) = "/peliculas/" in url

    private fun Document.crew(role: String): String? = select("[itemprop=$role] .data .name a")
        .eachText()
        .joinToString()
        .ifEmpty { null }

    private fun Document.synopsis(): String {
        val plot = select("#info > p, #info .wp-content > p").eachText().joinToString("\n\n")
        val facts = select("#info > b, #info .details-info > b").mapNotNull { label ->
            val value = label.valueText()
            if (value.isEmpty() || label.text().startsWith("Mas info")) null else "${label.text()} $value"
        }
        val movieFacts = select(".sheader .extra span").eachText().joinToString(" · ")
        return listOf(plot, facts.joinToString("\n").ifEmpty { movieFacts })
            .filter(String::isNotEmpty)
            .joinToString("\n\n")
    }

    // The value is loose text or a run of links between a label and the next <br>.
    private fun Element.valueText(): String = generateSequence(nextSibling()) { it.nextSibling() }
        .takeWhile { it.nodeName() != "br" && it.nodeName() != "b" }
        .joinToString("") { if (it is TextNode) it.text() else (it as? Element)?.text().orEmpty() }
        .trim()
}
