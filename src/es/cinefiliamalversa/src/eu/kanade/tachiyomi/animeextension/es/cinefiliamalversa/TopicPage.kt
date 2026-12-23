package eu.kanade.tachiyomi.animeextension.es.cinefiliamalversa

import eu.kanade.tachiyomi.animesource.model.SAnime
import keiyoushi.utils.parseAs
import keiyoushi.utils.tryParse
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.jsoup.nodes.Document
import java.text.SimpleDateFormat
import java.util.Locale

private val DATE_FORMAT = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT)
private val NOISE_LINE = Regex("""https?://|filmaffinity|\bimdb\b""", RegexOption.IGNORE_CASE)

@Serializable
private class LinkedData(@SerialName("@graph") val graph: List<Node>)

@Serializable
private class Node(
    @SerialName("@type") val type: String,
    val articleBody: String? = null,
    val datePublished: String? = null,
)

class TopicPage(private val document: Document) {
    private val content = document.selectFirst(".mlr_cnt") ?: throw Exception("El tema ya no está disponible")
    private val title = PostTitle.from(content) ?: throw Exception("El tema no tiene título")
    private val article by lazy {
        document.selectFirst("script[type=application/ld+json]")?.data()
            ?.parseAs<LinkedData>()?.graph?.firstOrNull { it.type == "Article" }
    }

    val datePublished: Long get() = DATE_FORMAT.tryParse(article?.datePublished)

    fun episodes(): List<TopicEpisode> = content.topicVideos().toEpisodes()

    fun details(): SAnime = SAnime.create().apply {
        title = this@TopicPage.title.name
        author = this@TopicPage.title.directors
        thumbnail_url = content.selectFirst("div[data-l^=gA,IMAGE] img.collage_img, img.vid-card_img")?.absUrl("src")
        description = buildDescription()
    }

    private fun buildDescription(): String {
        val synopsis = article?.articleBody.orEmpty()
            .lines()
            .map(String::trim)
            // The body repeats the heading before the synopsis
            .filterNot { it.isEmpty() || it in title.full || (title.name in it && it.length <= title.full.length + 5) }
            .filterNot(NOISE_LINE::containsMatchIn)
        val facts = listOfNotNull(
            title.year?.let { "Año: $it" },
            title.directors?.let { "Dirección: $it" },
            title.note?.replaceFirstChar(Char::uppercase),
        )
        return (synopsis + facts.joinToString("\n")).filter(String::isNotEmpty).joinToString("\n\n")
    }
}
