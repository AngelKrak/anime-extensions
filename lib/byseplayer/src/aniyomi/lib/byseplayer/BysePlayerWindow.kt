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

/** Byse's web player in a window of its own, where the viewer presses play to pass the check. */
internal object BysePlayerWindow {
    // Only for a window that dies without answering: closing it always sends a reply
    private const val VIEWER_TIMEOUT_MS = 15 * 60_000L

    /**
     * @return [video] with the link the player got, or null if the viewer closed it.
     * @throws IllegalStateException if the player can't be shown.
     */
    suspend fun play(video: Video, url: String, referer: String?): Video? {
        check(isAppOnScreen()) { "Byse necesita que pulses play con la app abierta" }

        val answer = CompletableDeferred<Bundle>()
        val receiver = Handler(Looper.getMainLooper()) { message -> answer.complete(message.data) }
        val player = Intent()
            .setClassName(extensionPackage(), BysePlayerActivity::class.java.name)
            // NO_USER_ACTION keeps the app's player from going into picture-in-picture
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra(BysePlayerActivity.EXTRA_URL, url)
            .putExtra(BysePlayerActivity.EXTRA_REFERER, referer)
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
        val playlistUrl = playlist.getString(BysePlayerActivity.KEY_PLAYLIST_URL) ?: return null
        val headers = Headers.Builder().apply {
            BysePlayerActivity.PLAYBACK_HEADERS.forEach { name -> playlist.getString(name)?.let { set(name, it) } }
        }.build()
        return video.copy(videoUrl = playlistUrl, headers = headers, initialized = true)
    }

    // Every extension with Byse has this window, so the one that loaded this class is told by its APK
    private fun extensionPackage(): String {
        val loadedFrom = BysePlayerActivity::class.java.classLoader.toString()
        return applicationContext.packageManager
            .queryIntentActivities(Intent(BysePlayerActivity.ACTION_PLAY), 0)
            .firstOrNull { it.activityInfo.applicationInfo.sourceDir in loadedFrom }
            ?.activityInfo?.packageName
            ?: error("Byse necesita la extensión instalada en el sistema")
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
}
