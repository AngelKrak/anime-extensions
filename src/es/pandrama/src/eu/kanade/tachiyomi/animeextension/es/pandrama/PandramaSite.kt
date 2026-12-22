package eu.kanade.tachiyomi.animeextension.es.pandrama

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import org.jsoup.nodes.Document

/** One of the websites that go by the name Pandrama. They share neither catalog nor markup. */
internal interface PandramaSite {
    val url: String
    val filters: AnimeFilterList

    /** First path segments of the title and episode pages, which no other site uses. */
    val pathRoots: Set<String>

    fun popularUrl(page: Int): String
    fun latestUrl(page: Int): String
    fun searchUrl(page: Int, query: String, filters: AnimeFilterList): String

    fun parseCatalog(document: Document): AnimesPage
    fun parseDetails(document: Document): SAnime

    /** Episodes of the title at [animePath], newest first. */
    fun parseEpisodes(document: Document, animePath: String): List<SEpisode>
    fun parseHosters(document: Document): List<Hoster>

    companion object {
        private val SITES = listOf(PandramaEu, PandramaAt)

        fun selected(baseUrl: String): PandramaSite = SITES.firstOrNull { it.url == baseUrl } ?: PandramaEu

        /** The site a saved [path] came from, so library entries survive a change of site. */
        fun owning(path: String): PandramaSite? = SITES.firstOrNull { path.trimStart('/').substringBefore('/') in it.pathRoots }
    }
}
