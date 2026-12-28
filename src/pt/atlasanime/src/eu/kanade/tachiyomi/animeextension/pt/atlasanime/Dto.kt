package eu.kanade.tachiyomi.animeextension.pt.atlasanime

import eu.kanade.tachiyomi.animesource.model.SAnime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
class HomeDto(val sections: List<SectionDto>)

@Serializable
class SectionDto(
    val key: String,
    val items: List<TitleDto>,
)

@Serializable
class SearchDto(
    val items: List<TitleDto>,
    val total: Int,
)

/** A title of the home page, the search or the details page; `id` is a string only in the first one. */
@Serializable
class TitleDto(
    private val id: JsonPrimitive,
    private val title: String,
    private val poster: String? = null,
    private val art: String? = null,
    private val year: Int? = null,
    private val genres: List<String> = emptyList(),
) {
    // The search also returns titles of another catalog, whose ids have a prefix and no details page.
    val hasPage get() = id.content.all(Char::isDigit)

    fun toSAnime() = SAnime.create().apply {
        url = "/anime/${id.content}"
        title = this@TitleDto.title
        thumbnail_url = poster ?: art?.let { "https://cdn.myanimelist.net/images/anime/${it}l.jpg" }
        genre = genres.joinToString().ifEmpty { null }
    }

    val yearText get() = year?.let { "Ano: $it" }
}

@Serializable
class EpisodesDto(private val episodes: Map<String, JsonPrimitive>) {
    /** Audio of each episode by number, or by "filme" in movies. */
    val audioByKey get() = episodes.mapValues { it.value.contentOrNull }
}

@Serializable
class SourcesDto(val sources: List<SourceDto>)

@Serializable
class SourceDto(
    val kind: String,
    val src: String,
    private val label: String? = null,
    private val edition: String? = null,
    private val machineTranslated: Boolean = false,
) {
    val name get() = buildString {
        append(label ?: "Atlasanime")
        when (edition) {
            "dub-br" -> append(" - Dublado")
            "sub-br" -> append(" - Legendado")
            "sub-pt" -> append(" - Legendado (PT)")
            "original" -> append(" - Original")
        }
        if (machineTranslated) append(" (tradução automática)")
    }
}
