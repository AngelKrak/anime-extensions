package aniyomi.lib.byseextractor

import aniyomi.lib.byseplayer.BysePlayer
import aniyomi.lib.playlistutils.PlaylistUtils
import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.Headers
import okhttp3.OkHttpClient

class ByseExtractor(
    private val client: OkHttpClient,
    @Suppress("UNUSED_PARAMETER")
    playlistUtils: PlaylistUtils = PlaylistUtils(client),
) {
    private val player by lazy { BysePlayer(client) }

    fun videosFromUrl(url: String, prefix: String = "Byse - ", headers: Headers? = null): List<Video> = player.videosFromUrl(url, prefix, headers)
}
