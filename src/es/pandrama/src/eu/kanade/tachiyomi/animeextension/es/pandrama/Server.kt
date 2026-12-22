package eu.kanade.tachiyomi.animeextension.es.pandrama

internal enum class Server(val label: String, vararg val hosts: String) {
    VK("Vk", "vk.com", "vkvideo.ru"),
    OKRU("Okru", "ok.ru"),
    BYSE("Byse", "byse", "filemoon"),
    VIDHIDE("VidHide", "morencius", "vidhide"),
    VIDARA("Vidara", "vidara"),
    VIDMOLY("Vidmoly", "vidmoly"),
    VIMEOS("Vimeos", "vimeos"),
    VOE("Voe", "voe"),
    LULU("Lulu", "lulu"),
    PANDRAMA("Pandrama", "pandrama"),
    ;

    companion object {
        fun from(host: String): Server? = entries.firstOrNull { server -> server.hosts.any { it in host } }
    }
}

internal fun serverLabel(host: String): String = Server.from(host)?.label ?: host
