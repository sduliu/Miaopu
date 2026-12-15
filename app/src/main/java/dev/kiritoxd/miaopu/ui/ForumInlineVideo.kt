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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    var started by remember(video.url) { mutableStateOf(false) }
    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
        if (!started) {
            AsyncImage(
                model = video.posterUrl,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Fit,
            )
            TextButton("播放视频", onClick = { started = true })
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
                player.setMediaItem(MediaItem.fromUri(video.url))
                player.prepare()
                player.play()
                onDispose { player.release() }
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
