// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import dev.kiritoxd.miaopu.data.forum.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text

@Composable
internal fun ForumCategoriesScreen(onBack: () -> Unit, onTopic: (ForumTopic) -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().navigationBarsPadding()) {
        HupuTopBar("专区", onBack)
        HupuZones(onTopic)
    }
}

@Composable
internal fun ForumFeedScreen(topicId: Long, title: String, onBack: () -> Unit, onPost: (ForumPost) -> Unit) {
    val feed = viewModel(key = "forum:feed:$topicId") { ForumFeedViewModel(topicId) }.feed
    val listState = rememberLazyListState()
    LaunchedEffect(feed, listState) {
        snapshotFlow {
            val page = (feed.state as? LoadState.Ready)?.value
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()
            page != null && last != null && last.index >= page.posts.size - 2
        }.distinctUntilChanged().filter { it }.collect { if (feed.moreError == null) feed.loadMore() }
    }
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().navigationBarsPadding()) {
        when (val state = feed.state) {
            LoadState.Loading -> { HupuTopBar(title, onBack); ForumStatePane("正在加载", "正在加载帖子", loading = true) }
            is LoadState.Failed -> { HupuTopBar(title, onBack); ForumStatePane("加载失败", state.message, onRetry = feed::loadFirst) }
            is LoadState.Ready -> LazyColumn(Modifier.fillMaxSize(), state = listState) {
                item(key = "header") {
                    Column(Modifier.fillMaxWidth().background(Color(0xFF28452B))) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            HupuAction("返回", onBack, Color.White)
                            HupuAction("刷新", feed::loadFirst, Color.White)
                        }
                        Row(Modifier.padding(16.dp).heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                                Text(if (title.contains("步行街")) "JRs" else title.take(1), color = HupuRed, fontWeight = FontWeight.Black, fontSize = 22.sp)
                            }
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(title, color = Color.White, fontSize = 20.sp)
                                Text("专区讨论", color = Color(0xFFCDD5CD), fontSize = 12.sp)
                            }
                        }
                    }
                    Text("理性发言，友善讨论", Modifier.padding(horizontal = 16.dp, vertical = 18.dp), color = HupuMuted, fontSize = 13.sp)
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column { Text("全部", color = HupuInk, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Spacer(Modifier.height(10.dp)); Spacer(Modifier.width(30.dp).height(3.dp).background(HupuRed)) }
                        Spacer(Modifier.weight(1f))
                        Text("全部帖子", color = HupuMuted, fontSize = 13.sp)
                    }
                    HupuLine()
                }
                items(state.value.posts, key = { "post:${it.id}" }) { post ->
                    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "打开帖子", onClick = { onPost(post) }).padding(16.dp)) {
                        Text(post.author, color = HupuMuted, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(post.title, color = HupuInk, fontSize = 17.sp, lineHeight = 25.sp)
                        post.thumbnailUrl?.let { AsyncImage(it, "帖子预览图", Modifier.padding(top = 8.dp).height(100.dp), contentScale = ContentScale.FillHeight) }
                        Text(listOfNotNull("${post.replyCount} 回复", post.createdAtFormat).joinToString(" / "),
                            Modifier.padding(top = 10.dp), color = HupuMuted, fontSize = 12.sp)
                    }
                    HupuLine()
                }
                if (state.value.posts.isEmpty()) item { Text("暂无帖子", Modifier.padding(24.dp), color = HupuMuted) }
                item(key = "pagination") {
                    when {
                        feed.loadingMore -> ForumProgress("正在加载更多帖子…")
                        feed.moreError != null -> HupuAction("${feed.moreError}，点此重试", feed::loadMore)
                        state.value.nextCursor.isNotEmpty() -> HupuAction("加载更多", feed::loadMore)
                        else -> ForumProgress("已显示全部帖子")
                    }
                }
            }
        }
    }
}

internal fun hupuShareUrl(id: Long): String { require(id > 0); return "https://m.hupu.com/bbs-share/$id.html" }

@Composable
internal fun ForumThreadScreen(threadId: Long, onBack: () -> Unit) {
    val state = viewModel(key = "forum:thread:$threadId") { ForumThreadViewModel(threadId) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var replyPath by rememberSaveable(threadId) { mutableStateOf(emptyList<String>()) }
    var sharing by rememberSaveable(threadId) { mutableStateOf(false) }
    var brightest by rememberSaveable(threadId) { mutableStateOf(true) }
    val context = LocalContext.current
    val readOnly = { Toast.makeText(context, "只读浏览，暂不支持发表评论或点赞", Toast.LENGTH_SHORT).show(); Unit }
    val openReplies: (ForumComment) -> Unit = { comment ->
        if (comment.id !in replyPath) {
            replyPath = replyPath + comment.id
            if (!state.repliesFor(comment.id).expanded) state.toggleReplies(comment.id)
        }
    }
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().navigationBarsPadding()) {
        HupuTopBar("", onBack) { HupuAction("分享", { sharing = true }) }
        when (val thread = state.thread) {
            LoadState.Loading -> Box(Modifier.weight(1f)) { ForumStatePane("正在加载", "正在加载正文", loading = true) }
            is LoadState.Failed -> Box(Modifier.weight(1f)) { ForumStatePane("加载失败", thread.message, onRetry = state::loadThread) }
            is LoadState.Ready -> {
                LazyColumn(Modifier.weight(1f), state = list) {
                    item(key = "body") {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(thread.value.title, color = HupuInk, fontSize = 21.sp, lineHeight = 29.sp)
                            Row(Modifier.padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                                ForumAvatar(thread.value.author, thread.value.avatarUrl, 36.dp)
                                Column(Modifier.padding(start = 8.dp)) {
                                    Text(thread.value.author, color = HupuInk, fontSize = 14.sp)
                                    thread.value.createdAtFormat?.let { Text(it, color = HupuMuted, fontSize = 12.sp) }
                                }
                            }
                            thread.value.body.forEach { ReferenceBody(it, article = true) }
                            if (thread.value.body.isEmpty()) Text("没有可显示的图文正文", color = HupuMuted)
                            thread.value.viewCount?.let { Text("阅读 $it", Modifier.padding(top = 24.dp, bottom = 16.dp), color = HupuMuted, fontSize = 12.sp) }
                        }
                        Spacer(Modifier.fillMaxWidth().height(7.dp).background(HupuRule))
                    }
                    item(key = "comment-heading") {
                        val count = (state.comments as? LoadState.Ready)?.value?.comments?.size ?: 0
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("全部回复", Modifier.weight(1f), color = HupuInk, fontSize = 17.sp)
                            Text("已加载 $count 条", color = HupuMuted, fontSize = 10.sp)
                            HupuAction("最亮", { brightest = true }, if (brightest) HupuInk else HupuMuted)
                            HupuAction("最早", { brightest = false }, if (!brightest) HupuInk else HupuMuted)
                        }
                        HupuLine()
                    }
                    when (val comments = state.comments) {
                        LoadState.Loading -> item { ForumProgress("正在加载回复…") }
                        is LoadState.Failed -> item { HupuAction("${comments.message}，重试评论", state::loadComments) }
                        is LoadState.Ready -> {
                            val sorted = orderForumComments(comments.value.comments, brightest)
                            items(sorted, key = { "comment:${it.id}" }) { comment -> ReferenceComment(comment, openReplies) }
                            if (sorted.isEmpty()) item { ForumProgress("还没有回复") }
                            if (comments.value.current < comments.value.total) item(key = "comments:more") {
                                if (state.loadingMoreComments) ForumProgress("正在加载更多回复…")
                                else HupuAction(state.moreCommentsError?.let { "$it，点此重试" } ?: "加载更多评论", state::loadMoreComments)
                            }
                        }
                    }
                }
                HupuLine()
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    HupuAction("我来评论", readOnly, HupuMuted, Modifier.weight(1f).background(HupuRule))
                    HupuAction("赞 ${thread.value.recommendCount ?: ""}", readOnly)
                    HupuAction("回复", {
                        scope.launch { list.animateScrollToItem(1) }
                    })
                    HupuAction("↗", { sharing = true })
                }
            }
        }
    }
    replyPath.lastOrNull()?.let { pid -> state.commentById(pid)?.let { parent ->
        ReferenceReplySheet(state, parent, { replyPath = replyPath.dropLast(1) }, openReplies)
    } }
    if (sharing) ReferenceShareSheet(threadId) { sharing = false }
}

internal fun orderForumComments(comments: List<ForumComment>, brightest: Boolean): List<ForumComment> =
    if (brightest) comments.sortedByDescending(ForumComment::lightCount)
    else comments.sortedWith(compareBy<ForumComment> { it.id.toLongOrNull() ?: Long.MAX_VALUE }.thenBy { it.id })

@Composable
private fun ReferenceComment(comment: ForumComment, onReplies: (ForumComment) -> Unit, showReplyEntry: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp)) {
        ForumAvatar(comment.author, comment.avatarUrl, 32.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(comment.author, color = HupuInk, fontSize = 14.sp)
            comment.createdAtFormat?.let { Text(it, Modifier.padding(top = 3.dp), color = HupuMuted, fontSize = 12.sp) }
            Spacer(Modifier.height(10.dp))
            comment.quote?.let { quote ->
                Column(Modifier.fillMaxWidth().background(HupuRule).padding(10.dp)) {
                    if (quote.author.isNotEmpty()) Text("${quote.author}：", color = HupuMuted, fontSize = 13.sp)
                    quote.body.forEach { ReferenceBody(it) }
                }
                Spacer(Modifier.height(10.dp))
            }
            comment.body.forEach { ReferenceBody(it) }
            if (showReplyEntry && comment.replyCount > 0) HupuAction("查看${comment.replyCount}条回复 ›", { onReplies(comment) }, HupuBlue)
            Text("亮了（${comment.lightCount}）", Modifier.padding(top = 12.dp), color = HupuMuted, fontSize = 12.sp)
        }
    }
    HupuLine()
}

@Composable
private fun ReferenceReplySheet(state: ForumThreadViewModel, parent: ForumComment, onBack: () -> Unit, onReplies: (ForumComment) -> Unit) {
    val savedLists = rememberSaveableStateHolder()
    val replies = state.repliesFor(parent.id)
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 44.dp).navigationBarsPadding()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(Color.White)) {
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                HupuAction("关闭", onBack)
                Text("查看回复", Modifier.weight(1f), color = HupuInk, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            HupuLine()
            savedLists.SaveableStateProvider(parent.id) {
                LazyColumn(Modifier.weight(1f), state = rememberLazyListState()) {
                    item(key = "parent") { ReferenceComment(parent, {}, showReplyEntry = false) }
                    item { Text("全部回复", Modifier.padding(16.dp), color = HupuInk, fontSize = 16.sp) }
                    items(replies.page?.replies.orEmpty(), key = { "reply:${it.id}" }) { ReferenceComment(it, onReplies) }
                    item {
                        when {
                            replies.loading -> ForumProgress("正在加载回复…")
                            replies.error != null -> HupuAction("${replies.error}，重试", { state.loadMoreReplies(parent.id) })
                            replies.page?.nextMaxPid != null -> HupuAction("加载更多回复", { state.loadMoreReplies(parent.id) })
                            replies.page?.replies.isNullOrEmpty() -> ForumProgress("没有可显示的回复")
                        }
                    }
                }
            }
            HupuLine()
            HupuAction("返回上一层", onBack, HupuMuted, Modifier.fillMaxWidth().background(HupuRule))
        }
    }
}

@Composable
private fun ReferenceShareSheet(threadId: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val url = hupuShareUrl(threadId)
    fun send(packageName: String?, destination: String? = null) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
        if (packageName != null && destination != null) {
            intent.setPackage(packageName)
            val target = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .firstOrNull { it.activityInfo.exported && shareDestinationMatches(it.loadLabel(context.packageManager).toString(), destination) }
            if (target == null) {
                Toast.makeText(context, "此渠道暂不支持文本链接，请复制链接或使用更多分享", Toast.LENGTH_SHORT).show()
                return
            }
            intent.component = ComponentName(target.activityInfo.packageName, target.activityInfo.name)
        }
        try { context.startActivity(if (packageName == null) Intent.createChooser(intent, "分享帖子") else intent.setPackage(packageName)) }
        catch (_: ActivityNotFoundException) { Toast.makeText(context, "未安装对应应用，可复制链接分享", Toast.LENGTH_SHORT).show() }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding()) {
                Text("分享帖子", Modifier.align(Alignment.CenterHorizontally).padding(16.dp), color = HupuInk, fontSize = 17.sp)
                listOf(listOf("微信好友", "微信朋友圈", "QQ好友", "QQ空间"), listOf("新浪微博", "复制链接", "更多")).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { label -> HupuAction(label, {
                            when (label) {
                                "复制链接" -> {
                                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("帖子链接", url))
                                    Toast.makeText(context, "链接已复制", Toast.LENGTH_SHORT).show(); onDismiss()
                                }
                                "更多" -> send(null)
                                "QQ好友", "QQ空间" -> send("com.tencent.mobileqq", label)
                                "新浪微博" -> send("com.sina.weibo")
                                else -> send("com.tencent.mm", label)
                            }
                        }) }
                    }
                }
                HupuLine(); HupuAction("取消", onDismiss, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** Never silently route Moments/Qzone to the ordinary friend-share activity. */
internal fun shareDestinationMatches(activityLabel: String, destination: String): Boolean {
    val label = activityLabel.lowercase()
    return when (destination) {
        "微信朋友圈" -> "朋友圈" in label || "moments" in label
        "微信好友" -> ("朋友" in label || "好友" in label || "chat" in label) && "朋友圈" !in label && "moments" !in label
        "QQ空间" -> "空间" in label || "qzone" in label
        "QQ好友" -> ("好友" in label || "friend" in label) && "空间" !in label && "qzone" !in label
        else -> false
    }
}

@Composable
private fun ReferenceBody(block: ForumBlock, article: Boolean = false) {
    when (block) {
        is ForumBlock.Text -> Text(block.text, Modifier.padding(bottom = 10.dp), color = HupuInk,
            fontSize = if (article) 18.sp else 16.sp, lineHeight = if (article) 28.sp else 25.sp)
        is ForumBlock.Image -> AsyncImage(block.url, if (article) "正文图片" else "评论图片",
            Modifier.fillMaxWidth().padding(vertical = 5.dp), contentScale = ContentScale.FillWidth)
        is ForumBlock.Video -> ForumInlineVideo(block, Modifier.fillMaxWidth())
    }
}

@Composable
private fun ForumProgress(label: String) { Text(label, Modifier.padding(20.dp), color = HupuMuted, fontSize = 13.sp) }
