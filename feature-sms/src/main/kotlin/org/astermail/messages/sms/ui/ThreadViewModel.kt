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

package org.astermail.messages.sms.ui

import android.net.Uri
import org.astermail.android.design.components.top_toast_defaults
import org.astermail.messages.sms.mms.MmsFiles
import org.astermail.messages.sms.mms.MmsSender
import android.webkit.MimeTypeMap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.data.IncomingArchive
import org.astermail.messages.sms.data.ThreadMessages
import org.astermail.messages.sms.data.delete_thread_now
import org.astermail.messages.sms.data.pending_message_delete
import org.astermail.messages.sms.local.ThreadTheme
import org.astermail.messages.sms.model.ThreadPrefs
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.model.message_key
import org.astermail.messages.sms.settings.ParityPrefs
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.withTimeoutOrNull
import org.astermail.messages.sms.notify.MuteDuration
import org.astermail.messages.sms.notify.ThreadMute
import org.astermail.messages.sms.schedule.ScheduledMessage
import org.astermail.messages.sms.send.SendResult
import org.astermail.messages.sms.spam.SpamTargets
import org.astermail.messages.sms.contacts.device_country_iso
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.all_alphanumeric_senders
import org.astermail.messages.sms.util.normalize_address
import org.astermail.messages.sms.util.send_targets
import org.astermail.messages.sms.schedule.ScheduledSendManager
import org.astermail.messages.sms.send.OutgoingRequest
import org.astermail.messages.sms.send.UndoOutcome
import org.astermail.messages.sms.send.SmsSender
import org.astermail.messages.sms.send.send_pipeline
import org.astermail.messages.sms.ui.components.thread_reply_target
import org.astermail.messages.sms.ui.media.release_kept_document_access
import org.astermail.messages.sms.ui.media.sender_granted_read

@OptIn(ExperimentalCoroutinesApi::class)
class ThreadViewModel(
    private val graph: SmsGraph,
    private val saved: SavedStateHandle,
    initial_thread_id: Long,
    initial_address: String?,
    initial_body: String?,
    initial_attachment: String? = null,
    initial_more_attachments: List<String> = emptyList(),
) : ViewModel() {
    val thread_id: StateFlow<Long> = saved.getStateFlow(key_thread_id, initial_thread_id)
    val recipient_input: StateFlow<String> = saved.getStateFlow(key_recipient, initial_address.orEmpty())
    private val initial_draft: String = initial_body.orEmpty()
    val draft: StateFlow<String> = saved.getStateFlow(key_draft, initial_draft)
    val attachments: StateFlow<ArrayList<String>> = saved.getStateFlow(key_attachments, arrayListOf())
    val picked_sub_id: StateFlow<Int> = saved.getStateFlow(key_sub_id, -1)
    val subject: StateFlow<String> = saved.getStateFlow(key_subject, "")
    val show_subject: StateFlow<Boolean> = saved.getStateFlow(key_show_subject, false)
    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice
    val pending_schedule: StateFlow<Long?> = saved.getStateFlow(key_pending_schedule, null)
    private val _undo = MutableStateFlow<ThreadUndo?>(null)
    val undo: StateFlow<ThreadUndo?> = _undo.asStateFlow()
    private val _pending_sends = MutableStateFlow<Map<String, ThreadPendingSend>>(emptyMap())
    val pending_sends: StateFlow<Map<String, ThreadPendingSend>> = _pending_sends.asStateFlow()
    private val _send_undone = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val send_undone: SharedFlow<String> = _send_undone.asSharedFlow()
    private val _reply_target = MutableStateFlow<thread_reply_target?>(null)
    val reply_target: StateFlow<thread_reply_target?> = _reply_target.asStateFlow()
    private val _hidden_keys = MutableStateFlow<Set<String>>(
        graph.pending_deletes.entries()
            .filterIsInstance<pending_message_delete>()
            .filter { it.thread_id == thread_id.value }
            .mapTo(HashSet()) { message_key(it.id, it.is_mms) },
    )
    private val pending_deletes = HashMap<String, Job>()
    @Volatile
    private var draft_loaded = false
    private val attachment_lock = Mutex()
    private val send_lock = Mutex()
    private val display_keys = ConcurrentHashMap<String, String>()
    @Volatile
    private var warm_sub_id: Pair<Long, Int>? = null
    @Volatile
    private var last_saved_draft: String? = null
    private var marked_read_thread = 0L

    @Volatile
    private var draft_thread_id = 0L

    private val seed_conversation = thread_id.value.takeIf { it > 0 }?.let { id -> graph.conversations.conversation(id) }

    private val seed_photo_uri: String? = seed_conversation?.let { conversation ->
        conversation.photo_uri ?: conversation.recipients.singleOrNull()?.let { graph.photo_cache.cached_uri(it) }
    }

    private val seed_messages: List<Message>? = thread_id.value.takeIf { it > 0 }?.let { graph.conversations.cached_messages(it) }

    private val thread_state: StateFlow<ThreadMessages> = thread_id
        .flatMapLatest { id -> if (id > 0) graph.conversations.thread_messages(id) else flowOf(ThreadMessages(emptyList(), loaded = true, complete = true)) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(30_000),
            ThreadMessages(seed_messages.orEmpty(), loaded = thread_id.value <= 0, complete = thread_id.value <= 0),
        )

    private val _optimistic = MutableStateFlow<List<Message>>(emptyList())
    private val optimistic_ids = AtomicLong(0L)

    val messages: StateFlow<List<Message>> = combine(thread_state, _hidden_keys, _optimistic) { state, hidden, optimistic ->
        val visible = if (hidden.isEmpty()) state.messages else state.messages.filter { it.key !in hidden }
        merge_optimistic(visible, optimistic)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), seed_messages.orEmpty())

    val starred_keys: StateFlow<Set<String>> = graph.starred.keys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptySet())

    val loaded: StateFlow<Boolean> = thread_state
        .map { it.loaded }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), thread_id.value <= 0)

    val history_complete: StateFlow<Boolean> = thread_state
        .map { it.complete }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), thread_id.value <= 0)

    val title: StateFlow<String> = thread_id
        .flatMapLatest { id ->
            if (id > 0) {
                combine(
                    graph.conversations.conversations.map { list -> list.firstOrNull { it.thread_id == id }?.title ?: resolve_title(id) },
                    graph.thread_prefs.flow(id),
                ) { base, thread_pref -> thread_pref.custom_title ?: base }
            } else {
                flowOf("")
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), seed_conversation?.title.orEmpty())

    val archived: StateFlow<Boolean> = thread_id
        .flatMapLatest { id ->
            if (id > 0) {
                graph.conversations.conversations.map { list ->
                    if (list.any { it.thread_id == id }) false
                    else withContext(Dispatchers.IO) { IncomingArchive.is_archived(graph.repository, id) }
                }
            } else {
                flowOf(false)
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), false)

    val recipients: StateFlow<List<String>> = thread_id
        .map { id -> if (id > 0) withContext(Dispatchers.IO) { graph.repository.thread_members(id) } else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), seed_conversation?.recipients.orEmpty())

    val prefs: StateFlow<ThreadPrefs?> = thread_id
        .flatMapLatest { id -> if (id > 0) graph.thread_prefs.flow(id) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), null)

    val theme: StateFlow<ThreadTheme> = thread_id
        .flatMapLatest { id -> if (id > 0) graph.thread_prefs.theme_flow(id) else flowOf(ThreadTheme()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), ThreadTheme())

    val known_contact: StateFlow<Boolean> = thread_id
        .flatMapLatest { id ->
            if (id > 0) graph.conversations.conversations.map { list -> list.firstOrNull { it.thread_id == id }?.is_known_contact == true } else flowOf(false)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), seed_conversation?.is_known_contact == true)

    val photo_uri: StateFlow<String?> = thread_id
        .flatMapLatest { id ->
            if (id > 0) graph.conversations.conversations.map { list -> list.firstOrNull { it.thread_id == id }?.photo_uri } else flowOf(null)
        }
        .map { it ?: seed_photo_uri }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), seed_photo_uri)

    val muted_until: StateFlow<Long?> = prefs
        .map { current ->
            val id = thread_id.value
            if (id > 0 && current?.muted == true) withContext(Dispatchers.IO) { ThreadMute.muted_until(graph.app_context, id) } else null
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), null)

    val pending: StateFlow<List<ScheduledMessage>> = thread_id
        .flatMapLatest { id -> if (id > 0) graph.scheduled.pending(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), emptyList())

    val blocked_state: StateFlow<Boolean?> = combine(graph.blocks.flow(), recipients) { blocked_list, targets ->
        targets.any { target -> blocked_list.any { graph.blocks.matches(it.address, target) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), null)

    val blocked: StateFlow<Boolean> = blocked_state
        .map { it == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(30_000), false)

    val reply_unsupported: StateFlow<Boolean> = recipients
        .map { targets -> all_alphanumeric_senders(targets) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        val id = thread_id.value
        if (id > 0) {
            viewModelScope.launch(Dispatchers.IO) {
                val incoming = initial_body.orEmpty()
                if (draft.value == incoming) {
                    val stored = graph.repository.draft_for(id)
                    if (draft.value == incoming) {
                        val opened = open_draft(stored, incoming)
                        last_saved_draft = opened.unedited
                        if (opened.text != incoming) saved[key_draft] = opened.text
                    }
                }
                draft_loaded = true
            }
        } else if (id == 0L && !initial_address.isNullOrBlank() && !initial_address.contains(',') && !initial_address.contains(';')) {
            viewModelScope.launch(Dispatchers.IO) {
                val existing = graph.repository.thread_id_for_address(normalize_address(initial_address))
                if (existing != null && existing > 0 && thread_id.value == 0L) adopt_thread(existing)
            }
        }
        val initial_attachments = listOfNotNull(initial_attachment) + initial_more_attachments
        if (initial_attachments.isNotEmpty() && saved.get<Boolean>(key_initial_imported) != true) {
            saved[key_initial_imported] = true
            initial_attachments.forEach { add_attachment(it, external = true) }
        }
        warm_send_path(id)
    }

    private fun warm_send_path(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                ParityPrefs.load(graph.app_context)
                if (id > 0) warm_sub_id = id to graph.sims.resolve_sub_id(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                SafeLog.w("send warm-up failed: ${e.javaClass.simpleName}")
            }
        }
    }

    fun display_key(key: String): String = display_keys[key] ?: key

    private fun adopt_thread(id: Long) {
        if (id <= 0) return
        saved[key_thread_id] = id
        warm_send_path(id)
        if (draft_loaded) return
        viewModelScope.launch(Dispatchers.IO) {
            val incoming = initial_draft
            if (draft.value == incoming) {
                val stored = graph.repository.draft_for(id)
                val opened = open_draft(stored, incoming)
                if (draft.value == incoming) {
                    last_saved_draft = opened.unedited
                    if (opened.text != incoming) saved[key_draft] = opened.text
                }
            }
            draft_loaded = true
        }
    }

    private fun user_reason(raw: String): String = when (raw) {
        MmsSender.reason_too_large, MmsSender.reason_attachment_missing, MmsSender.reason_empty, MmsSender.reason_provider, SmsSender.reason_not_default -> raw
        else -> {
            SafeLog.w("send failed: $raw")
            error_send_failed
        }
    }

    private suspend fun resolve_title(id: Long): String = withContext(Dispatchers.IO) { graph.repository.thread_title(id) }

    fun set_reply_target(target: thread_reply_target?) {
        _reply_target.value = target
    }

    fun update_draft(text: String) {
        saved[key_draft] = text
        _error.value = null
    }

    fun update_recipient(text: String) {
        saved[key_recipient] = text
        _error.value = null
    }

    fun add_attachment(uri: String, external: Boolean = false, on_added: (() -> Unit)? = null) {
        _error.value = null
        viewModelScope.launch {
            attachment_lock.withLock {
                val local = withContext(Dispatchers.IO) { import_attachment(uri, external) }
                if (local == null) {
                    if (_error.value == null) _error.value = error_attachment_failed
                    return@withLock
                }
                saved[key_attachments] = ArrayList(attachments.value + local)
                on_added?.invoke()
            }
        }
    }

    private fun import_attachment(source: String, external: Boolean): String? {
        val ctx = graph.app_context
        val own_export = is_own_export(source, MmsFiles.authority(ctx))
        if (!external && own_export) return source
        val parsed = Uri.parse(source)
        if (!own_export && !attachment_source_allowed(parsed.scheme, parsed.authority, ctx.packageName)) {
            SafeLog.w("attachment source rejected")
            return null
        }
        if (external && !own_export) {
            release_kept_document_access(ctx)
            if (!sender_granted_read(ctx, parsed)) {
                SafeLog.w("attachment source not shared")
                return null
            }
        }
        return try {
            val type = ctx.contentResolver.getType(parsed)
            val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(type)
                ?: parsed.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.isNotEmpty() && it.length <= 10 && it.all(Char::isLetterOrDigit) }
                ?: "bin"
            val file = MmsFiles.file(ctx, "attach_${UUID.randomUUID()}.$extension")
            val copied = try {
                ctx.contentResolver.openInputStream(parsed)?.use { input ->
                    file.outputStream().use { output -> copy_capped(input, output, attachment_cap_for(type)) }
                }
            } catch (e: Exception) {
                file.delete()
                throw e
            }
            if (copied != true) {
                file.delete()
                if (copied == false) _error.value = error_attachment_too_large
                return null
            }
            MmsFiles.shared_uri(ctx, file)?.toString()
        } catch (e: SecurityException) {
            SafeLog.w("attachment import denied: ${e.javaClass.simpleName}")
            null
        } catch (e: IOException) {
            SafeLog.w("attachment import failed: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            SafeLog.w("attachment import rejected: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalStateException) {
            SafeLog.w("attachment import failed: ${e.javaClass.simpleName}")
            null
        } catch (e: RuntimeException) {
            SafeLog.w("attachment import failed: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun copy_capped(input: InputStream, output: OutputStream, limit: Long): Boolean {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return true
            total += read
            if (total > limit) return false
            output.write(buffer, 0, read)
        }
    }

    fun remove_attachment(uri: String) {
        saved[key_attachments] = ArrayList(attachments.value - uri)
    }

    fun append_location(latitude: Double, longitude: Double) {
        val lat = String.format(Locale.US, "%.5f", latitude)
        val lng = String.format(Locale.US, "%.5f", longitude)
        val current = draft.value
        val prefix = if (current.isBlank()) "" else current.trimEnd() + "\n"
        saved[key_draft] = prefix + "geo:$lat,$lng\nhttps://maps.google.com/?q=$lat,$lng"
    }

    fun show_notice(text: String?) {
        _notice.value = text
    }

    fun show_undo(text: String, duration_ms: Long = undo_window_ms, action: () -> Unit): ThreadUndo {
        _notice.value = null
        val entry = ThreadUndo(text, System.nanoTime(), action, duration_ms)
        _undo.value = entry
        return entry
    }

    fun run_undo(entry: ThreadUndo) {
        if (_undo.value?.stamp != entry.stamp) return
        _undo.value = null
        entry.action()
    }

    fun dismiss_undo(entry: ThreadUndo) {
        if (_undo.value?.stamp == entry.stamp) _undo.value = null
    }

    fun undo_send(key: String) {
        val entry = _pending_sends.value[key] ?: return
        entry.undo()
    }

    private fun clear_pending_send(key: String?) {
        if (key == null) return
        _pending_sends.update { current -> if (key in current) current - key else current }
    }

    suspend fun position_of(message_key: String): Int {
        val id = thread_id.value
        if (id <= 0) return -1
        val loaded_index = messages.value.indexOfFirst { it.key == message_key }
        if (loaded_index >= 0) return loaded_index
        return graph.conversations.position_of(id, message_key)
    }

    fun load_older() {
        val id = thread_id.value
        if (id > 0) graph.conversations.load_older(id)
    }

    fun load_full_history() {
        val id = thread_id.value
        if (id > 0) graph.conversations.load_full_history(id)
    }

    fun toggle_star(message: Message, on_starred: String, on_unstarred: String) {
        viewModelScope.launch {
            val starred = graph.starred.toggle(message)
            _notice.value = if (starred) on_starred else on_unstarred
        }
    }

    fun clear_error() {
        _error.value = null
    }

    fun persist_draft() {
        val id = thread_id.value
        if (id <= 0 || !draft_loaded) return
        val text = draft.value
        if (text == last_saved_draft) return
        last_saved_draft = text
        val targets = recipients.value
        val address = targets.firstOrNull().orEmpty()
        graph.scope.launch(Dispatchers.IO) {
            if (text.isBlank() || targets.isEmpty()) {
                val moved = draft_thread_id
                graph.repository.save_draft(id, address, text)
                if (text.isBlank() && moved > 0 && moved != id) graph.repository.save_draft(moved, address, "")
                return@launch
            }
            val live = graph.repository.live_thread_id(id, targets)
            draft_thread_id = live
            graph.repository.save_draft(live, address, text)
        }
    }

    fun mark_read() {
        val id = thread_id.value
        if (id <= 0) return
        val has_unread = messages.value.any { !it.read && !it.is_outgoing } || graph.repository.is_marked_unread(id)
        if (!has_unread && marked_read_thread == id) return
        marked_read_thread = id
        if (!has_unread) {
            graph.scope.launch(Dispatchers.IO) { graph.notifier.cancel_thread(id) }
            return
        }
        graph.scope.launch(Dispatchers.IO) {
            graph.repository.mark_thread_read(id)
            graph.notifier.cancel_thread(id)
        }
    }

    private fun resolve_targets(on_invalid_address: String): List<String>? {
        val targets = send_targets(thread_id.value, recipients.value, recipient_input.value, device_country_iso(graph.app_context))
        if (targets == null) _error.value = on_invalid_address
        return targets
    }

    suspend fun sending_sub_id(id: Long): Int = sub_id_for(id)

    private suspend fun sub_id_for(id: Long): Int {
        val picked = picked_sub_id.value
        if (picked >= 0) return picked
        val warm = warm_sub_id
        if (warm != null && warm.first == id && id > 0) return warm.second
        return graph.sims.resolve_sub_id(id)
    }

    private fun clear_composer() {
        saved[key_draft] = ""
        saved[key_attachments] = arrayListOf<String>()
        saved[key_subject] = ""
        last_saved_draft = ""
    }

    fun set_subject(text: String) {
        saved[key_subject] = text
    }

    fun toggle_subject() {
        val shown = !show_subject.value
        saved[key_show_subject] = shown
        if (!shown) saved[key_subject] = ""
    }

    fun set_theme_background(background: String?) {
        val id = thread_id.value
        if (id <= 0) return
        graph.scope.launch { graph.thread_prefs.set_theme_background(id, background) }
    }

    fun set_theme_color(color: String?) {
        val id = thread_id.value
        if (id <= 0) return
        graph.scope.launch { graph.thread_prefs.set_theme_color(id, color) }
    }

    fun send(on_invalid_address: String, on_past: String = "", on_done: String = "", on_undo_text: String = "", on_undone: String = "",
        on_fan_out: String = "", quote: String? = null) {
        if (_sending.value || reply_unsupported.value) return
        val send_at = pending_schedule.value
        if (send_at != null) {
            schedule(send_at, on_invalid_address, on_past, on_done, quote)
            return
        }
        val typed = draft.value.trim()
        val files = attachments.value.map(Uri::parse)
        if (typed.isEmpty() && files.isEmpty()) return
        val body = if (quote.isNullOrEmpty() || typed.isEmpty()) typed else quote + typed
        val id = thread_id.value
        val targets = resolve_targets(on_invalid_address) ?: return
        val pending_attachments = ArrayList(attachments.value)
        val pending_subject = subject.value
        val mms_subject = pending_subject.trim().takeIf { show_subject.value && it.isNotEmpty() }
        val reply = take_reply_target()
        clear_composer()
        _error.value = null
        val optimistic = optimistic_message(body, pending_attachments.isEmpty(), sub_id_hint = picked_sub_id.value)
        optimistic?.let { entry -> _optimistic.update { it + entry } }
        val hold = optimistic == null
        if (hold) _sending.value = true
        graph.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var released = !hold
            var undo_entry: ThreadUndo? = null
            var pending_key: String? = null
            try {
                val ticket = send_lock.withLock {
                    withContext(Dispatchers.Default) {
                        val request = OutgoingRequest(
                            recipients = targets,
                            text = body.takeIf { it.isNotEmpty() },
                            attachments = pending_attachments.toList(),
                            sub_id = sub_id_for(id),
                            thread_id = id.coerceAtLeast(0L),
                            subject = mms_subject,
                        )
                        val pipeline = graph.send_pipeline
                        val submitted = pipeline.submit(request)
                        val window = submitted.dispatch_at - System.currentTimeMillis()
                        if (window > 0L) {
                            if (!released) {
                                released = true
                                _sending.value = false
                            }
                            if (optimistic != null) {
                                pending_key = optimistic.key
                                val now = System.currentTimeMillis()
                                val entry = ThreadPendingSend(now, now + window) { pipeline.undo(submitted.token) }
                                _pending_sends.update { it + (optimistic.key to entry) }
                            } else {
                                undo_entry = show_undo(on_undo_text, window) { pipeline.undo(submitted.token) }
                            }
                        } else {
                            submitted.await()
                        }
                        submitted
                    }
                }
                val outcome = try {
                    ticket.await()
                } finally {
                    clear_pending_send(pending_key)
                }
                val result = when (outcome) {
                    is UndoOutcome.Undone -> {
                        drop_optimistic(optimistic)
                        restore_composer(typed, pending_attachments, pending_subject)
                        restore_reply_target(reply)
                        if (on_undone.isNotEmpty()) {
                            if (pending_key != null) _send_undone.tryEmit(on_undone) else _notice.value = on_undone
                        }
                        return@launch
                    }
                    is UndoOutcome.Dispatched -> outcome.result
                }
                undo_entry?.let { dismiss_undo(it) }
                when (result) {
                    is SendResult.Queued -> {
                        _error.value = if (result.failed_recipients.isEmpty()) null else error_partial_failed
                        val draft_thread = if (result.fan_out) id else result.thread_id
                        if (draft_thread > 0 && draft.value.isBlank()) {
                            withContext(Dispatchers.IO) { graph.repository.save_draft(draft_thread, targets.first(), "") }
                        }
                        last_saved_draft = null
                        if (!result.fan_out && result.thread_id > 0 && result.thread_id != id) adopt_thread(result.thread_id)
                        if (result.fan_out && result.failed_recipients.isEmpty() && on_fan_out.isNotEmpty()) _notice.value = on_fan_out
                        if (result.fan_out) drop_optimistic(optimistic) else if (optimistic != null) viewModelScope.launch { settle_optimistic(optimistic) }
                    }
                    is SendResult.Failed -> {
                        drop_optimistic(optimistic)
                        restore_composer(typed, pending_attachments, pending_subject)
                        restore_reply_target(reply)
                        _error.value = user_reason(result.reason)
                    }
                }
            } catch (e: CancellationException) {
                drop_optimistic(optimistic)
                throw e
            } catch (e: Exception) {
                SafeLog.w("send failed: ${e.javaClass.simpleName}")
                drop_optimistic(optimistic)
                restore_composer(typed, pending_attachments, pending_subject)
                restore_reply_target(reply)
                _error.value = error_send_failed
            } finally {
                if (!released) _sending.value = false
            }
        }
    }

    fun send_reaction(target: Message, text: String, on_failed: () -> Unit = {}) {
        val body = text.trim()
        if (body.isEmpty()) return on_failed()
        val id = thread_id.value.takeIf { it > 0 } ?: target.thread_id
        if (id <= 0) return on_failed()
        val known = recipients.value
        graph.scope.launch {
            try {
                val targets = known.ifEmpty { withContext(Dispatchers.IO) { graph.repository.thread_members(id) } }
                if (!can_reply_to(targets)) {
                    withContext(Dispatchers.Main) { on_failed() }
                    return@launch
                }
                val settings = graph.settings.state.first()
                val sub_id = sub_id_for(id)
                when (val result = graph.outgoing.send(targets, body, emptyList(), sub_id, id, settings.delivery_reports, null)) {
                    is SendResult.Queued -> {
                        if (result.failed_recipients.isNotEmpty()) _error.value = error_partial_failed
                        graph.conversations.refresh()
                    }
                    is SendResult.Failed -> {
                        _error.value = user_reason(result.reason)
                        withContext(Dispatchers.Main) { on_failed() }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w("reaction send failed: ${e.javaClass.simpleName}")
                _error.value = error_send_failed
                withContext(Dispatchers.Main) { on_failed() }
            }
        }
    }

    private fun optimistic_message(body: String, text_only: Boolean, sub_id_hint: Int): Message? {
        if (body.isEmpty() || !text_only) return null
        val text = try {
            ParityPrefs.outgoing_text(graph.app_context, body)
        } catch (e: RuntimeException) {
            body
        }
        val now = System.currentTimeMillis()
        return Message(
            id = optimistic_ids.decrementAndGet(),
            thread_id = thread_id.value,
            address = "",
            body = text,
            date = now,
            date_sent = now,
            box = MessageBox.outbox,
            delivery = DeliveryState.none,
            read = true,
            sub_id = sub_id_hint,
            is_mms = false,
            error_code = 0,
        )
    }

    private fun drop_optimistic(entry: Message?) {
        if (entry == null) return
        _optimistic.update { current -> current.filterNot { it.id == entry.id } }
    }

    private suspend fun settle_optimistic(entry: Message?) {
        if (entry == null) return
        withTimeoutOrNull(optimistic_hold_ms) {
            thread_state.first { state -> state.messages.any { optimistic_matches(it, entry) } }
        }
        drop_optimistic(entry)
    }

    private fun merge_optimistic(real: List<Message>, optimistic: List<Message>): List<Message> {
        if (optimistic.isEmpty()) return real
        val claimed = HashMap<String, String>()
        for (message in real) display_keys[message.key]?.let { claimed[it] = message.key }
        val used = HashSet<String>(claimed.values)
        val left = optimistic.filter { entry ->
            if (entry.key in claimed) return@filter false
            val match = real.firstOrNull { it.key !in used && !display_keys.containsKey(it.key) && optimistic_matches(it, entry) }
            if (match != null) {
                used.add(match.key)
                display_keys.putIfAbsent(match.key, entry.key)
            }
            match == null
        }
        return if (left.isEmpty()) real else real + left
    }

    private fun optimistic_matches(real: Message, entry: Message): Boolean =
        real.id > 0 && real.is_outgoing && real.body == entry.body && real.date >= entry.date - optimistic_match_slack_ms

    private fun take_reply_target(): thread_reply_target? {
        val current = _reply_target.value
        _reply_target.value = null
        return current
    }

    private fun restore_reply_target(target: thread_reply_target?) {
        if (target != null && _reply_target.value == null) _reply_target.value = target
    }

    private fun restore_composer(body: String, files: ArrayList<String>, mms_subject: String) {
        val typed_since = draft.value
        saved[key_draft] = when {
            typed_since.isEmpty() -> body
            body.isEmpty() -> typed_since
            else -> body + "\n" + typed_since
        }
        saved[key_attachments] = ArrayList((files + attachments.value).distinct())
        if (subject.value.isEmpty()) saved[key_subject] = mms_subject
    }

    fun set_schedule(send_at: Long, on_invalid_address: String, on_past: String, on_done: String, quote: String? = null): Boolean {
        if (send_at <= System.currentTimeMillis()) {
            _error.value = on_past
            return false
        }
        if (draft.value.isBlank() && attachments.value.isEmpty()) {
            saved[key_pending_schedule] = send_at
            return false
        }
        schedule(send_at, on_invalid_address, on_past, on_done, quote)
        return true
    }

    fun clear_schedule() {
        saved[key_pending_schedule] = null
    }

    fun schedule(send_at: Long, on_invalid_address: String, on_past: String, on_done: String, quote: String? = null) {
        if (send_at <= System.currentTimeMillis()) {
            _error.value = on_past
            return
        }
        val body = draft.value.trim()
        val files = attachments.value.toList()
        if (body.isEmpty() && files.isEmpty()) return
        val targets = resolve_targets(on_invalid_address) ?: return
        saved[key_pending_schedule] = null
        val id = thread_id.value
        val mms_subject = subject.value.trim().takeIf { show_subject.value && it.isNotEmpty() }
        val reply_quote = quote?.takeIf { body.isNotEmpty() }
        val reply = take_reply_target()
        clear_composer()
        graph.scope.launch(Dispatchers.Main.immediate) {
            val sub_id = sub_id_for(id)
            try {
                graph.scheduled.schedule(targets, body, files, sub_id, send_at, subject = mms_subject, quote = reply_quote)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w("schedule failed", e)
                restore_composer(body, ArrayList(files), mms_subject.orEmpty())
                restore_reply_target(reply)
                _error.value = error_send_failed
                return@launch
            }
            if (id <= 0) {
                val created = withContext(Dispatchers.IO) { graph.repository.get_or_create_thread_id(targets) }
                if (created != null && created > 0) adopt_thread(created)
            }
            val draft_thread = thread_id.value
            if (draft_thread > 0 && draft.value.isBlank()) {
                withContext(Dispatchers.IO) { graph.repository.save_draft(draft_thread, targets.first(), "") }
            }
            last_saved_draft = null
            _notice.value = on_done
        }
    }

    fun cancel_scheduled(id: Long, refused_notice: String, on_refused: () -> Unit) {
        graph.scope.launch {
            if (graph.scheduled.cancel(id)) return@launch
            on_refused()
            _notice.value = refused_notice
        }
    }

    fun update_scheduled(id: Long, body: String, send_at: Long, on_past: String, on_failed: String) {
        if (send_at <= System.currentTimeMillis()) {
            _error.value = on_past
            return
        }
        val trimmed = body.trim()
        graph.scope.launch {
            if (!graph.scheduled.update(id, trimmed, send_at)) _error.value = on_failed
        }
    }

    fun send_scheduled_now(id: Long, on_failed: String) {
        graph.scope.launch {
            when (val result = graph.scheduled.send_now(id)) {
                is SendResult.Queued -> {
                    if (result.failed_recipients.isNotEmpty()) _error.value = error_partial_failed
                    graph.conversations.refresh()
                }
                is SendResult.Failed -> if (result.reason != ScheduledSendManager.reason_not_pending) {
                    _error.value = if (result.reason.isBlank()) on_failed else user_reason(result.reason)
                }
            }
        }
    }

    fun pick_sim(sub_id: Int) {
        saved[key_sub_id] = sub_id
        val id = thread_id.value
        graph.scope.launch { graph.sims.remember_sub_id(id, sub_id) }
    }

    fun retry(message: Message) {
        graph.scope.launch { graph.send_pipeline.retry(message) }
    }

    fun download(message: Message) {
        graph.mms_inbound.download(message.id)
    }

    fun delete_message(message: Message, notice: String) {
        delete_messages(listOf(message), notice)
    }

    fun delete_messages(messages: List<Message>, notice: String) {
        if (messages.isEmpty()) return
        val targets = messages.toList()
        val keys = targets.map { it.key }.toSet()
        _hidden_keys.value = _hidden_keys.value + keys
        val batch = keys.joinToString("|")
        val staged = graph.stage_message_deletes(targets, System.currentTimeMillis())
        val job = graph.scope.launch {
            delay(undo_window_ms)
            synchronized(pending_deletes) { pending_deletes.remove(batch) }
            graph.commit_deletes(staged)
            _hidden_keys.value = _hidden_keys.value - keys
        }
        synchronized(pending_deletes) { pending_deletes[batch] = job }
        show_undo(notice) {
            val pending = synchronized(pending_deletes) { pending_deletes.remove(batch) }
            if (pending != null && pending.isActive) {
                pending.cancel()
                graph.unstage_deletes(staged)
                _hidden_keys.value = _hidden_keys.value - keys
            }
        }
    }

    fun delete_thread(on_failed: String, on_done: () -> Unit) {
        val id = thread_id.value
        viewModelScope.launch {
            val deleted = graph.delete_thread_now(id)
            graph.conversations.refresh()
            if (deleted) on_done() else _error.value = on_failed
        }
    }

    fun set_pinned(pinned: Boolean) {
        val id = thread_id.value
        if (id <= 0) return
        graph.scope.launch { graph.thread_prefs.set_pinned(id, pinned) }
    }

    fun mute(duration: MuteDuration) {
        val id = thread_id.value
        if (id <= 0) return
        graph.scope.launch { ThreadMute.set(graph.app_context, id, duration) }
    }

    fun unmute() {
        val id = thread_id.value
        if (id <= 0) return
        graph.scope.launch { ThreadMute.clear(graph.app_context, id) }
    }

    fun archive(on_done: () -> Unit) {
        val id = thread_id.value
        if (id <= 0) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { graph.repository.set_archived(id, true) }
            graph.conversations.refresh()
            on_done()
        }
    }

    fun unarchive(notice: String) {
        val id = thread_id.value
        if (id <= 0) return
        viewModelScope.launch {
            val done = withContext(Dispatchers.IO) { graph.repository.set_archived(id, false) }
            graph.conversations.refresh()
            if (done) _notice.value = notice
        }
    }

    fun mark_unread(on_done: () -> Unit) {
        val id = thread_id.value
        if (id <= 0) return
        viewModelScope.launch {
            graph.conversations.mark_thread_unread(id)
            on_done()
        }
    }

    fun set_custom_title(title: String) {
        val id = thread_id.value
        if (id <= 0) return
        graph.scope.launch { graph.thread_prefs.set_custom_title(id, title) }
    }

    fun set_blocked(blocked: Boolean, notice: String? = null) {
        val members = recipients.value
        if (members.isEmpty()) return
        viewModelScope.launch {
            val changed = if (blocked) {
                val targets = withContext(Dispatchers.IO) {
                    SpamTargets.block_targets(members) { graph.contacts.lookup(it) != null }
                }
                targets.filter { graph.blocks.block(it) }
            } else {
                members.filter { graph.blocks.unblock(it) > 0 }
            }
            graph.conversations.refresh()
            if (notice != null) {
                show_undo(notice) {
                    viewModelScope.launch {
                        changed.forEach { if (blocked) graph.blocks.unblock(it) else graph.blocks.block(it) }
                        graph.conversations.refresh()
                    }
                }
            }
        }
    }

    fun mark_not_spam(notice: String) {
        val members = recipients.value
        if (members.isEmpty()) return
        viewModelScope.launch {
            val targets = org.astermail.messages.sms.spam.SpamTargets.release_targets(
                members,
                graph.blocks.flow().first(),
                graph.blocks::matches,
            )
            targets.forEach {
                graph.blocks.unblock(it)
                graph.tabs.mark_not_spam(graph.app_context, it)
            }
            graph.conversations.refresh()
            _notice.value = notice
        }
    }

    private val reporting = java.util.concurrent.atomic.AtomicBoolean(false)

    fun report_spam(message: Message?, send_to_carrier: Boolean, on_reported: String, on_reported_carrier: String, on_failed: String) {
        if (!reporting.compareAndSet(false, true)) return
        val target = message ?: messages.value.lastOrNull { !it.is_outgoing }
        val addresses = org.astermail.messages.sms.spam.SpamTargets.report_targets(recipients.value, target?.address)
        if (addresses.isEmpty()) {
            reporting.set(false)
            return
        }
        viewModelScope.launch {
            try {
                val added = addresses.map { graph.blocks.block(it, org.astermail.messages.sms.spam.SpamReporter.reason_reported) }
                val revert = org.astermail.messages.sms.spam.SpamTargets.undo_targets(addresses, added)
                val carrier_result = if (send_to_carrier && target != null) graph.spam.report_7726(target) else null
                val undo_report: () -> Unit = {
                    viewModelScope.launch {
                        revert.forEach { graph.blocks.unblock(it) }
                        graph.conversations.refresh()
                    }
                }
                when (carrier_result) {
                    null -> show_undo(on_reported, action = undo_report)
                    is SendResult.Queued -> show_undo(on_reported_carrier, action = undo_report)
                    is SendResult.Failed -> {
                        show_undo(on_reported, action = undo_report)
                        _error.value = on_failed
                    }
                }
                graph.conversations.refresh()
            } finally {
                reporting.set(false)
            }
        }
    }

    fun set_wallpaper(source: Uri?) {
        val id = thread_id.value
        if (id <= 0) return
        graph.scope.launch(Dispatchers.IO) {
            val dir = File(graph.app_context.filesDir, wallpaper_dir)
            if (!dir.exists() && !dir.mkdirs()) {
                SafeLog.w("wallpaper dir missing")
                return@launch
            }
            if (source == null) {
                graph.thread_prefs.set_wallpaper(id, null)
                delete_wallpapers(dir, id, null)
                return@launch
            }
            val target = File(dir, "${id}_${System.currentTimeMillis()}")
            val copied = try {
                graph.app_context.contentResolver.openInputStream(source)?.use { input ->
                    target.outputStream().use { output -> copy_capped(input, output, max_attachment_bytes) }
                } == true
            } catch (e: IOException) {
                SafeLog.w("wallpaper copy failed: ${e.javaClass.simpleName}")
                false
            } catch (e: SecurityException) {
                SafeLog.w("wallpaper copy denied: ${e.javaClass.simpleName}")
                false
            }
            if (!copied || !wallpaper_dimensions_ok(target)) {
                SafeLog.w("wallpaper not replaced")
                if (target.exists() && !target.delete()) SafeLog.w("partial wallpaper not deleted")
                _error.value = error_wallpaper_failed
                return@launch
            }
            graph.thread_prefs.set_theme_background(id, null)
            graph.thread_prefs.set_wallpaper(id, target.absolutePath)
            delete_wallpapers(dir, id, target)
        }
    }

    private fun wallpaper_dimensions_ok(file: File): Boolean {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
        return wallpaper_size_allowed(bounds.outWidth, bounds.outHeight)
    }

    private fun delete_wallpapers(dir: File, id: Long, keep: File?) {
        dir.listFiles()?.filter { it.name.startsWith("${id}_") && it != keep }?.forEach { old ->
            if (!old.delete()) SafeLog.w("old wallpaper not deleted")
        }
    }

    companion object {
        const val undo_window_ms = top_toast_defaults.undo_ms
        const val wallpaper_max_side = 8192
        const val wallpaper_max_pixels = 40_000_000L

        fun wallpaper_size_allowed(width: Int, height: Int): Boolean =
            width > 0 && height > 0 && width <= wallpaper_max_side && height <= wallpaper_max_side &&
                width.toLong() * height <= wallpaper_max_pixels
        private const val optimistic_hold_ms = 15_000L
        private const val optimistic_match_slack_ms = 2_000L
        const val error_send_failed = "ui_send_failed"
        const val error_partial_failed = "ui_send_partial"
        const val error_attachment_too_large = "ui_attachment_too_large"
        const val error_attachment_failed = "composer_attach_failed"
        const val error_wallpaper_failed = "ui_wallpaper_failed"
        private const val max_attachment_bytes = 100L * 1024L * 1024L
        private const val max_video_attachment_bytes = 512L * 1024L * 1024L

        fun attachment_cap_for(type: String?): Long =
            if (type.orEmpty().startsWith("video/")) max_video_attachment_bytes else max_attachment_bytes

        private const val key_thread_id = "thread_id"
        private const val key_recipient = "recipient"
        private const val key_draft = "draft"
        private const val key_attachments = "attachments"
        private const val key_initial_imported = "initial_imported"
        private const val key_sub_id = "sub_id"
        private const val key_subject = "subject"
        private const val key_show_subject = "show_subject"
        private const val key_pending_schedule = "pending_schedule"
        private const val wallpaper_dir = "wallpapers"

        fun is_own_export(uri: String, own_authority: String): Boolean = uri.startsWith("content://$own_authority/")

        fun attachment_source_allowed(scheme: String?, authority: String?, own_package: String): Boolean {
            if (!scheme.equals("content", ignoreCase = true)) return false
            if (authority.isNullOrBlank()) return false
            val host = authority.substringAfterLast('@').lowercase(Locale.ROOT)
            val own = own_package.lowercase(Locale.ROOT)
            if (host in message_store_authorities) return false
            return host != own && !host.startsWith("$own.")
        }

        private val message_store_authorities = setOf(
            "mms",
            "sms",
            "mms-sms",
            "telephony",
            "com.android.providers.telephony",
            "com.google.android.apps.messaging.shared.datamodel.data",
        )

        fun can_reply_to(targets: List<String>): Boolean = targets.isNotEmpty() && !all_alphanumeric_senders(targets)

        internal class opened_draft(val text: String, val unedited: String)

        internal fun open_draft(stored: String?, incoming: String): opened_draft {
            val text = merged_draft(stored, incoming)
            return opened_draft(text, unedited = text)
        }

        fun merged_draft(stored: String?, incoming: String): String {
            val kept = stored.orEmpty()
            if (incoming.isEmpty()) return kept
            if (kept.isBlank() || kept == incoming || kept.contains(incoming)) return kept.ifBlank { incoming }
            return kept.trimEnd() + "\n" + incoming
        }
    }
}

data class ThreadPendingSend(val started_at: Long, val dispatch_at: Long, val undo: () -> Unit) {
    fun progress(now: Long): Float {
        val span = (dispatch_at - started_at).coerceAtLeast(1L)
        return ((now - started_at).toFloat() / span).coerceIn(0f, 1f)
    }
}

data class ThreadUndo(val text: String, val stamp: Long, val action: () -> Unit, val duration_ms: Long = ThreadViewModel.undo_window_ms)
