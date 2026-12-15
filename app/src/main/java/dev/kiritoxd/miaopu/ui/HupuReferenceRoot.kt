// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import dev.kiritoxd.miaopu.data.forum.*
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

internal val HupuRed = Color(0xFFF00020)
internal val HupuInk = Color(0xFF24262A)
internal val HupuMuted = Color(0xFF9398A2)
internal val HupuRule = Color(0xFFF0F1F4)
internal val HupuBlue = Color(0xFF347FFF)

internal class HupuHomeViewModel : ViewModel() {
    var state by mutableStateOf<LoadState<List<HomeArticle>>>(LoadState.Loading)
        private set
    private var loading = false
    init { refresh() }
    fun refresh() {
        if (loading) return
        loading = true
        viewModelScope.launch {
            state = loadForum { HupuHomeRepository.home() }
            loading = false
        }
    }
}

internal class HupuZonesViewModel : ViewModel() {
    var state by mutableStateOf<LoadState<List<ForumCategory>>>(LoadState.Loading)
        private set
    private var loading = false
    init { refresh() }
    fun refresh() {
        if (loading) return
        loading = true
        state = LoadState.Loading
        viewModelScope.launch {
            state = loadForum { ForumRepository.categories() }
            loading = false
        }
    }
}

/** Reference shell: content remains public, live and read-only, not a copied screenshot. */
@Composable
internal fun HupuReferenceRoot(viewModel: MiaopuViewModel, onTopic: (ForumTopic) -> Unit, onThread: (Long) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sports by rememberSaveable { mutableStateOf(false) }
    val holder = rememberSaveableStateHolder()
    val context = LocalContext.current
    val notice: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    // Widget intents still select EVENTS on the shared model, including on a warm activity.
    LaunchedEffect(viewModel.selectedMainSection) {
        if (viewModel.selectedMainSection == MainSection.EVENTS) sports = true
    }
    val closeSports = { sports = false; viewModel.selectMainSection(MainSection.HOME) }
    BackHandler(tab != 0 || sports) { if (sports) closeSports() else tab = 0 }
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().navigationBarsPadding()) {
        Box(Modifier.weight(1f)) {
            holder.SaveableStateProvider(if (sports) "sports" else "tab:$tab") {
                when {
                    sports -> Column {
                        HupuTopBar("赛事", closeSports)
                        Box(Modifier.weight(1f)) { ScheduleScreen(viewModel, onExit = closeSports) }
                    }
                    tab == 1 -> HupuZones(onTopic)
                    tab == 4 -> ProfileContent(viewModel, PaddingValues())
                    else -> HupuHome(onThread, onSports = {
                        // This is the schedule destination, not the old overview tab.
                        viewModel.selectMainSection(MainSection.EVENTS)
                        sports = true
                    }, notice = notice)
                }
            }
        }
        HupuLine()
        Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("首页", "专区", "发布", "深聊", "我的").forEachIndexed { index, label ->
                Column(Modifier.weight(1f).fillMaxHeight().semantics { selected = !sports && tab == index }
                    .clickable(role = Role.Tab, onClickLabel = label) {
                        when (index) {
                            2 -> notice("只读浏览，暂不支持发布")
                            3 -> notice("暂不支持深聊，可前往专区阅读讨论")
                            else -> { closeSports(); tab = index }
                        }
                    }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    if (index == 2) Box(Modifier.size(42.dp).background(HupuRed, CircleShape), contentAlignment = Alignment.Center) {
                        Text("+", color = Color.White, fontSize = 34.sp)
                    } else {
                        val icon = when (index) { 0 -> MiaopuIcons.House; 1 -> LucideIcons.MessageSquare; 3 -> MiaopuIcons.RefreshCw; else -> MiaopuIcons.CircleUserRound }
                        Icon(icon, null, Modifier.size(25.dp), tint = if (tab == index && !sports) HupuInk else HupuMuted)
                        Text(label, fontSize = 12.sp, color = if (tab == index && !sports) HupuInk else HupuMuted)
                    }
                }
            }
        }
    }
}

@Composable
internal fun HupuLogo() {
    Text("喵扑", color = HupuRed, fontSize = 25.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic)
}

@Composable
internal fun HupuAction(label: String, onClick: () -> Unit, color: Color = HupuInk, modifier: Modifier = Modifier) {
    Box(modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
        .clickable(role = Role.Button, onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = color, fontSize = 14.sp)
    }
}

@Composable
internal fun HupuTopBar(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = "返回", onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(MiaopuIcons.ChevronLeft, "返回", Modifier.size(24.dp), tint = HupuInk)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (title.isEmpty()) HupuLogo() else Text(title, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = HupuInk)
        }
        Row(Modifier.widthIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
    HupuLine()
}

@Composable
internal fun HupuLine() { Spacer(Modifier.fillMaxWidth().height(0.5.dp).background(HupuRule)) }

@Composable
internal fun HupuSearch(value: String, onChange: (String) -> Unit, onSearch: () -> Unit) {
    Row(Modifier.weightlessSearch(), verticalAlignment = Alignment.CenterVertically) {
        Icon(MiaopuIcons.Search, null, Modifier.padding(start = 8.dp).size(18.dp), tint = HupuMuted)
        Box(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            if (value.isBlank()) Text("搜索标题 / 帖子链接或 ID", color = HupuMuted, fontSize = 13.sp)
            BasicTextField(value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = "搜索帖子" },
                singleLine = true, textStyle = TextStyle(color = HupuInk, fontSize = 13.sp))
        }
        Box(Modifier.background(HupuRed).clickable(role = Role.Button, onClickLabel = "搜索", onClick = onSearch).padding(horizontal = 12.dp, vertical = 7.dp)) {
            Text("搜索", color = Color.White, fontSize = 13.sp)
        }
    }
}

private fun Modifier.weightlessSearch() = fillMaxWidth().height(36.dp).border(0.5.dp, HupuRule, RoundedCornerShape(2.dp))

internal fun hupuThreadId(input: String): Long? {
    val value = input.trim()
    val number = value.toLongOrNull() ?: Regex("https://(?:m\\.hupu\\.com/(?:bbs|bbs-share)/|bbs\\.hupu\\.com/)([0-9]+)(?:-[0-9]+)?\\.html(?:[?#].*)?")
        .matchEntire(value)?.groupValues?.get(1)?.toLongOrNull()
    return number?.takeIf { it > 0 }
}

@Composable
private fun HupuHome(onThread: (Long) -> Unit, onSports: () -> Unit, notice: (String) -> Unit) {
    val model = viewModel<HupuHomeViewModel>()
    var channel by rememberSaveable { mutableStateOf("推荐") }
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            HupuLogo()
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) { HupuSearch(search, { search = it }) {
                hupuThreadId(search)?.let(onThread) ?: run { filter = search.trim() }
            } }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(42.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("热榜", "推荐", "NBA", "国际足球", "AI工坊", "赛事").forEach { label ->
                Column(Modifier.clickable(role = Role.Tab) {
                    if (label == "赛事") onSports()
                    else if (label == "AI工坊") notice("暂不支持 AI 工坊")
                    else channel = label
                }.padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, fontSize = 17.sp, fontWeight = if (channel == label) FontWeight.Bold else FontWeight.Normal,
                        color = if (channel == label) HupuInk else HupuMuted)
                    Spacer(Modifier.height(5.dp))
                    Spacer(Modifier.width(30.dp).height(3.dp).background(if (channel == label) HupuRed else Color.Transparent))
                }
            }
        }
        HupuLine()
        when (val state = model.state) {
            LoadState.Loading -> ForumStatePane("正在加载", "正在加载首页", loading = true)
            is LoadState.Failed -> ForumStatePane("加载失败", state.message, onRetry = model::refresh)
            is LoadState.Ready -> {
                val posts = remember(state.value, channel, filter) {
                    state.value.filter { post ->
                        (filter.isEmpty() || post.title.contains(filter, true)) &&
                            when (channel) {
                                "NBA" -> post.board.contains("篮球") || post.board.contains("NBA")
                                "国际足球" -> post.board.contains("足球")
                                else -> true
                            }
                    }.let { if (channel == "热榜") it.sortedByDescending(HomeArticle::replies) else it }
                }
                LazyColumn(Modifier.fillMaxSize(), state = list) {
                    items(posts, key = HomeArticle::id) { post ->
                        Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "打开帖子", onClick = { onThread(post.id) }).padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(32.dp).background(HupuRule, CircleShape), contentAlignment = Alignment.Center) {
                                    Text(post.board.take(1).ifEmpty { "虎" }, color = HupuMuted)
                                }
                                Text(post.board, Modifier.weight(1f).padding(start = 9.dp), color = HupuMuted, fontSize = 13.sp)
                                Text("⋮", color = HupuMuted)
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(post.title, fontSize = 17.sp, lineHeight = 25.sp, color = HupuInk)
                            post.images.firstOrNull()?.let { image ->
                                AsyncImage(image, "帖子预览图", Modifier.padding(top = 8.dp).fillMaxWidth(0.75f).heightIn(max = 240.dp), contentScale = ContentScale.FillWidth)
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(post.board, fontSize = 12.sp, color = HupuMuted)
                                Text("${post.replies} 回复", fontSize = 12.sp, color = HupuMuted)
                            }
                        }
                        Spacer(Modifier.fillMaxWidth().height(7.dp).background(HupuRule))
                    }
                    if (posts.isEmpty()) item { Text("暂无匹配的内容", Modifier.padding(24.dp), color = HupuMuted) }
                    item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { HupuAction("刷新首页", model::refresh) } }
                }
            }
        }
    }
}

@Composable
internal fun HupuZones(onTopic: (ForumTopic) -> Unit) {
    val model = viewModel<HupuZonesViewModel>()
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Color.White)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            HupuLogo()
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("广场", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = HupuInk)
                Spacer(Modifier.height(8.dp)); Spacer(Modifier.width(32.dp).height(3.dp).background(HupuRed))
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(44.dp).clickable(role = Role.Button, onClickLabel = "搜索专区", onClick = {
                searching = !searching
                if (!searching) query = ""
            }), contentAlignment = Alignment.Center) {
                Icon(MiaopuIcons.Search, "搜索专区", Modifier.size(23.dp), tint = HupuInk)
            }
        }
        if (searching) Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { HupuSearch(query, { query = it }, {}) }
        Spacer(Modifier.fillMaxWidth().height(7.dp).background(HupuRule))
        when (val state = model.state) {
            LoadState.Loading -> ForumStatePane("正在加载", "正在加载专区", loading = true)
            is LoadState.Failed -> ForumStatePane("加载失败", state.message, onRetry = model::refresh)
            is LoadState.Ready -> {
                val categories = state.value
                val selectedCategory = categories.firstOrNull { it.id == categoryId } ?: categories.firstOrNull()
                Row(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.width(76.dp).fillMaxHeight().background(Color(0xFFF7F8FA))) {
                        items(categories, key = ForumCategory::id) { category ->
                            Box(Modifier.fillMaxWidth().height(46.dp).background(if (selectedCategory?.id == category.id) Color.White else Color.Transparent)
                                .semantics { selected = selectedCategory?.id == category.id }
                                .clickable(role = Role.Tab) { categoryId = category.id; query = "" }, contentAlignment = Alignment.Center) {
                                if (selectedCategory?.id == category.id) Spacer(Modifier.align(Alignment.CenterStart).height(14.dp).width(3.dp).background(HupuRed))
                                Text(category.name, fontSize = 14.sp, color = if (selectedCategory?.id == category.id) HupuInk else Color(0xFF666A70),
                                    fontWeight = if (selectedCategory?.id == category.id) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                    val topics = (if (query.isBlank()) selectedCategory?.topics.orEmpty() else categories.flatMap(ForumCategory::topics))
                        .filter { query.isBlank() || it.name.contains(query, true) }.distinctBy(ForumTopic::id)
                    key(categoryId, query) {
                        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                            item { Text(if (query.isBlank()) selectedCategory?.name.orEmpty() else "搜索结果", Modifier.padding(10.dp), color = HupuInk, fontWeight = FontWeight.Bold) }
                            items(topics.chunked(3), key = { it.first().id }) { row ->
                                Row(Modifier.fillMaxWidth()) {
                                    row.forEach { topic ->
                                        Column(Modifier.weight(1f).heightIn(min = 102.dp).clickable(role = Role.Button, onClickLabel = topic.name, onClick = { onTopic(topic) })
                                            .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            if (topic.logoUrl != null) AsyncImage(topic.logoUrl, null, Modifier.size(48.dp), contentScale = ContentScale.Fit)
                                            else Box(Modifier.size(48.dp).background(HupuRule, CircleShape), contentAlignment = Alignment.Center) { Text(topic.name.take(1), color = HupuRed, fontSize = 22.sp) }
                                            Text(topic.name, Modifier.padding(top = 5.dp), fontSize = 12.sp, color = HupuInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            topic.countLabel?.let { Text(it, fontSize = 11.sp, color = HupuMuted) }
                                        }
                                    }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            if (topics.isEmpty()) item { Text("暂无匹配专区", Modifier.padding(12.dp), color = HupuMuted) }
                        }
                    }
                }
            }
        }
    }
}
