// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.data.forum

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForumMetadataTest {
    @Test
    fun doesNotTreatAmbiguousListActivityTimesAsPostingTimes() {
        val first = ForumParser.firstPostPage(fixture("topic.html")).posts.first()
        val next = ForumParser.nextPostPage(fixture("page2.json")).posts.first()
        // Live checks found old posts labelled 刚刚 and 1分钟前; this is not creation time.
        assertNull(first.createdAtFormat)
        assertNull(next.createdAtFormat)
        // These real list responses do not supply previews. Never borrow a topic logo.
        assertNull(first.thumbnailUrl)
        assertNull(next.thumbnailUrl)
    }

    @Test
    fun preservesExplicitCreationTimes() {
        val html = pageVariant("topic.html") { page ->
            val list = page.getValue("postList").jsonObject
            val posts = list.getValue("topicThreads") as JsonArray
            val first = JsonObject(posts.first().jsonObject + ("createdAtFormat" to JsonPrimitive("2小时前")))
            JsonObject(page + ("postList" to JsonObject(list +
                ("topicThreads" to JsonArray(listOf(first) + posts.drop(1))))))
        }
        assertEquals("2小时前", ForumParser.firstPostPage(html).posts.first().createdAtFormat)
    }

    @Test
    fun nonPlaceholderActivityTimesAreNotCreationTimesEither() {
        val html = pageVariant("topic.html") { page ->
            val list = page.getValue("postList").jsonObject
            val posts = list.getValue("topicThreads") as JsonArray
            val first = JsonObject(posts.first().jsonObject + ("time" to JsonPrimitive("1分钟前")))
            JsonObject(page + ("postList" to JsonObject(list +
                ("topicThreads" to JsonArray(listOf(first) + posts.drop(1))))))
        }
        assertNull(ForumParser.firstPostPage(html).posts.first().createdAtFormat)
    }

    @Test
    fun readsRealThreadAvatarTimeAndAvailableStatistics() {
        val thread = ForumParser.thread(fixture("thread.html"))
        assertEquals("https://i2.hoopchina.com.cn/user/f02e5a09d5c3fdb8d58a9544627eac9c_w_716_h_716_.jpg", thread.avatarUrl)
        assertEquals("12-01 11:27", thread.createdAtFormat)
        assertEquals(51, thread.replyCount)
        assertEquals(4426L, thread.viewCount)
        assertEquals(6, thread.recommendCount)
    }

    @Test
    fun readsRealCommentAndNestedReplyAuthorsAndRelativeTimes() {
        val comment = ForumParser.comments(fixture("comments.html")).comments.first()
        assertEquals("https://i2.hoopchina.com.cn/user/557/78857906891557-4745227779039749317.png@150h_150w_2e", comment.avatarUrl)
        assertEquals("8天前", comment.createdAtFormat)
        assertNull(comment.floor) // The server's popularity ordering is not a floor number.
        val reply = ForumParser.replies(fixture("replies-page1.json")).replies.first()
        assertEquals("https://i3.hoopchina.com.cn/user/c3d9f16651bb858e9afc26ad1eb19e93_w_1024_h_1023_.jpg@150h_150w_2e", reply.avatarUrl)
        assertEquals("1天前", reply.createdAtFormat)
    }

    @Test
    fun missingOptionalMetadataDoesNotBreakExistingBodyParsing() {
        val original = ForumParser.thread(fixture("thread.html"))
        val withoutMetadata = pageVariant("thread.html") { page ->
            val data = page.getValue("threadData").jsonObject.getValue("data").jsonObject
            val modules = data.getValue("moduleConfigList").jsonObject
            val userModule = modules.getValue("user").jsonObject
            val user = userModule.getValue("moduleContent").jsonObject
            val updatedUser = JsonObject(user - setOf("header", "time", "view"))
            val updatedModule = JsonObject(userModule + ("moduleContent" to updatedUser))
            val updatedModules = JsonObject(modules + ("user" to updatedModule))
            val updatedData = JsonObject(data - "replies" + ("moduleConfigList" to updatedModules))
            val updatedThread = JsonObject(page.getValue("threadData").jsonObject + ("data" to updatedData))
            JsonObject(page - "threadInfo" + ("threadData" to updatedThread))
        }
        val thread = ForumParser.thread(withoutMetadata)
        assertEquals(original.copy(avatarUrl = null, createdAtFormat = null, replyCount = null,
            viewCount = null, recommendCount = null), thread)
    }

    @Test
    fun optionalPreviewSlotAcceptsHttpsAndRejectsInvalidUrls() {
        // Derived variants of the real response exercise the optional slot; the live list has no pic.
        fun withPic(value: JsonPrimitive) = pageVariant("topic.html") { page ->
            val list = page.getValue("postList").jsonObject
            val posts = list.getValue("topicThreads") as JsonArray
            JsonObject(page + ("postList" to JsonObject(list + ("topicThreads" to
                JsonArray(listOf(JsonObject(posts.first().jsonObject + ("pic" to value))) + posts.drop(1))))))
        }
        val image = (ForumParser.thread(fixture("thread.html")).body[1] as ForumBlock.Image).url
        assertEquals(image, ForumParser.firstPostPage(withPic(JsonPrimitive(image))).posts.first().thumbnailUrl)
        assertNull(ForumParser.firstPostPage(withPic(JsonPrimitive("javascript:invalid"))).posts.first().thumbnailUrl)
        assertNull(ForumParser.firstPostPage(withPic(JsonNull)).posts.first().thumbnailUrl)
    }

    @Test
    fun previousConstructorSamplesStillWorkWithoutNewFields() {
        assertNull(ForumPost(1L, "帖子", "作者", 0).createdAtFormat)
        assertNull(ForumThread("帖子", "作者", emptyList()).viewCount)
        assertNull(ForumComment("1", "作者", emptyList(), 0, 0).avatarUrl)
    }

    private fun pageVariant(name: String, transform: (JsonObject) -> JsonObject): String {
        val data = Jsoup.parse(fixture(name)).selectFirst("script#__NEXT_DATA__")!!.data()
        val root = Json.parseToJsonElement(data).jsonObject
        val props = root.getValue("props").jsonObject
        val result = JsonObject(root + ("props" to JsonObject(props +
            ("pageProps" to transform(props.getValue("pageProps").jsonObject)))))
        return "<script id=\"__NEXT_DATA__\">$result</script>"
    }

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResource("/forum/$name")).readText()
}
