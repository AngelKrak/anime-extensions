package eu.kanade.tachiyomi.animeextension.pt.animexhd

import android.annotation.SuppressLint
import android.app.Application
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import keiyoushi.utils.parseAs
import okhttp3.Headers.Companion.headersOf
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Reads the site's pages from a WebView when Cloudflare challenges them.
 *
 * Normal requests work while the clearance earned in the app's WebView lasts. When Cloudflare refuses one, the page is
 * opened in a hidden WebView, in case the check passes on its own. One that needs the user is left to the app.
 */
internal class WebViewPageInterceptor(private val siteHost: () -> String) : Interceptor {
    private val handler = Handler(Looper.getMainLooper())

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        val isChallenged = request.method == "GET" &&
            request.url.host == siteHost() &&
            response.header("cf-mitigated") == "challenge"
        if (!isChallenged) return response

        val page = loadPage(request) ?: return response
        return response.newBuilder()
            .code(page.code)
            .message("")
            .headers(headersOf())
            .body(page.html.toResponseBody("text/html; charset=utf-8".toMediaType()))
            .build()
            .also { response.close() }
    }

    private class Page(val code: Int, val html: String)

    @SuppressLint("SetJavaScriptEnabled")
    private fun loadPage(request: Request): Page? {
        val latch = CountDownLatch(1)
        var page: Page? = null
        var webView: WebView? = null

        handler.post {
            webView = WebView(Injekt.get<Application>()).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.blockNetworkImage = true
                request.header("User-Agent")?.let { settings.userAgentString = it }
                webViewClient = object : WebViewClient() {
                    private var code = 200

                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                        code = 200
                    }

                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                        if (request.isForMainFrame) code = errorResponse.statusCode
                    }

                    // The ads and the embedded player aren't needed to read the page
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val host = request.url.host.orEmpty()
                        val isAllowed = host == siteHost() || host == CHALLENGE_HOST || request.url.scheme !in WEB_SCHEMES
                        return if (isAllowed) null else WebResourceResponse("text/plain", "utf-8", "".byteInputStream())
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        view.evaluateJavascript(PAGE_SCRIPT) { result ->
                            // The challenge page has no content; the site's page loads after it's passed
                            val html = result?.parseAs<String?>() ?: return@evaluateJavascript
                            page = Page(code, html)
                            latch.countDown()
                        }
                    }
                }
                loadUrl(request.url.toString())
            }
        }

        latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        handler.post {
            webView?.stopLoading()
            webView?.destroy()
        }
        return page
    }

    private companion object {
        const val TIMEOUT_SECONDS = 25L
        const val CHALLENGE_HOST = "challenges.cloudflare.com"
        const val PAGE_SCRIPT = "window._cf_chl_opt ? null : document.documentElement.outerHTML"
        val WEB_SCHEMES = listOf("http", "https")
    }
}
