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

package org.astermail.messages.sms.mms

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.Telephony
import kotlinx.coroutines.CancellationException
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.spam.BlockRepository
import org.astermail.messages.sms.spam.SpamScorer
import org.astermail.messages.sms.spam.SpamStore
import org.astermail.messages.sms.spam.group_is_spam
import org.astermail.messages.sms.spam.spam_settings
import org.astermail.messages.sms.spam.spam_input
import org.astermail.messages.sms.util.SafeLog

object MmsInboundFilter {
    suspend fun is_blocked(blocks: BlockRepository, from: String?, body: String?): Boolean {
        if (from.isNullOrBlank()) return checked_block({ null }) { blocks.blocks_body(body) }
        return checked_block({ blocks.is_blocked_incoming(from, body) }) { blocks.blocks_body(body) }
    }

    suspend fun checked_block(check: suspend () -> Boolean?, keywords: () -> Boolean): Boolean {
        val result = try {
            check()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w("block check failed", e)
            null
        }
        if (result != null) return result
        return try {
            keywords()
        } catch (e: Exception) {
            SafeLog.w("keyword check failed", e)
            false
        }
    }

    suspend fun is_marked_spam(context: Context, from: String?): Boolean {
        if (from.isNullOrBlank()) return false
        return try {
            val spam = SpamStore.snapshot(context)
            !spam.is_not_spam(from) && spam.is_marked_spam(from)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w("mms spam check failed", e)
            false
        }
    }

    const val max_scored_chars = 4_000

    suspend fun looks_like_spam(graph: SmsGraph, from: String?, body: String, thread_id: Long): Boolean {
        if (from.isNullOrBlank()) return false
        return try {
            val spam = SpamStore.snapshot(graph.app_context)
            when {
                spam.is_not_spam(from) -> false
                spam.is_marked_spam(from) -> true
                !spam.detect_spam -> false
                else -> scores_as_spam(graph, spam, from, body.take(max_scored_chars), thread_id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w("mms spam check failed", e)
            false
        }
    }

    private suspend fun scores_as_spam(graph: SmsGraph, spam: spam_settings, from: String, body: String, thread_id: Long): Boolean {
        val conversation = if (thread_id > 0) graph.conversations.conversation(thread_id) else null
        if (conversation?.is_known_contact == true) return false
        if (graph.contacts.lookup(from) != null) return false
        if (conversation != null && (conversation.is_group || conversation.recipients.size != 1)) {
            return group_receive_spam(graph, spam, conversation.recipients, body, thread_id)
        }
        if (graph.tabs.is_marked_known(from)) return false
        if (has_outgoing(graph, thread_id)) return false
        return SpamScorer.score(spam_input(address = from, body = body)).is_spam
    }

    suspend fun group_receive_spam(graph: SmsGraph, spam: spam_settings, members: List<String>, body: String, thread_id: Long): Boolean {
        val trusted = members.filterTo(HashSet()) { graph.contacts.lookup(it) != null || graph.tabs.is_marked_known(it) }
        return group_is_spam(
            members = members,
            has_outgoing = has_outgoing(graph, thread_id),
            blocked = false,
            body = body,
            spam = spam,
            trusted_member = { it in trusted },
        )
    }

    private fun has_outgoing(graph: SmsGraph, thread_id: Long): Boolean {
        if (thread_id <= 0) return false
        val types = listOf(
            Telephony.Sms.MESSAGE_TYPE_SENT, Telephony.Sms.MESSAGE_TYPE_OUTBOX,
            Telephony.Sms.MESSAGE_TYPE_FAILED, Telephony.Sms.MESSAGE_TYPE_QUEUED,
        ).joinToString(",")
        val sent_sms = graph.repository.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID),
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE} IN ($types)",
            arrayOf(thread_id.toString()),
            null,
        ) { cursor -> cursor.moveToFirst() } ?: true
        if (sent_sms) return true
        val boxes = listOf(Telephony.Mms.MESSAGE_BOX_SENT, Telephony.Mms.MESSAGE_BOX_OUTBOX).joinToString(",")
        return graph.repository.query(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID),
            "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.MESSAGE_BOX} IN ($boxes)",
            arrayOf(thread_id.toString()),
            null,
        ) { cursor -> cursor.moveToFirst() } ?: true
    }

    fun mark_read(context: Context, message_id: Long) {
        if (message_id <= 0) return
        val values = ContentValues().apply {
            put(Telephony.Mms.READ, 1)
            put(Telephony.Mms.SEEN, 1)
        }
        try {
            context.contentResolver.update(ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, message_id), values, null, null)
        } catch (e: SecurityException) {
            SafeLog.w("mms mark read denied", e)
        } catch (e: RuntimeException) {
            SafeLog.w("mms mark read failed", e)
        }
    }
}
