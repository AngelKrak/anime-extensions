package eu.kanade.tachiyomi.animeextension.es.doramasprincess

import aniyomi.lib.doodextractor.DoodExtractor
import aniyomi.lib.filemoonextractor.FilemoonExtractor
import aniyomi.lib.streamtapeextractor.StreamTapeExtractor
import aniyomi.lib.streamwishextractor.StreamWishExtractor
import aniyomi.lib.universalextractor.UniversalExtractor
import aniyomi.lib.vidaraextractor.VidaraExtractor
import aniyomi.lib.vidhideextractor.VidHideExtractor
import aniyomi.lib.voeextractor.VoeExtractor
import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/** Sends an embed url to the extractor of its host. */
class VideoResolver(client: OkHttpClient, private val headers: Headers) {

    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val doodExtractor by lazy { DoodExtractor(client) }
    private val vidaraExtractor by lazy { VidaraExtractor(client, headers) }
    private val filemoonExtractor by lazy { FilemoonExtractor(client) }
    private val vidHideExtractor by lazy { VidHideExtractor(client, headers) }
    private val streamTapeExtractor by lazy { StreamTapeExtractor(client) }
    private val universalExtractor by lazy { UniversalExtractor(client) }

    suspend fun videosFrom(embedUrl: String, lang: String): List<Video> {
        val url = embedUrl.toHttpUrl()
        val host = url.host
        return when {
            host.matches(VOE_HOSTS) -> voeExtractor.videosFromUrl(embedUrl, lang)

            // The site still links VidHide domains that no longer resolve; this mirror has the same ids.
            host.matches(VIDHIDE_HOSTS) -> vidHideExtractor.videosFromUrl("https://callistanise.com/v/${url.pathSegments.last()}") { "$lang VidHide - $it" }

            host.matches(STREAMWISH_HOSTS) -> streamWishExtractor.videosFromUrl(embedUrl) { "$lang StreamWish - $it" }

            host.matches(DOOD_HOSTS) -> doodExtractor.videosFromUrl(embedUrl, lang)

            host.matches(FILEMOON_HOSTS) -> filemoonExtractor.videosFromUrl(embedUrl, "$lang Filemoon - ")

            host.matches(STREAMTAPE_HOSTS) -> streamTapeExtractor.videosFromUrl(embedUrl, "$lang StreamTape")

            host.matches(VIDARA_HOSTS) -> vidaraExtractor.videosFromUrl(embedUrl) { "$lang Vidara - $it" }

            else -> universalExtractor.videosFromUrl(embedUrl, headers, prefix = "$lang ")
        }
    }

    private fun String.matches(pattern: Regex) = pattern.containsMatchIn(this)

    private companion object {
        val VOE_HOSTS = Regex("""(^|\.)voe\.""")
        val VIDHIDE_HOSTS = Regex("""vidhide|filelions|callistanise|dintezuvio|dingtezuh|morencius""")
        val STREAMWISH_HOSTS = Regex("""wish|hglink|hanerix|ghbrisk""")
        val DOOD_HOSTS = Regex("""dood|d000d|dsvplay""")
        val FILEMOON_HOSTS = Regex("""filemoon|byse""")
        val STREAMTAPE_HOSTS = Regex("""streamtape""")
        val VIDARA_HOSTS = Regex("""vidara""")
    }
}
