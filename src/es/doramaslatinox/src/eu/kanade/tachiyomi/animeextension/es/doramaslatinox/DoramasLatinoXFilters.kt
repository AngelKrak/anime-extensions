package eu.kanade.tachiyomi.animeextension.es.doramaslatinox

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import keiyoushi.source.model.HomeSection

object DoramasLatinoXFilters {
    fun filterList() = AnimeFilterList(
        AnimeFilter.Header("El sitio no combina filtros: se aplica el primero elegido"),
        AnimeFilter.Header("Se ignoran al buscar por texto"),
        SectionFilter(),
        TypeFilter(),
        CountryFilter(),
        GenreFilter(),
        NetworkFilter(),
        YearFilter(),
    )

    /** Path of the listing chosen in [filters], or null when every filter is left as is. */
    fun listingPath(filters: AnimeFilterList): String? = filters.filterIsInstance<PathFilter>()
        .firstNotNullOfOrNull { it.path.ifEmpty { null } }

    fun genreId(filters: AnimeFilterList): Int? = filters.filterIsInstance<GenreFilter>().firstOrNull()?.id

    fun homeSections() = listOf(
        homeSection("En emisión", SectionFilter(), "estado/emision"),
        homeSection("Películas", SectionFilter(), "peliculas"),
        homeSection("Audio latino", SectionFilter(), "audio/latino"),
        homeSection("Subtitulados", SectionFilter(), "audio/subtitulado"),
        homeSection("De Corea", CountryFilter(), "pais/corea-del-sur"),
        homeSection("De China", CountryFilter(), "pais/china"),
        HomeSection("Romance", AnimeFilterList(GenreFilter().select(1764))),
        homeSection("Netflix", NetworkFilter(), "network/netflix"),
    )

    private fun homeSection(name: String, filter: PathFilter, path: String) = HomeSection(name, AnimeFilterList(filter.select(path)))

    private open class PathFilter(name: String, private val options: List<Pair<String, String>>) : AnimeFilter.Select<String>(name, options.map { it.first }.toTypedArray()) {
        val path get() = options[state].second

        fun select(path: String) = apply { state = options.indexOfFirst { it.second == path }.coerceAtLeast(0) }
    }

    private fun options(prefix: String, vararg entries: Pair<String, String>) = listOf("Cualquiera" to "") + entries.map { (label, slug) -> label to "$prefix/$slug" }

    private class SectionFilter :
        PathFilter(
            "Sección",
            listOf(
                "Cualquiera" to "",
                "Tendencias" to "tendencias",
                "Series" to "series",
                "Películas" to "peliculas",
                "En emisión" to "estado/emision",
                "Completos" to "estado/completo",
                "Audio latino" to "audio/latino",
                "Subtitulados" to "audio/subtitulado",
                "Películas mejor valoradas" to "ratings",
            ),
        )

    private class TypeFilter :
        PathFilter(
            "Tipo",
            options(
                "tipo",
                "KDrama" to "kdrama",
                "CDrama" to "cdrama",
                "JDrama" to "jdrama",
                "TDrama" to "tdrama",
                "Dorama" to "dorama",
                "Drama" to "drama",
                "Serie" to "serie",
                "Miniserie" to "miniseries",
                "K-Show" to "kshow",
                "J-Show" to "jshow",
                "Mini drama coreano" to "kminidrama",
                "Drama de Singapur" to "singdrama",
                "Serie turca" to "turkishtv",
            ),
        )

    private class CountryFilter :
        PathFilter(
            "País",
            options(
                "pais",
                "Corea del Sur" to "corea-del-sur",
                "China" to "china",
                "Japón" to "japon",
                "Tailandia" to "tailandia",
                "Taiwán" to "taiwan",
                "Hong Kong" to "hong-kong",
                "Filipinas" to "filipinas",
                "Singapur" to "singapur",
                "Indonesia" to "indonesia",
                "Malasia" to "malaysia",
                "Vietnam" to "vietnamita",
                "India" to "india",
                "Turquía" to "turco",
                "Estados Unidos" to "estados-unidos",
                "Brasil" to "brasil",
            ),
        )

    // The site's genre pages answer "not found", so genres go through the WordPress API.
    private class GenreFilter :
        AnimeFilter.Select<String>(
            "Género (solo series)",
            (listOf("Cualquiera") + GENRES.map { it.first }).toTypedArray(),
        ) {
        val id get() = GENRES.getOrNull(state - 1)?.second

        fun select(id: Int) = apply { state = GENRES.indexOfFirst { it.second == id } + 1 }
    }

    private val GENRES = listOf(
        "Acción" to 61,
        "Action & Adventure" to 2903,
        "Animación" to 104,
        "Aventura" to 2344,
        "Bélica" to 3394,
        "Ciencia ficción" to 305,
        "Comedia" to 315,
        "Crimen" to 326,
        "Deportes" to 350,
        "Drama" to 372,
        "Escolar" to 2875,
        "Familia" to 402,
        "Fantasía" to 2343,
        "Guerra" to 2472,
        "Histórico" to 557,
        "Legal" to 1332,
        "Medicina" to 1420,
        "Melodrama" to 1423,
        "Misterio" to 1459,
        "Música" to 1495,
        "Política" to 1711,
        "Reality" to 1740,
        "Romance" to 1764,
        "Sci-Fi & Fantasy" to 2945,
        "Suspense" to 3002,
        "Suspenso" to 1964,
        "Terror" to 2012,
    )

    private class NetworkFilter :
        PathFilter(
            "Cadena",
            options(
                "network",
                "Netflix" to "netflix",
                "tvN" to "tvn",
                "JTBC" to "jtbc",
                "MBC" to "mbc",
                "SBS" to "sbs",
                "Disney+" to "disney",
                "KBS2" to "kbs2",
                "TVING" to "tving",
                "iQiyi" to "iqiyi",
                "Tencent Video" to "tencent-video",
                "ENA" to "ena",
                "Prime Video" to "prime-video",
                "Wavve" to "wavve",
                "Youku" to "youku",
                "ONE 31" to "one-31",
                "Mango TV" to "mango-tv",
                "Apple TV+" to "apple-tv",
                "Fuji TV" to "fuji-tv",
            ),
        )

    private class YearFilter :
        PathFilter(
            "Año",
            listOf("Cualquiera" to "") + (2026 downTo 2005).map { "$it" to "release/$it" },
        )
}
