package aniyomi.lib.playlisttoken

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistTokenTest {
    private val playlistUrl = "https://cdn.example.com/hls/a/index.m3u8?t=abc&e=1".toHttpUrl()

    private fun fix(playlist: String) = addPlaylistToken(playlist, playlistUrl) { "served:$it" }

    @Test
    fun `adds the token to the segments without one`() {
        val playlist = "#EXTM3U\n#EXTINF:10,\nseg-1.ts\n#EXTINF:10,\n/hls/b/seg-2.ts"

        assertEquals(
            "#EXTM3U\n#EXTINF:10,\nhttps://cdn.example.com/hls/a/seg-1.ts?t=abc&e=1\n#EXTINF:10,\nhttps://cdn.example.com/hls/b/seg-2.ts?t=abc&e=1",
            fix(playlist),
        )
    }

    @Test
    fun `keeps the segments that have their own`() {
        assertEquals(
            "#EXTINF:10,\nhttps://cdn.example.com/hls/a/seg-1.ts?t=own",
            fix("#EXTINF:10,\nseg-1.ts?t=own"),
        )
    }

    @Test
    fun `covers the urls in tags`() {
        assertEquals(
            """#EXT-X-KEY:METHOD=AES-128,URI="https://cdn.example.com/hls/a/key.bin?t=abc&e=1"""",
            fix("""#EXT-X-KEY:METHOD=AES-128,URI="key.bin""""),
        )
    }

    @Test
    fun `serves the playlists of a master`() {
        assertEquals(
            "#EXT-X-STREAM-INF:BANDWIDTH=1\nserved:https://cdn.example.com/hls/a/720.m3u8?t=abc&e=1",
            fix("#EXT-X-STREAM-INF:BANDWIDTH=1\n720.m3u8"),
        )
    }
}
