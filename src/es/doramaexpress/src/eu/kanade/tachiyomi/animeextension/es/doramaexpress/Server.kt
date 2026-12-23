package eu.kanade.tachiyomi.animeextension.es.doramaexpress

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Hosts the app can play, matched against the embed's domain. The others only open as a web page:
 * peestream and embedorigin encrypt their streams, and vixeo builds them in a scripted player.
 */
enum class Server(val label: String, private val domains: List<String>) {
    OKRU("Ok.ru", listOf("ok.ru")),
    VK("VK", listOf("vkvideo.ru", "vk.com")),
    VOE("Voe", listOf("voe.sx")),
    BYSE("Filemoon", listOf("byse.sx", "bysevepoin.com")),
    STREAMWISH("StreamHg", listOf("hglink.to", "hanerix.com", "playerwish.com", "obeywish.com")),
    VIDHIDE("Earnvid", listOf("morencius.com", "dingtezuni.com", "callistanise.com", "minochinos.com", "dhtpre.com")),
    DOOD("Doodstream", listOf("dsvplay.com", "playmogo.com", "do0od.com", "dood.la")),
    ABYSS("Abyss", listOf("abyssplayer.com", "short.icu")),
    LULU("Lulu", listOf("luluvdo.com", "lulustream.com", "luluvido.com", "luluvid.com")),
    MIXDROP("Mixdrop", listOf("mxdrop.to", "mixdrop.ag", "m1xdrop.bz")),
    UQLOAD("Uqload", listOf("uqload.cx", "uqload.net", "uqload.is")),
    VIDGUARD("Vidguard", listOf("listeamed.net")),
    STREAMTAPE("StreamTape", listOf("streamtape.com")),
    ;

    companion object {
        fun fromUrl(url: String): Server? {
            val host = url.toHttpUrlOrNull()?.host ?: return null
            return entries.firstOrNull { server -> server.domains.any { host == it || host.endsWith(".$it") } }
        }
    }
}
