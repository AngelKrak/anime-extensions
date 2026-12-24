package eu.kanade.tachiyomi.animeextension.pt.animexhd

import android.annotation.SuppressLint
import android.app.Application
import android.graphics.Bitmap
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import aniyomi.lib.playlistutils.PlaylistUtils
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import keiyoushi.utils.parseAs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import okhttp3.Headers
import okhttp3.OkHttpClient
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Opens VidRift in a WebView, the only client its API answers, and takes the playlist its player loads. */
internal class VidriftExtractor(client: OkHttpClient, private val headers: Headers) {
    private val playlistUtils = PlaylistUtils(client, headers)

    suspend fun videosFromUrl(url: String, prefix: String): List<Video> {
        val stream = findStream(url) ?: return emptyList()
        return withContext(Dispatchers.IO) {
            playlistUtils.extractFromHls(
                stream.playlistUrl,
                referer = PLAYER_URL,
                videoNameGen = { "$prefix$it" },
                subtitleList = stream.subtitles.map { Track(it.url, it.label) },
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun findStream(url: String): Stream? = withContext(Dispatchers.Main) {
        val stream = CompletableDeferred<Stream>()
        val webView = WebView(Injekt.get<Application>()).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            headers["User-Agent"]?.let { settings.userAgentString = it }
            addJavascriptInterface(StreamListener(stream), BRIDGE)
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) = view.evaluateJavascript(LISTEN_SCRIPT, null)
            }
            loadUrl(url, mapOf("Referer" to headers["Referer"].orEmpty()))
        }
        try {
            withTimeoutOrNull(TIMEOUT_MILLIS) { stream.await() }
        } finally {
            webView.stopLoading()
            webView.destroy()
        }
    }

    private class Stream(val playlistUrl: String, val subtitles: List<Subtitle>)

    @Serializable private class Subtitle(val url: String, val label: String)

    private class StreamListener(private val stream: CompletableDeferred<Stream>) {
        @JavascriptInterface
        fun onPlaylist(url: String, subtitles: String) {
            stream.complete(Stream(url, subtitles.parseAs()))
        }
    }

    private companion object {
        const val PLAYER_URL = "https://embed.vidrift.net/"
        const val BRIDGE = "PlaylistBridge"
        const val TIMEOUT_MILLIS = 30_000L

        // The page tries its sources in turn: only the one hls.js manages to read is reported
        const val LISTEN_SCRIPT = """
            const pageFetch = window.fetch;
            let subtitles = [];
            window.fetch = async (url, options) => {
                const response = await pageFetch(url, options);
                if (String(url).startsWith('/api/source/')) {
                    response.clone().json().then((source) => { subtitles = source.subtitles || []; }).catch(() => {});
                }
                return response;
            };
            (function listen() {
                if (!window.Hls) return setTimeout(listen, 20);
                const attachMedia = Hls.prototype.attachMedia;
                Hls.prototype.attachMedia = function (media) {
                    this.on(Hls.Events.MANIFEST_PARSED, () => $BRIDGE.onPlaylist(this.url, JSON.stringify(subtitles)));
                    return attachMedia.call(this, media);
                };
            })();
        """
    }
}
