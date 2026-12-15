// SPDX-License-Identifier: GPL-3.0-only
package dev.kiritoxd.miaopu.ui

import android.view.View
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import dev.kiritoxd.miaopu.data.forum.ForumBlock
import top.yukonga.miuix.kmp.basic.TextButton

@OptIn(UnstableApi::class)
@Composable
internal fun ForumInlineVideo(video: ForumBlock.Video, modifier: Modifier = Modifier) {
    key(video.url) {
        ForumInlineVideoPlayer(video, modifier)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ForumInlineVideoPlayer(video: ForumBlock.Video, modifier: Modifier) {
    val playback = rememberSaveable(saver = InlineVideoPlayback.Saver) { InlineVideoPlayback() }
    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
        if (!playback.started) {
            AsyncImage(
                model = video.posterUrl,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Fit,
            )
            TextButton("播放视频", onClick = { playback.started = true })
        } else {
            val context = LocalContext.current
            val player = remember(context, video.url) { ExoPlayer.Builder(context).build() }
            var failed by remember(player) { mutableStateOf(false) }
            var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }
            DisposableEffect(player) {
                player.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) {
                        isPlaying = playing
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        failed = true
                    }
                })
                player.setAudioAttributes(AudioAttributes.DEFAULT, true)
                player.setMediaItem(MediaItem.fromUri(video.url), playback.position)
                player.playWhenReady = playback.playWhenReady
                playback.player = player
                player.prepare()
                onDispose {
                    playback.position = player.currentPosition
                    playback.playWhenReady = player.playWhenReady
                    playback.player = null
                    player.release()
                }
            }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
            AndroidView(
                factory = {
                    PlayerView(it).apply {
                        setEnableComposeSurfaceSyncWorkaround(true)
                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        setShowPreviousButton(false)
                        setShowNextButton(false)
                        findViewById<View>(androidx.media3.ui.R.id.exo_settings)?.visibility = View.GONE
                    }
                },
                modifier = Modifier.matchParentSize(),
                onReset = null,
                onRelease = {
                    it.keepScreenOn = false
                    it.player = null
                },
                update = {
                    it.player = player
                    it.keepScreenOn = isPlaying
                },
            )
            if (failed) {
                TextButton("视频加载失败，点此重试", onClick = {
                    failed = false
                    player.prepare()
                    player.play()
                })
            }
        }
    }
}

private class InlineVideoPlayback(
    started: Boolean = false,
    var position: Long = 0L,
    var playWhenReady: Boolean = true,
) {
    var started by mutableStateOf(started)
    var player: Player? = null

    companion object {
        val Saver = listSaver<InlineVideoPlayback, Any>(
            save = {
                listOf(
                    it.started,
                    it.player?.currentPosition ?: it.position,
                    it.player?.playWhenReady ?: it.playWhenReady,
                )
            },
            restore = { InlineVideoPlayback(it[0] as Boolean, it[1] as Long, it[2] as Boolean) },
        )
    }
}
