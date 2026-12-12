package aniyomi.lib.uqloadextractor

import aniyomi.lib.playlistutils.PlaylistUtils
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import keiyoushi.lib.autoUnpacker
import keiyoushi.utils.useAsJsoup
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document

class UqloadExtractor(private val client: OkHttpClient) {

    private val playlistUtils by lazy { PlaylistUtils(client) }

    companion object {
        const val BASE_URL = "https://uqload.is/"

        private const val EMBED_FORM_SELECTOR = "form#F1[action=/dl]"
        private val hostRegex by lazy { Regex("""https?://(?:www\.)?[^/]+/""") }
        private val packedSourceRegex by lazy { Regex(""""((?:https?:/)?/[^"]*(?:\.m3u8|\.mp4)[^"]*)"""") }
    }

    suspend fun videosFromUrl(url: String, prefix: String = ""): List<Video> {
        val fixedUrl = if (url.startsWith(BASE_URL, true)) url else url.replace(hostRegex, BASE_URL)
        val page = client.newCall(GET(fixedUrl)).awaitSuccess().useAsJsoup()
        val doc = if (page.selectFirst(EMBED_FORM_SELECTOR) != null) postEmbedForm(page) else page

        val quality = if (prefix.isNotBlank()) "${prefix.trim()} Uqload" else "Uqload"
        val videoHeaders = Headers.headersOf("Referer", fixedUrl)

        val script = doc.selectFirst("script:containsData(sources:)")?.data()
        if (script != null) {
            val videoUrl = script.substringAfter("sources: [\"").substringBefore('"')
                .takeIf(String::isNotBlank)
                ?.takeIf { it.startsWith("http") }
            if (videoUrl != null) {
                return videosFromSource(videoUrl, quality, fixedUrl, videoHeaders)
            }
        }

        val packed = doc.select("script")
            .find { it.html().contains("eval(function(p,a,c,k,e,d)") }
            ?.html()
            ?.let(::autoUnpacker)
            ?: return emptyList()

        val sources = packedSourceRegex.findAll(packed).mapNotNull { match ->
            val link = match.groupValues[1]
            when {
                link.startsWith("http") -> link
                link.startsWith("//") -> "https:$link"
                else -> BASE_URL.dropLast(1) + link
            }.takeIf { it.toHttpUrlOrNull() != null }
        }.distinct().toList()

        return sources.flatMap { videosFromSource(it, quality, fixedUrl, videoHeaders) }
            .distinctBy { it.videoUrl }
    }

    /**
     * Newer embed pages only hold a form that their script fills with the file code from the path
     * and posts to `/dl`, which answers with the player page.
     */
    private suspend fun postEmbedForm(page: Document): Document {
        val pageUrl = page.location().toHttpUrl()
        val fileCode = pageUrl.pathSegments.last().removeSuffix(".html").substringAfterLast('-')
        val form = FormBody.Builder()
            .add("op", "embed")
            .add("file_code", fileCode)
            .add("auto", "1")
            .add("referer", "")
            .build()
        val headers = Headers.headersOf("Referer", pageUrl.toString(), "Origin", "https://${pageUrl.host}")
        return client.newCall(POST("https://${pageUrl.host}/dl", headers, form)).awaitSuccess().useAsJsoup()
    }

    /**
     * Multi-quality streams are served as a single `_,l,n,h,.urlset/master.m3u8` playlist, so the
     * variants have to be extracted to expose anything more than one unlabelled entry. Falls back
     * to the master playlist itself when it cannot be read.
     */
    private fun videosFromSource(
        videoUrl: String,
        quality: String,
        referer: String,
        videoHeaders: Headers,
    ): List<Video> {
        if (!videoUrl.contains(".m3u8")) {
            return listOf(Video(videoUrl = videoUrl, videoTitle = quality, headers = videoHeaders))
        }

        return playlistUtils.extractFromHls(
            videoUrl,
            referer = referer,
            // A single-stream playlist has no resolution to report and is named "Video";
            // keep the plain label there so those entries read as they did before.
            videoNameGen = { variant -> if (variant == "Video") quality else "$quality - $variant" },
        ).ifEmpty { listOf(Video(videoUrl = videoUrl, videoTitle = quality, headers = videoHeaders)) }
    }
}
