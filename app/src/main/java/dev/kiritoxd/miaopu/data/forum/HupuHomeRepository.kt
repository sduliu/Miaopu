// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.data.forum

import dev.kiritoxd.miaopu.data.HupuHttpTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Separate from forum pagination: the public mobile home has its own response shape. */
internal object HupuHomeRepository {
    suspend fun home(): List<HomeArticle> {
        val response = HupuHttpTransport.execute(Request.Builder().url("https://m.hupu.com/")
            .header("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_6 like Mac OS X) AppleWebKit/605.1.15 Version/17.6 Mobile/15E148 Safari/604.1")
            .build())
        if (response.status !in 200..299) throw ForumLoadException("虎扑请求失败（HTTP ${response.status}）")
        return withContext(Dispatchers.Default) {
            try { ForumParser.home(response.body) }
            catch (failure: IllegalArgumentException) { throw ForumLoadException("首页数据暂不可用", failure) }
        }
    }
}
