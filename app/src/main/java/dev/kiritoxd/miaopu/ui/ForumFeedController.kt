// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kiritoxd.miaopu.data.forum.ForumPost
import dev.kiritoxd.miaopu.data.forum.ForumPostPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** A refresh owns a new pagination session; old requests must never append to it. */
internal class ForumFeedController(
    private val scope: CoroutineScope,
    private val firstPage: suspend () -> ForumPostPage,
    private val nextPage: suspend (page: Int, cursor: String) -> ForumPostPage,
) {
    var state by mutableStateOf<LoadState<ForumPostPage>>(LoadState.Loading)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var moreError by mutableStateOf<String?>(null)
        private set

    private var pageNumber = 2
    private val consumedCursors = mutableSetOf<String>()
    private val requests = TargetRequestGate()
    private var job: Job? = null

    fun loadFirst() {
        val token = requests.begin()
        job?.cancel()
        pageNumber = 2
        consumedCursors.clear()
        loadingMore = false
        moreError = null
        state = LoadState.Loading
        job = scope.launch {
            val result = loadForum(firstPage)
            ensureActive()
            if (requests.complete(token)) state = result
        }
    }

    fun loadMore() {
        val current = (state as? LoadState.Ready)?.value ?: return
        val cursor = current.nextCursor
        if (cursor.isEmpty() || loadingMore) return
        val token = requests.begin()
        loadingMore = true
        moreError = null
        job = scope.launch {
            val result = loadForum { nextPage(pageNumber, cursor) }
            ensureActive()
            if (!requests.complete(token)) return@launch
            when (result) {
                is LoadState.Ready -> {
                    consumedCursors += cursor
                    pageNumber++
                    state = LoadState.Ready(
                        ForumPostPage(
                            posts = (current.posts + result.value.posts).distinctBy(ForumPost::id),
                            nextCursor = result.value.nextCursor.takeUnless { it in consumedCursors }.orEmpty(),
                        ),
                    )
                }
                is LoadState.Failed -> moreError = result.message
                LoadState.Loading -> Unit
            }
            loadingMore = false
        }
    }
}
