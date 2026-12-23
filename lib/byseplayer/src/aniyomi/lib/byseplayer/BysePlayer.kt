package aniyomi.lib.byseplayer

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Messenger
import eu.kanade.tachiyomi.animesource.model.Video
import keiyoushi.utils.applicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Headers

/**
 * Byse only hands out links after the viewer presses play in its web player, so its videos are
 * listed unresolved and [resolve] opens that player when one is about to be played.
 *
 * @param extensionPackage application ID of the extension, which owns the player window.
 */
class BysePlayer(private val extensionPackage: String) {

    /** @param referer page that embeds the player. */
    fun videosFromUrl(url: String, referer: String, prefix: String = ""): List<Video> = listOf(
        Video(
            videoTitle = "${prefix}Byse (pide pulsar play)",
            headers = Headers.headersOf("Referer", referer),
            internalData = url,
            initialized = false,
        ),
    )

    fun handles(video: Video): Boolean = !video.initialized && video.videoTitle.contains("Byse")

    /**
     * @return the playable video, or null if the viewer closed the player.
     * @throws IllegalStateException if the player can't be shown.
     */
    suspend fun resolve(video: Video): Video? {
        check(isAppOnScreen()) { "Byse necesita que pulses play con la app abierta" }

        val answer = CompletableDeferred<Bundle>()
        val receiver = Handler(Looper.getMainLooper()) { message -> answer.complete(message.data) }
        val player = Intent()
            .setClassName(extensionPackage, BysePlayerActivity::class.java.name)
            // NO_USER_ACTION keeps the app's player from going into picture-in-picture
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra(BysePlayerActivity.EXTRA_URL, video.internalData)
            .putExtra(BysePlayerActivity.EXTRA_REFERER, video.headers?.get("Referer"))
            .putExtra(BysePlayerActivity.EXTRA_REPLY_TO, Messenger(receiver))
        val appReturn = AppReturn()
        applicationContext.registerActivityLifecycleCallbacks(appReturn)
        val playlist = try {
            applicationContext.startActivity(player)
            withTimeoutOrNull(VIEWER_TIMEOUT_MS) {
                // The app's player drops the videos it gets while the window still covers it
                answer.await().also { appReturn.await() }
            }
        } catch (e: ActivityNotFoundException) {
            throw IllegalStateException("Byse necesita la extensión instalada en el sistema", e)
        } finally {
            applicationContext.unregisterActivityLifecycleCallbacks(appReturn)
        } ?: return null
        val url = playlist.getString(BysePlayerActivity.KEY_PLAYLIST_URL) ?: return null
        val headers = Headers.Builder().apply {
            BysePlayerActivity.PLAYBACK_HEADERS.forEach { name -> playlist.getString(name)?.let { set(name, it) } }
        }.build()
        return video.copy(videoUrl = url, headers = headers, initialized = true)
    }

    private fun isAppOnScreen(): Boolean {
        val process = RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
        return process.importance == RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    /** Waits for the app to be back on screen, when registered just before another app covers it. */
    private class AppReturn : Application.ActivityLifecycleCallbacks {
        private val resumed = CompletableDeferred<Unit>()

        suspend fun await() = resumed.await()

        override fun onActivityResumed(activity: Activity) {
            resumed.complete(Unit)
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private companion object {
        // Only for a window that dies without answering: closing it always sends a reply
        const val VIEWER_TIMEOUT_MS = 15 * 60_000L
    }
}
