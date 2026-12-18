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

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import com.google.common.collect.ImmutableList
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.astermail.messages.sms.R
import org.astermail.messages.sms.notify.MessageNotifier
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.settings.LockScreenLevel
import org.astermail.messages.sms.util.SafeLog

@androidx.annotation.OptIn(UnstableApi::class)
class VoicePlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var exo_player: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    private val idle_stop = Runnable {
        val player = session?.player ?: return@Runnable
        if (!player.playWhenReady) {
            player.stop()
            player.clearMediaItems()
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            handler.removeCallbacks(idle_stop)
            when {
                player.playbackState == Player.STATE_ENDED -> {
                    player.stop()
                    player.clearMediaItems()
                }
                player.mediaItemCount == 0 && player.playbackState == Player.STATE_IDLE -> stopSelf()
                !player.playWhenReady -> handler.postDelayed(idle_stop, paused_hold_ms(app_lock_on()))
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            SafeLog.w("voice playback failed: ${error.errorCode}")
        }
    }

    override fun onCreate() {
        super.onCreate()
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.addListener(listener)
        exo_player = player
        val builder = MediaSession.Builder(this, item_metadata_player(player)).setId(session_id)
        launch_pending_intent()?.let { builder.setSessionActivity(it) }
        session = builder.build()
        val provider = voice_notification_provider(this)
        provider.setSmallIcon(R.drawable.ic_notification)
        setMediaNotificationProvider(provider)
        setShowNotificationForIdlePlayer(MediaSessionService.SHOW_NOTIFICATION_FOR_IDLE_PLAYER_NEVER)
        ContextCompat.registerReceiver(this, screen_off, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        screen_off_registered = true
    }

    private var screen_off_registered = false

    private val screen_off = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_SCREEN_OFF) return
            val player = session?.player ?: return
            val playing = player.playWhenReady && player.mediaItemCount > 0
            if (!VoicePlaybackPrivacy.stops_on_screen_off(app_lock_on(), lock_screen_hides_content(), playing)) return
            player.pause()
            player.stop()
            player.clearMediaItems()
        }
    }

    private fun lock_screen_hides_content(): Boolean = try {
        LocalPrefs.lock_screen_level(this) != LockScreenLevel.sender_and_message
    } catch (e: RuntimeException) {
        true
    }

    private fun app_lock_on(): Boolean = try {
        MessageNotifier.read_app_lock_enabled(this)
    } catch (e: RuntimeException) {
        true
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        val current = session ?: return null
        return if (controllerInfo.packageName == packageName || controllerInfo.isTrusted) current else null
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            pauseAllPlayersAndStopSelf()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(idle_stop)
        if (screen_off_registered) {
            unregisterReceiver(screen_off)
            screen_off_registered = false
        }
        session?.let { current ->
            exo_player?.removeListener(listener)
            current.player.release()
            current.release()
        }
        session = null
        super.onDestroy()
    }

    private fun launch_pending_intent(): PendingIntent? {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    companion object {
        private const val session_id = "aster_voice_playback"
        internal const val channel_id = "voice_playback"
        private const val paused_idle_ms = 10 * 60 * 1000L
        private const val locked_paused_idle_ms = 2_000L

        internal fun paused_hold_ms(app_lock_enabled: Boolean): Long =
            if (app_lock_enabled) locked_paused_idle_ms else paused_idle_ms
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal class item_metadata_player(player: Player) : ForwardingPlayer(player) {
    override fun getMediaMetadata(): MediaMetadata = currentMediaItem?.mediaMetadata ?: MediaMetadata.EMPTY

    override fun getPlaylistMetadata(): MediaMetadata = MediaMetadata.EMPTY
}

@androidx.annotation.OptIn(UnstableApi::class)
private class voice_notification_provider(private val context: Context) : DefaultMediaNotificationProvider(
    context,
    { DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID },
    VoicePlaybackService.channel_id,
    R.string.voice_playback_channel,
) {
    override fun addNotificationActions(
        mediaSession: MediaSession,
        mediaButtons: ImmutableList<CommandButton>,
        builder: NotificationCompat.Builder,
        actionFactory: MediaNotification.ActionFactory,
    ): IntArray {
        builder.setColor(ContextCompat.getColor(context, R.color.notification_accent))
        return super.addNotificationActions(mediaSession, mediaButtons, builder, actionFactory)
    }
}
