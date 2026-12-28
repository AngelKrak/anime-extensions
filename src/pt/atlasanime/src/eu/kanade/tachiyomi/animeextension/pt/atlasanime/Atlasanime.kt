package eu.kanade.tachiyomi.animeextension.pt.atlasanime

import aniyomi.lib.playlistutils.PlaylistUtils
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.util.asJsoup
import keiyoushi.annotation.Source
import keiyoushi.network.get
import keiyoushi.source.AniSource
import keiyoushi.source.model.HomeSection
import keiyoushi.source.model.SAnimeUpdate
import keiyoushi.utils.firstInstanceOrNull
import keiyoushi.utils.parseAs
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document

@Source
abstract class Atlasanime : AniSource() {

    override val supportsLatest = true

    private val playlistUtils by lazy { PlaylistUtils(client, headers) }

    override fun headersBuilder() = super.headersBuilder().add("Referer", "$baseUrl/")

    // The home page is the only listing of the site: its sections have a single page.
    override suspend fun getPopularAnime(page: Int) = section("most-liked")

    override suspend fun getLatestUpdates(page: Int) = section("new-episodes")

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
        if (query.isBlank()) return section((filters.firstInstanceOrNull<SectionFilter>() ?: SectionFilter()).key)

        val url = "$baseUrl/catalogo".toHttpUrl().newBuilder()
            .addQueryParameter("busca", query.trim())
            .addQueryParameter("pagina", page.toString())
            .build()
        val results = client.get(url).parseAs<SearchDto>()
        val animes = results.items.filter { it.hasPage }.map { it.toSAnime() }
        return AnimesPage(animes, page * SEARCH_PAGE_SIZE < results.total)
    }

    override fun getFilterList() = AnimeFilterList(SectionFilter())

    override fun homeSections() = SECTIONS.mapIndexed { index, (_, name) ->
        HomeSection(name, AnimeFilterList(SectionFilter(index)))
    }

    private suspend fun section(key: String): AnimesPage {
        val home = client.get("$PLAYER_URL/api/animefire-catalogo?inicio=1").parseAs<HomeDto>()
        val titles = home.sections.firstOrNull { it.key == key }?.items.orEmpty()
        return AnimesPage(titles.map { it.toSAnime() }.distinctBy { it.url }, false)
    }

    override suspend fun fetchAnimeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ) = SAnimeUpdate(
        anime = if (fetchDetails) parseDetails(client.get(baseUrl + anime.url).asJsoup(), anime) else anime,
        episodes = if (fetchEpisodes) fetchEpisodes(anime) else episodes,
    )

    private fun parseDetails(document: Document, anime: SAnime): SAnime {
        val entry = document.selectFirst("script#public-title-entry")!!.data().parseAs<TitleDto>()
        // "Série de TV · 23 min por episódio · Bridge Inc."
        val facts = document.selectFirst("#atlas-ficha > p")?.text().orEmpty()
        val synopsis = document.selectFirst("#atlas-resumo, #synopsis:not(:empty)")?.text()
        return entry.toSAnime().apply {
            url = anime.url
            thumbnail_url = thumbnail_url ?: anime.thumbnail_url
            author = facts.split(" · ").drop(1).lastOrNull()
            description = listOfNotNull(synopsis, entry.yearText, facts)
                .filter { it.isNotEmpty() }
                .joinToString("\n\n")
            if (facts.startsWith("Filme")) status = SAnime.COMPLETED
        }
    }

    private suspend fun fetchEpisodes(anime: SAnime): List<SEpisode> {
        val url = "$PLAYER_URL/api/animefire-episodios".toHttpUrl().newBuilder()
            .addQueryParameter("anime", anime.url.substringAfterLast('/'))
            .addQueryParameter("arte", "1")
            .build()
        return client.get(url).parseAs<EpisodesDto>().audioByKey
            .map { (key, audio) ->
                SEpisode.create().apply {
                    this.url = "${anime.url}?episodio=$key"
                    name = if (key == MOVIE_KEY) "Filme" else "Episódio $key"
                    episode_number = key.toFloatOrNull() ?: 1F
                    scanlator = audio
                }
            }
            .sortedByDescending { it.episode_number }
    }

    override suspend fun fetchHosterList(episode: SEpisode): List<Hoster> {
        val episodeUrl = (baseUrl + episode.url).toHttpUrl()
        val url = "$PLAYER_URL/api/fontes".toHttpUrl().newBuilder()
            .addQueryParameter("anime", episodeUrl.pathSegments.last())
            .addQueryParameter("episodio", episodeUrl.queryParameter("episodio"))
            .build()
        return client.get(url).parseAs<SourcesDto>().sources
            .filter { it.kind == "hls" }
            .map { Hoster(hosterUrl = url.resolve(it.src).toString(), hosterName = it.name) }
            .distinctBy { it.hosterUrl }
    }

    override suspend fun fetchVideoList(hoster: Hoster): List<Video> = playlistUtils.extractFromHls(
        playlistUrl = hoster.hosterUrl,
        masterHeaders = headers,
        videoHeaders = headers,
    )

    companion object {
        private const val PLAYER_URL = "https://player.atlasanime.com.br"
        private const val SEARCH_PAGE_SIZE = 48
        private const val MOVIE_KEY = "filme"
    }
}
