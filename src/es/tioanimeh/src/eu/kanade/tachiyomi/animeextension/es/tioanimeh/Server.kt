package eu.kanade.tachiyomi.animeextension.es.tioanimeh

/**
 * Video servers the extension can play, matched by a text found in the link and listed in the order they are offered.
 *
 * The site still lists MixDrop, VidGuard, StreamSB, Mail.ru and its own Amus and Mepu players, but their links are dead.
 * Netu (hqq.tv) is left out because its player only runs in a WebView, where it can crash the whole app.
 */
enum class Server(val label: String, private val marker: String) {
    YOURUPLOAD("YourUpload", "yourupload.com"),
    VOE("Voe", "voe.sx"),
    MEGA("Mega", "mega.nz"),
    MEDIAFIRE("MediaFire", "mediafire.com"),
    OKRU("Okru", "ok.ru"),
    ;

    companion object {
        fun from(url: String): Server? = entries.firstOrNull { it.marker in url }
    }
}
