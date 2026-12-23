package eu.kanade.tachiyomi.animeextension.es.doramasprincess

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import keiyoushi.source.model.HomeSection
import keiyoushi.utils.firstInstance

/**
 * The site's own filter form ends in a `?filter={json}` url, which its firewall can take for an SQL
 * injection and answer with an IP ban. Only its plain section and category pages are used instead.
 */
object DoramasPrincessFilters {
    fun filterList() = AnimeFilterList(
        AnimeFilter.Header("El filtro se ignora al buscar por texto"),
        SectionFilter(),
    )

    /** Path of the listing page chosen in [filters]. */
    fun section(filters: AnimeFilterList): String = filters.firstInstance<SectionFilter>().path

    fun homeSections() = listOf(
        homeSection("Películas", "movies"),
        homeSection("Romance", "category/romance"),
        homeSection("Comedia", "category/comedy"),
        homeSection("Acción y aventura", "category/action-adventure"),
        homeSection("Misterio", "category/mystery"),
    )

    private fun homeSection(name: String, path: String) = HomeSection(name, AnimeFilterList(SectionFilter().select(path)))

    private class SectionFilter : AnimeFilter.Select<String>("Sección", SECTIONS.map { it.first }.toTypedArray()) {
        val path get() = SECTIONS[state].second

        fun select(path: String) = apply { state = SECTIONS.indexOfFirst { it.second == path } }
    }

    private val SECTIONS = listOf(
        "Series" to "series",
        "Películas" to "movies",
        "Acción" to "category/action",
        "Acción y aventura" to "category/action-adventure",
        "Animación" to "category/animation",
        "Aventura" to "category/adventure",
        "Bélica" to "category/war",
        "Bélica y política" to "category/war-politics",
        "Ciencia ficción" to "category/science-fiction",
        "Ciencia ficción y fantasía" to "category/sci-fi-fantasy",
        "Comedia" to "category/comedy",
        "Crimen" to "category/crime",
        "Documental" to "category/documentary",
        "Drama" to "category/drama",
        "Familia" to "category/family",
        "Fantasía" to "category/fantasy",
        "Historia" to "category/history",
        "Kids" to "category/kids",
        "Misterio" to "category/mystery",
        "Música" to "category/music",
        "Noticias" to "category/news",
        "Película de TV" to "category/tv-movie",
        "Reality" to "category/reality",
        "Romance" to "category/romance",
        "Soap" to "category/soap",
        "Suspenso" to "category/thriller",
        "Talk" to "category/talk",
        "Terror" to "category/horror",
        "Western" to "category/western",
    )
}
