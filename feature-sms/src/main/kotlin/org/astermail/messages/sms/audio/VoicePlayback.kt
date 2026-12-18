//
// Aster Communications Inc.
//
// Copyright (c) 2026 Aster Communications Inc.
//
// This file is part of this project.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU Affero General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU Affero General Public License for more details.
//
// You should have received a copy of the GNU Affero General Public License
// along with this program. If not, see <https://www.gnu.org/licenses/>.
//

package org.astermail.messages.sms.audio

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.util.LruCache
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.astermail.messages.sms.R
import org.astermail.messages.sms.util.SafeLog

data class VoicePlaybackState(
    val uri: String? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val position_ms: Long = 0L,
    val duration_ms: Long = 0L,
    val speed: Float = 1f,
    val error: Boolean = false,
) {
    fun fraction(): Float =
        if (duration_ms > 0L) (position_ms.toFloat() / duration_ms.toFloat()).coerceIn(0f, 1f) else 0f
}

@androidx.annotation.OptIn(UnstableApi::class)
class VoicePlayback(context: Context) {
    private val app_context: Context = context.applicationContext
    private val main_looper: Looper = Looper.getMainLooper()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable_state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = mutable_state.asStateFlow()
    private val mutable_saved = MutableStateFlow<Map<String, Long>>(emptyMap())
    val saved: StateFlow<Map<String, Long>> = mutable_saved.asStateFlow()

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val pending = ArrayList<(MediaController) -> Unit>()
    private val positions = LruCache<String, Long>(position_memory)
    private var speed = 1f
    private var error_uri: String? = null
    private var requested_uri: String? = null
    private var pending_seek: Pair<String, Float>? = null
    private var ticker: Job? = null
    private var idle_release: Job? = null

    private val listener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            fail(error)
        }

        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
        }
    }

    private val controller_listener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            on_disconnected(controller)
        }
    }

    fun toggle(uri: String, title: String?) {
        on_main {
            requested_uri = uri
            with_controller { c ->
                val loaded = c.currentMediaItem?.mediaId == uri &&
                    (c.playbackState == Player.STATE_READY || c.playbackState == Player.STATE_BUFFERING)
                when {
                    loaded && c.playWhenReady -> {
                        save_position(uri, c.currentPosition.coerceAtLeast(0L))
                        c.pause()
                    }
                    loaded -> c.play()
                    else -> start(c, uri, title, positions.get(uri) ?: 0L)
                }
            }
        }
    }

    fun seek(uri: String, fraction: Float, title: String? = null, duration_hint_ms: Long = 0L) {
        on_main {
            val target = fraction.coerceIn(0f, 1f)
            val existing = controller
            val idle = existing == null || !existing.isConnected || existing.currentMediaItem?.mediaId != uri
            if (idle && duration_hint_ms > 0L) {
                save_position(uri, (duration_hint_ms * target).toLong())
                return@on_main
            }
            requested_uri = uri
            with_controller { c ->
                val loaded = c.currentMediaItem?.mediaId == uri &&
                    c.playbackState != Player.STATE_IDLE && c.playbackState != Player.STATE_ENDED
                val duration = c.duration
                when {
                    loaded && duration != C.TIME_UNSET && duration > 0L -> {
                        val position = (duration * target).toLong()
                        c.seekTo(position)
                        if (!c.playWhenReady) save_position(uri, position)
                        val current = mutable_state.value
                        if (current.uri == uri) mutable_state.value = current.copy(position_ms = position)
                    }
                    loaded -> pending_seek = uri to target
                    duration_hint_ms > 0L -> save_position(uri, (duration_hint_ms * target).toLong())
                    else -> {
                        pending_seek = uri to target
                        start(c, uri, title, 0L)
                    }
                }
            }
        }
    }

    fun cycle_speed() {
        on_main {
            val index = speeds.indexOfFirst { abs(it - speed) < speed_epsilon }
            speed = speeds[(index + 1) % speeds.size]
            controller?.takeIf { it.isConnected }?.setPlaybackSpeed(speed)
            mutable_state.value = mutable_state.value.copy(speed = speed)
        }
    }

    fun stop() {
        on_main {
            pending.clear()
            pending_seek = null
            error_uri = null
            requested_uri = null
            val c = controller
            if (c == null || !c.isConnected) {
                mutable_state.value = VoicePlaybackState(speed = speed)
                return@on_main
            }
            c.currentMediaItem?.mediaId?.let { save_position(it, c.currentPosition.coerceAtLeast(0L)) }
            c.stop()
            c.clearMediaItems()
        }
    }

    fun stop_uri(uri: String) {
        on_main {
            val current = controller?.takeIf { it.isConnected }?.currentMediaItem?.mediaId ?: mutable_state.value.uri
            if (current == uri) stop()
        }
    }

    private fun save_position(uri: String, position_ms: Long) {
        if (position_ms <= 0L) {
            forget_position(uri)
            return
        }
        positions.put(uri, position_ms)
        mutable_saved.value = positions.snapshot()
    }

    private fun forget_position(uri: String) {
        if (positions.remove(uri) != null) mutable_saved.value = positions.snapshot()
    }

    private fun on_main(block: () -> Unit) {
        if (Looper.myLooper() == main_looper) block() else scope.launch { block() }
    }

    private fun with_controller(block: (MediaController) -> Unit) {
        cancel_release()
        val current = controller
        if (current != null && current.isConnected) {
            block(current)
            return
        }
        if (current != null) release_controller()
        pending.add(block)
        if (future != null) return
        val token = SessionToken(app_context, ComponentName(app_context, VoicePlaybackService::class.java))
        val request = MediaController.Builder(app_context, token)
            .setListener(controller_listener)
            .setApplicationLooper(main_looper)
            .buildAsync()
        future = request
        request.addListener({ on_connected(request) }, ContextCompat.getMainExecutor(app_context))
    }

    private fun on_connected(request: ListenableFuture<MediaController>) {
        if (future !== request) return
        val connected = try {
            request.get()
        } catch (e: ExecutionException) {
            SafeLog.w("voice playback connection failed", e)
            null
        } catch (e: CancellationException) {
            null
        } catch (e: InterruptedException) {
            null
        }
        if (connected == null) {
            future = null
            pending.clear()
            val failed = requested_uri
            error_uri = failed
            mutable_state.value = VoicePlaybackState(uri = failed, error = failed != null, speed = speed)
            return
        }
        controller = connected
        connected.addListener(listener)
        val blocks = pending.toList()
        pending.clear()
        if (blocks.isEmpty()) publish(connected) else blocks.forEach { it(connected) }
    }

    private fun on_disconnected(disconnected: MediaController) {
        if (controller !== disconnected) return
        stop_ticker()
        disconnected.removeListener(listener)
        controller = null
        future = null
        pending.clear()
        pending_seek = null
        val failed = error_uri
        mutable_state.value = if (failed != null) {
            VoicePlaybackState(uri = failed, error = true, speed = speed)
        } else {
            VoicePlaybackState(speed = speed)
        }
    }

    private fun start(c: MediaController, uri: String, title: String?, start_ms: Long) {
        val previous = c.currentMediaItem?.mediaId
        if (previous != null && previous != uri) save_position(previous, c.currentPosition.coerceAtLeast(0L))
        error_uri = null
        if (pending_seek?.first != uri) pending_seek = null
        val metadata = MediaMetadata.Builder()
            .setTitle(app_context.getString(R.string.thread_voice_message))
            .setArtist(title?.takeIf { it.isNotBlank() })
            .build()
        val item = MediaItem.Builder()
            .setMediaId(uri)
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
        mutable_state.value = VoicePlaybackState(
            uri = uri,
            playing = true,
            buffering = true,
            position_ms = start_ms,
            duration_ms = 0L,
            speed = speed,
        )
        c.setMediaItem(item, start_ms)
        c.setPlaybackSpeed(speed)
        c.prepare()
        c.play()
    }

    private fun fail(error: PlaybackException) {
        val c = controller ?: return
        val id = c.currentMediaItem?.mediaId ?: requested_uri
        SafeLog.w("voice playback error ${error.errorCode}")
        stop_ticker()
        pending_seek = null
        error_uri = id
        if (id != null) forget_position(id)
        c.stop()
        c.clearMediaItems()
        mutable_state.value = VoicePlaybackState(uri = id, error = id != null, speed = speed)
    }

    private fun publish(player: Player) {
        val id = player.currentMediaItem?.mediaId
        if (id == null) {
            stop_ticker()
            pending_seek = null
            val failed = error_uri
            mutable_state.value = if (failed != null) {
                VoicePlaybackState(uri = failed, error = true, speed = speed)
            } else {
                VoicePlaybackState(speed = speed)
            }
            schedule_release()
            return
        }
        val playback_state = player.playbackState
        if (playback_state == Player.STATE_ENDED) {
            forget_position(id)
            stop_ticker()
            pending_seek = null
            mutable_state.value = VoicePlaybackState(speed = speed)
            schedule_release()
            return
        }
        if (player.playerError != null) return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        val seek = pending_seek
        if (seek != null && seek.first == id && duration > 0L) {
            pending_seek = null
            player.seekTo((duration * seek.second).toLong())
        }
        val prepared = playback_state == Player.STATE_READY || playback_state == Player.STATE_BUFFERING
        val position = player.currentPosition.coerceAtLeast(0L)
        if (prepared && !player.playWhenReady) save_position(id, position)
        mutable_state.value = VoicePlaybackState(
            uri = id,
            playing = player.playWhenReady && prepared,
            buffering = player.playWhenReady && playback_state == Player.STATE_BUFFERING,
            position_ms = position,
            duration_ms = duration,
            speed = speed,
            error = false,
        )
        if (player.isPlaying) start_ticker() else stop_ticker()
        cancel_release()
    }

    private fun start_ticker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                val c = controller ?: break
                if (!c.isPlaying) break
                val id = c.currentMediaItem?.mediaId ?: break
                val current = mutable_state.value
                if (current.uri == id) {
                    val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: current.duration_ms
                    mutable_state.value = current.copy(position_ms = c.currentPosition.coerceAtLeast(0L), duration_ms = duration)
                }
                delay(tick_ms)
            }
        }
    }

    private fun stop_ticker() {
        ticker?.cancel()
        ticker = null
    }

    private fun schedule_release() {
        if (idle_release?.isActive == true) return
        idle_release = scope.launch {
            delay(release_delay_ms)
            val c = controller
            if (c == null || c.currentMediaItem == null) release_controller()
        }
    }

    private fun cancel_release() {
        idle_release?.cancel()
        idle_release = null
    }

    private fun release_controller() {
        stop_ticker()
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        controller = null
        future = null
        pending.clear()
    }

    private companion object {
        const val tick_ms = 60L
        const val release_delay_ms = 30_000L
        const val position_memory = 64
        const val speed_epsilon = 0.01f
        val speeds = floatArrayOf(1f, 1.5f, 2f)
    }
}
