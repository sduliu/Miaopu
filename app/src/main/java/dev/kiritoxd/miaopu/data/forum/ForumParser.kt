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
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

internal object ForumParser {
    fun categories(html: String): List<ForumCategory> =
        pageProps(html).array("data").map { entry ->
            val category = entry.jsonObject
            ForumCategory(
                id = category.field("categoryId").long,
                name = category.field("name").content,
                topics = category.array("topicList").map { topicEntry ->
                    val topic = topicEntry.jsonObject
                    ForumTopic(topic.field("topicId").long, topic.field("topicName").content)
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
        val modules = pageProps(html).obj("threadData").obj("data").obj("moduleConfigList")
        val content = modules.module("content").field("content").content
        return ForumThread(
            title = modules.module("title").field("title").content,
            author = modules.module("user").field("name").content,
            body = if (content.trimStart().startsWith("{") &&
                runCatching { Json.parseToJsonElement(content) }.getOrNull() is JsonObject
            ) {
                listOf(ForumBlock.Text("暂不支持显示嵌入内容"))
            } else {
                body(content, "https://m.hupu.com/")
            },
        )
    }

    fun comments(html: String): List<ForumComment> =
        pageProps(html).obj("detail").obj("replies").array("list").mapNotNull { entry ->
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
            )
        }.distinctBy(ForumComment::id)

    private fun postPage(page: JsonObject): ForumPostPage = ForumPostPage(
        posts = page.array("topicThreads").map { entry ->
            val post = entry.jsonObject
            ForumPost(
                id = post.field("tid").long,
                title = post.field("title").content,
                author = post.field("username").content,
                replyCount = post.field("replies").int,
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
                        val attributes = if (node.hasClass("hupu-img")) {
                            listOf("data-gif", "data_url", "data-src", "src")
                        } else {
                            listOf("data-gif", "data-src", "src")
                        }
                        val url = attributes.asSequence().filter { node.attr(it).isNotBlank() }
                            .map(node::absUrl).firstOrNull { it.startsWith("https://") }
                        if (url != null) {
                            flushText()
                            add(ForumBlock.Image(url))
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

    private val ignoredTags = setOf("script", "style", "iframe", "video", "audio", "noscript")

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
