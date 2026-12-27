package aniyomi.lib.byseplayer

import aniyomi.lib.byseaccess.ByseAccess
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.NetworkHelper
import keiyoushi.source.VideoFallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Plays the videos [BysePlayer] couldn't get a link for: tries once more on its own, then opens
 * Byse's web player. [VideoFallback] creates it by name.
 */
internal class ByseFallback : VideoFallback {
    override fun handles(video: Video): Boolean = video.internalData.startsWith(DATA_PREFIX)

    override suspend fun resolve(video: Video): Video? {
        val url = video.internalData.removePrefix(DATA_PREFIX)
        val referer = video.headers?.get("Referer")
        val found = withContext(Dispatchers.IO) {
            ByseAccess(Injekt.get<NetworkHelper>().client).videosFromUrl(url, referer = referer)
        }
        val automatic = found?.firstOrNull() ?: return BysePlayerWindow.play(video, url, referer)
        return video.copy(
            videoUrl = automatic.videoUrl,
            headers = automatic.headers,
            subtitleTracks = automatic.subtitleTracks,
            initialized = true,
        )
    }

    companion object {
        private const val DATA_PREFIX = "byse:"

        fun video(url: String, prefix: String, referer: String?) = Video(
            videoTitle = "${prefix}Byse (pide pulsar play)",
            headers = referer?.let { Headers.headersOf("Referer", it) },
            internalData = DATA_PREFIX + url,
            initialized = false,
        )
    }
}
