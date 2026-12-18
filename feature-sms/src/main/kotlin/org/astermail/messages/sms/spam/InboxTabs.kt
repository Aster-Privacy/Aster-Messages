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

package org.astermail.messages.sms.spam

import android.content.Context
import android.provider.Telephony
import org.astermail.messages.sms.mms.MmsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import org.astermail.messages.sms.data.ConversationStore
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.local.UnknownDecisionDao
import org.astermail.messages.sms.local.UnknownDecisionEntity
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.settings.AppSettings
import org.astermail.messages.sms.util.comparison_key
import org.astermail.messages.sms.util.is_short_code
import org.astermail.messages.sms.util.normalize_address

class InboxTabs(
    private val conversations: ConversationStore,
    private val repository: SmsRepository,
    private val settings: AppSettings,
    private val decisions: UnknownDecisionDao,
    scope: CoroutineScope,
    private val is_contact: (String) -> Boolean = { false },
) {
    private data class Split(val main: List<Conversation>, val unknown: List<Conversation>, val ready: Boolean)

    private val outgoing_positive = ConcurrentHashMap.newKeySet<Long>()
    private val outgoing_negative = ConcurrentHashMap<Long, Long>()

    private val outgoing_threads: StateFlow<Set<Long>> = conversations.conversations
        .map { list -> withContext(Dispatchers.IO) { outgoing_for(list) } }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(keep_alive_ms), emptySet())

    private val known_keys: Flow<Set<String>> = decisions.flow()
        .map { rows -> rows.filter { it.marked_known }.map { it.address }.toSet() }
        .distinctUntilChanged()

    private val split: StateFlow<Split> = combine(
        conversations.conversations,
        settings.state.map { it.filter_unknown }.distinctUntilChanged(),
        outgoing_threads,
        known_keys,
    ) { list, filter_unknown, outgoing, known ->
        val ready = conversations.loaded.value
        if (!filter_unknown) return@combine Split(list, emptyList(), ready)
        val main = ArrayList<Conversation>(list.size)
        val unknown = ArrayList<Conversation>()
        list.forEach { conversation ->
            val marked = conversation.recipients.any { known.contains(comparison_key(it)) }
            val tab = UnknownFilter.classify(
                conversation = conversation,
                is_known_contact = conversation.is_known_contact,
                has_outgoing = outgoing.contains(conversation.thread_id),
                latest_body = conversation.snippet,
                marked_known = marked,
                filter_unknown = true,
            )
            if (tab == Tab.main) main.add(conversation) else unknown.add(conversation)
        }
        Split(main, unknown, ready)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(keep_alive_ms), Split(emptyList(), emptyList(), false))

    val main_conversations: StateFlow<List<Conversation>> = split.map { it.main }.distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(keep_alive_ms), emptyList())
    val unknown_conversations: StateFlow<List<Conversation>> = split.map { it.unknown }.distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(keep_alive_ms), emptyList())
    val unknown_count: StateFlow<Int> = split.map { it.unknown.size }.distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(keep_alive_ms), 0)
    val ready: StateFlow<Boolean> = split.map { it.ready }.distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(keep_alive_ms), false)

    val spam_state: StateFlow<List<Conversation>?> = combine(
        conversations.conversations,
        conversations.loaded,
        outgoing_threads,
        known_keys,
        SpamStore.state.filterNotNull(),
    ) { list, loaded, outgoing, known, spam ->
        if (!loaded) return@combine null
        withContext(Dispatchers.Default) {
            list.filter { conversation ->
                is_spam_conversation(conversation, outgoing.contains(conversation.thread_id), known, spam)
            }
        }
    }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(keep_alive_ms), null)

    private val spam_list: Flow<List<Conversation>> = spam_state.filterNotNull()

    val spam_conversations: Flow<List<Conversation>> = spam_list
    val spam_ids: Flow<Set<Long>> = spam_list.map { list -> list.mapTo(HashSet<Long>()) { it.thread_id } }.distinctUntilChanged()
    suspend fun flagged_thread_ids(): Set<Long> = withTimeoutOrNull(flagged_wait_ms) { spam_ids.first() }.orEmpty()

    val spam_count: Flow<Int> = spam_list.map { it.size }.distinctUntilChanged()

    suspend fun mark_not_spam(context: Context, address: String) {
        SpamStore.mark_not_spam(context, address)
        mark_known(address, true)
    }

    suspend fun mark_spam(context: Context, address: String) {
        SpamStore.mark_spam(context, address)
        mark_known(address, false)
    }

    suspend fun mark_known(address: String, known: Boolean = true) = withContext(Dispatchers.IO) {
        val key = comparison_key(address)
        if (key.isEmpty()) return@withContext
        decisions.upsert(UnknownDecisionEntity(key, known, System.currentTimeMillis()))
    }

    suspend fun is_marked_known(address: String): Boolean = withContext(Dispatchers.IO) {
        decisions.get(comparison_key(address))?.marked_known == true
    }

    private fun is_spam_conversation(
        conversation: Conversation,
        has_outgoing: Boolean,
        known: Set<String>,
        spam: spam_settings,
    ): Boolean {
        if (conversation.is_group || conversation.recipients.size != 1) {
            return group_is_spam(
                members = conversation.recipients,
                has_outgoing = has_outgoing,
                blocked = conversation.blocked,
                body = conversation.snippet,
                spam = spam,
                trusted_member = { member ->
                    conversation.is_known_contact || is_contact(member) || known.contains(comparison_key(member))
                },
            )
        }
        if (conversation.blocked) return true
        val address = conversation.recipients[0]
        if (spam.is_not_spam(address)) return false
        if (spam.is_marked_spam(address)) return true
        if (spam.pattern_blocks(address)) return true
        val trusted = conversation.is_known_contact || has_outgoing || known.contains(comparison_key(address))
        if (trusted) return false
        if (spam.block_unknown && is_plain_unknown_number(address) && !SpamScorer.is_plain_code(conversation.snippet)) return true
        if (!spam.detect_spam) return false
        return SpamScorer.score(
            spam_input(
                address = address,
                body = conversation.snippet,
                is_known_contact = false,
                has_outgoing = false,
            ),
        ).is_spam
    }

    private fun outgoing_for(list: List<Conversation>): Set<Long> {
        val live = list.mapTo(HashSet()) { it.thread_id }
        outgoing_positive.retainAll(live)
        outgoing_negative.keys.retainAll(live)
        val pending = outgoing_candidates(list, outgoing_positive, outgoing_negative)
        if (pending.isNotEmpty()) {
            val found = load_outgoing_threads(pending.map { it.thread_id })
            pending.forEach { conversation ->
                if (found.contains(conversation.thread_id)) {
                    outgoing_positive.add(conversation.thread_id)
                    outgoing_negative.remove(conversation.thread_id)
                } else {
                    outgoing_negative[conversation.thread_id] = conversation.date
                }
            }
        }
        return HashSet(outgoing_positive)
    }

    private fun load_outgoing_threads(thread_ids: List<Long>): Set<Long> {
        val out = HashSet<Long>()
        val sms_types = listOf(
            Telephony.Sms.MESSAGE_TYPE_SENT, Telephony.Sms.MESSAGE_TYPE_OUTBOX,
            Telephony.Sms.MESSAGE_TYPE_FAILED, Telephony.Sms.MESSAGE_TYPE_QUEUED,
        ).joinToString(",")
        val mms_boxes = "${Telephony.Mms.MESSAGE_BOX_SENT},${Telephony.Mms.MESSAGE_BOX_OUTBOX},${MmsStore.box_failed}"
        thread_ids.chunked(outgoing_batch).forEach { chunk ->
            val ids = chunk.joinToString(",")
            repository.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID),
                "${Telephony.Sms.TYPE} IN ($sms_types) AND ${Telephony.Sms.THREAD_ID} IN ($ids)",
                null,
                null,
            ) { cursor ->
                while (cursor.moveToNext()) out.add(cursor.getLong(0))
            }
            val remaining = chunk.filter { !out.contains(it) }
            if (remaining.isEmpty()) return@forEach
            repository.query(
                Telephony.Mms.CONTENT_URI,
                arrayOf(Telephony.Mms.THREAD_ID),
                "${Telephony.Mms.MESSAGE_BOX} IN ($mms_boxes) AND ${Telephony.Mms.THREAD_ID} IN (${remaining.joinToString(",")})",
                null,
                null,
            ) { cursor ->
                while (cursor.moveToNext()) out.add(cursor.getLong(0))
            }
        }
        return out
    }

    companion object {
        private const val keep_alive_ms = 30_000L
        private const val flagged_wait_ms = 1_000L
        private const val outgoing_batch = 200

        fun outgoing_candidates(list: List<Conversation>, positive: Set<Long>, negative: Map<Long, Long>): List<Conversation> =
            list.filter { conversation ->
                !positive.contains(conversation.thread_id) && negative[conversation.thread_id] != conversation.date
            }
    }
}

internal fun is_plain_unknown_number(address: String): Boolean {
    val normalized = normalize_address(address)
    return normalized.isNotEmpty() && normalized.none { it.isLetter() } && !is_short_code(normalized)
}

internal fun group_is_spam(
    members: List<String>,
    has_outgoing: Boolean,
    blocked: Boolean,
    body: String,
    spam: spam_settings,
    trusted_member: (String) -> Boolean,
): Boolean {
    if (has_outgoing) return false
    if (blocked) return true
    val flagged = group_has_flagged_member(members, false) { member ->
        !spam.is_not_spam(member) && (spam.is_marked_spam(member) || spam.pattern_blocks(member))
    }
    if (flagged) return true
    if (members.isEmpty() || members.any { spam.is_not_spam(it) || trusted_member(it) }) return false
    if (spam.block_unknown && members.all { is_plain_unknown_number(it) } && !SpamScorer.is_plain_code(body)) return true
    if (!spam.detect_spam) return false
    return group_scores_as_spam(members, body)
}

internal fun group_scores_as_spam(members: List<String>, body: String): Boolean =
    members.isNotEmpty() && members.all { SpamScorer.score(spam_input(address = it, body = body)).is_spam }

internal fun group_has_flagged_member(members: List<String>, has_outgoing: Boolean, flagged: (String) -> Boolean): Boolean =
    !has_outgoing && members.any(flagged)
