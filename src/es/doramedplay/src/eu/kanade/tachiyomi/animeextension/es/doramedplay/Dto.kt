package eu.kanade.tachiyomi.animeextension.es.doramedplay

import kotlinx.serialization.Serializable

/** `DMP_PLAYBACK`, the player configuration embedded in an episode or movie the visitor may watch. */
@Serializable
class PlaybackDto(
    val postId: String,
    val sources: List<PlaybackSourceDto>,
    val doramedPlayer: PlayerApiDto? = null,
)

@Serializable
class PlaybackSourceDto(
    val index: Int,
    val name: String,
    val language: String = "",
    val type: String,
    val provider: String,
    val value: String,
)

@Serializable
class PlayerApiDto(
    val endpoint: String,
    val nonce: String,
)

/** What is needed to ask the site for a link to its own player. */
@Serializable
class DoramedTicketDto(
    val api: PlayerApiDto,
    val request: PlayerLinkRequestDto,
)

@Serializable
class PlayerLinkRequestDto(
    val postId: String,
    val index: Int,
)

@Serializable
class PlayerLinkDto(val url: String)

@Serializable
class PlayerSessionDto(val session: String)
