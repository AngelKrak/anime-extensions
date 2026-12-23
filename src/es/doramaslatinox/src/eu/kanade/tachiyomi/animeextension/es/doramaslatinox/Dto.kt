package eu.kanade.tachiyomi.animeextension.es.doramaslatinox

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class SearchResultDto(val url: String)

@Serializable
class PostDto(val link: String)

@Serializable
class PlayerDto(@SerialName("embed_url") val embedUrl: String)

@Serializable
class ArchiveItemDto(val files: List<ArchiveFileDto> = emptyList())

@Serializable
class ArchiveFileDto(val name: String, val height: String? = null)
