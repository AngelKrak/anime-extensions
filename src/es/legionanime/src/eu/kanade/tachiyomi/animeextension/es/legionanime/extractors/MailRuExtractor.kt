package eu.kanade.tachiyomi.animeextension.es.legionanime.extractors

import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import keiyoushi.utils.parseAs
import kotlinx.serialization.Serializable
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

class MailRuExtractor(private val client: OkHttpClient, private val headers: Headers) {

    suspend fun videosFromUrl(url: String): List<Video> {
        val videoId = url.toHttpUrl().pathSegments.last()
        val metadata = client.newCall(GET("https://my.mail.ru/+/video/meta/$videoId", headers)).awaitSuccess().parseAs<MetadataDto>()
        return metadata.videos.map { Video(videoUrl = "https:${it.url}", videoTitle = "Mail.ru:${it.key}", headers = headers) }
    }

    @Serializable
    private class MetadataDto(val videos: List<FileDto>)

    @Serializable
    private class FileDto(val key: String, val url: String)
}
