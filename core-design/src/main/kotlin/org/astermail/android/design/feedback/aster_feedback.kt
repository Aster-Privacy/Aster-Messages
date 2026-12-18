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

package org.astermail.android.design.feedback

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.astermail.android.design.R
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class AsterSound { sent, incoming, tick }

enum class AsterHaptic { confirm, reject, tick, long_press }

object FeedbackGate {
    const val sound_min_interval_ms = 350L
    const val haptic_min_interval_ms = 80L
    const val key_memory_ms = 10_000L

    fun allows_sound(ringer_normal: Boolean, app_enabled: Boolean, touch_sounds: Boolean, sound: AsterSound): Boolean = when (sound) {
        AsterSound.tick -> ringer_normal && app_enabled && touch_sounds
        AsterSound.sent, AsterSound.incoming -> ringer_normal && app_enabled
    }

    fun allows_haptic(haptics_enabled: Boolean, scrolling: Boolean, haptic: AsterHaptic): Boolean = when (haptic) {
        AsterHaptic.tick, AsterHaptic.long_press -> haptics_enabled && !scrolling
        AsterHaptic.confirm, AsterHaptic.reject -> haptics_enabled
    }

    fun is_throttled(last_ms: Long, now_ms: Long, interval_ms: Long): Boolean = last_ms > 0L && now_ms - last_ms in 0 until interval_ms

    fun haptic_constant(haptic: AsterHaptic, sdk: Int): Int = when (haptic) {
        AsterHaptic.confirm -> if (sdk >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK
        AsterHaptic.reject -> if (sdk >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        AsterHaptic.tick -> HapticFeedbackConstants.CLOCK_TICK
        AsterHaptic.long_press -> HapticFeedbackConstants.LONG_PRESS
    }
}

object AsterFeedback {
    private const val prefs_name = "aster_feedback"
    private const val key_conversation_sounds = "conversation_sounds"
    private const val no_thread = Long.MIN_VALUE

    @Volatile
    private var app_context: Context? = null

    @Volatile
    private var pool: SoundPool? = null

    @Volatile
    private var prefs: SharedPreferences? = null

    private val sound_ids = ConcurrentHashMap<AsterSound, Int>()
    private val loaded = ConcurrentHashMap.newKeySet<Int>()
    private val last_sound = ConcurrentHashMap<AsterSound, Long>()
    private val last_haptic = AtomicLong(0L)
    private val recent_keys = ConcurrentHashMap<String, Long>()
    private val open_thread = AtomicLong(no_thread)
    private val scrolling = AtomicInteger(0)
    private var host: WeakReference<View>? = null
    private val _conversation_sounds = MutableStateFlow(true)

    val conversation_sounds: StateFlow<Boolean> = _conversation_sounds.asStateFlow()

    fun init(context: Context) {
        if (app_context != null) return
        synchronized(this) {
            if (app_context != null) return
            val app = context.applicationContext
            val store = app.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)
            prefs = store
            _conversation_sounds.value = store.getBoolean(key_conversation_sounds, true)
            app_context = app
        }
    }

    fun set_conversation_sounds(enabled: Boolean) {
        _conversation_sounds.value = enabled
        prefs?.edit()?.putBoolean(key_conversation_sounds, enabled)?.apply()
        if (!enabled) release_pool()
    }

    fun attach_host(view: View) {
        init(view.context)
        host = WeakReference(view)
    }

    fun detach_host(view: View) {
        if (host?.get() === view) host = null
    }

    fun set_open_thread(thread_id: Long) {
        open_thread.set(thread_id)
    }

    fun clear_open_thread(thread_id: Long) {
        open_thread.compareAndSet(thread_id, no_thread)
    }

    fun is_thread_open(thread_id: Long): Boolean = thread_id > 0 && open_thread.get() == thread_id && host_visible()

    fun set_scrolling(active: Boolean) {
        if (active) scrolling.incrementAndGet() else scrolling.updateAndGet { (it - 1).coerceAtLeast(0) }
    }

    fun message_sent(key: String? = null) {
        if (!host_visible() || !first_time(key)) return
        play(AsterSound.sent)
        haptic(AsterHaptic.confirm)
    }

    fun message_failed(key: String? = null) {
        if (!host_visible() || !first_time(key)) return
        haptic(AsterHaptic.reject)
    }

    fun incoming_in_open_thread(thread_id: Long, key: String? = null): Boolean {
        if (!is_thread_open(thread_id)) return false
        if (first_time(key)) play(AsterSound.incoming)
        return true
    }

    fun tap(view: View? = null) {
        if (scrolling.get() > 0) return
        play(AsterSound.tick)
        haptic(AsterHaptic.tick, view)
    }

    fun long_press(view: View? = null) {
        haptic(AsterHaptic.long_press, view)
    }

    fun haptic(kind: AsterHaptic, view: View? = null) {
        val target = view ?: host?.get() ?: return
        if (!FeedbackGate.allows_haptic(haptics_enabled(target.context), scrolling.get() > 0, kind)) return
        val now = SystemClock.uptimeMillis()
        val previous = last_haptic.get()
        if (FeedbackGate.is_throttled(previous, now, FeedbackGate.haptic_min_interval_ms)) return
        if (!last_haptic.compareAndSet(previous, now)) return
        val constant = FeedbackGate.haptic_constant(kind, Build.VERSION.SDK_INT)
        target.post { target.performHapticFeedback(constant) }
    }

    fun play(sound: AsterSound) {
        val context = app_context ?: return
        if (!FeedbackGate.allows_sound(ringer_normal(context), _conversation_sounds.value, touch_sounds(context), sound)) return
        val now = SystemClock.uptimeMillis()
        val previous = last_sound[sound] ?: 0L
        if (FeedbackGate.is_throttled(previous, now, FeedbackGate.sound_min_interval_ms)) return
        last_sound[sound] = now
        val active = ensure_pool(context) ?: return
        val id = sound_ids[sound] ?: return
        if (id !in loaded) return
        try {
            active.play(id, volume(sound), volume(sound), 1, 0, 1f)
        } catch (e: IllegalStateException) {
            release_pool()
        }
    }

    fun preload(context: Context) {
        init(context)
        if (_conversation_sounds.value) app_context?.let { ensure_pool(it) }
    }

    private fun volume(sound: AsterSound): Float = when (sound) {
        AsterSound.sent -> 0.55f
        AsterSound.incoming -> 0.6f
        AsterSound.tick -> 0.35f
    }

    private fun first_time(key: String?): Boolean {
        if (key == null) return true
        val now = SystemClock.uptimeMillis()
        recent_keys.entries.removeIf { now - it.value > FeedbackGate.key_memory_ms }
        return recent_keys.putIfAbsent(key, now) == null
    }

    private fun host_visible(): Boolean {
        val view = host?.get() ?: return false
        return view.isAttachedToWindow && view.windowVisibility == View.VISIBLE
    }

    private fun ensure_pool(context: Context): SoundPool? {
        pool?.let { return it }
        synchronized(this) {
            pool?.let { return it }
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val created = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attributes).build()
            created.setOnLoadCompleteListener { _, sample_id, status -> if (status == 0) loaded.add(sample_id) }
            sound_ids[AsterSound.sent] = created.load(context, R.raw.aster_sound_sent, 1)
            sound_ids[AsterSound.incoming] = created.load(context, R.raw.aster_sound_incoming, 1)
            sound_ids[AsterSound.tick] = created.load(context, R.raw.aster_sound_tick, 1)
            pool = created
            return created
        }
    }

    private fun release_pool() {
        synchronized(this) {
            pool?.release()
            pool = null
            sound_ids.clear()
            loaded.clear()
        }
    }

    private fun ringer_normal(context: Context): Boolean {
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        return audio.ringerMode == AudioManager.RINGER_MODE_NORMAL
    }

    private fun touch_sounds(context: Context): Boolean =
        Settings.System.getInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 1) != 0

    private fun haptics_enabled(context: Context): Boolean =
        Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
}

@Composable
fun AsterFeedbackHost() {
    val view = LocalView.current
    DisposableEffect(view) {
        AsterFeedback.attach_host(view)
        AsterFeedback.preload(view.context)
        onDispose { AsterFeedback.detach_host(view) }
    }
}

@Composable
fun AsterOpenThread(thread_id: Long) {
    DisposableEffect(thread_id) {
        if (thread_id > 0) AsterFeedback.set_open_thread(thread_id)
        onDispose { AsterFeedback.clear_open_thread(thread_id) }
    }
}

@Composable
fun AsterScrollFeedbackGuard(state: ScrollableState) {
    LaunchedEffect(state) {
        var active = false
        try {
            snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
                if (scrolling != active) {
                    active = scrolling
                    AsterFeedback.set_scrolling(scrolling)
                }
            }
        } finally {
            if (active) AsterFeedback.set_scrolling(false)
        }
    }
}
