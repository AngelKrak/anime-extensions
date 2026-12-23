package eu.kanade.tachiyomi.animeextension.es.doramasprincess

import eu.kanade.tachiyomi.animesource.model.Hoster
import org.jsoup.nodes.Document

const val LANG_LATINO = "[LAT]"
const val LANG_SPANISH = "[CAST]"
const val LANG_SUB = "[SUB]"

/**
 * One hoster per player button of an episode or movie page. The button only holds the id which
 * `/ajax/embed` turns into the player's iframe, so that id travels in [Hoster.internalData].
 */
fun Document.toHosters(pageUrl: String): List<Hoster> = select("[data-embed].dropdown-source")
    .ifEmpty { select("a.btn-service[data-embed]") }
    .map { button ->
        val language = button.select(".language").text()
        val server = button.selectFirst(".name")?.text() ?: button.select("span").text()
        Hoster(
            hosterUrl = pageUrl,
            hosterName = "${languageTag(language)} $server".trim(),
            internalData = button.attr("data-embed"),
        )
    }

private fun languageTag(language: String): String = when {
    language.contains("latino", ignoreCase = true) -> LANG_LATINO
    language.contains("sub", ignoreCase = true) -> LANG_SUB
    language.contains("castellano", ignoreCase = true) || language.contains("español", ignoreCase = true) -> LANG_SPANISH
    else -> language
}
