package eu.kanade.tachiyomi.animeextension.es.cinefiliamalversa

import okhttp3.HttpUrl

enum class Server(val label: String) {
    OKRU("Okru"),
    VIDHIDE("VidHide"),
    BYSE("Byse"),

    /** A host without an extractor: its link can only be opened in the browser. */
    WEB("Navegador"),
    ;

    companion object {
        private val VIDHIDE_HOSTS = Regex("""morencius|minochinos|dintezuvio|dingtezuni|callistanise|vidhide|filelions""")
        private val BYSE_HOSTS = Regex("""filemoon|byse""")

        /** Film databases, social networks and donations, which never hold the film. */
        private val REFERENCE_HOSTS = Regex(
            """(^|\.)(ok\.ru|filmaffinity\.com|imdb\.com|wikipedia\.org|letterboxd\.com|themoviedb\.org|rottentomatoes\.com|paypal\.me|""" +
                """paypal\.com|youtube\.com|youtu\.be|facebook\.com|instagram\.com|twitter\.com|x\.com)$""",
        )

        /** The server behind a link in the text of a topic, or null when the link isn't a video. */
        fun ofLink(url: HttpUrl): Server? = when {
            REFERENCE_HOSTS.containsMatchIn(url.host) -> null
            VIDHIDE_HOSTS.containsMatchIn(url.host) -> VIDHIDE
            BYSE_HOSTS.containsMatchIn(url.host) -> BYSE
            else -> WEB
        }
    }
}
