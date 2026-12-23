package eu.kanade.tachiyomi.animeextension.es.tudorama

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import keiyoushi.source.model.HomeSection
import keiyoushi.utils.firstInstanceOrNull

object Filters {
    const val SERIES = "genero/series"
    const val AIRING = "genero/emision"

    private val CATEGORIES = arrayOf(
        "K-Dramas" to SERIES,
        "C-Dramas" to "genero/cdrama",
        "J-Dramas" to "genero/jdrama",
        "Reality shows" to "genero/reality-show",
        "Películas" to "genero/peliculas",
        "En emisión" to AIRING,
        "Español latino" to "genero/espanol-latino",
        "Sub español" to "genero/sub-espanol",
        "Próximamente" to "genero/proximamente",
    )

    private val GENRES = arrayOf(
        "Todos" to "",
        "Acción" to "genres/action",
        "Aventura" to "genres/adventure",
        "Comedia" to "genres/comedia",
        "Crimen" to "genres/crimen",
        "Drama" to "genres/drama",
        "Familia" to "genres/familia",
        "Fantasía" to "genres/fantasia",
        "Fantasy" to "genres/fantasy",
        "Terror" to "genres/terror",
    )

    private class CategoryFilter : PathFilter("Categoría", CATEGORIES)

    private class GenreFilter : PathFilter("Género (tiene prioridad)", GENRES)

    private open class PathFilter(name: String, private val options: Array<Pair<String, String>>) : AnimeFilter.Select<String>(name, options.map { it.first }.toTypedArray()) {
        val path get() = options[state].second

        fun select(path: String) {
            state = options.indexOfFirst { it.second == path }
        }
    }

    fun filterList() = AnimeFilterList(
        AnimeFilter.Header("La búsqueda por texto ignora los filtros"),
        CategoryFilter(),
        GenreFilter(),
    )

    fun listingPath(filters: AnimeFilterList): String = filters.firstInstanceOrNull<GenreFilter>()?.path?.ifEmpty { null }
        ?: filters.firstInstanceOrNull<CategoryFilter>()?.path
        ?: SERIES

    fun homeSections() = listOf(
        "Películas" to "genero/peliculas",
        "Español latino" to "genero/espanol-latino",
        "C-Dramas" to "genero/cdrama",
        "J-Dramas" to "genero/jdrama",
        "Reality shows" to "genero/reality-show",
    ).map { (name, path) ->
        val filters = filterList()
        filters.firstInstanceOrNull<CategoryFilter>()!!.select(path)
        HomeSection(name, filters)
    }
}
