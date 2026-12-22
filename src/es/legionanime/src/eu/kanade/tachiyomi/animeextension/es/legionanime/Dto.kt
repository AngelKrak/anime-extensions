package eu.kanade.tachiyomi.animeextension.es.legionanime

import kotlinx.serialization.Serializable

@Serializable
class EpisodeLinksDto(val response: EpisodePlayersDto)

@Serializable
class EpisodePlayersDto(val players: List<PlayerDto>)

@Serializable
class PlayerDto(private val name: String) {
    /** The API sends the link after a "X-" mark, reversed unless the mark is "F-". Some links carry a stray "url=". */
    val url: String
        get() {
            val link = name.substringAfter("-")
            return (if (name.startsWith("F-")) link else link.reversed()).removePrefix("url=")
        }
}
