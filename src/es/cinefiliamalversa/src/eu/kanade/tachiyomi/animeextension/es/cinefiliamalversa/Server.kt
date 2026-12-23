package eu.kanade.tachiyomi.animeextension.es.cinefiliamalversa

import okhttp3.HttpUrl

enum class Server(val label: String) {
    OKRU("Okru"),
    VIDHIDE("VidHide"),
    BYSE("Byse"),
    ;

    companion object {
        private val VIDHIDE_HOSTS = Regex("""morencius|minochinos|dintezuvio|dingtezuni|callistanise|vidhide|filelions""")
        private val BYSE_HOSTS = Regex("""filemoon|byse""")

        /** The server behind a link in the text of a topic, or null when no extractor reads its host. */
        fun ofLink(url: HttpUrl): Server? = when {
            VIDHIDE_HOSTS.containsMatchIn(url.host) -> VIDHIDE
            BYSE_HOSTS.containsMatchIn(url.host) -> BYSE
            else -> null
        }
    }
}
