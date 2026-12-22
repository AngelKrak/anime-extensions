package eu.kanade.tachiyomi.animeextension.es.pandrama

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document

internal object PandramaAt : PandramaSite {
    override val url = "https://pandrama.at"
    override val pathRoots = setOf("detalle", "capitulo")

    private val NUMBER_REGEX = Regex("""\d+(?:\.\d+)?""")

    override val filters: AnimeFilterList
        get() = AnimeFilterList(
            AnimeFilter.Header("La búsqueda por texto ignora los filtros"),
            UriPartFilter("Tipo", TYPES, "tipo"),
            UriPartFilter("Género", GENRES, "genero"),
            UriPartFilter("Idioma", LANGUAGES, "idioma"),
            UriPartFilter("Orden", ORDERS, "orden"),
        )

    override fun popularUrl(page: Int) = catalogUrl(page, mapOf("orden" to "popular"))

    override fun latestUrl(page: Int) = catalogUrl(page, mapOf("orden" to "actualizacion"))

    override fun searchUrl(page: Int, query: String, filters: AnimeFilterList): String {
        if (query.isNotBlank()) {
            return "$url/page/$page/".toHttpUrl().newBuilder().addQueryParameter("s", query).build().toString()
        }
        return catalogUrl(page, filters.filterIsInstance<UriPartFilter>().associate { it.parameter to it.toUriPart() })
    }

    private fun catalogUrl(page: Int, parameters: Map<String, String>) = "$url/catalogo/".toHttpUrl().newBuilder().apply {
        parameters.forEach { (name, value) -> if (value.isNotEmpty()) addQueryParameter(name, value) }
        addQueryParameter("pagina", page.toString())
    }.build().toString()

    override fun parseCatalog(document: Document): AnimesPage {
        val animes = document.select("article.pd4-card").mapNotNull { card ->
            val link = card.selectFirst("a.pd4-picture[href*=/detalle/]") ?: return@mapNotNull null
            SAnime.create().apply {
                url = link.absUrl("href").toHttpUrl().encodedPath
                title = link.attr("aria-label")
                thumbnail_url = card.selectFirst("img.pd4-poster-img")?.absUrl("src")
            }
        }
        return AnimesPage(animes.distinctBy { it.url }, document.selectFirst("a.next.page-numbers") != null)
    }

    override fun parseDetails(document: Document) = SAnime.create().apply {
        title = document.selectFirst("h1")!!.text()
        description = document.selectFirst(".pd5-description-text")?.text()
        genre = document.select(".pd5-genre-tags a").joinToString { it.text() }
        author = document.select(".pd12-side-row").firstOrNull { it.selectFirst("dt")?.text() == "Director" }
            ?.selectFirst("dd")?.text()
        status = when (document.selectFirst(".pd5-status-tag")?.text()) {
            "En emisión" -> SAnime.ONGOING
            "Completo" -> SAnime.COMPLETED
            else -> SAnime.UNKNOWN
        }
    }

    override fun parseEpisodes(document: Document, animePath: String): List<SEpisode> {
        // Movies play on their own page.
        if (document.selectFirst(MOVIE_PLAYER) != null) {
            return listOf(
                SEpisode.create().apply {
                    url = animePath
                    name = "Película"
                    episode_number = 1F
                },
            )
        }
        return document.select("a.pd11-episode-card[href]").map { card ->
            val number = NUMBER_REGEX.find(card.attr("aria-label"))?.value
            SEpisode.create().apply {
                url = card.absUrl("href").toHttpUrl().encodedPath
                name = number?.let { "Episodio $it" } ?: card.attr("aria-label")
                episode_number = number?.toFloat() ?: -1F
            }
        }.reversed()
    }

    override fun parseHosters(document: Document): List<Hoster> {
        val servers = document.select("button.pd6-server[data-pd6-player]").map { button ->
            hoster(button.attr("data-pd6-player"), button.selectFirst("small")?.text().orEmpty())
        }
        val movieLanguage = document.selectFirst(".pd5-audio-tag")?.text().orEmpty()
        return servers + document.select(MOVIE_PLAYER).map { hoster(it.attr("data-src"), movieLanguage) }
    }

    private fun hoster(embedUrl: String, languageLabel: String): Hoster {
        val language = when {
            languageLabel.contains("lat", ignoreCase = true) -> "LAT"
            languageLabel.contains("cast", ignoreCase = true) -> "CAST"
            else -> "SUB"
        }
        return Hoster(hosterUrl = embedUrl, hosterName = "$language ${serverLabel(embedUrl.toHttpUrl().host)}")
    }

    private const val MOVIE_PLAYER = "iframe.pdci-movie-frame[data-src]"

    private val TYPES = arrayOf(
        "Todos" to "",
        "Drama" to "drama",
        "Serie" to "serie",
        "Anime" to "anime",
        "Película" to "pelicula",
    )

    private val GENRES = arrayOf(
        "Todos" to "",
        "Acción" to "accion",
        "Acción y aventura" to "action-adventure",
        "Ciencia ficción y fantasía" to "sci-fi-fantasy",
        "Comedia" to "comedia",
        "Crimen" to "crimen",
        "Drama" to "drama",
        "Fantasía" to "fantasia",
        "Guerra y política" to "war-politics",
        "Histórica" to "historica",
        "Juventud" to "juventud",
        "Ley" to "ley",
        "Melodrama" to "melodrama",
        "Misterio" to "misterio",
        "Negocio" to "negocio",
        "Psicológica" to "psicologica",
        "Romance" to "romance",
        "Vida" to "vida",
    )

    private val LANGUAGES = arrayOf(
        "Todos" to "",
        "Latino" to "latino",
        "Subtitulado" to "sub_es",
        "Coreano" to "coreano",
        "Japonés" to "japones",
        "Mandarín" to "mandarin",
    )

    private val ORDERS = arrayOf(
        "Popularidad" to "popular",
        "Actualización" to "actualizacion",
        "Calificación" to "calificacion",
    )
}
