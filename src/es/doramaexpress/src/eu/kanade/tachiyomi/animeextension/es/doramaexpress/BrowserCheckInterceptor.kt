package eu.kanade.tachiyomi.animeextension.es.doramaexpress

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * The site answers 503 with a "Verificando…" page until a browser has run its script. The user passes it
 * in the app's WebView, which shares its cookies with the client.
 */
class BrowserCheckInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.code != 503 || "<title>Verificando" !in response.peekBody(PEEK_BYTES).string()) return response

        response.close()
        throw IOException("Abre la fuente en WebView para pasar la verificación del sitio y vuelve a intentarlo")
    }

    private companion object {
        const val PEEK_BYTES = 2048L
    }
}
