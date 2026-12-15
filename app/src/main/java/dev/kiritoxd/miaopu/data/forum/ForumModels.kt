// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.data.forum

internal data class ForumCategory(val id: Long, val name: String, val topics: List<ForumTopic>)

internal data class ForumTopic(val id: Long, val name: String, val logoUrl: String? = null, val countLabel: String? = null)

internal data class ForumPost(
    val id: Long,
    val title: String,
    val author: String,
    val replyCount: Int,
    val createdAtFormat: String? = null,
    val thumbnailUrl: String? = null,
)

internal data class ForumPostPage(val posts: List<ForumPost>, val nextCursor: String)

internal data class ForumThread(
    val title: String,
    val author: String,
    val body: List<ForumBlock>,
    val avatarUrl: String? = null,
    val createdAtFormat: String? = null,
    val replyCount: Int? = null,
    val viewCount: Long? = null,
    val recommendCount: Int? = null,
)

internal data class ForumComment(
    val id: String,
    val author: String,
    val body: List<ForumBlock>,
    val lightCount: Int,
    val replyCount: Int,
    val avatarUrl: String? = null,
    val createdAtFormat: String? = null,
    val floor: Int? = null,
    val quote: ForumQuote? = null,
)

internal data class ForumQuote(val author: String, val body: List<ForumBlock>)

internal data class HomeArticle(val id: Long, val title: String, val board: String, val replies: Int, val images: List<String>)

internal data class ForumCommentPage(val comments: List<ForumComment>, val current: Int, val total: Int)

internal data class ForumReplyPage(val replies: List<ForumComment>, val nextMaxPid: String?)

internal sealed interface ForumBlock {
    data class Text(val text: String) : ForumBlock
    data class Image(val url: String) : ForumBlock
    data class Video(val url: String, val posterUrl: String?) : ForumBlock
}
