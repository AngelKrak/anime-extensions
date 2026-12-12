package aniyomi.lib.mp4uploadextractor

import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import keiyoushi.lib.jsunpacker.JsUnpacker
import okhttp3.Headers
import okhttp3.OkHttpClient

class Mp4uploadExtractor(private val client: OkHttpClient) {
    // Retain the legacy Video constructor for extensions targeting lib 14.
    @Suppress("DEPRECATION")
    fun videosFromUrl(url: String, headers: Headers, prefix: String = "", suffix: String = ""): List<Video> {
        val newHeaders = headers.newBuilder()
            .set("referer", REFERER)
            .build()

        val doc = client.newCall(GET(url, newHeaders)).execute().asJsoup()

        // The newer player puts the file straight in its video element, without a size in the page
        doc.selectFirst("video[src]")?.attr("abs:src")?.takeIf(String::isNotBlank)?.let { videoUrl ->
            return listOf(Video(videoUrl = videoUrl, videoTitle = "${prefix}Mp4Upload$suffix", headers = newHeaders))
        }

        val script = doc.selectFirst("script:containsData(eval):containsData(p,a,c,k,e,d)")?.data()
            ?.let(JsUnpacker::unpackAndCombine)
            ?: doc.selectFirst("script:containsData(player.src)")?.data()
            ?: return emptyList()

        val videoUrl = script.substringAfter(".src(").substringBefore(")")
            .substringAfter("src:").substringAfter('"').substringBefore('"')

        val resolution = QUALITY_REGEX.find(script)?.groupValues?.let { "${it[1]}p" } ?: "Unknown resolution"
        val quality = "${prefix}Mp4Upload - $resolution$suffix"

        return listOf(Video(videoUrl = videoUrl, videoTitle = quality, headers = newHeaders))
    }

    companion object {
        private val QUALITY_REGEX by lazy { """\WHEIGHT=(\d+)""".toRegex() }
        private const val REFERER = "https://mp4upload.com/"
    }
}
