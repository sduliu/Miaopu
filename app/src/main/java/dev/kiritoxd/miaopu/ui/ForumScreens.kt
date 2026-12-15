// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import dev.kiritoxd.miaopu.data.forum.ForumBlock
import dev.kiritoxd.miaopu.data.forum.ForumCategory
import dev.kiritoxd.miaopu.data.forum.ForumComment
import dev.kiritoxd.miaopu.data.forum.ForumPost
import dev.kiritoxd.miaopu.data.forum.ForumRepository
import dev.kiritoxd.miaopu.data.forum.ForumTopic
import kotlinx.coroutines.flow.filter
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun ForumCategoriesScreen(onBack: () -> Unit, onTopic: (ForumTopic) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    val categories by produceState<LoadState<List<ForumCategory>>>(
        LoadState.Loading, attempt,
    ) {
        value = LoadState.Loading
        value = loadForum(ForumRepository::categories)
    }
    ForumScaffold("论坛", onBack) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        when (val state = categories) {
            LoadState.Loading -> LoadingPane("正在加载专区", modifier)
            is LoadState.Failed -> ErrorPane(state.message, true, { attempt++ }, modifier)
            is LoadState.Ready -> if (state.value.isEmpty()) {
                EmptyPane("还没有专区", modifier)
            } else {
                LazyColumn(modifier, contentPadding = PaddingValues(bottom = 16.dp)) {
                    state.value.forEach { category ->
                        item(key = "category:${category.id}") { SectionHeading(category.name) }
                        items(category.topics, key = { "${category.id}:${it.id}" }) { topic ->
                            ArrowPreference(title = topic.name, onClick = { onTopic(topic) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ForumFeedScreen(topicId: Long, title: String, onBack: () -> Unit, onPost: (ForumPost) -> Unit) {
    val feed = viewModel { ForumFeedViewModel(topicId) }
    val listState = rememberLazyListState()
    LaunchedEffect(feed, listState) {
        snapshotFlow {
            val page = (feed.state as? LoadState.Ready)?.value
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()
            page != null && lastVisible != null && lastVisible.index >= page.posts.lastIndex
        }.filter { it }.collect {
            if (feed.moreError == null) feed.loadMore()
        }
    }
    ForumScaffold(title, onBack) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        when (val state = feed.state) {
            LoadState.Loading -> LoadingPane("正在加载帖子", modifier)
            is LoadState.Failed -> ErrorPane(state.message, true, feed::loadFirst, modifier)
            is LoadState.Ready -> if (state.value.posts.isEmpty()) {
                EmptyPane("还没有帖子", modifier)
            } else {
                LazyColumn(modifier, state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(state.value.posts, key = ForumPost::id) { post ->
                        ArrowPreference(
                            title = post.title,
                            summary = "${post.author} · ${post.replyCount} 条回复",
                            onClick = { onPost(post) },
                        )
                    }
                    if (state.value.nextCursor.isNotEmpty()) {
                        item {
                            when {
                                feed.loadingMore -> ForumLabel("正在加载更多帖子…")
                                feed.moreError != null -> TextButton(
                                    "${feed.moreError}，点此重试", onClick = feed::loadMore,
                                )
                                else -> TextButton("加载更多", onClick = feed::loadMore)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ForumThreadScreen(threadId: Long, onBack: () -> Unit) {
    val state = viewModel { ForumThreadViewModel(threadId) }
    ForumScaffold("帖子详情", onBack) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        when (val thread = state.thread) {
            LoadState.Loading -> LoadingPane("正在加载正文", modifier)
            is LoadState.Failed -> ErrorPane(thread.message, true, state::loadThread, modifier)
            is LoadState.Ready -> LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
                item { PageHeading(thread.value.title, thread.value.author) }
                if (thread.value.body.isEmpty()) {
                    item { ForumLabel("没有可显示的图文正文") }
                } else {
                    items(thread.value.body) { block ->
                        ForumBodyBlock(block, "正文图片", Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                    }
                }
                item { SectionHeading("评论") }
                when (val comments = state.comments) {
                    LoadState.Loading -> item { ForumLabel("正在加载评论…") }
                    is LoadState.Failed -> item {
                        TextButton("${comments.message}，重试评论", onClick = state::loadComments)
                    }
                    is LoadState.Ready -> {
                        if (comments.value.comments.isEmpty()) item { ForumLabel("还没有评论") }
                        comments.value.comments.forEach { comment ->
                            commentWithReplies(comment, state)
                        }
                        if (comments.value.current < comments.value.total) {
                            item(key = "comments:more") {
                                ForumMoreButton(
                                    "加载更多评论", "正在加载更多评论…",
                                    state.loadingMoreComments, state.moreCommentsError, state::loadMoreComments,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.commentWithReplies(comment: ForumComment, state: ForumThreadViewModel) {
    val replies = state.repliesFor(comment.id)
    item(key = "comment:${comment.id}") {
        ForumCommentItem(comment, Modifier.padding(horizontal = 20.dp)) {
            if (comment.replyCount > 0) {
                val label = if (replies.expanded) "收起回复" else "${comment.replyCount} 条回复"
                TextButton(label, onClick = { state.toggleReplies(comment.id) })
            }
        }
    }
    if (!replies.expanded) return
    items(replies.page?.replies.orEmpty(), key = { "reply:${comment.id}:${it.id}" }) { reply ->
        ForumCommentItem(reply, Modifier.padding(start = 40.dp, end = 20.dp))
    }
    if (replies.loading || replies.error != null || replies.page?.nextMaxPid != null) {
        item(key = "replies:more:${comment.id}") {
            Column(Modifier.padding(start = 40.dp, end = 20.dp)) {
                ForumMoreButton("加载更多回复", "正在加载回复…", replies.loading, replies.error) {
                    state.loadMoreReplies(comment.id)
                }
            }
        }
    } else if (replies.page?.replies?.isEmpty() == true) {
        item(key = "replies:empty:${comment.id}") { ForumLabel("没有可显示的回复") }
    }
}

@Composable
private fun ForumCommentItem(
    comment: ForumComment,
    modifier: Modifier,
    footer: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("${comment.author} · 亮了 ${comment.lightCount}", style = MiuixTheme.textStyles.footnote1)
        comment.body.forEach { ForumBodyBlock(it, "评论图片") }
        footer()
    }
}

@Composable
private fun ForumMoreButton(label: String, loadingLabel: String, loading: Boolean, error: String?, onClick: () -> Unit) {
    if (loading) ForumLabel(loadingLabel)
    else TextButton(if (error == null) label else "${error}，点此重试", onClick = onClick)
}

@Composable
private fun ForumBodyBlock(block: ForumBlock, imageLabel: String, modifier: Modifier = Modifier) {
    when (block) {
        is ForumBlock.Text -> Text(block.text, modifier)
        is ForumBlock.Image -> AsyncImage(
            model = block.url,
            contentDescription = imageLabel,
            modifier = modifier.fillMaxWidth(),
            contentScale = ContentScale.FillWidth,
        )
        is ForumBlock.Video -> ForumInlineVideo(block, modifier)
    }
}

@Composable
private fun ForumLabel(text: String) {
    Text(text, Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
}

@Composable
private fun ForumScaffold(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            SmallTopAppBar(title = title, navigationIcon = {
                TopBarIconButton(onClick = onBack) { Icon(MiaopuIcons.ChevronLeft, "返回") }
            })
        },
        content = content,
    )
}
