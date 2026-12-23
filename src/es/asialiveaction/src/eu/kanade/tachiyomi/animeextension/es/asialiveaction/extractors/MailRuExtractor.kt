package eu.kanade.tachiyomi.animeextension.es.asialiveaction.extractors

import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import keiyoushi.utils.bodyString
import keiyoushi.utils.parseAs
import kotlinx.serialization.Serializable
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

class MailRuExtractor(private val client: OkHttpClient, private val headers: Headers) {

    suspend fun videosFromUrl(url: String): List<Video> {
        // The embed url names the owner's album, while the metadata is addressed by an id only its page has
        val embedPage = client.newCall(GET(url, headers)).awaitSuccess().bodyString()
        val metadataPath = METADATA_URL.find(embedPage)?.groupValues?.get(1) ?: return emptyList()
        val metadataUrl = url.toHttpUrl().resolve(metadataPath) ?: return emptyList()
        val metadata = client.newCall(GET(metadataUrl, headers)).awaitSuccess().parseAs<MetadataDto>()
        return metadata.videos.map { Video(videoUrl = "https:${it.url}", videoTitle = "Mail.ru:${it.key}", headers = headers) }
    }

    @Serializable
    private class MetadataDto(val videos: List<FileDto>)

    @Serializable
    private class FileDto(val key: String, val url: String)

    private companion object {
        val METADATA_URL = Regex(""""metadataUrl"\s*:\s*"([^"]+)"""")
    }
}
