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

package org.astermail.messages.sms.channel

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.R

const val aster_channel_address = "org.astermail.messages.channel"

const val aster_channel_thread_id = -1L

fun is_verified_sender(thread_id: Long, address: String?): Boolean =
    thread_id == aster_channel_thread_id && address == aster_channel_address

@Immutable
data class ChannelPost(
    val seq: Int,
    val posted_at: Long,
    @StringRes val title_res: Int,
    @StringRes val body_res: Int,
)

private const val welcome_post_seq = 1

val aster_channel_posts: List<ChannelPost> = listOf(
    ChannelPost(
        seq = welcome_post_seq,
        posted_at = 1_790_956_800_000L,
        title_res = R.string.channel_post_welcome_title,
        body_res = R.string.channel_post_welcome_body,
    ),
)

@Immutable
data class ChannelState(
    val posts: List<ChannelPost>,
    val read_through: Int,
    val muted: Boolean,
    val hidden: Boolean,
    val pinned: Boolean = false,
    val reactions: Map<Int, Set<String>> = emptyMap(),
) {
    val latest: ChannelPost? get() = posts.maxByOrNull { it.seq }
    val unread_count: Int get() = posts.count { it.seq > read_through }
    val visible: Boolean get() = !hidden && posts.isNotEmpty()

    companion object {
        val initial = ChannelState(posts = aster_channel_posts, read_through = Int.MAX_VALUE, muted = false, hidden = true, pinned = false)
    }
}

private const val reaction_separator = ':'

private fun reaction_entry(seq: Int, emoji: String): String = "$seq$reaction_separator$emoji"

private fun decode_reactions(entries: Set<String>): Map<Int, Set<String>> {
    val out = HashMap<Int, MutableSet<String>>()
    entries.forEach { entry ->
        val split = entry.indexOf(reaction_separator)
        if (split <= 0 || split == entry.length - 1) return@forEach
        val seq = entry.substring(0, split).toIntOrNull() ?: return@forEach
        out.getOrPut(seq) { LinkedHashSet() } += entry.substring(split + 1)
    }
    return out
}

private val Context.channel_store: DataStore<Preferences> by preferencesDataStore(name = "aster_channel")

class AsterChannel private constructor(private val context: Context) {
    private object Keys {
        val read_through = intPreferencesKey("read_through")
        val muted = booleanPreferencesKey("muted")
        val hidden = booleanPreferencesKey("hidden")
        val pinned = booleanPreferencesKey("pinned")
        val reactions = stringSetPreferencesKey("reactions")
    }

    @Volatile
    var last_state: ChannelState? = null
        private set

    val state: Flow<ChannelState> = context.channel_store.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            ChannelState(
                posts = aster_channel_posts,
                read_through = prefs[Keys.read_through] ?: welcome_post_seq,
                muted = prefs[Keys.muted] ?: false,
                hidden = prefs[Keys.hidden] ?: false,
                pinned = prefs[Keys.pinned] ?: false,
                reactions = decode_reactions(prefs[Keys.reactions].orEmpty()),
            )
        }
        .distinctUntilChanged()
        .onEach { last_state = it }

    private suspend fun quiet_edit(change: (androidx.datastore.preferences.core.MutablePreferences) -> Unit): Boolean =
        withContext(NonCancellable) {
            try {
                context.channel_store.edit { change(it) }
                true
            } catch (e: IOException) {
                false
            }
        }

    suspend fun mark_read(): Boolean {
        val latest = aster_channel_posts.maxOfOrNull { it.seq } ?: return true
        return quiet_edit { prefs ->
            if ((prefs[Keys.read_through] ?: 0) < latest) prefs[Keys.read_through] = latest
        }
    }

    suspend fun mark_unread(): Boolean {
        val latest = aster_channel_posts.maxOfOrNull { it.seq } ?: return true
        return quiet_edit { prefs -> prefs[Keys.read_through] = latest - 1 }
    }

    suspend fun set_pinned(value: Boolean): Boolean = quiet_edit { it[Keys.pinned] = value }

    suspend fun set_muted(value: Boolean) {
        context.channel_store.edit { it[Keys.muted] = value }
    }

    suspend fun try_set_muted(value: Boolean): Boolean = quiet_edit { it[Keys.muted] = value }

    suspend fun set_hidden(value: Boolean): Boolean = quiet_edit { it[Keys.hidden] = value }

    suspend fun set_reaction(seq: Int, emoji: String, add: Boolean) {
        val entry = reaction_entry(seq, emoji)
        context.channel_store.edit { prefs ->
            val current = prefs[Keys.reactions].orEmpty()
            prefs[Keys.reactions] = if (add) current + entry else current - entry
        }
    }

    companion object {
        @Volatile
        private var instance: AsterChannel? = null

        fun get(context: Context): AsterChannel =
            instance ?: synchronized(this) {
                instance ?: AsterChannel(context.applicationContext).also { instance = it }
            }
    }
}
