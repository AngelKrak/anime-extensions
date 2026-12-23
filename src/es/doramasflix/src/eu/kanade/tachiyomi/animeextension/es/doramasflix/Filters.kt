package eu.kanade.tachiyomi.animeextension.es.doramasflix

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import keiyoushi.source.model.HomeSection

fun getDoramasflixFilters() = AnimeFilterList(
    AnimeFilter.Header("La búsqueda por texto ignora los filtros"),
    TypeFilter(),
    GenreFilter(),
    SortFilter(),
)

fun doramasflixHomeSections() = listOf(
    homeSection("Películas", Doramasflix.TYPE_MOVIES, Doramasflix.SORT_RECENT),
    homeSection("Variedades", Doramasflix.TYPE_VARIETIES, Doramasflix.SORT_RECENT),
    homeSection("Mejor valorados", Doramasflix.TYPE_DORAMAS, Doramasflix.SORT_RATING),
)

private fun homeSection(name: String, type: String, sort: String): HomeSection {
    val filters = getDoramasflixFilters()
    filters.filterIsInstance<UriPartFilter>().forEach {
        when (it) {
            is TypeFilter -> it.select(type)
            is SortFilter -> it.select(sort)
        }
    }
    return HomeSection(name, filters)
}

open class UriPartFilter(displayName: String, private val vals: Array<Pair<String, String>>) : AnimeFilter.Select<String>(displayName, vals.map { it.first }.toTypedArray()) {
    fun toUriPart() = vals[state].second

    fun select(uriPart: String) {
        state = vals.indexOfFirst { it.second == uriPart }
    }
}

class TypeFilter :
    UriPartFilter(
        "Tipo",
        arrayOf(
            "Doramas" to Doramasflix.TYPE_DORAMAS,
            "Películas" to Doramasflix.TYPE_MOVIES,
            "Variedades" to Doramasflix.TYPE_VARIETIES,
        ),
    )

class SortFilter :
    UriPartFilter(
        "Ordenar por",
        arrayOf(
            "Popularidad" to Doramasflix.SORT_POPULAR,
            "Recientes" to Doramasflix.SORT_RECENT,
            "Valoración" to Doramasflix.SORT_RATING,
            "Nombre" to "NAME_ASC",
        ),
    )

class GenreFilter :
    UriPartFilter(
        "Género",
        arrayOf(
            "Todos" to "",
            "Acción" to "accion",
            "Animación" to "animacion",
            "Aventura" to "aventura",
            "Ciencia ficción" to "ciencia-ficcion",
            "Comedia" to "comedia",
            "Crimen" to "crimen",
            "Documental" to "documental",
            "Drama" to "drama",
            "Familia" to "familia",
            "Fantasía" to "fantasia",
            "Historia" to "history",
            "Misterio" to "misterio",
            "Música" to "music",
            "Política" to "politica",
            "Reality" to "reality",
            "Romance" to "romance",
            "Terror" to "terror",
            "Thriller" to "thriller",
            "Bélica" to "war",
        ),
    )
