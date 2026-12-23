package eu.kanade.tachiyomi.animeextension.es.tudorama

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class EpisodesResponse(
    val success: Boolean,
    val data: EpisodesPage? = null,
)

@Serializable
class EpisodesPage(
    val results: List<EpisodeDto>,
    val hasMore: Boolean = false,
)

@Serializable
class EpisodeDto(
    @SerialName("season_number") private val seasonNumber: Int,
    @SerialName("episode_number") private val episodeNumber: Int,
    private val permalink: String,
    private val title: String? = null,
) {
    fun toEpisode() = Episode(seasonNumber, episodeNumber, title, permalink)
}

/** A streaming server or download, as returned by the theme's `admin-ajax.php` actions. */
@Serializable
class LinkDto(
    private val name: String? = null,
    private val server: String? = null,
    private val url: String? = null,
    private val link: String? = null,
    private val type: String? = null,
    private val lang: String? = null,
) {
    fun toPlayerLink(): PlayerLink? {
        val address = (link ?: url)?.takeIf { it.startsWith("http") } ?: return null
        val label = name ?: server.orEmpty()
        return PlayerLink(Server.unwrap(address, label), Language.from(lang, label), type == "direct" || type == "video")
    }
}
