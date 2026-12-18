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

package org.astermail.messages.sms.data

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.ThreadPrefs
import org.astermail.messages.sms.local.LocalThreadState
import org.astermail.messages.sms.local.StarredRepository
import org.astermail.messages.sms.local.ThreadPrefsRepository
import org.astermail.messages.sms.spam.BlockRepository
import org.astermail.messages.sms.util.addresses_match
import org.astermail.messages.sms.util.SafeLog

@OptIn(FlowPreview::class)
class ConversationStore(
    private val context: Context,
    private val repository: SmsRepository,
    private val mms_reader: MmsReader?,
    private val scope: CoroutineScope,
    private val thread_prefs: ThreadPrefsRepository? = null,
    private val blocks: BlockRepository? = null,
    logos: Flow<Map<String, String>>? = null,
    private val starred: StarredRepository? = null,
    private val thread_state: LocalThreadState? = null,
    private val photo_cache: ContactPhotoCache? = null,
) {
    private val changes = MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 8)
    private val live_changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val history_requests = MutableSharedFlow<HistoryRequest>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private class HistoryRequest(val thread_id: Long, val full: Boolean)

    private enum class thread_event { changed, older, full }
    private val message_cache = object : LinkedHashMap<Long, List<Message>>(cache_threads * 2, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<Message>>?): Boolean = size > cache_threads
    }
    private val warm_dates = ConcurrentHashMap<Long, Long>()
    private val warming = ConcurrentHashMap.newKeySet<Long>()
    private val stale_threads = ConcurrentHashMap.newKeySet<Long>()
    val change_events: Flow<Unit>
        get() = changes
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded
    private var observer: ContentObserver? = null
    private val immediate = AtomicBoolean(true)
    private val local_watch = AtomicBoolean(false)

    private val prefs_flow: Flow<Map<Long, ThreadPrefs>> = thread_prefs?.all() ?: flowOf(emptyMap())
    private val blocked_flow: Flow<List<String>> = blocks?.flow()?.map { rows -> rows.map { it.address } } ?: flowOf(emptyList())
    private val logos_flow: Flow<Map<String, String>> = logos ?: flowOf(emptyMap())
    private val local_flow: Flow<local_state> = combine(prefs_flow, blocked_flow, logos_flow) { prefs, blocked, logo_map ->
        local_state(prefs, blocked, logo_map)
    }

    private class local_state(val prefs: Map<Long, ThreadPrefs>, val blocked: List<String>, val logos: Map<String, String>)

    private fun list_debounce(): Long = if (immediate.compareAndSet(true, false)) 0L else list_debounce_ms

    private class provider_snapshot(val list: List<Conversation>, val readable: Boolean)

    private val provider_conversations: Flow<provider_snapshot> = changes
        .onStart { emit(Unit) }
        .debounce { list_debounce() }
        .conflate()
        .map {
            withContext(Dispatchers.IO) {
                val readable = repository.can_read()
                val list = if (readable) repository.conversations() else emptyList()
                if (readable) {
                    schedule_prewarm(list)
                    photo_cache?.prewarm(list)
                }
                provider_snapshot(list, readable)
            }
        }

    val conversations: StateFlow<List<Conversation>> = combine(provider_conversations, local_flow) { snapshot, local ->
        _loaded.value = snapshot.readable
        merge_local(snapshot.list, local)
    }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(list_keep_alive_ms), emptyList())

    fun conversation(thread_id: Long): Conversation? = conversations.value.firstOrNull { it.thread_id == thread_id }

    suspend fun mark_thread_read(thread_id: Long) {
        withContext(Dispatchers.IO) { repository.mark_thread_read(thread_id) }
        refresh_now()
    }

    suspend fun mark_thread_unread(thread_id: Long): Boolean {
        val done = withContext(Dispatchers.IO) { repository.mark_thread_unread(thread_id) }
        refresh_now()
        return done
    }

    suspend fun position_of(thread_id: Long, message_key: String): Int {
        load_full_history(thread_id)
        return withContext(Dispatchers.IO) { load_messages(thread_id) }.index_of_key(message_key)
    }

    fun load_older(thread_id: Long) {
        if (thread_id > 0) history_requests.tryEmit(HistoryRequest(thread_id, full = false))
    }

    fun load_full_history(thread_id: Long) {
        if (thread_id > 0) history_requests.tryEmit(HistoryRequest(thread_id, full = true))
    }

    private val provider_archived: Flow<List<Conversation>> = changes
        .onStart { emit(Unit) }
        .debounce(list_debounce_ms)
        .conflate()
        .map { withContext(Dispatchers.IO) { repository.conversations(include_archived = true).filter { it.archived } } }

    val archived: Flow<List<Conversation>> = combine(provider_archived, local_flow) { list, local ->
        merge_local(list, local)
    }

    private fun merge_local(list: List<Conversation>, local: local_state): List<Conversation> {
        val prefs = local.prefs
        val blocked = local.blocked
        if (prefs.isEmpty() && blocked.isEmpty() && local.logos.isEmpty()) return list
        val merged = list.map { conversation ->
            val pref = prefs[conversation.thread_id]
            val is_blocked = blocked.isNotEmpty() && conversation.recipients.any { recipient -> blocked.any { blocks?.matches(it, recipient) ?: addresses_match(it, recipient) } }
            val logo = if (conversation.photo_uri == null && !is_blocked && conversation.recipients.size == 1) local.logos[conversation.recipients[0]] else null
            if (pref == null && !is_blocked && logo == null) conversation
            else conversation.copy(
                pinned = pref?.pinned ?: false,
                muted = pref?.muted ?: false,
                blocked = is_blocked,
                photo_uri = logo ?: conversation.photo_uri,
                title = pref?.custom_title ?: conversation.title,
            )
        }
        if (prefs.isEmpty() && blocked.isEmpty()) return merged
        return merged.sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.date })
    }

    val total_unread: Flow<Int> = changes
        .onStart { emit(Unit) }
        .debounce(list_debounce_ms)
        .conflate()
        .mapNotNull { withContext(Dispatchers.IO) { repository.total_unread() } }
        .distinctUntilChanged()

    fun messages(thread_id: Long): Flow<List<Message>> = thread_messages(thread_id)
        .map { it.messages }
        .distinctUntilChanged()

    fun thread_messages(thread_id: Long): Flow<ThreadMessages> {
        val source = provider_thread_messages(thread_id)
        val keys = starred?.thread_keys(thread_id) ?: return source
        return combine(source, keys.onStart { emit(emptySet()) }) { messages, starred_keys -> apply_starred(messages, starred_keys) }
            .distinctUntilChanged()
    }

    private fun provider_thread_messages(thread_id: Long): Flow<ThreadMessages> = channelFlow {
        val events = Channel<thread_event>(Channel.UNLIMITED)
        launch(start = CoroutineStart.UNDISPATCHED) { live_changes.collect { events.trySend(thread_event.changed) } }
        launch(start = CoroutineStart.UNDISPATCHED) {
            history_requests.collect { request ->
                if (request.thread_id == thread_id) events.trySend(if (request.full) thread_event.full else thread_event.older)
            }
        }
        var last: ThreadMessages? = null
        suspend fun publish(next: ThreadMessages) {
            if (next.loaded) remember(thread_id, next.messages)
            if (next != last) {
                last = next
                send(next)
            }
        }
        val cached = cached_messages(thread_id)
        if (cached != null) publish(ThreadMessages(cached, loaded = false, complete = false))
        publish(withContext(Dispatchers.IO) { load_page(thread_id) })
        var since_full = 0
        while (true) {
            val pending = HashSet<thread_event>()
            pending.add(events.receive())
            if (thread_event.changed in pending) delay(messages_debounce_ms)
            while (true) pending.add(events.tryReceive().getOrNull() ?: break)
            if (thread_event.full in pending) {
                if (last?.complete != true || last?.loaded != true) {
                    since_full = 0
                    publish(withContext(Dispatchers.IO) { load_all(thread_id) })
                    continue
                }
            }
            if (thread_event.changed in pending) {
                val previous = last
                val next = withContext(Dispatchers.IO) {
                    since_full += 1
                    refreshed(thread_id, previous, since_full < full_reload_every)
                }
                if (since_full >= full_reload_every) since_full = 0
                publish(next)
            }
            if (thread_event.older in pending) {
                val previous = last
                if (previous != null && previous.loaded && !previous.complete && previous.messages.isNotEmpty()) {
                    publish(withContext(Dispatchers.IO) { load_older_page(thread_id, previous) })
                }
            }
        }
    }

    private fun refreshed(thread_id: Long, previous: ThreadMessages?, incremental: Boolean): ThreadMessages {
        val window = window_size(previous)
        val stale = stale_threads.remove(thread_id)
        if (previous == null || !previous.loaded || previous.messages.isEmpty() || !incremental || stale) return load_page(thread_id, window)
        val tail = load_page(thread_id)
        val merged = merge_tail(previous.messages, tail.messages, tail.complete) ?: return load_page(thread_id, window)
        return ThreadMessages(merged, loaded = true, complete = tail.complete || previous.complete)
    }

    private fun window_size(previous: ThreadMessages?): Int =
        maxOf(page_size, if (previous != null && previous.loaded) previous.messages.size else 0)

    private fun load_older_page(thread_id: Long, previous: ThreadMessages): ThreadMessages {
        val boundary = previous.messages.first()
        val sms = repository.messages_before(thread_id, boundary.date, boundary.id, page_size)
        val mms = mms_reader?.messages_before(thread_id, boundary.date, boundary.id, page_size) ?: MessagePage(emptyList(), true)
        val merged = if (mms.messages.isEmpty()) sms.messages else (sms.messages + mms.messages).sortedWith(message_order)
        val complete = sms.complete && mms.complete && merged.size <= page_size
        return ThreadMessages(prepend_older(previous.messages, merged.takeLast(page_size)), loaded = true, complete = complete)
    }

    fun cached_messages(thread_id: Long): List<Message>? = synchronized(message_cache) { message_cache[thread_id] }

    fun invalidate(thread_id: Long) {
        synchronized(message_cache) { message_cache.remove(thread_id) }
        warm_dates.remove(thread_id)
        stale_threads.add(thread_id)
    }

    fun prewarm(thread_ids: List<Long>) {
        val wanted = thread_ids.filter { it > 0 }.distinct().filter { warming.add(it) }
        if (wanted.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            wanted.forEach { thread_id ->
                try {
                    if (repository.can_read()) remember(thread_id, load_page(thread_id).messages)
                } finally {
                    warming.remove(thread_id)
                }
            }
        }
    }

    fun prewarm_thread(thread_id: Long) {
        if (thread_id <= 0 || cached_messages(thread_id) != null) return
        prewarm(listOf(thread_id))
    }

    private fun schedule_prewarm(list: List<Conversation>) {
        val stale = ArrayList<Long>()
        list.forEachIndexed { index, conversation ->
            val known = warm_dates[conversation.thread_id]
            if (known == conversation.date) return@forEachIndexed
            if (index < prewarm_threads) {
                warm_dates[conversation.thread_id] = conversation.date
                stale.add(conversation.thread_id)
            } else if (known != null) {
                invalidate(conversation.thread_id)
            }
        }
        if (stale.isNotEmpty()) prewarm(stale)
    }

    private fun remember(thread_id: Long, messages: List<Message>) {
        val page = if (messages.size > page_size) messages.takeLast(page_size) else messages
        synchronized(message_cache) { message_cache[thread_id] = page }
    }

    private fun load_page(thread_id: Long, limit: Int = page_size): ThreadMessages {
        val sms = repository.recent_messages(thread_id, limit)
        val mms = mms_reader?.recent_messages(thread_id, limit) ?: MessagePage(emptyList(), true)
        val merged = if (mms.messages.isEmpty()) sms.messages else (sms.messages + mms.messages).sortedWith(message_order)
        val complete = sms.complete && mms.complete && merged.size <= limit
        return ThreadMessages(merged.takeLast(limit), loaded = true, complete = complete)
    }

    private fun load_all(thread_id: Long): ThreadMessages = ThreadMessages(load_messages(thread_id), loaded = true, complete = true)

    private fun load_messages(thread_id: Long): List<Message> {
        val sms = repository.messages(thread_id)
        val mms = mms_reader?.messages(thread_id).orEmpty()
        if (mms.isEmpty()) return sms
        return (sms + mms).sortedWith(message_order)
    }

    fun start() {
        immediate.set(true)
        watch_local_state()
        if (observer != null) return
        val handler = Handler(Looper.getMainLooper())
        val obs = object : ContentObserver(handler) {
            override fun onChange(self_change: Boolean, uri: Uri?) {
                signal()
            }
        }
        try {
            context.contentResolver.registerContentObserver(Uri.parse("content://mms-sms/"), true, obs)
            context.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, obs)
            context.contentResolver.registerContentObserver(Telephony.Mms.CONTENT_URI, true, obs)
            observer = obs
        } catch (e: SecurityException) {
            SafeLog.w("content observer registration denied", e)
            context.contentResolver.unregisterContentObserver(obs)
        }
        signal()
    }

    private fun watch_local_state() {
        val state = thread_state ?: return
        if (!local_watch.compareAndSet(false, true)) return
        scope.launch {
            state.version.drop(1).collect {
                immediate.set(true)
                changes.tryEmit(Unit)
            }
        }
    }

    private fun signal() {
        changes.tryEmit(Unit)
        live_changes.tryEmit(Unit)
    }

    fun refresh() {
        signal()
    }

    fun refresh_now() {
        immediate.set(true)
        signal()
    }

    fun refresh_async() {
        scope.launch {
            live_changes.tryEmit(Unit)
            changes.emit(Unit)
        }
    }

    fun conversation_flow(thread_id: Long): Flow<Conversation?> = conversations
        .map { list -> list.firstOrNull { it.thread_id == thread_id } }
        .distinctUntilChanged()

    companion object {
        private const val list_keep_alive_ms = 30_000L
        private const val full_reload_every = 10
        private const val list_debounce_ms = 120L
        private const val messages_debounce_ms = 80L
        private const val cache_threads = 24
        private const val page_size = 50
        private const val prewarm_threads = 8
        private val message_order: Comparator<Message> = compareBy({ it.date }, { it.id })

        fun prepend_older(current: List<Message>, older: List<Message>): List<Message> {
            if (older.isEmpty()) return current
            val keys = current.mapTo(HashSet()) { it.key }
            val fresh = older.filter { it.key !in keys }
            return if (fresh.isEmpty()) current else fresh + current
        }

        fun merge_tail(previous: List<Message>, tail: List<Message>, tail_complete: Boolean): List<Message>? {
            if (tail_complete) return tail
            if (tail.isEmpty() || previous.isEmpty()) return null
            val tail_keys = tail.mapTo(HashSet()) { it.key }
            if (previous.none { it.key in tail_keys }) return null
            val first = tail.first()
            val older = previous.filter { message_order.compare(it, first) < 0 && it.key !in tail_keys }
            return older + tail
        }

        fun apply_starred(messages: ThreadMessages, keys: Set<String>): ThreadMessages {
            if (keys.isEmpty() && messages.messages.none { it.starred }) return messages
            return messages.copy(
                messages = messages.messages.map { message ->
                    val starred = message.key in keys
                    if (message.starred == starred) message else message.copy(starred = starred)
                },
            )
        }
    }
}

data class ThreadMessages(val messages: List<Message>, val loaded: Boolean, val complete: Boolean) {
    fun index_of(key: String): Int = messages.index_of_key(key)
}

fun List<Message>.index_of_key(key: String): Int = indexOfFirst { it.key == key }
