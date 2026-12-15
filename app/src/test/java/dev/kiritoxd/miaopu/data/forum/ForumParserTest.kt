// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.data.forum

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumParserTest {
    @Test
    fun parsesZoneCategoriesAndTopicsFromMobileSsr() {
        val categories = ForumParser.categories(fixture("zones.html"))
        val pedestrianStreet = categories.single { it.name == "步行街" }
        assertEquals(1L, pedestrianStreet.id)
        assertEquals(
            listOf(ForumTopic(1L, "步行街主干道"), ForumTopic(6L, "恋爱区")),
            pedestrianStreet.topics.filter { it.id == 1L || it.id == 6L }.map { it.copy(logoUrl = null, countLabel = null) },
        )
        assertTrue(categories.single { it.name == "NBA" }.topics.any { it.id == 177L && it.name == "湿乎乎的话题" })
    }

    @Test
    fun parsesFirstPageInServerOrderAndKeepsCursor() {
        val page = ForumParser.firstPostPage(fixture("topic.html"))
        assertEquals(listOf(644451989L, 644648127L, 644341214L), page.posts.take(3).map(ForumPost::id))
        assertEquals("拉不拉多拉不拉的多", page.posts.first().author)
        assertEquals(31, page.posts.first().replyCount)
        assertEquals("1797298999", page.nextCursor)
    }

    @Test
    fun parsesPaginationJsonAndHonorsEmptyCursor() {
        val json = fixture("page2.json")
        val page = ForumParser.nextPostPage(json)
        assertEquals(listOf(644538492L, 644522484L, 644412083L), page.posts.take(3).map(ForumPost::id))
        assertEquals("1797298980", page.nextCursor)
        assertEquals("", ForumParser.nextPostPage(json.replace("1797298980", "")).nextCursor)
    }

    @Test
    fun parsesMobileThreadTitleAuthorAndInlineImageOrder() {
        val thread = ForumParser.thread(fixture("thread.html"))
        assertEquals("东子拿MVP真是笑话", thread.title)
        assertEquals("欧文弗拉格理智蜜", thread.author)
        assertEquals(3, thread.body.size)
        assertTrue((thread.body[0] as ForumBlock.Text).text.startsWith("过去九场，场均32.0分"))
        assertTrue((thread.body[1] as ForumBlock.Image).url.startsWith("https://i5.hoopchina.com.cn/ba50b0cc"))
        assertTrue((thread.body[2] as ForumBlock.Image).url.startsWith("https://i11.hoopchina.com.cn/08e0ef5b"))
    }

    @Test
    fun usesLazyImageSourceAndOriginalGifWithoutReorderingText() {
        val html = """
            <p>之前</p><img src="placeholder.png" data-src="//cdn.example.com/lazy.jpg">
            <p>之间</p><center class="hupu-img" src="still.jpg" data-gif="https://cdn.example.com/animated.gif"></center>
            <center class="hupu-img" src="another-still.jpg" data_url="https://cdn.example.com/another.gif"></center>
            <p>之后</p>
        """.trimIndent()
        val source = fixture("thread.html")
        val start = source.indexOf("""\u003cp\u003e过去九场""")
        val closingImage = """\u003c/center\u003e\u003c/div\u003e"""
        val firstImageEnd = source.indexOf(closingImage, start) + closingImage.length
        val end = source.indexOf(closingImage, firstImageEnd) + closingImage.length
        val variant = source.replaceRange(start, end, JsonPrimitive(html).toString().removeSurrounding("\""))
        assertEquals(
            listOf(
                ForumBlock.Text("之前"),
                ForumBlock.Image("https://cdn.example.com/lazy.jpg"),
                ForumBlock.Text("之间"),
                ForumBlock.Image("https://cdn.example.com/animated.gif"),
                ForumBlock.Image("https://cdn.example.com/another.gif"),
                ForumBlock.Text("之后"),
            ),
            ForumParser.thread(variant).body,
        )
    }

    @Test
    fun parsesFirstDesktopCommentPage() {
        val comments = ForumParser.comments(fixture("comments.html")).comments
        val first = comments.first()
        assertEquals(20, comments.size)
        assertEquals("42474", first.id)
        assertEquals("大地缸", first.author)
        assertEquals(8, first.lightCount)
        assertEquals(ForumBlock.Text("美国太危险了！！！"), first.body.first())
        assertTrue(first.body[1] is ForumBlock.Image)
    }

    @Test
    fun parsesNextDesktopCommentPage() {
        val first = ForumParser.comments(fixture("comments.html"))
        val second = ForumParser.comments(fixture("comments-page2.html"))
        assertEquals(1, first.current)
        assertEquals(2, first.total)
        assertEquals(2, second.current)
        assertEquals(2, second.total)
        assertEquals("181379", second.comments.first().id)
        assertTrue(second.comments.none { comment -> first.comments.any { it.id == comment.id } })
        assertEquals(2, first.comments.first().replyCount)
    }

    @Test
    fun parsesNestedRepliesAndMaxPidAcrossServerPages() {
        val first = ForumParser.replies(fixture("replies-page1.json"))
        val second = ForumParser.replies(fixture("replies-page2.json"))
        assertEquals(20, first.replies.size)
        assertEquals("40254", first.replies.first().id)
        assertEquals("140402", first.nextMaxPid)
        assertEquals(first.replies.last().id, first.nextMaxPid)
        assertEquals(13, second.replies.size)
        assertEquals("140995", second.replies.first().id)
        assertNull(second.nextMaxPid)
    }

    @Test
    fun usesOriginalGifFilesFromRealThreadAndComment() {
        val thread = ForumParser.thread(fixture("thread-gif.html"))
        assertEquals(
            listOf(
                "https://i11.hoopchina.com.cn/1135616f07f6113458fbd6cd1ba5f7b3_w_282_h_340_.gif",
                "https://i11.hoopchina.com.cn/ec0d3a67255cb3312331ff47c585a71d_w_240_h_240_.gif",
                "https://i3.hoopchina.com.cn/8458eb60da3953228fa12b48a3cfffcd_w_198_h_426_.gif",
            ),
            thread.body.filterIsInstance<ForumBlock.Image>().map { it.url }.filter { ".gif" in it },
        )
        val comment = ForumParser.comments(fixture("comments.html")).comments.single { it.id == "152096" }
        assertEquals(
            listOf(ForumBlock.Image("https://i11.hoopchina.com.cn/hupuapp/bbs/3/thread_3_20250520212651_s_807249_w_150_h_150_46613.gif")),
            comment.body.filterIsInstance<ForumBlock.Image>(),
        )
    }

    @Test
    fun readsSignedVideoAndCoverFromMobileThread() {
        val video = ForumParser.thread(fixture("thread-video.html")).body.single() as ForumBlock.Video
        assertTrue(video.url.startsWith(
            "https://v.hoopchina.com.cn/6cb3bd18e86ccb551f7015bf7c2f8a8e_w_0_h_0__wz_transcode.mp4?auth_key=",
        ))
        assertEquals("https://i2.hoopchina.com.cn/bbs-editor-web/17962782512571.jpg", video.posterUrl)
    }

    @Test
    fun rejectsUnexpectedHydrationAndApiErrors() {
        assertThrows(IllegalArgumentException::class.java) { ForumParser.categories("<html></html>") }
        assertThrows(IllegalArgumentException::class.java) { ForumParser.nextPostPage("""{"code":500}""") }
    }

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResource("/forum/$name")).readText()
}
