package eu.kanade.tachiyomi.animeextension.es.cinefiliamalversa

import keiyoushi.network.get
import keiyoushi.network.post
import keiyoushi.utils.useAsJsoup
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class FeedPost(val topicId: String, val title: PostTitle, val cover: String?)

class FeedPage(val posts: List<FeedPost>, val hasNextPage: Boolean)

/**
 * The group's topic list, newest first. The site only gives the next page to whoever holds the cursor
 * of the previous one, so the pages already read are kept.
 */
class GroupFeed(
    private val client: OkHttpClient,
    private val headers: () -> Headers,
    private val groupUrl: () -> String,
) {
    private val mutex = Mutex()
    private val pages = mutableListOf<List<FeedPost>>()
    private var loader: HttpUrl? = null
    private var cursor: String? = null

    /** Forgets the pages read, so that new topics show up. */
    suspend fun refresh() = mutex.withLock { pages.clear() }

    /** Page [number], starting at 1, reading the ones before it if needed. */
    suspend fun page(number: Int): FeedPage = mutex.withLock {
        if (pages.isEmpty()) loadFirst()
        while (pages.size < number && cursor != null) loadNext()
        FeedPage(
            posts = pages.getOrNull(number - 1).orEmpty(),
            hasNextPage = number < pages.size || cursor != null,
        )
    }

    private suspend fun loadFirst() {
        val document = client.get("${groupUrl()}/topics", headers()).useAsJsoup()
        val element = document.selectFirst("[data-url*=cmd=AltGroupForum][data-last-element]")
        loader = element?.let { it.absUrl("data-url").toHttpUrl() }
        cursor = element?.attr("data-last-element")?.takeIf { it.isNotEmpty() && loader != null }
        pages += parsePosts(document)
    }

    private suspend fun loadNext() {
        // Asks for the new topics only instead of the whole page
        val url = loader!!.newBuilder().addQueryParameter("gwt.requested", "1").build()
        val form = FormBody.Builder()
            .add("st.page", (pages.size + 1).toString())
            .add("st.lastelem", cursor!!)
            .build()
        val response = client.post(url, headers(), form)
        val headerCursor = response.header("lastelem")
        val document = response.useAsJsoup()
        val next = headerCursor ?: document.selectFirst("[data-last-element]")?.attr("data-last-element")
        val posts = parsePosts(document)
        cursor = next?.takeIf { it.isNotEmpty() && it != cursor && posts.isNotEmpty() }
        pages += posts
    }

    private fun parsePosts(document: Document): List<FeedPost> = document.select("div.groups_post-w").mapNotNull(::parsePost)

    private fun parsePost(post: Element): FeedPost? {
        val topicId = post.selectFirst("[data-l^=topicId,]")?.attr("data-l")?.split(',')?.getOrNull(1) ?: return null
        val title = PostTitle.from(post) ?: return null
        val cover = post.selectFirst("div[data-l^=gA,IMAGE] img.collage_img, img.vid-card_img")?.absUrl("src")
        // Announcements (donations, rules) have neither a release year nor a picture
        if (title.year == null && cover == null) return null
        return FeedPost(topicId, title, cover)
    }
}
