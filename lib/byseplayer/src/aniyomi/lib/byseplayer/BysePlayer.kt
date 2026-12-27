package aniyomi.lib.byseplayer

import aniyomi.lib.byseaccess.ByseAccess
import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.Headers
import okhttp3.OkHttpClient

/**
 * Gets the videos of Byse, the platform behind Filemoon. They come from [ByseAccess] without the
 * viewer doing anything; if Byse refuses that, a single video that [ByseFallback] resolves is listed.
 */
class BysePlayer(client: OkHttpClient) {
    private val access by lazy { ByseAccess(client) }

    /** @param referer page that embeds the player. */
    fun videosFromUrl(
        url: String,
        prefix: String = "",
        headers: Headers? = null,
        referer: String? = null,
    ): List<Video> = access.videosFromUrl(url, prefix, headers, referer)
        ?: listOf(ByseFallback.video(url, prefix, referer ?: headers?.get("Referer")))
}
