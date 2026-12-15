// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.data.forum

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.long
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

internal object ForumParser {
    /** Public mobile home feed; never treat the board label as the post's author. */
    fun home(html: String): List<HomeArticle> = pageProps(html).array("res").mapNotNull { entry ->
        val row = entry as? JsonObject ?: return@mapNotNull null
        val id = row.optionalCount("tid")?.takeIf { it > 0 } ?: return@mapNotNull null
        val title = row.optionalText("title") ?: return@mapNotNull null
        HomeArticle(id, title, row.optionalText("label").orEmpty(),
            row.optionalCount("replies")?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0,
            (row["source"] as? JsonArray).orEmpty().mapNotNull { image ->
                (image as? JsonPrimitive)?.content?.toHttpUrlOrNull()?.takeIf { it.isHttps }?.toString()
            })
    }.distinctBy(HomeArticle::id)

    fun categories(html: String): List<ForumCategory> =
        pageProps(html).array("data").map { entry ->
            val category = entry.jsonObject
            ForumCategory(
                id = category.field("categoryId").long,
                name = category.field("name").content,
                topics = category.array("topicList").map { topicEntry ->
                    val topic = topicEntry.jsonObject
                    ForumTopic(topic.field("topicId").long, topic.field("topicName").content,
                        topic.imageUrl("topicLogo"), topic.optionalText("count"))
                },
            )
        }

    fun firstPostPage(html: String): ForumPostPage = postPage(pageProps(html).obj("postList"))

    fun nextPostPage(json: String): ForumPostPage {
        val response = Json.parseToJsonElement(json).jsonObject
        require(response.field("code").int == 200) { "Hupu rejected the forum page request" }
        return postPage(response.obj("data"))
    }

    fun thread(html: String): ForumThread {
        val page = pageProps(html)
        val thread = page.obj("threadData").obj("data")
        val modules = thread.obj("moduleConfigList")
        val user = modules.module("user")
        val statistics = (page["threadInfo"] as? JsonObject)?.get("t_detail") as? JsonObject
        val content = modules.module("content").field("content").content
        val video = (thread["video_info"] as? JsonObject)?.let(::video)
        val blocks = if (content.trimStart().startsWith("{") &&
            runCatching { Json.parseToJsonElement(content) }.getOrNull() is JsonObject
        ) {
            listOf(ForumBlock.Text("暂不支持显示嵌入内容"))
        } else {
            body(content, "https://m.hupu.com/")
        }
        return ForumThread(
            title = modules.module("title").field("title").content,
            author = modules.module("user").field("name").content,
            body = listOfNotNull(video) + blocks,
            avatarUrl = user.imageUrl("header"),
            createdAtFormat = user.optionalText("createdAtFormat") ?: user.optionalText("time"),
            replyCount = thread.optionalCount("replies")?.takeIf { it <= Int.MAX_VALUE }?.toInt(),
            viewCount = user.optionalCount("view") ?: statistics?.optionalCount("hits"),
            recommendCount = statistics?.optionalCount("rcmd")?.takeIf { it <= Int.MAX_VALUE }?.toInt(),
        )
    }

    fun comments(html: String): ForumCommentPage {
        val page = pageProps(html).obj("detail").obj("replies")
        return ForumCommentPage(comments(page.array("list")), page.field("current").int, page.field("total").int)
    }

    fun replies(json: String): ForumReplyPage {
        val response = Json.parseToJsonElement(json).jsonObject
        require(response.field("code").int == 200) { "Hupu rejected the forum replies request" }
        val data = response.obj("data")
        val rows = data.array("list")
        val cursor = if (data.field("nextPage").int != 0) rows.lastOrNull()?.jsonObject?.field("pid")?.content else null
        return ForumReplyPage(comments(rows), cursor)
    }

    private fun comments(rows: JsonArray): List<ForumComment> =
        rows.mapNotNull { entry ->
            val reply = entry.jsonObject
            if (listOf("isDelete", "isSelfDelete", "isHidden").any {
                    (reply[it] as? JsonPrimitive)?.booleanOrNull == true
                }
            ) return@mapNotNull null
            ForumComment(
                id = reply.field("pid").content,
                author = reply.obj("author").field("puname").content,
                body = body(reply.field("content").content, "https://bbs.hupu.com/"),
                lightCount = reply.field("count").int,
                replyCount = reply.field("replyNum").int,
                avatarUrl = reply.obj("author").imageUrl("header"),
                createdAtFormat = reply.optionalText("createdAtFormat"),
                floor = reply.optionalCount("floor")?.takeIf { it in 1..Int.MAX_VALUE }?.toInt(),
                quote = (reply["quote"] as? JsonObject)?.takeUnless { quoted ->
                    listOf("isDelete", "isSelfDelete", "isHidden").any { (quoted[it] as? JsonPrimitive)?.booleanOrNull == true }
                }?.let { quoted ->
                    val author = quoted["author"] as? JsonObject
                    val content = quoted.optionalText("content") ?: return@let null
                    ForumQuote(author?.optionalText("puname").orEmpty(), body(content, "https://bbs.hupu.com/"))
                },
            )
        }.distinctBy(ForumComment::id)

    private fun video(info: JsonObject): ForumBlock.Video? {
        fun url(key: String) = (info[key] as? JsonPrimitive)?.content?.toHttpUrlOrNull()?.takeIf { it.isHttps }
        val source = url("src") ?: return null
        return ForumBlock.Video(source.toString(), (url("cover_url") ?: url("img"))?.toString())
    }

    private fun postPage(page: JsonObject): ForumPostPage = ForumPostPage(
        posts = page.array("topicThreads").map { entry ->
            val post = entry.jsonObject
            ForumPost(
                id = post.field("tid").long,
                title = post.field("title").content,
                author = post.field("username").content,
                replyCount = post.field("replies").int,
                // The mobile list's `time` also labels days-old threads "1分钟前".
                // Its activity time must not masquerade as the author's posting time.
                createdAtFormat = post.optionalText("createdAtFormat"),
                // Not supplied by today's mobile list; leave absent rather than fetch every thread.
                thumbnailUrl = post.imageUrl("pic"),
            )
        }.distinctBy(ForumPost::id),
        nextCursor = page.field("nextCursor").content,
    )

    private fun pageProps(html: String): JsonObject {
        val script = requireNotNull(Jsoup.parse(html).selectFirst("script#__NEXT_DATA__"))
        return Json.parseToJsonElement(script.data()).jsonObject.obj("props").obj("pageProps")
    }

    private fun body(html: String, baseUrl: String): List<ForumBlock> = buildList {
        val text = StringBuilder()
        fun flushText() {
            val value = text.toString().trim()
            if (value.isNotEmpty()) add(ForumBlock.Text(value))
            text.clear()
        }
        fun lineBreak() {
            if (text.isNotEmpty() && text.last() != '\n') text.append('\n')
        }
        fun visit(node: Node) {
            when (node) {
                is TextNode -> text.append(node.text())
                is Element -> when {
                    node.normalName() in ignoredTags -> Unit
                    node.normalName() == "img" || node.hasClass("hupu-img") -> {
                        // 动图的 src 可能是服务端转出的静态预览。
                        val url = imageAttributes.asSequence().filter { node.attr(it).isNotBlank() }
                            .map(node::absUrl).mapNotNull { it.toHttpUrlOrNull() }.firstOrNull { it.isHttps }
                        if (url != null) {
                            flushText()
                            add(ForumBlock.Image(originalImage(url).toString()))
                        } else {
                            node.childNodes().forEach(::visit)
                        }
                    }
                    node.normalName() == "br" -> lineBreak()
                    else -> {
                        if (node.isBlock) lineBreak()
                        node.childNodes().forEach(::visit)
                        if (node.isBlock) lineBreak()
                    }
                }
            }
        }
        Jsoup.parseBodyFragment(html, baseUrl).body().childNodes().forEach(::visit)
        flushText()
    }

    private fun originalImage(url: HttpUrl): HttpUrl {
        if (!url.encodedPath.endsWith(".gif", ignoreCase = true)) return url
        val query = url.encodedQuery ?: return url
        val original = query.split('&').filterIndexed { index, _ ->
            val name = url.queryParameterName(index)
            name != "x-oss-process" && !name.startsWith("imageMogr2/")
        }.joinToString("&").ifEmpty { null }
        return url.newBuilder().encodedQuery(original).build()
    }

    private val ignoredTags = setOf("script", "style", "iframe", "video", "audio", "noscript")
    private val imageAttributes = listOf("data-gif", "data_url", "data-src", "src")

    private fun JsonObject.optionalText(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeUnless { it === JsonNull }?.content?.trim()?.takeIf(String::isNotEmpty)

    private fun JsonObject.optionalCount(key: String): Long? =
        optionalText(key)?.toLongOrNull()?.takeIf { it >= 0 }

    private fun JsonObject.imageUrl(key: String): String? = optionalText(key)?.let { value ->
        (if (value.startsWith("//")) "https:$value" else value).toHttpUrlOrNull()
            ?.takeIf { it.isHttps }?.toString()
    }

    private fun JsonObject.obj(key: String): JsonObject =
        requireNotNull(this[key] as? JsonObject) { "Expected object: $key" }

    private fun JsonObject.array(key: String): JsonArray =
        requireNotNull(this[key] as? JsonArray) { "Expected array: $key" }

    private fun JsonObject.field(key: String): JsonPrimitive =
        requireNotNull(this[key] as? JsonPrimitive) { "Expected field: $key" }.also {
            require(it !== JsonNull) { "Unexpected null: $key" }
        }

    private fun JsonObject.module(key: String): JsonObject = obj(key).obj("moduleContent")
}
