package aniyomi.lib.byseaccess

import android.util.Log
import keiyoushi.utils.parseAs
import keiyoushi.utils.toJsonRequestBody
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request

internal const val BYSE_TAG = "ByseAccess"

internal class ByseHttpException(val code: Int, message: String) : IllegalStateException(message)

/**
 * Blocking JSON POST that parses the response as [ResponseT].
 * Throws [ByseHttpException] when the server answers with a non-2xx status.
 */
internal inline fun <reified RequestT, reified ResponseT> OkHttpClient.postJson(
    url: String,
    headers: Headers,
    body: RequestT,
    label: String,
): ResponseT {
    val request = Request.Builder()
        .url(url)
        .headers(headers)
        .post(body.toJsonRequestBody())
        .build()
    return newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
            val detail = response.body.string().take(200)
            throw ByseHttpException(response.code, "$label: HTTP ${response.code} $detail")
        }
        response.parseAs<ResponseT>()
    }
}

internal fun logDebug(message: String) = Log.d(BYSE_TAG, message)

internal fun logWarn(message: String) = Log.w(BYSE_TAG, message)

internal fun logError(message: String, error: Throwable? = null) {
    if (error == null) Log.e(BYSE_TAG, message) else Log.e(BYSE_TAG, message, error)
}
