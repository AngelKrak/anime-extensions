package eu.kanade.tachiyomi.animeextension.es.cinefiliamalversa

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Element

/** One upload or link of a topic. */
class TopicVideo(val server: Server, val id: String, val url: String, val name: String?)

/** The videos of a topic that play the same thing. [key] is stable while the topic grows. */
class TopicEpisode(
    val key: String,
    val name: String,
    val number: Float,
    val videos: List<TopicVideo>,
)

// Some uploads hold several episodes: "Title s1 e1-5"
private val EPISODE_NUMBER = Regex(
    """(?:^|[ ._-])(?:s(\d{1,2})[ ._-]?)?(e|ep|episodio|cap[ií]tulo|parte|part|pt|cd)[ ._]?""" +
        """(\d{1,3})(?:[ ._]?-[ ._]?(?:ep?)?(\d{1,3}))?(?:\.\w{2,4})?$""",
    RegexOption.IGNORE_CASE,
)
private val TRAILING_NOTE = Regex("""(\s*[(\[][^)\]]*[)\]])+$""")
private val LEADING_YEAR = Regex("""^((?:19|20)\d\d)[ ._-]""")
private val TRAILER = Regex("""tr[aá]iler|teaser""", RegexOption.IGNORE_CASE)

private data class Position(val season: Int, val first: Int, val last: Int, val year: String? = null) {
    val key get() = listOfNotNull(year, season, first, last.takeIf { it != first }).joinToString("-")

    fun overlaps(other: Position) = season == other.season && first <= other.last && other.first <= last
}

private class Number(val position: Position, val year: String?, val isPart: Boolean)

/** Uploads to Ok.ru and links to other hosts, in the order they appear in the topic. */
fun Element.topicVideos(): List<TopicVideo> = select("div[data-module=OKVideo][data-movie-id], a[href]")
    .mapNotNull { if (it.hasAttr("data-movie-id")) it.toUpload() else it.toLink() }
    .filterNot { video -> video.name?.let(TRAILER::containsMatchIn) == true }

private fun Element.toUpload(): TopicVideo? {
    if (attr("data-options").contains("YOUTUBE", ignoreCase = true)) return null
    val id = attr("data-movie-id")
    val name = closest("div.vid-card")?.selectFirst("a.video-card_n")?.text()
    return TopicVideo(Server.OKRU, id, "https://ok.ru/videoembed/$id", name)
}

private fun Element.toLink(): TopicVideo? {
    val url = absUrl("href").toHttpUrlOrNull() ?: return null
    val server = Server.ofLink(url) ?: return null
    val title = closest(".media-link__v2")?.selectFirst(".media-link_tx")?.text()
    if (server == Server.WEB) return TopicVideo(server, url.toString(), url.toString(), title)
    // /e/<id>, /embed/<id> or /v/<id>, sometimes followed by the file name
    val id = url.pathSegments.getOrNull(1)?.takeIf(String::isNotEmpty) ?: return null
    return TopicVideo(server, id, playerUrl(server, url, id), title ?: url.pathSegments.getOrNull(2))
}

private fun playerUrl(server: Server, url: HttpUrl, id: String): String = when {
    server == Server.BYSE -> "https://${url.host}/e/$id"
    url.host.contains("morencius") -> url.toString()
    // The other VidHide domains the group used are gone; they share their files with this one
    else -> "https://callistanise.com/v/$id"
}

/**
 * Groups the videos by the episode or part numbers in their names. A topic without numbers is a film,
 * and everything in it is a mirror of the same one. No video is left out: in a series, one without a
 * number gets an entry of its own.
 */
fun List<TopicVideo>.toEpisodes(): List<TopicEpisode> {
    if (isEmpty()) return emptyList()
    // The same file can be linked twice, only one of the times with a name
    val files = groupBy { it.server to it.id }.values
        .map { copies -> copies.first() to copies.firstNotNullOfOrNull { it.name?.let(::parseNumber) } }
    val numbered = files.mapNotNull { (video, number) -> number?.let { video to it } }
    val unnumbered = files.filter { it.second == null }.map { it.first }
    val positions = numbered.map { it.second.position }.distinct()
    // "Film part 1" can name one mirror of a film and not the others
    val isFilm = positions.isEmpty() ||
        (positions.size == 1 && unnumbered.isNotEmpty() && numbered.all { it.second.isPart })
    if (isFilm) return listOf(TopicEpisode("0", "Película", 1f, files.map { it.first }))

    val extras = if (positions.size > 1) {
        unnumbered.map { TopicEpisode("x-${it.id}", it.name ?: "Extra", 0f, listOf(it)) }
    } else {
        emptyList()
    }
    val mirrors = if (positions.size == 1) unnumbered else emptyList()
    return extras + numberedEpisodes(numbered, mirrors)
}

private fun numberedEpisodes(numbered: List<Pair<TopicVideo, Number>>, mirrors: List<TopicVideo>): List<TopicEpisode> {
    // Seasons named only by their year, as in "2020 Show e1" and "2026 Show e1"
    val splitByYear = numbered.any { (_, a) ->
        numbered.any { (_, b) ->
            a.year != null && b.year != null && a.year != b.year && a.position.overlaps(b.position)
        }
    }
    return numbered
        .groupBy { (_, number) -> number.position.copy(year = number.year.takeIf { splitByYear }) }
        .toSortedMap(compareBy<Position> { it.year }.thenBy { it.season }.thenBy { it.first }.thenBy { it.last })
        .map { (position, entries) ->
            val isPart = entries.all { it.second.isPart }
            val label = when {
                position.first == position.last -> "${if (isPart) "Parte" else "Episodio"} ${position.first}"
                else -> "${if (isPart) "Partes" else "Episodios"} ${position.first}-${position.last}"
            }
            val season = position.year ?: position.season.takeIf { it > 1 }?.let { "Temporada $it" }
            TopicEpisode(
                key = position.key,
                name = listOfNotNull(season, label).joinToString(" - "),
                number = position.first.toFloat(),
                videos = entries.map { it.first } + mirrors,
            )
        }
}

private fun parseNumber(name: String): Number? {
    val title = name.replace(TRAILING_NOTE, "").trim()
    val match = EPISODE_NUMBER.find(title) ?: return null
    val (season, marker, first, last) = match.destructured
    val start = first.toInt()
    return Number(
        position = Position(season.toIntOrNull() ?: 1, start, last.toIntOrNull()?.coerceAtLeast(start) ?: start),
        year = LEADING_YEAR.find(title)?.groupValues?.get(1),
        isPart = marker.lowercase().let { it.startsWith("p") || it == "cd" },
    )
}
