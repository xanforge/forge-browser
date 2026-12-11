package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDetectionTest {

    @Test
    fun `x twitter video cdn detected with quality`() {
        val c = MediaSniffer.classify(
            "https://video.twimg.com/ext_tw_video/123/pu/vid/1280x720/abc.mp4?tag=12",
            source = MediaSource.NETWORK,
        )!!
        assertEquals(MediaType.VIDEO, c.type)
        assertEquals("X", c.platform)
        assertEquals("1280x720", c.qualityLabel)
        assertTrue(c.downloadable)
    }

    @Test
    fun `tiktok extensionless cdn detected`() {
        val c = MediaSniffer.classify(
            "https://v16-webapp-prime.tiktokcdn.com/video/tos/alisg/tos-alisg-pve-0037/abc/?a=1988&mime_type=video_mp4",
        )!!
        assertEquals(MediaType.VIDEO, c.type)
        assertEquals("TikTok", c.platform)
    }

    @Test
    fun `facebook fbcdn video detected, images not offered as video`() {
        val v = MediaSniffer.classify(
            "https://video-lhr8-1.xx.fbcdn.net/v/t42.1790-2/123_n.mp4?oh=abc",
        )!!
        assertEquals("Facebook", v.platform)
        assertEquals(MediaType.VIDEO, v.type)
        val img = MediaSniffer.classify(
            "https://scontent.xx.fbcdn.net/v/t39.30808-6/photo_n.jpg",
        )
        assertTrue(img == null || img.type == MediaType.IMAGE)
    }

    @Test
    fun `youtube googlevideo detected with honest note and itag quality`() {
        val c = MediaSniffer.classify(
            "https://rr2---sn.googlevideo.com/videoplayback?expire=1&itag=22&mime=video%2Fmp4",
        )!!
        assertEquals("YouTube", c.platform)
        assertEquals("720p", c.qualityLabel)
        assertNotNull(c.note)
        assertTrue(c.note!!.contains("protected"))
    }

    @Test
    fun `content type classifies extensionless media`() {
        val c = MediaSniffer.classify(
            "https://cdn.example.com/stream/abc123",
            contentType = "video/mp4",
        )!!
        assertEquals(MediaType.VIDEO, c.type)
        val hls = MediaSniffer.classify(
            "https://cdn.example.com/live/playlist",
            contentType = "application/vnd.apple.mpegurl",
        )!!
        assertEquals(MediaType.STREAM_HLS, hls.type)
    }

    @Test
    fun `noise filtered - segments thumbnails tracking`() {
        assertNull(MediaSniffer.classify("https://cdn.example.com/seg-001.ts"))
        assertNull(MediaSniffer.classify("https://cdn.example.com/chunk.m4s"))
        assertNull(MediaSniffer.classify("https://cdn.example.com/init.mp4"))
        assertNull(MediaSniffer.classify("https://cdn.example.com/video_thumbnail.jpg"))
        assertNull(MediaSniffer.classify("https://www.google-analytics.com/collect?v=1"))
        assertNull(MediaSniffer.classify("blob:https://example.com/1234"))
    }

    @Test
    fun `dash manifest detected but not downloadable`() {
        val c = MediaSniffer.classify("https://cdn.example.com/manifest.mpd")!!
        assertEquals(MediaType.STREAM_DASH, c.type)
        assertFalse(c.downloadable)
    }

    @Test
    fun `merge dedupes volatile range params and ranks quality first`() {
        val low = MediaSniffer.classify("https://video.twimg.com/v/320x180/a.mp4")!!
        val high = MediaSniffer.classify("https://video.twimg.com/v/1280x720/a.mp4")!!
        val ranged = MediaSniffer.classify(
            "https://rr.googlevideo.com/videoplayback?itag=22&range=0-100&rn=1",
        )!!
        val ranged2 = MediaSniffer.classify(
            "https://rr.googlevideo.com/videoplayback?itag=22&range=100-200&rn=2",
        )!!
        val merged = MediaSniffer.merge(listOf(low, ranged), listOf(high, ranged2))
        assertEquals(3, merged.size) // ranged duplicates collapse
        assertEquals("1280x720", merged.first().qualityLabel)
    }

    @Test
    fun `download headers map only includes present values`() {
        val headers = DownloadHeaders(
            referer = "https://x.com/user/status/1",
            userAgent = "UA",
            cookie = "session=abc",
        ).toMap()
        assertEquals("https://x.com/user/status/1", headers["Referer"])
        assertEquals("UA", headers["User-Agent"])
        assertEquals("session=abc", headers["Cookie"])
        assertTrue(DownloadHeaders().toMap().isEmpty())
        assertEquals("https://example.com/page", DownloadHeaders.refererFor("https://example.com/page"))
        assertNull(DownloadHeaders.refererFor("about:blank"))
    }
}

class HlsPlaylistTest {

    @Test
    fun `master playlist variants and best pick`() {
        val text = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
            low/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1280x720
            high/index.m3u8
        """.trimIndent()
        val parsed = HlsPlaylist.parse(text, "https://cdn.example.com/live/master.m3u8")
        assertTrue(parsed.isMaster)
        assertEquals(2, parsed.variants.size)
        assertEquals(
            "https://cdn.example.com/live/high/index.m3u8",
            HlsPlaylist.bestVariant(parsed)!!.url,
        )
        assertFalse(parsed.encrypted)
    }

    @Test
    fun `media playlist segments resolved in order`() {
        val text = """
            #EXTM3U
            #EXT-X-TARGETDURATION:6
            #EXTINF:6.0,
            seg1.ts
            #EXTINF:6.0,
            /abs/seg2.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        val parsed = HlsPlaylist.parse(text, "https://cdn.example.com/v/index.m3u8")
        assertFalse(parsed.isMaster)
        assertEquals(
            listOf(
                "https://cdn.example.com/v/seg1.ts",
                "https://cdn.example.com/abs/seg2.ts",
            ),
            parsed.segments,
        )
        assertTrue(parsed.ended)
    }

    @Test
    fun `encrypted playlist flagged, method none is not`() {
        val encrypted = HlsPlaylist.parse(
            "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n#EXTINF:6,\nseg.ts\n",
            "https://cdn.example.com/v/index.m3u8",
        )
        assertTrue(encrypted.encrypted)
        val clear = HlsPlaylist.parse(
            "#EXTM3U\n#EXT-X-KEY:METHOD=NONE\n#EXTINF:6,\nseg.ts\n",
            "https://cdn.example.com/v/index.m3u8",
        )
        assertFalse(clear.encrypted)
    }
}
