package keiyoushi.source

import eu.kanade.tachiyomi.animesource.model.Video

/**
 * Last resort of an extractor lib for a video it couldn't get a link for: the lib lists the video
 * unresolved, and every base source class asks [resolve] for it right before playing.
 */
interface VideoFallback {
    fun handles(video: Video): Boolean

    /** @return the playable video, or null if there is none. */
    suspend fun resolve(video: Video): Video?

    companion object {
        // Looked up by name: core can't depend on lib/byseplayer, and the app may ask for a video it
        // cached in an earlier run, before any extractor exists to register itself
        private val installed: VideoFallback? by lazy {
            runCatching {
                Class.forName("aniyomi.lib.byseplayer.ByseFallback", true, VideoFallback::class.java.classLoader)
                    .getDeclaredConstructor()
                    .newInstance() as VideoFallback
            }.getOrNull()
        }

        /** Resolves [video] with the fallback it belongs to, or else with [default]. */
        suspend fun resolve(video: Video, default: suspend (Video) -> Video?): Video? {
            val fallback = installed?.takeIf { !video.initialized && it.handles(video) }
            return if (fallback != null) fallback.resolve(video) else default(video)
        }
    }
}
