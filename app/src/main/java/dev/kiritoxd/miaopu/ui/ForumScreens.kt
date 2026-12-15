// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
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
            LoadState.Loading -> ForumStatePane("正在加载", "正在加载专区", modifier, loading = true)
            is LoadState.Failed -> ForumStatePane("加载失败", state.message, modifier, onRetry = { attempt++ })
            is LoadState.Ready -> if (state.value.isEmpty()) {
                ForumStatePane("暂无内容", "还没有专区", modifier)
            } else {
                LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.value.forEach { category ->
                        item(key = "category:${category.id}") { SectionHeading(category.name) }
                        items(category.topics.chunked(2), key = { "${category.id}:${it.first().id}" }) { topics ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                topics.forEach { topic ->
                                    ForumTopicCard(topic, { onTopic(topic) }, Modifier.weight(1f))
                                }
                                if (topics.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ForumFeedScreen(topicId: Long, title: String, onBack: () -> Unit, onPost: (ForumPost) -> Unit) {
    val feed = viewModel(key = "forum:feed:$topicId") { ForumFeedViewModel(topicId) }.feed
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
            LoadState.Loading -> ForumStatePane("正在加载", "正在加载帖子", modifier, loading = true)
            is LoadState.Failed -> ForumStatePane("加载失败", state.message, modifier, onRetry = feed::loadFirst)
            is LoadState.Ready -> if (state.value.posts.isEmpty()) {
                ForumStatePane("暂无内容", "还没有帖子", modifier)
            } else {
                LazyColumn(modifier, state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.value.posts, key = ForumPost::id) { post ->
                        ForumPostCard(post, onClick = { onPost(post) })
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
    val state = viewModel(key = "forum:thread:$threadId") { ForumThreadViewModel(threadId) }
    ForumScaffold("帖子详情", onBack) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        when (val thread = state.thread) {
            LoadState.Loading -> ForumStatePane("正在加载", "正在加载正文", modifier, loading = true)
            is LoadState.Failed -> ForumStatePane("加载失败", thread.message, modifier, onRetry = state::loadThread)
            is LoadState.Ready -> LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        cornerRadius = 20.dp, insideMargin = PaddingValues(18.dp)) {
                        Text(thread.value.title, style = MiuixTheme.textStyles.title2,
                            fontWeight = FontWeight.Bold)
                        Row(Modifier.padding(top = 16.dp, bottom = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ForumAvatar(thread.value.author, thread.value.avatarUrl, size = 40.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(thread.value.author, style = MiuixTheme.textStyles.body2,
                                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                thread.value.createdAtFormat?.let { ForumMetadata(it) }
                            }
                        }
                        val statistics = listOfNotNull(
                            thread.value.recommendCount?.let { "推荐 $it" },
                            thread.value.replyCount?.let { "$it 评论" },
                            thread.value.viewCount?.let { "$it 浏览" },
                        )
                        if (statistics.isNotEmpty()) {
                            FlowRow(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                statistics.forEach { TagPill(it) }
                            }
                        }
                        ForumDivider()
                        Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            if (thread.value.body.isEmpty()) {
                                Text("没有可显示的图文正文", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                            thread.value.body.forEach { block -> ForumBodyBlock(block, "正文图片", article = true) }
                        }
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
        ForumCommentItem(comment, Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp)) {
            if (comment.replyCount > 0) {
                val label = if (replies.expanded) "收起回复" else "${comment.replyCount} 条回复"
                TextButton(label, onClick = { state.toggleReplies(comment.id) })
            }
        }
    }
    if (!replies.expanded) return
    items(replies.page?.replies.orEmpty(), key = { "reply:${comment.id}:${it.id}" }) { reply ->
        ForumReplyQuote {
            ForumCommentItem(reply, Modifier, quoted = true)
        }
    }
    if (replies.loading || replies.error != null || replies.page?.nextMaxPid != null) {
        item(key = "replies:more:${comment.id}") {
            ForumReplyQuote {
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
    quoted: Boolean = false,
    footer: @Composable () -> Unit = {},
) {
    val content: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ForumAvatar(comment.author, comment.avatarUrl, size = if (quoted) 28.dp else 34.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(comment.author, Modifier.weight(1f), style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TagPill("亮了 ${comment.lightCount}")
                }
                val metadata = listOfNotNull(comment.createdAtFormat,
                    comment.floor?.let { "${it}楼" }).joinToString(" · ")
                if (metadata.isNotBlank()) ForumMetadata(metadata)
                comment.body.forEach { ForumBodyBlock(it, "评论图片") }
                footer()
            }
        }
        ForumDivider(Modifier.padding(top = 14.dp))
    }
    if (quoted) Column(modifier.padding(12.dp)) { content() }
    else Card(modifier.fillMaxWidth(), cornerRadius = 18.dp, insideMargin = PaddingValues(14.dp)) { content() }
}

@Composable
private fun ForumReplyQuote(content: @Composable () -> Unit) {
    val ruleColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.35f)
    Box(Modifier.fillMaxWidth().padding(start = 32.dp, end = 16.dp, bottom = 8.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
        // Paint the rule at the measured height; intrinsic sizing can collapse unloaded Coil images.
        .drawBehind { drawRect(ruleColor, size = Size(3.dp.toPx(), size.height)) }
        .padding(start = 3.dp)) {
        content()
    }
}

@Composable
private fun ForumMoreButton(label: String, loadingLabel: String, loading: Boolean, error: String?, onClick: () -> Unit) {
    if (loading) ForumLabel(loadingLabel)
    else TextButton(if (error == null) label else "${error}，点此重试", onClick = onClick)
}

@Composable
private fun ForumBodyBlock(block: ForumBlock, imageLabel: String, modifier: Modifier = Modifier, article: Boolean = false) {
    when (block) {
        is ForumBlock.Text -> if (article) {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                block.text.lines().filter(String::isNotBlank).forEach { paragraph ->
                    Text(paragraph, fontSize = 17.sp, lineHeight = 27.sp)
                }
            }
        } else Text(block.text, modifier, fontSize = 15.sp, lineHeight = 23.sp)
        is ForumBlock.Image -> AsyncImage(
            model = block.url,
            contentDescription = imageLabel,
            modifier = modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.FillWidth,
        )
        is ForumBlock.Video -> ForumInlineVideo(block, modifier)
    }
}

@Composable
private fun ForumLabel(text: String) {
    Text(text, Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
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
