// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.ui

import dev.kiritoxd.miaopu.data.forum.ForumPost
import dev.kiritoxd.miaopu.data.forum.ForumPostPage
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

class ForumFeedControllerTest {
    @Test fun refreshRestartsPageNumbersAndCursorHistory() = withScope { scope ->
        val requests = mutableListOf<Pair<Int, String>>()
        val feed = ForumFeedController(scope, { page(1, cursor = "a") }) { number, cursor ->
            requests += number to cursor
            page(number.toLong(), cursor = if (cursor == "a") "b" else "c")
        }
        feed.loadFirst()
        feed.loadMore()
        feed.loadMore()
        feed.loadFirst()
        feed.loadMore()
        assertEquals(listOf(2 to "a", 3 to "b", 2 to "a"), requests)
        assertEquals("b", feed.page().nextCursor)
        assertEquals(listOf(1L, 2L), feed.ids())
    }

    @Test fun failedNextPageKeepsPostsAndRetriesTheSameCursor() = withScope { scope ->
        val requests = mutableListOf<Pair<Int, String>>()
        val feed = ForumFeedController(scope, { page(1, cursor = "a") }) { number, cursor ->
            requests += number to cursor
            if (requests.size == 1) throw IOException("offline")
            page(2)
        }
        feed.loadFirst()
        feed.loadMore()
        assertNotNull(feed.moreError)
        assertFalse(feed.loadingMore)
        assertEquals(listOf(1L), feed.ids())
        feed.loadMore()
        assertEquals(listOf(2 to "a", 2 to "a"), requests)
        assertNull(feed.moreError)
        assertEquals(listOf(1L, 2L), feed.ids())
    }

    @Test fun refreshClearsPreviousPaginationErrors() = withScope { scope ->
        val feed = ForumFeedController(scope, { page(1, cursor = "a") }) { _, _ ->
            throw IOException("offline")
        }
        feed.loadFirst()
        feed.loadMore()
        assertNotNull(feed.moreError)
        feed.loadFirst()
        assertNull(feed.moreError)
        assertFalse(feed.loadingMore)
        assertEquals("a", feed.page().nextCursor)
    }

    @Test fun repeatedCursorsEndPaginationAndDuplicatePostsAreNotAppended() = withScope { scope ->
        var requests = 0
        val feed = ForumFeedController(scope, { page(1, cursor = "a") }) { _, _ ->
            requests++
            ForumPostPage(listOf(post(1), post(2)), "a")
        }
        feed.loadFirst()
        feed.loadMore()
        feed.loadMore()
        assertEquals(1, requests)
        assertEquals(listOf(1L, 2L), feed.ids())
        assertEquals("", feed.page().nextCursor)
    }

    @Test fun cursorCyclesAreAlsoTerminated() = withScope { scope ->
        var requests = 0
        val feed = ForumFeedController(scope, { page(1, cursor = "a") }) { number, cursor ->
            requests++
            page(number.toLong(), cursor = if (cursor == "a") "b" else "a")
        }
        feed.loadFirst()
        repeat(4) { feed.loadMore() }
        assertEquals(2, requests)
        assertEquals(listOf(1L, 2L, 3L), feed.ids())
        assertEquals("", feed.page().nextCursor)
    }

    @Test fun refreshedFeedRejectsLatePaginationEvenWhenTheSourceIgnoresCancellation() = withScope { scope ->
        var firstCalls = 0
        val oldPage = CompletableDeferred<ForumPostPage>()
        val feed = ForumFeedController(scope, {
            page(if (++firstCalls == 1) 1 else 10, cursor = "a")
        }) { _, _ -> withContext(NonCancellable) { oldPage.await() } }
        feed.loadFirst()
        feed.loadMore()
        assertTrue(feed.loadingMore)
        feed.loadFirst()
        oldPage.complete(page(2, cursor = "b"))
        assertEquals(listOf(10L), feed.ids())
        assertEquals("a", feed.page().nextCursor)
        assertFalse(feed.loadingMore)
        assertNull(feed.moreError)
    }

    @Test fun olderFirstPageCannotReplaceNewerRefresh() = withScope { scope ->
        var requests = 0
        val oldPage = CompletableDeferred<ForumPostPage>()
        val feed = ForumFeedController(scope, {
            if (++requests == 1) withContext(NonCancellable) { oldPage.await() } else page(10)
        }) { _, _ -> error("No next page") }
        feed.loadFirst()
        feed.loadFirst()
        oldPage.complete(page(1))
        assertEquals(listOf(10L), feed.ids())
    }

    @Test fun repeatedLoadMoreWhilePendingStartsOnlyOneRequest() = withScope { scope ->
        var requests = 0
        val pending = CompletableDeferred<ForumPostPage>()
        val feed = ForumFeedController(scope, { page(1, cursor = "a") }) { _, _ ->
            requests++
            pending.await()
        }
        feed.loadFirst()
        repeat(3) { feed.loadMore() }
        assertEquals(1, requests)
        pending.complete(page(2))
        assertEquals(listOf(1L, 2L), feed.ids())
        assertFalse(feed.loadingMore)
    }

    private fun page(id: Long, cursor: String = "") = ForumPostPage(listOf(post(id)), cursor)
    private fun post(id: Long) = ForumPost(id, "帖子 $id", "公开作者", 0)
    private fun ForumFeedController.page() = (state as LoadState.Ready).value
    private fun ForumFeedController.ids() = page().posts.map { it.id }

    private fun withScope(block: suspend (CoroutineScope) -> Unit) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try { block(scope) } finally { scope.cancel() }
    }
}
