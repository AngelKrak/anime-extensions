package aniyomi.lib.mediafireextractor

import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import keiyoushi.utils.useAsJsoup
import okhttp3.Headers
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document

/** Resolves MediaFire file pages to the direct link of the file. */
class MediaFireExtractor(private val client: OkHttpClient, private val headers: Headers) {

    suspend fun videosFromUrl(url: String, prefix: String = ""): List<Video> {
        val buttonUrl = fetchPage(url).selectFirst("a#downloadButton")?.absUrl("href").orEmpty()
        val fileUrl = when {
            buttonUrl.isEmpty() -> null
            // Some files go through a second page, which redirects to the file with a script
            "dkey=" in buttonUrl -> REDIRECT_REGEX.find(fetchPage(buttonUrl).html())?.groupValues?.get(1)
            else -> buttonUrl
        } ?: return emptyList()
        return listOf(Video(videoUrl = fileUrl, videoTitle = "${prefix}MediaFire"))
    }

    private suspend fun fetchPage(url: String): Document = client.newCall(GET(url, headers)).awaitSuccess().useAsJsoup()

    private companion object {
        val REDIRECT_REGEX = Regex("""window\.location\.href\s*=\s*'(https://download[^']+)'""")
    }
}
