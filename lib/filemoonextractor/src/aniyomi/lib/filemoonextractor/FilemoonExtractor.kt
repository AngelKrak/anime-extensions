package aniyomi.lib.filemoonextractor

import aniyomi.lib.byseplayer.BysePlayer
import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.Headers
import okhttp3.OkHttpClient

class FilemoonExtractor(client: OkHttpClient) {
    private val player by lazy { BysePlayer(client) }

    fun videosFromUrl(
        url: String,
        prefix: String = "Filemoon - ",
        headers: Headers? = null,
        referer: String? = null,
    ): List<Video> = player.videosFromUrl(url, prefix, headers, referer)
}
