// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.data.forum

import org.jsoup.Jsoup
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ForumReferenceDataTest {
    @Test fun publicHomePreservesThreadIdentityAndActualBoardAndImages() {
        val rows = ForumParser.home(fixture("home.html"))
        assertEquals(4, rows.size)
        assertEquals(644671396L, rows.first().id)
        assertEquals("国际足球资讯", rows.first().board)
        assertTrue(rows.first().images.single().startsWith("https://"))
        assertTrue(rows.first().title.contains("亚马尔"))
    }

    @Test fun homeDropsAdsWithoutThreadIdsAndDeduplicatesFeedCards() {
        val data = Jsoup.parse(fixture("home.html")).selectFirst("script#__NEXT_DATA__")!!.data()
        val page = Json.parseToJsonElement(data).jsonObject["props"]!!.jsonObject["pageProps"]!!.jsonObject
        val rows = page["res"]!!.jsonArray
        val variant = buildJsonObject { put("props", buildJsonObject { put("pageProps", buildJsonObject {
            put("res", JsonArray(listOf(buildJsonObject { put("type", "ad"); put("title", "推广") }) + rows + rows.first()))
        }) }) }
        assertEquals(4, ForumParser.home("<script id='__NEXT_DATA__'>$variant</script>").size)
    }

    @Test fun zoneIconsAndCountsComeFromThePublicResponse() {
        val first = ForumParser.categories(fixture("zones.html")).first().topics.first()
        assertEquals("步行街主干道", first.name)
        assertEquals("https://i1.hoopchina.com.cn/marketing-activity/25318-bw7gqp.png", first.logoUrl)
        assertEquals("62.9万", first.countLabel)
    }

    @Test fun commentsPreserveQuotedAuthorAndBodySeparatelyFromTheReply() {
        val comments = ForumParser.comments(fixture("comments.html")).comments
        val quoted = comments.first { it.quote != null }
        assertTrue(quoted.quote!!.author.isNotBlank())
        assertTrue(quoted.quote!!.body.isNotEmpty())
        assertNotEquals(quoted.body, quoted.quote!!.body)
        assertTrue(ForumParser.replies(fixture("replies-page1.json")).replies.any { it.quote != null })
    }

    private fun fixture(name: String) = javaClass.getResource("/forum/$name")!!.readText()
}
