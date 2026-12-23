package eu.kanade.tachiyomi.animeextension.es.tudorama

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class Language(val label: String) {
    LATINO("[LAT]"),
    SUBTITLED("[SUB]"),
    UNKNOWN(""),
    ;

    companion object {
        /** Servers carry a flag code (`es` is the Latin dub); downloads only say it in their name. */
        fun from(code: String?, name: String): Language = when {
            code == "es" || name.contains("lat", ignoreCase = true) -> LATINO
            code == "en" || name.contains("sub", ignoreCase = true) -> SUBTITLED
            else -> UNKNOWN
        }
    }
}

/** [embed] is the player address up to the file id. */
enum class Server(val label: String, private val hosts: List<String>, private val embed: String) {
    STREAMHG("StreamHG", listOf("hglink", "hanerix", "streamwish"), "https://hglink.to/e/"),
    FILEMOON("Filemoon", listOf("byse", "filemoon"), "https://bysesukior.com/e/"),
    EARNVIDS("EarnVids", listOf("dingtezuni", "dintezuvio", "callistanise", "vidhide"), "https://callistanise.com/v/"),
    PIXELDRAIN("PixelDrain", listOf("pixeldrain"), "https://pixeldrain.com/u/"),
    VOE("Voe", listOf("voe.sx"), "https://voe.sx/e/"),
    ABYSS("Abyss", listOf("abyssplayer"), "https://abyssplayer.com/"),
    ;

    companion object {
        fun fromUrl(url: String): Server? {
            val host = url.toHttpUrlOrNull()?.host ?: return null
            return entries.firstOrNull { server -> server.hosts.any { it in host } }
        }

        /**
         * The site hides most links behind its own pages, which take the file id and only say the server
         * in the link's [name]. Links to anything else are returned as they are.
         */
        fun unwrap(url: String, name: String): String {
            val address = url.toHttpUrlOrNull() ?: return url
            val id = address.queryParameter("id1") ?: address.queryParameter("id") ?: return url
            val server = entries.firstOrNull { name.contains(it.label, ignoreCase = true) } ?: return url
            return server.embed + id
        }
    }
}

class PlayerLink(
    val url: String,
    val language: Language,
    val isDirect: Boolean = false,
) {
    val server = Server.fromUrl(url)

    private val serverName = server?.label
        ?: url.toHttpUrlOrNull()?.host?.removePrefix("www.")?.substringBeforeLast(".").orEmpty()

    val label = "${language.label} $serverName".trim()

    /** Tells apart the site's links to one file, which may come from both the player and the downloads. */
    val fileKey: String
        get() = if (server == null) url else "$server ${playerUrl.trimEnd('/').substringAfterLast('/')}"

    /** The address the server's extractor understands, whether the site linked to the player or the download page. */
    val playerUrl: String
        get() = when (server) {
            Server.FILEMOON -> toByseEmbed()
            // The site's EarnVids domains are download pages; this mirror has the player for the same file id
            Server.EARNVIDS -> "https://callistanise.com/v/${url.substringBefore('?').trimEnd('/').substringAfterLast('/')}"
            else -> url
        }

    // A download page is /d/<id> or /d/<id>/<file name>
    private fun toByseEmbed(): String {
        val address = url.toHttpUrlOrNull() ?: return url
        if (address.pathSegments.firstOrNull() != "d") return url
        return "https://${address.host}/e/${address.pathSegments[1]}"
    }
}
