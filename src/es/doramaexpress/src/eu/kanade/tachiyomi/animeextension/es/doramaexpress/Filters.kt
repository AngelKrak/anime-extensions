package eu.kanade.tachiyomi.animeextension.es.doramaexpress

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import keiyoushi.source.model.HomeSection
import keiyoushi.utils.firstInstance

open class UriPartFilter(name: String, private val options: Array<Pair<String, String>>) : AnimeFilter.Select<String>(name, options.map { it.first }.toTypedArray()) {
    val uriPart get() = options[state].second

    fun select(uriPart: String) {
        state = options.indexOfFirst { it.second == uriPart }
    }
}

class TypeFilter :
    UriPartFilter(
        "Tipo de contenido",
        arrayOf("Todo" to "", "Series" to "serie", "Películas" to "pelicula"),
    )

/** A site taxonomy. Only one of them can be browsed at a time. */
open class SectionFilter(name: String, options: Array<Pair<String, String>>) : UriPartFilter(name, arrayOf("<Todos>" to "") + options)

class GenreFilter :
    SectionFilter(
        "Género",
        arrayOf(
            "Acción" to "genre/accion",
            "Action & Adventure" to "genre/action-adventure",
            "Animación" to "genre/animacion",
            "Aventura" to "genre/aventura",
            "Bélica" to "genre/belica",
            "Ciencia ficción" to "genre/ciencia-ficcion",
            "Comedia" to "genre/comedia",
            "Crimen" to "genre/crimen",
            "Documental" to "genre/documental",
            "Drama" to "genre/drama",
            "Familia" to "genre/familia",
            "Fantasía" to "genre/fantasia",
            "Historia" to "genre/historia",
            "Kids" to "genre/kids",
            "Misterio" to "genre/misterio",
            "Música" to "genre/musica",
            "Reality" to "genre/reality",
            "Romance" to "genre/romance",
            "Sci-Fi & Fantasy" to "genre/sci-fi-fantasy",
            "Soap" to "genre/soap",
            "Suspenso" to "genre/suspenso",
            "Terror" to "genre/terror",
        ),
    )

class CountryFilter :
    SectionFilter(
        "País",
        arrayOf(
            "Corea del Sur" to "pais/corea-del-sur",
            "China" to "pais/china",
            "Japón" to "pais/japon",
            "Tailandia" to "pais/tailandia",
            "Taiwán" to "pais/taiwan",
            "Estados Unidos" to "pais/usa",
            "Reino Unido" to "pais/reino-unido",
            "España" to "pais/espana",
            "Francia" to "pais/francia",
        ),
    )

class ThemeFilter :
    SectionFilter(
        "Temática",
        arrayOf(
            "Amor imposible" to "tematica/amor-imposible",
            "Amor trágico" to "tematica/amor-tragico",
            "Bullying escolar" to "tematica/bullying-escolar",
            "Crecimiento personal" to "tematica/crecimiento-personal",
            "Drama legal" to "tematica/drama-legal",
            "Mafia y crimen" to "tematica/mafia-y-crimen",
            "Presión estética" to "tematica/presion-estetica",
            "Psicología oscura" to "tematica/psicologia-oscura",
            "Relaciones tóxicas" to "tematica/relaciones-toxicas",
            "Romance de oficina" to "tematica/romance-de-oficina",
            "Secretos familiares" to "tematica/secretos-familiares",
            "Thriller" to "tematica/thriller",
            "Venganza calculadora" to "tematica/venganza-calculadora",
            "Vida en prisión" to "tematica/vida-en-prision",
            "Vida en secundaria" to "tematica/vida-en-secundaria",
        ),
    )

class KindFilter :
    SectionFilter(
        "Clase",
        arrayOf(
            "Serie asiática" to "tipo/serie-asiatica",
            "Serie occidental" to "tipo/serie-occidental",
            "Película asiática" to "tipo/pelicula-asiatica",
            "Película occidental" to "tipo/pelicula-occidental",
        ),
    )

class StatusFilter :
    SectionFilter(
        "Estado",
        arrayOf(
            "En emisión" to "estado/emision",
            "Kdramas en emisión" to "estado/kdramas-en-emision",
            "Cdramas en emisión" to "estado/cdramas-en-emision",
            "Finalizado" to "estado/finalizado",
            "Estreno" to "estado/estreno",
            "Estrenada" to "estado/estrenada",
            "Pendiente" to "estado/pendiente",
            "En cartelera" to "estado/cartelera",
        ),
    )

class AudioFilter :
    SectionFilter(
        "Audio",
        arrayOf(
            "Latino" to "audios/latino",
            "Castellano" to "audios/castellano",
            "Subtitulado" to "audios/sub-espanol",
        ),
    )

class NetworkFilter :
    SectionFilter(
        "Cadena",
        arrayOf(
            "Netflix" to "network/netflix",
            "Disney+" to "network/disney",
            "Prime Video" to "network/prime-video",
            "tvN" to "network/tvn",
            "JTBC" to "network/jtbc",
            "SBS" to "network/sbs",
            "MBC" to "network/mbc",
            "KBS2" to "network/kbs2",
            "iQiyi" to "network/iqiyi",
            "Youku" to "network/youku",
            "WeTV" to "network/wetv",
            "Viu" to "network/viu",
        ),
    )

class CollectionFilter :
    SectionFilter(
        "Colección",
        arrayOf(
            "Kdramas latino" to "coleccion/kdramas-latino",
            "Boys Love" to "coleccion/boys-love",
        ),
    )

class OrderFilter :
    UriPartFilter(
        "Orden",
        arrayOf("Recientes" to "", "Populares" to "populares", "A-Z" to "az"),
    )

class YearFilter :
    UriPartFilter(
        "Año",
        arrayOf("Todos" to "") + ((2026 downTo 2002) + listOf(2000, 1997, 1983, 1981)).map { "$it" to "$it" },
    )

fun buildFilterList() = AnimeFilterList(
    TypeFilter(),
    OrderFilter(),
    YearFilter(),
    AnimeFilter.Separator(),
    AnimeFilter.Header("La búsqueda por texto ignora las secciones"),
    AnimeFilter.Header("Solo se aplica la primera sección elegida"),
    GenreFilter(),
    CountryFilter(),
    ThemeFilter(),
    KindFilter(),
    StatusFilter(),
    AudioFilter(),
    NetworkFilter(),
    CollectionFilter(),
)

fun buildHomeSections() = listOf(
    homeSection("Kdramas en emisión") { firstInstance<StatusFilter>().select("estado/kdramas-en-emision") },
    homeSection("Cdramas populares") {
        firstInstance<CountryFilter>().select("pais/china")
        firstInstance<OrderFilter>().select("populares")
    },
    homeSection("Doramas en latino") { firstInstance<AudioFilter>().select("audios/latino") },
    homeSection("Películas") { firstInstance<TypeFilter>().select("pelicula") },
)

private fun homeSection(name: String, selection: AnimeFilterList.() -> Unit) = HomeSection(name, buildFilterList().apply(selection))
