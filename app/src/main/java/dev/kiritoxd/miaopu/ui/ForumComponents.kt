// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.kiritoxd.miaopu.data.forum.ForumPost
import dev.kiritoxd.miaopu.data.forum.ForumTopic
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

// Match cards use 16dp outer spacing/corners and 14dp inner spacing;
// comment cards use 18dp corners. Keep forum surfaces in the same family.
@Composable
internal fun ForumTopicCard(topic: ForumTopic, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.semantics { role = Role.Button },
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(14.dp),
        onClick = onClick,
        showIndication = true,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(topic.name.take(1), color = MiuixTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Text(topic.name, Modifier.weight(1f), style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun ForumPostCard(post: ForumPost, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(16.dp),
        onClick = onClick,
        showIndication = true,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(post.title, style = MiuixTheme.textStyles.body1, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(post.author.ifBlank { "虎扑用户" }, Modifier.weight(1f),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${post.replyCount} 回复", style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        }
    }
}

@Composable
internal fun ForumAvatar(author: String, avatarUrl: String? = null, size: Dp = 34.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(MiuixTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text(author.take(1).ifBlank { "虎" }, style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(avatarUrl, "${author}头像", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
internal fun ForumDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp)
        .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.12f)))
}
