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

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.settings.AppSettingsState
import org.astermail.messages.sms.ui.components.is_short_code

enum class hide_scope { inbox, archived, everywhere }

private val hash_like = Regex("^[0-9a-fA-F]{16,}$")
private val token_like = Regex("^[A-Za-z0-9+/=_-]{24,}$")

fun is_hash_address(value: String): Boolean {
    val v = value.trim()
    if (v.isEmpty() || v.contains('@')) return false
    if (v.all { it.isDigit() || it == '+' }) return false
    return hash_like.matches(v) || (token_like.matches(v) && v.any { it.isDigit() } && v.any { it.isLetter() })
}

fun is_listable(c: Conversation): Boolean {
    if (c.has_draft) return true
    val addresses = c.recipients.map { it.trim() }.filter { it.isNotEmpty() }
    if (addresses.isEmpty()) return false
    if (c.message_count <= 0 && c.snippet.isBlank()) return false
    if (addresses.all { is_hash_address(it) }) return false
    if (c.message_count <= 0 && addresses.all { is_short_code(it) }) return false
    return true
}

fun clean_conversation(c: Conversation): Conversation? {
    if (!is_listable(c)) return null
    val title = c.title.trim()
    if (title.isNotEmpty() && title != c.thread_id.toString() && !is_hash_address(title)) return c
    val fallback = c.recipients.map { it.trim() }.firstOrNull { it.isNotEmpty() && !is_hash_address(it) } ?: return null
    return c.copy(title = fallback)
}

fun inbox_is_ready(
    loaded: Boolean,
    list: List<Conversation>,
    main_list: List<Conversation>,
    unknown_list: List<Conversation>,
    prefs: AppSettingsState?,
): Boolean {
    val filter_unknown = prefs?.filter_unknown ?: false
    val split_pending = filter_unknown && list.isNotEmpty() && main_list.isEmpty() && unknown_list.isEmpty()
    return loaded && prefs != null && !split_pending
}

class ConversationListViewModel(
    private val graph: SmsGraph,
) : ViewModel() {
    val list_state = LazyListState()

    val top_anchor = list_top_anchor()

    var filter_index by mutableIntStateOf(0)

    var display_index by mutableIntStateOf(0)

    val all: StateFlow<List<Conversation>> = graph.conversations.conversations
        .map { list -> list.mapNotNull(::clean_conversation) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, graph.conversations.conversations.value.mapNotNull(::clean_conversation))

    val main: StateFlow<List<Conversation>> = graph.tabs.main_conversations
        .stateIn(viewModelScope, SharingStarted.Eagerly, graph.tabs.main_conversations.value)

    val unknown: StateFlow<List<Conversation>> = graph.tabs.unknown_conversations
        .stateIn(viewModelScope, SharingStarted.Eagerly, graph.tabs.unknown_conversations.value)

    val unknown_count: StateFlow<Int> = graph.tabs.unknown_count
        .stateIn(viewModelScope, SharingStarted.Eagerly, graph.tabs.unknown_count.value)

    val tabs_ready: StateFlow<Boolean> = graph.tabs.ready
        .stateIn(viewModelScope, SharingStarted.Eagerly, graph.tabs.ready.value)

    val spam_ids: StateFlow<Set<Long>?> = graph.tabs.spam_ids
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val spam_count: StateFlow<Int> = graph.tabs.spam_count
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val settings: StateFlow<AppSettingsState?> = graph.settings_snapshot

    val archived: StateFlow<List<Conversation>?> = graph.conversations.archived
        .map { list -> list.mapNotNull(::clean_conversation) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _has_loaded = MutableStateFlow(
        inbox_is_ready(graph.conversations.loaded.value, all.value, main.value, unknown.value, settings.value),
    )
    val has_loaded: StateFlow<Boolean> = _has_loaded.asStateFlow()

    private val _hidden = MutableStateFlow<Map<Long, hide_scope>>(graph.pending_deletes.thread_ids().associateWith { hide_scope.everywhere })
    val hidden: StateFlow<Map<Long, hide_scope>> = _hidden.asStateFlow()

    init {
        viewModelScope.launch {
            combine(graph.conversations.loaded, all, main, unknown, settings, ::inbox_is_ready)
                .collect { ready -> if (ready) _has_loaded.value = true }
        }
        viewModelScope.launch {
            graph.delete_outcomes.collect { outcome ->
                val restored = outcome.kept_threads + outcome.failed_threads
                if (restored.isNotEmpty()) unhide(restored)
            }
        }
    }

    fun hide(ids: Collection<Long>, where: hide_scope) {
        if (ids.isEmpty()) return
        _hidden.value = _hidden.value + ids.associateWith { where }
    }

    fun unhide(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        _hidden.value = _hidden.value - ids.toSet()
    }

    fun prune_hidden(inbox: Set<Long>, archived: Set<Long>) {
        val current = _hidden.value
        if (current.isEmpty()) return
        val next = current.filter { (id, where) ->
            when (where) {
                hide_scope.inbox -> id in inbox
                hide_scope.archived -> id in archived
                hide_scope.everywhere -> id in inbox || id in archived
            }
        }
        if (next.size != current.size) _hidden.value = next
    }

    fun mark_known(thread_ids: Set<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            thread_ids.forEach { id ->
                graph.repository.thread_recipients(id).forEach { graph.tabs.mark_known(it) }
            }
            graph.conversations.refresh_async()
        }
    }
}
