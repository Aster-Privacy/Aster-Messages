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

package org.astermail.messages.sms.ui.composer

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.io.IOException
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.mms.MmsFiles
import org.astermail.messages.sms.util.SafeLog

enum class composer_voice_phase { idle, holding, locked, preview }

private const val sample_interval_ms = 50L
private const val min_voice_ms = 1_000L
private const val max_voice_ms = 5L * 60L * 1000L
private const val level_capacity = (max_voice_ms / sample_interval_ms).toInt() + 64
private const val voice_bitrate = 32_000
private const val voice_sample_rate = 44_100
private const val hint_visible_ms = 3_200L
private const val amplitude_ceiling = 32_767f
const val composer_preview_bars = 40
private const val saved_preview_path = "path"
private const val saved_preview_duration = "duration"
private const val saved_preview_levels = "levels"

@Stable
class composer_voice_state internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    var phase by mutableStateOf(composer_voice_phase.idle)
        private set
    var elapsed_ms by mutableLongStateOf(0L)
        private set
    var level_version by mutableIntStateOf(0)
        private set
    var level_count = 0
        private set
    val levels = FloatArray(level_capacity)
    var drag_cancel by mutableFloatStateOf(0f)
    var drag_lock by mutableFloatStateOf(0f)
    var hint by mutableIntStateOf(0)
        private set
    var hint_opens_settings by mutableStateOf(false)
        private set
    var preview_levels by mutableStateOf(FloatArray(0))
        private set
    var preview_duration_ms by mutableLongStateOf(0L)
        private set
    var preview_position_ms by mutableLongStateOf(0L)
        private set
    var preview_playing by mutableStateOf(false)
        private set

    internal var request_permission: (() -> Unit)? = null
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var started_at = 0L
    private var sampler: Job? = null
    private var hint_job: Job? = null
    private var player: MediaPlayer? = null
    private var player_ready = false
    private var ticker: Job? = null
    private var focus_request: AudioFocusRequest? = null
    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)

    private val focus_listener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            scope.launch {
                when (phase) {
                    composer_voice_phase.holding, composer_voice_phase.locked -> finish()
                    composer_voice_phase.preview -> pause_preview()
                    composer_voice_phase.idle -> Unit
                }
            }
        }
    }

    val active: Boolean get() = phase != composer_voice_phase.idle

    fun has_permission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun start_locked() {
        if (phase != composer_voice_phase.idle) return
        if (!has_permission()) {
            request_permission?.invoke()
            return
        }
        begin(locked = true)
    }

    internal fun begin(locked: Boolean): Boolean {
        if (phase != composer_voice_phase.idle) return false
        if (!has_permission()) {
            request_permission?.invoke()
            return false
        }
        clear_hint()
        SmsGraph.from(context).voice_playback.stop()
        val target = MmsFiles.file(context, "voice_${System.currentTimeMillis()}.m4a")
        val fresh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else legacy_recorder()
        try {
            fresh.setAudioSource(MediaRecorder.AudioSource.MIC)
            fresh.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            fresh.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            fresh.setAudioChannels(1)
            fresh.setAudioEncodingBitRate(voice_bitrate)
            fresh.setAudioSamplingRate(voice_sample_rate)
            fresh.setMaxDuration(max_voice_ms.toInt())
            fresh.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) scope.launch { finish() }
            }
            fresh.setOutputFile(target.absolutePath)
            fresh.prepare()
            fresh.start()
        } catch (e: IOException) {
            SafeLog.w("voice note prepare failed", e)
            fresh.release()
            delete_quietly(target)
            show_hint(R.string.composer_voice_failed)
            return false
        } catch (e: IllegalStateException) {
            SafeLog.w("voice note start failed", e)
            fresh.release()
            delete_quietly(target)
            show_hint(R.string.composer_voice_failed)
            return false
        } catch (e: RuntimeException) {
            SafeLog.w("voice note recorder unavailable", e)
            fresh.release()
            delete_quietly(target)
            show_hint(R.string.composer_voice_failed)
            return false
        }
        recorder = fresh
        file = target
        started_at = SystemClock.elapsedRealtime()
        elapsed_ms = 0L
        level_count = 0
        level_version = 0
        drag_cancel = 0f
        drag_lock = 0f
        request_focus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        phase = if (locked) composer_voice_phase.locked else composer_voice_phase.holding
        sampler = scope.launch {
            while (isActive && recorder != null) {
                val amplitude = try {
                    recorder?.maxAmplitude ?: 0
                } catch (e: IllegalStateException) {
                    0
                }
                val level = sqrt((amplitude / amplitude_ceiling).coerceIn(0f, 1f))
                if (level_count < levels.size) {
                    levels[level_count] = level
                    level_count += 1
                }
                elapsed_ms = SystemClock.elapsedRealtime() - started_at
                level_version += 1
                delay(sample_interval_ms)
            }
        }
        return true
    }

    fun lock() {
        if (phase == composer_voice_phase.holding) {
            phase = composer_voice_phase.locked
            drag_cancel = 0f
            drag_lock = 0f
        }
    }

    fun finish() {
        if (phase != composer_voice_phase.holding && phase != composer_voice_phase.locked) return
        val duration = SystemClock.elapsedRealtime() - started_at
        val kept = stop_recorder()
        val target = file
        file = null
        drag_cancel = 0f
        drag_lock = 0f
        if (!kept || target == null || !target.exists() || target.length() == 0L) {
            delete_quietly(target)
            phase = composer_voice_phase.idle
            show_hint(if (duration < min_voice_ms) R.string.composer_voice_too_short else R.string.composer_voice_failed)
            return
        }
        if (duration < min_voice_ms) {
            delete_quietly(target)
            phase = composer_voice_phase.idle
            show_hint(R.string.composer_voice_too_short)
            return
        }
        file = target
        preview_duration_ms = duration
        preview_position_ms = 0L
        preview_playing = false
        preview_levels = downsample(levels, level_count, composer_preview_bars)
        phase = composer_voice_phase.preview
    }

    fun cancel() {
        when (phase) {
            composer_voice_phase.holding, composer_voice_phase.locked -> {
                stop_recorder()
                delete_quietly(file)
                file = null
            }
            composer_voice_phase.preview -> {
                release_player()
                delete_quietly(file)
                file = null
            }
            composer_voice_phase.idle -> return
        }
        drag_cancel = 0f
        drag_lock = 0f
        phase = composer_voice_phase.idle
    }

    fun take_preview(): String? {
        if (phase != composer_voice_phase.preview) return null
        release_player()
        val target = file
        file = null
        phase = composer_voice_phase.idle
        if (target == null) return null
        val uri = MmsFiles.shared_uri(context, target)
        if (uri == null) {
            delete_quietly(target)
            show_hint(R.string.composer_voice_failed)
        }
        return uri?.toString()
    }

    fun toggle_preview() {
        if (phase != composer_voice_phase.preview) return
        if (preview_playing) pause_preview() else play_preview()
    }

    fun seek_preview(fraction: Float) {
        if (phase != composer_voice_phase.preview) return
        val target = (preview_duration_ms * fraction.coerceIn(0f, 1f)).toLong()
        preview_position_ms = target
        val current = player
        if (current != null && player_ready) {
            try {
                current.seekTo(target.toInt())
            } catch (e: IllegalStateException) {
                SafeLog.w("voice preview seek failed", e)
            }
        }
    }

    internal fun pause_preview() {
        val current = player
        if (current != null && player_ready) {
            try {
                if (current.isPlaying) current.pause()
                preview_position_ms = current.currentPosition.toLong()
            } catch (e: IllegalStateException) {
                SafeLog.w("voice preview pause failed", e)
            }
        }
        preview_playing = false
        ticker?.cancel()
        ticker = null
        abandon_focus()
    }

    private fun play_preview() {
        val target = file ?: return
        SmsGraph.from(context).voice_playback.stop()
        val existing = player
        if (existing != null && player_ready) {
            start_player(existing)
            return
        }
        release_player()
        val fresh = MediaPlayer()
        player = fresh
        player_ready = false
        try {
            fresh.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            fresh.setDataSource(target.absolutePath)
            fresh.setOnPreparedListener { prepared ->
                if (player !== prepared) return@setOnPreparedListener
                player_ready = true
                val duration = prepared.duration.toLong()
                if (duration > 0L) preview_duration_ms = duration
                if (preview_playing) start_player(prepared)
            }
            fresh.setOnCompletionListener { done ->
                if (player !== done) return@setOnCompletionListener
                preview_playing = false
                preview_position_ms = 0L
                ticker?.cancel()
                ticker = null
                abandon_focus()
                try {
                    done.seekTo(0)
                } catch (e: IllegalStateException) {
                    SafeLog.w("voice preview rewind failed", e)
                }
            }
            fresh.setOnErrorListener { failed, _, _ ->
                if (player === failed) {
                    release_player()
                    show_hint(R.string.composer_voice_play_failed)
                }
                true
            }
            preview_playing = true
            fresh.prepareAsync()
        } catch (e: IOException) {
            SafeLog.w("voice preview prepare failed", e)
            release_player()
            show_hint(R.string.composer_voice_play_failed)
        } catch (e: IllegalStateException) {
            SafeLog.w("voice preview prepare failed", e)
            release_player()
            show_hint(R.string.composer_voice_play_failed)
        }
    }

    private fun start_player(target: MediaPlayer) {
        try {
            val position = preview_position_ms
            if (position > 0L && position < preview_duration_ms) target.seekTo(position.toInt())
            request_focus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            target.start()
        } catch (e: IllegalStateException) {
            SafeLog.w("voice preview start failed", e)
            release_player()
            return
        }
        preview_playing = true
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive && preview_playing) {
                withFrameMillis { }
                val current = player ?: break
                try {
                    preview_position_ms = current.currentPosition.toLong()
                } catch (e: IllegalStateException) {
                    break
                }
            }
        }
    }

    internal fun on_external_playback() {
        if (preview_playing) pause_preview()
    }

    internal fun on_pause() {
        when (phase) {
            composer_voice_phase.holding, composer_voice_phase.locked -> finish()
            composer_voice_phase.preview -> pause_preview()
            composer_voice_phase.idle -> Unit
        }
    }

    internal fun save_preview(): Bundle? {
        val target = file
        if (phase != composer_voice_phase.preview || target == null) return null
        return Bundle().apply {
            putString(saved_preview_path, target.absolutePath)
            putLong(saved_preview_duration, preview_duration_ms)
            putFloatArray(saved_preview_levels, preview_levels)
        }
    }

    internal fun restore_preview(saved: Bundle) {
        if (phase != composer_voice_phase.idle) return
        val path = saved.getString(saved_preview_path) ?: return
        val target = MmsFiles.file(context, File(path).name)
        if (target.absolutePath != path || !target.isFile || target.length() == 0L) return
        val duration = saved.getLong(saved_preview_duration)
        if (duration < min_voice_ms) return
        file = target
        preview_duration_ms = duration
        preview_position_ms = 0L
        preview_playing = false
        preview_levels = saved.getFloatArray(saved_preview_levels) ?: FloatArray(0)
        phase = composer_voice_phase.preview
    }

    internal fun release_all(keep_preview: Boolean = false) {
        stop_recorder()
        release_player()
        if (!keep_preview || phase != composer_voice_phase.preview) delete_quietly(file)
        file = null
        hint_job?.cancel()
        phase = composer_voice_phase.idle
    }

    internal fun show_hint(@StringRes text: Int, opens_settings: Boolean = false) {
        hint = text
        hint_opens_settings = opens_settings
        hint_job?.cancel()
        hint_job = scope.launch {
            delay(hint_visible_ms)
            hint = 0
            hint_opens_settings = false
        }
    }

    fun clear_hint() {
        hint_job?.cancel()
        hint_job = null
        hint = 0
        hint_opens_settings = false
    }

    fun open_settings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: RuntimeException) {
            SafeLog.w("app settings unavailable", e)
        }
        clear_hint()
    }

    private fun stop_recorder(): Boolean {
        sampler?.cancel()
        sampler = null
        val active = recorder ?: return false
        recorder = null
        var kept = true
        try {
            active.stop()
        } catch (e: RuntimeException) {
            SafeLog.w("voice note stop failed", e)
            kept = false
        }
        active.release()
        abandon_focus()
        return kept
    }

    private fun release_player() {
        ticker?.cancel()
        ticker = null
        val current = player
        player = null
        player_ready = false
        preview_playing = false
        if (current != null) {
            try {
                current.reset()
            } catch (e: IllegalStateException) {
                SafeLog.w("voice preview reset failed", e)
            }
            current.release()
        }
        abandon_focus()
    }

    private fun request_focus(gain: Int) {
        val manager = audio ?: return
        abandon_focus()
        val request = AudioFocusRequest.Builder(gain)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setOnAudioFocusChangeListener(focus_listener)
            .build()
        focus_request = request
        manager.requestAudioFocus(request)
    }

    private fun abandon_focus() {
        val request = focus_request ?: return
        focus_request = null
        audio?.abandonAudioFocusRequest(request)
    }

    private fun delete_quietly(target: File?) {
        if (target != null && target.exists() && !target.delete()) SafeLog.w("voice note file not deleted")
    }
}

@Suppress("DEPRECATION")
private fun legacy_recorder(): MediaRecorder = MediaRecorder()

fun downsample(source: FloatArray, count: Int, bars: Int): FloatArray {
    if (count <= 0 || bars <= 0) return FloatArray(bars.coerceAtLeast(0))
    val out = FloatArray(bars)
    val ratio = count.toFloat() / bars.toFloat()
    for (index in 0 until bars) {
        val from = (index * ratio).toInt().coerceIn(0, count - 1)
        val to = ((index + 1) * ratio).toInt().coerceIn(from + 1, count)
        var peak = 0f
        for (position in from until to) if (source[position] > peak) peak = source[position]
        out[index] = peak
    }
    return out
}

private fun find_activity(context: Context): Activity? {
    var current: Context? = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
fun remember_composer_voice(): composer_voice_state {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = rememberSaveable(
        context,
        scope,
        saver = Saver<composer_voice_state, Bundle>(
            save = { it.save_preview() },
            restore = { saved -> composer_voice_state(context, scope).also { it.restore_preview(saved) } },
        ),
    ) { composer_voice_state(context, scope) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            state.begin(locked = true)
        } else {
            val activity = find_activity(context)
            val can_ask = activity?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == true
            if (can_ask) {
                state.show_hint(R.string.composer_voice_permission)
            } else {
                state.show_hint(R.string.composer_voice_permission_settings, opens_settings = true)
            }
        }
    }
    val latest_launcher by rememberUpdatedState(launcher)
    state.request_permission = remember(state) {
        {
            try {
                latest_launcher.launch(Manifest.permission.RECORD_AUDIO)
            } catch (e: IllegalStateException) {
                SafeLog.w("microphone permission request failed", e)
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) state.on_pause()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            state.release_all(keep_preview = find_activity(context)?.isChangingConfigurations == true || composer_voice_hold.hidden_by_lock())
        }
    }
    LaunchedEffect(state) {
        SmsGraph.from(context).voice_playback.state.collect { playback ->
            if (playback.playing) state.on_external_playback()
        }
    }
    return state
}

object composer_voice_hold {
    @Volatile
    var hidden_by_lock: () -> Boolean = { false }
}
