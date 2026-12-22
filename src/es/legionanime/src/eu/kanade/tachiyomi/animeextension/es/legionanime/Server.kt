package eu.kanade.tachiyomi.animeextension.es.legionanime

/**
 * Video servers the extension can play, matched by a text found in the link and listed in the order they are offered.
 *
 * The API also returns Sendvid, which answers every link with a "temporarily unavailable" clip, and playmogo.com
 * (DoodStream), which is behind Cloudflare. Both are left out.
 */
enum class Server(val label: String, private vararg val markers: String) {
    BYSE("Byse", "://byse"),
    MP4UPLOAD("Mp4Upload", "mp4upload"),
    YOURUPLOAD("YourUpload", "yourupload"),
    OKRU("Okru", "ok.ru"),
    UQLOAD("Uqload", "uqload"),
    MEGA("Mega", "://mega.nz", "://mega.co.nz"),
    STREAMTAPE("Streamtape", "streamtape"),
    MEDIAFIRE("MediaFire", "mediafire"),
    MAILRU("Mail.ru", "my.mail.ru"),
    GOOGLE_DRIVE("Google Drive", "drive.google.com"),
    TIOANIME("TioAnime", "tioanime"),
    DOOD("DoodStream", "dood"),
    DESU("Desu", "jkanime"),
    AMAZON("Amazon", "/stream/amz.php?"),
    VIDEOFLV("VideoFLV", "flvvideo"),
    ANIMECEN("AnimeCen", "cdnlat4animecen"),

    // Last because many of its files time out. playnixes.com is one of its domains.
    STREAMWISH("StreamWish", "streamwish", "playnixes"),
    ;

    companion object {
        fun from(url: String): Server? {
            if (!url.startsWith("http")) return null
            return entries.firstOrNull { server -> server.markers.any { it in url } }
        }
    }
}
