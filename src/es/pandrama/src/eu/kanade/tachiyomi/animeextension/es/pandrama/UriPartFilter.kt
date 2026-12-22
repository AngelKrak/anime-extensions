package eu.kanade.tachiyomi.animeextension.es.pandrama

import eu.kanade.tachiyomi.animesource.model.AnimeFilter

internal class UriPartFilter(
    displayName: String,
    private val options: Array<Pair<String, String>>,
    val parameter: String = "",
) : AnimeFilter.Select<String>(displayName, options.map { it.first }.toTypedArray()) {
    fun toUriPart() = options[state].second
}
