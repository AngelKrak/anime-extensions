package eu.kanade.tachiyomi.animeextension.es.doramedplay

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import keiyoushi.source.model.HomeSection
import keiyoushi.utils.firstInstanceOrNull

object DoramedPlayFilters {
    fun filterList(): AnimeFilterList = AnimeFilterList(
        AnimeFilter.Header("El Top 10 ignora los demás filtros y la búsqueda por texto"),
        SectionFilter(),
        TypeFilter(),
        SortFilter(),
        GenreFilter(),
    )

    fun homeSections() = listOf(
        homeSection("En emisión", type = "tvshows", genre = "emision"),
        homeSection("Top 10 series", section = "tvshows"),
        homeSection("Top 10 películas", section = "movies"),
        homeSection("Doramas recientes", type = "tvshows"),
        homeSection("Películas", type = "movies"),
        homeSection("Romance", genre = "romance"),
        homeSection("Comedia", genre = "comedia"),
        homeSection("Drama", genre = "drama"),
    )

    /** The kind of title of the Top 10 chosen on the home page, or `null` to browse the catalog. */
    fun topTenType(filters: AnimeFilterList): String? = filters.firstInstanceOrNull<SectionFilter>()?.value?.ifEmpty { null }

    fun catalogQuery(filters: AnimeFilterList) = CatalogQuery(
        type = filters.firstInstanceOrNull<TypeFilter>()?.value.orEmpty(),
        order = filters.firstInstanceOrNull<SortFilter>()?.value ?: ORDER_RECENT,
        genre = filters.firstInstanceOrNull<GenreFilter>()?.value.orEmpty(),
    )

    private fun homeSection(name: String, section: String = "", type: String = "", genre: String = ""): HomeSection {
        val filters = filterList()
        filters.firstInstanceOrNull<SectionFilter>()?.select(section)
        filters.firstInstanceOrNull<TypeFilter>()?.select(type)
        filters.firstInstanceOrNull<GenreFilter>()?.select(genre)
        return HomeSection(name, filters)
    }

    private open class UriPartFilter(name: String, private val options: Array<Pair<String, String>>) : AnimeFilter.Select<String>(name, options.map { it.first }.toTypedArray()) {
        val value get() = options[state].second

        fun select(value: String) {
            state = options.indexOfFirst { it.second == value }.coerceAtLeast(0)
        }
    }

    private class SectionFilter :
        UriPartFilter(
            "Sección",
            arrayOf(
                "Catálogo" to "",
                "Top 10 series" to "tvshows",
                "Top 10 películas" to "movies",
            ),
        )

    private class TypeFilter :
        UriPartFilter(
            "Tipo",
            arrayOf(
                "Todos" to "",
                "Doramas" to "tvshows",
                "Películas" to "movies",
            ),
        )

    private class SortFilter :
        UriPartFilter(
            "Orden",
            arrayOf(
                "Más recientes" to ORDER_RECENT,
                "Más populares" to ORDER_POPULAR,
                "Título A-Z" to "title",
            ),
        )

    private class GenreFilter :
        UriPartFilter(
            "Género",
            arrayOf(
                "Todos" to "",
                "Acción" to "accion",
                "Action" to "action",
                "Action & Adventure" to "action-adventure",
                "Adventure" to "adventure",
                "Animación" to "animacion",
                "Aventura" to "aventura",
                "Bélica" to "belica",
                "Ciencia ficción" to "ciencia-ficcion",
                "Comedia" to "comedia",
                "Comedy" to "comedy",
                "Crime" to "crime",
                "Crimen" to "crimen",
                "Documental" to "documental",
                "Doramed" to "doramed",
                "Drama" to "drama",
                "En emisión" to "emision",
                "Familia" to "familia",
                "Fantasía" to "fantasia",
                "Historia" to "historia",
                "History" to "history",
                "Misterio" to "misterio",
                "Música" to "musica",
                "Mystery" to "mystery",
                "Reality" to "reality",
                "Romance" to "romance",
                "Sci-Fi & Fantasy" to "sci-fi-fantasy",
                "Science Fiction" to "science-fiction",
                "Soap" to "soap",
                "Suspense" to "suspense",
                "Terror" to "terror",
                "War & Politics" to "war-politics",
            ),
        )

    const val ORDER_RECENT = "recent"
    const val ORDER_POPULAR = "popular"
}

class CatalogQuery(
    val type: String = "",
    val order: String,
    val genre: String = "",
)
