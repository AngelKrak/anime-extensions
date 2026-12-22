package eu.kanade.tachiyomi.animeextension.es.pandrama

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document

internal object PandramaEu : PandramaSite {
    override val url = "https://pandrama.eu"
    override val pathRoots = setOf("series", "peliculas", "episodios")

    const val PLAYER_PATH = "/wp-admin/admin-ajax.php"

    private val EPISODE_REGEX = Regex("""-(\d+)x(\d+)/?$""")

    override val filters: AnimeFilterList
        get() = AnimeFilterList(
            AnimeFilter.Header("La búsqueda por texto ignora el filtro"),
            UriPartFilter("Género", GENRES),
        )

    // The ranking is a single page.
    override fun popularUrl(page: Int) = "$url/ranking/"

    override fun latestUrl(page: Int) = "$url/explorar/page/$page/"

    override fun searchUrl(page: Int, query: String, filters: AnimeFilterList): String {
        if (query.isNotBlank()) {
            return "$url/page/$page/".toHttpUrl().newBuilder().addQueryParameter("s", query).build().toString()
        }
        val genre = filters.filterIsInstance<UriPartFilter>().firstOrNull()?.toUriPart().orEmpty()
        return if (genre.isEmpty()) latestUrl(page) else "$url/generos/$genre/page/$page/"
    }

    override fun parseCatalog(document: Document): AnimesPage {
        val catalog = document.select("a.hl-item-thumb[title]").map { card ->
            SAnime.create().apply {
                url = card.absUrl("href").toHttpUrl().encodedPath
                title = card.attr("title")
                thumbnail_url = card.absUrl("data-original")
            }
        }
        val ranking = document.select("a.pc-podium__item, .pc-rank-row--page > a").map { card ->
            SAnime.create().apply {
                url = card.absUrl("href").toHttpUrl().encodedPath
                title = card.selectFirst("b, .pc-rank-row__name")!!.text()
                thumbnail_url = card.selectFirst("img")?.absUrl("src")
            }
        }
        val hasNextPage = document.selectFirst("a.next.pc-page") != null
        return AnimesPage((catalog + ranking).distinctBy { it.url }, hasNextPage)
    }

    override fun parseDetails(document: Document) = SAnime.create().apply {
        title = document.selectFirst("h1")!!.text()
        description = document.selectFirst("#details .dpx-clamp")?.text()
        val rows = document.select("#details dl > div").associate {
            it.selectFirst("dt")?.text().orEmpty() to it.selectFirst("dd")?.text().orEmpty()
        }
        genre = rows["Géneros"]
        author = rows["Creador"]
        artist = document.select("#cast .dpx-person__name").take(4).joinToString { it.text() }
    }

    override fun parseEpisodes(document: Document, animePath: String): List<SEpisode> {
        val tiles = document.select("a.pc-epg__tile[href]").distinctBy { it.attr("href") }
        val hasSeasons = document.select("[data-pc-season]").size > 1
        return tiles.mapNotNull { tile ->
            val (season, number) = EPISODE_REGEX.find(tile.attr("href"))?.destructured ?: return@mapNotNull null
            val label = "Episodio $number"
            val episodeTitle = tile.attr("title").substringAfter(" · ", "").takeIf { it.isNotBlank() && it != label }
            SEpisode.create().apply {
                url = tile.absUrl("href").toHttpUrl().encodedPath
                name = listOfNotNull("T$season".takeIf { hasSeasons }, label, episodeTitle).joinToString(" · ")
                episode_number = number.toFloat()
            }
        }.reversed()
    }

    // Each option's embed is only known after asking PLAYER_PATH, which happens when the hoster is opened.
    override fun parseHosters(document: Document): List<Hoster> = document.select("ul[data-lang-panel]").flatMap { panel ->
        val language = when (val code = panel.attr("data-lang-panel")) {
            "mx" -> "LAT"
            "es" -> "CAST"
            "kr" -> "SUB"
            else -> code.uppercase()
        }
        panel.select("li.dooplay_player_option").map { option ->
            val playerUrl = "$url$PLAYER_PATH".toHttpUrl().newBuilder()
                .addQueryParameter("action", "doo_player_ajax")
                .addQueryParameter("post", option.attr("data-post"))
                .addQueryParameter("nume", option.attr("data-nume"))
                .addQueryParameter("type", option.attr("data-type"))
                .build()
            Hoster(
                hosterUrl = playerUrl.toString(),
                hosterName = "$language ${serverLabel(option.selectFirst(".server")?.text().orEmpty())}",
            )
        }
    }

    private val GENRES = arrayOf(
        "Todos" to "",
        "Acción" to "accion",
        "Acción y aventura" to "action-adventure",
        "Animación" to "animacion",
        "Boys Love" to "boys-love",
        "Ciencia ficción y fantasía" to "sci-fi-fantasy",
        "Comedia" to "comedia",
        "Crimen" to "crimen",
        "Deporte" to "deporte",
        "Drama" to "drama",
        "Erótico" to "erotico",
        "Escolar" to "escolar",
        "Familia" to "familia",
        "Fantasía" to "fantasia",
        "Girls Love" to "girls-love",
        "Guerra y política" to "war-politics",
        "Histórico" to "historico",
        "Melodrama" to "melodrama",
        "Misterio" to "misterio",
        "Música" to "musica",
        "Romance" to "romance",
        "Sobrenatural" to "sobrenatural",
        "Suspenso" to "suspenso",
        "Terror" to "terror",
        "Vida" to "vida",
        "Xianxia" to "xianxia",
    )
}
