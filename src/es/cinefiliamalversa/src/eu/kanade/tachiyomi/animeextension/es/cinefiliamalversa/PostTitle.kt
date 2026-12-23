package eu.kanade.tachiyomi.animeextension.es.cinefiliamalversa

import org.jsoup.nodes.Element
import java.text.Normalizer

/**
 * Heading of a post, usually "Title (Spanish title) - 2025 - Directors (subtitulado al español)".
 */
class PostTitle private constructor(
    val full: String,
    val name: String,
    val year: String?,
    val directors: String?,
    val note: String?,
) {
    companion object {
        private val PATTERN = Regex("""^(.+?)\s*[-–—]\s*((?:19|20)\d\d)\s*(?:[-–—]\s*(.*))?$""")
        private val NOTE = Regex("""\s*\(((?:subtitulad|doblad|audio|vose)[^)]*)\)""", RegexOption.IGNORE_CASE)

        /**
         * Reads the heading of a feed post or a topic page. A heading with a period in it is split by
         * the site into the heading itself and a description paragraph.
         */
        fun from(post: Element): PostTitle? {
            val heading = post.selectFirst(".media-text_heading-v2") ?: return null
            val rest = heading.nextElementSibling()?.takeIf { it.hasClass("media-text_description-lnk-v2") }
            // Some posts are written with Unicode "bold" letters, which searches would miss
            val full = Normalizer.normalize("${heading.text()} ${rest?.text().orEmpty()}".trim(), Normalizer.Form.NFKC)
            if (full.isEmpty()) return null

            val note = NOTE.find(full)?.groupValues?.get(1)
            val plain = full.replace(NOTE, "")
            val match = PATTERN.find(plain)
            return PostTitle(
                full = full,
                name = match?.groupValues?.get(1) ?: plain,
                year = match?.groupValues?.get(2),
                directors = match?.groupValues?.get(3)?.takeIf(String::isNotBlank),
                note = note,
            )
        }
    }
}
