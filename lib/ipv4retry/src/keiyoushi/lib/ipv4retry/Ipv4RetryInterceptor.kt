package keiyoushi.lib.ipv4retry

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Repeats over IPv4 the requests Cloudflare challenges. The clearance cookie only works from the
 * address that solved the challenge, and the WebView may solve it over IPv4 while OkHttp tries IPv6
 * first, so the app would keep failing right after the WebView passes.
 *
 * @param appClient the app's own client (`network.client`), whose cookies and timeouts are reused.
 */
class Ipv4RetryInterceptor(private val appClient: OkHttpClient) : Interceptor {
    // Without the app's interceptors, which would open the WebView for this same challenge
    private val ipv4Client by lazy {
        appClient.newBuilder()
            .apply { interceptors().clear() }
            .dns(::lookupIpv4)
            .build()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.header("cf-mitigated") != "challenge") return response

        val retried = ipv4Client.newCall(chain.request()).execute()
        if (retried.header("cf-mitigated") == "challenge") {
            retried.close()
            return response
        }
        response.close()
        return retried
    }

    private fun lookupIpv4(hostname: String): List<InetAddress> {
        val addresses = appClient.dns.lookup(hostname)
        return addresses.filterIsInstance<Inet4Address>().ifEmpty { addresses }
    }
}
