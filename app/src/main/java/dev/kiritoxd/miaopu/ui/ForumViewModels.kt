// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.kiritoxd.miaopu.data.forum.ForumComment
import dev.kiritoxd.miaopu.data.forum.ForumCommentPage
import dev.kiritoxd.miaopu.data.forum.ForumLoadException
import dev.kiritoxd.miaopu.data.forum.ForumPost
import dev.kiritoxd.miaopu.data.forum.ForumPostPage
import dev.kiritoxd.miaopu.data.forum.ForumReplyPage
import dev.kiritoxd.miaopu.data.forum.ForumRepository
import dev.kiritoxd.miaopu.data.forum.ForumThread
import kotlinx.coroutines.launch
import java.io.IOException

internal class ForumFeedViewModel(private val topicId: Long) : ViewModel() {
    var state by mutableStateOf<LoadState<ForumPostPage>>(LoadState.Loading)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var moreError by mutableStateOf<String?>(null)
        private set
    private var nextPage = 2
    private val consumedCursors = mutableSetOf<String>()

    init {
        loadFirst()
    }

    fun loadFirst() {
        state = LoadState.Loading
        viewModelScope.launch { state = loadForum { ForumRepository.firstPage(topicId) } }
    }

    fun loadMore() {
        val current = (state as? LoadState.Ready)?.value ?: return
        val cursor = current.nextCursor
        if (cursor.isEmpty() || loadingMore) return
        loadingMore = true
        moreError = null
        viewModelScope.launch {
            when (val result = loadForum { ForumRepository.nextPage(topicId, nextPage, cursor) }) {
                is LoadState.Ready -> {
                    consumedCursors += cursor
                    nextPage++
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

internal class ForumThreadViewModel(private val threadId: Long) : ViewModel() {
    var thread by mutableStateOf<LoadState<ForumThread>>(LoadState.Loading)
        private set
    var comments by mutableStateOf<LoadState<ForumCommentPage>>(LoadState.Loading)
        private set
    var loadingMoreComments by mutableStateOf(false)
        private set
    var moreCommentsError by mutableStateOf<String?>(null)
        private set
    private val replies = mutableStateMapOf<String, ForumRepliesState>()

    init {
        loadThread()
        loadComments()
    }

    fun loadThread() {
        thread = LoadState.Loading
        viewModelScope.launch { thread = loadForum { ForumRepository.thread(threadId) } }
    }

    fun loadComments() {
        comments = LoadState.Loading
        viewModelScope.launch { comments = loadForum { ForumRepository.comments(threadId) } }
    }

    fun loadMoreComments() {
        val current = (comments as? LoadState.Ready)?.value ?: return
        if (loadingMoreComments || current.current >= current.total) return
        loadingMoreComments = true
        moreCommentsError = null
        viewModelScope.launch {
            when (val result = loadForum { ForumRepository.comments(threadId, current.current + 1) }) {
                is LoadState.Ready -> comments = LoadState.Ready(
                    result.value.copy(comments = (current.comments + result.value.comments).distinctBy(ForumComment::id)),
                )
                is LoadState.Failed -> moreCommentsError = result.message
                LoadState.Loading -> Unit
            }
            loadingMoreComments = false
        }
    }

    fun repliesFor(parentPid: String): ForumRepliesState = replies[parentPid] ?: ForumRepliesState()

    fun toggleReplies(parentPid: String) {
        val current = repliesFor(parentPid)
        replies[parentPid] = current.copy(expanded = !current.expanded)
        if (!current.expanded && current.page == null && current.error == null) loadMoreReplies(parentPid)
    }

    fun loadMoreReplies(parentPid: String) {
        val current = repliesFor(parentPid)
        if (!current.expanded || current.loading) return
        val maxPid = if (current.page == null) "0" else current.page.nextMaxPid ?: return
        replies[parentPid] = current.copy(loading = true, error = null)
        viewModelScope.launch {
            val result = loadForum { ForumRepository.replies(threadId, parentPid, maxPid) }
            val latest = repliesFor(parentPid)
            replies[parentPid] = when (result) {
                is LoadState.Ready -> latest.copy(
                    loading = false,
                    page = ForumReplyPage(
                        replies = (current.page?.replies.orEmpty() + result.value.replies).distinctBy(ForumComment::id),
                        nextMaxPid = result.value.nextMaxPid?.takeUnless { it == maxPid },
                    ),
                )
                is LoadState.Failed -> latest.copy(loading = false, error = result.message)
                LoadState.Loading -> latest.copy(loading = false)
            }
        }
    }
}

internal data class ForumRepliesState(
    val expanded: Boolean = false,
    val loading: Boolean = false,
    val page: ForumReplyPage? = null,
    val error: String? = null,
)

internal suspend fun <T> loadForum(load: suspend () -> T): LoadState<T> = try {
    LoadState.Ready(load())
} catch (failure: ForumLoadException) {
    LoadState.Failed(failure.message.orEmpty(), retryable = true)
} catch (failure: IOException) {
    LoadState.Failed("无法连接虎扑，请检查网络", retryable = true)
}
