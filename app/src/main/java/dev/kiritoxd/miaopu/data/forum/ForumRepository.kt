// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.data.forum

import dev.kiritoxd.miaopu.data.HupuHttpTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException

internal class ForumLoadException(message: String, cause: Throwable? = null) : IOException(message, cause)

internal object ForumRepository {
    suspend fun categories(): List<ForumCategory> =
        read("$MOBILE/zone".toHttpUrl(), MOBILE_UA, ForumParser::categories)

    suspend fun firstPage(topicId: Long): ForumPostPage =
        read("$MOBILE/zone/$topicId".toHttpUrl(), MOBILE_UA, ForumParser::firstPostPage)

    suspend fun nextPage(topicId: Long, page: Int, cursor: String): ForumPostPage {
        val url = "$MOBILE/api/v2/bbs/topicThreads".toHttpUrl().newBuilder()
            .addQueryParameter("topicId", topicId.toString())
            .addQueryParameter("page", page.toString())
            .addQueryParameter("cursor", cursor)
            .build()
        return read(url, MOBILE_UA, ForumParser::nextPostPage)
    }

    suspend fun thread(id: Long): ForumThread =
        read("$MOBILE/bbs/$id.html".toHttpUrl(), MOBILE_UA, ForumParser::thread)

    suspend fun comments(id: Long, page: Int = 1): ForumCommentPage {
        val path = if (page == 1) "$id.html" else "$id-$page.html"
        return read("$DESKTOP/$path".toHttpUrl(), DESKTOP_UA) {
            ForumParser.comments(it).also { result -> require(result.current == page) }
        }
    }

    suspend fun replies(id: Long, parentPid: String, maxPid: String): ForumReplyPage {
        val url = "$DESKTOP/api/v2/reply/reply".toHttpUrl().newBuilder()
            .addQueryParameter("tid", id.toString())
            .addQueryParameter("pid", parentPid)
            .addQueryParameter("maxpid", maxPid)
            .build()
        return read(url, DESKTOP_UA, ForumParser::replies)
    }

    private suspend fun <T> read(url: HttpUrl, userAgent: String, parse: (String) -> T): T {
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        val response = HupuHttpTransport.execute(request)
        if (response.status !in 200..299) throw ForumLoadException("虎扑请求失败（HTTP ${response.status}）")
        return withContext(Dispatchers.Default) {
            try {
                parse(response.body)
            } catch (error: IllegalArgumentException) {
                throw ForumLoadException("虎扑返回的数据格式无法识别", error)
            }
        }
    }

    private const val MOBILE = "https://m.hupu.com"
    private const val DESKTOP = "https://bbs.hupu.com"
    private const val MOBILE_UA = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_6 like Mac OS X) " +
        "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.6 Mobile/15E148 Safari/604.1"
    // 桌面评论地址会把移动浏览器重定向到不含桌面评论数据的移动页面。
    private const val DESKTOP_UA = "Mozilla/5.0 (X11; Linux x86_64) " +
        "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
}
