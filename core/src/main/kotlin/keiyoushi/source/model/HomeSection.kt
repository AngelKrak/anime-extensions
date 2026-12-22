package keiyoushi.source.model

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList

/** A titled row of the source's home screen in Animetail, with the anime a search with [filters] returns. */
class HomeSection(
    val name: String,
    val filters: AnimeFilterList,
)
