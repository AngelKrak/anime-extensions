package eu.kanade.tachiyomi.animeextension.pt.animexhd

import eu.kanade.tachiyomi.animesource.model.Video
import keiyoushi.network.get
import keiyoushi.network.post
import keiyoushi.utils.parseAs
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.OkHttpClient

/** Reads the MP4 files Superflix hosts itself. Its other servers refuse requests that don't come from a browser. */
internal class SuperflixExtractor(private val client: OkHttpClient, private val headers: Headers) {
    suspend fun videosFromUrl(url: String): List<Video> {
        // The player is only served to an iframe
        val frameHeaders = headers.newBuilder().set("Sec-Fetch-Dest", "iframe").build()
        val page = client.get(url, frameHeaders).use { response -> PlayerPage(response.request.url, response.body.string()) }
        val token = page.variable("PAGE_TOKEN") ?: return emptyList()
        val contentId = page.variable("INITIAL_CONTENT_ID") ?: return emptyList()
        val origin = "${page.url.scheme}://${page.url.host}"
        val apiHeaders = headers.newBuilder()
            .set("Referer", page.url.toString())
            .set("Origin", origin)
            .set("X-Requested-With", "XMLHttpRequest")
            .set("X-Page-Token", token)
            .build()
        // Refused unless it's opened from its own page
        val playerHeaders = frameHeaders.newBuilder().set("Referer", page.url.toString()).build()

        val optionsBody = FormBody.Builder()
            .add("contentid", contentId)
            .add("type", page.variable("CONTENT_TYPE").orEmpty())
            .add("season", page.variable("CURRENT_SEASON").orEmpty())
            .add("episode", page.variable("CURRENT_EPISODE").orEmpty())
            .add("page_token", token)
            .build()
        val options = client.post("$origin/player/bootstrap", apiHeaders, optionsBody).parseAs<ApiResponse<PlayerOptions>>().data.options

        return options.filter { it.isFile }.mapNotNull { option ->
            val sourceBody = FormBody.Builder().add("video_id", option.id.content).add("page_token", token).build()
            val source = client.post("$origin/player/source", apiHeaders, sourceBody).parseAs<ApiResponse<PlayerSource>>().data
            val player = client.get(source.videoUrl, playerHeaders).use { it.body.string() }
            val file = FILES_REGEX.find(player)?.groupValues?.get(1)?.parseAs<List<PlayerFile>>()?.firstOrNull() ?: return@mapNotNull null
            Video(videoUrl = file.src, videoTitle = "Superflix - ${option.name} ${file.label}".trim(), headers = headers)
        }
    }

    private class PlayerPage(val url: HttpUrl, private val html: String) {
        fun variable(name: String) = Regex("""var $name\s*=\s*"?([^";]*)""").find(html)?.groupValues?.get(1)?.takeIf(String::isNotEmpty)
    }

    @Serializable private class ApiResponse<T>(val data: T)

    @Serializable private class PlayerOptions(val options: List<PlayerOption> = emptyList())

    @Serializable private class PlayerOption(
        @SerialName("ID") val id: JsonPrimitive, // A number for the servers and a text for the files
        val name: String,
        @SerialName("is_file") val isFile: Boolean = false,
    )

    @Serializable private class PlayerSource(@SerialName("video_url") val videoUrl: String)

    @Serializable private class PlayerFile(val src: String, val label: String = "")

    private companion object {
        val FILES_REGEX = Regex("""var SOURCES\s*=\s*(\[.*?])\s*;""")
    }
}
