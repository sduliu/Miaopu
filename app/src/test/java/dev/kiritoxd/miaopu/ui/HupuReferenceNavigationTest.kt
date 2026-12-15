// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.ui

import dev.kiritoxd.miaopu.data.forum.ForumComment
import org.junit.Assert.*
import org.junit.Test

class HupuReferenceNavigationTest {
    @Test fun destinationShortcutsCannotFallBackToAnUnrelatedShareActivity() {
        assertTrue(shareDestinationMatches("分享到朋友圈", "微信朋友圈"))
        assertFalse(shareDestinationMatches("发送给朋友", "微信朋友圈"))
        assertFalse(shareDestinationMatches("分享到朋友圈", "微信好友"))
        assertTrue(shareDestinationMatches("分享到QQ空间", "QQ空间"))
        assertFalse(shareDestinationMatches("发送给好友", "QQ空间"))
        assertFalse(shareDestinationMatches("微信", "微信好友"))
    }
    @Test fun visibleSearchRecognizesOnlyPositiveIdsOrKnownHupuThreadUrls() {
        listOf("643970681", "https://bbs.hupu.com/643970681.html", "https://m.hupu.com/bbs/643970681.html",
            "https://m.hupu.com/bbs-share/643970681.html?share=1").forEach { assertEquals(643970681L, hupuThreadId(it)) }
        listOf("0", "-1", "99999999999999999999999", "https://evil.example/643970681.html",
            "https://m.hupu.com.evil.example/bbs/643970681.html", "普通搜索词").forEach { assertNull(hupuThreadId(it)) }
    }

    @Test fun loadedReplySortingKeepsServerObjectsAndDoesNotUsePopularityAsAFloor() {
        val a = ForumComment("200", "a", emptyList(), 10, 0)
        val b = ForumComment("100", "b", emptyList(), 1, 0)
        assertEquals(listOf(a, b), orderForumComments(listOf(b, a), true))
        assertEquals(listOf(b, a), orderForumComments(listOf(a, b), false))
        assertNull(a.floor)
        assertEquals("https://m.hupu.com/bbs-share/643970681.html", hupuShareUrl(643970681))
    }
}
