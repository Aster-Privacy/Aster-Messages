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

package org.astermail.messages.sms.schedule

import androidx.compose.runtime.Immutable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.astermail.messages.sms.local.ScheduledMessageEntity

enum class ScheduledState { pending, sending, sent, failed, canceled }

@Immutable
data class ScheduledMessage(
    val id: Long,
    val thread_id: Long,
    val recipients: List<String>,
    val body: String,
    val attachments: List<String>,
    val sub_id: Int,
    val send_at: Long,
    val state: ScheduledState,
    val created_at: Long,
    val subject: String = "",
    val quote: String = "",
) {
    val has_attachments: Boolean
        get() = attachments.isNotEmpty()

    val has_subject: Boolean
        get() = subject.isNotBlank()

    val send_body: String
        get() = if (quote.isEmpty() || body.isEmpty()) body else quote + body
}

object ScheduleCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val list_serializer = ListSerializer(String.serializer())

    fun encode_list(values: List<String>): String = json.encodeToString(list_serializer, values)

    fun decode_list(raw: String): List<String> = try {
        if (raw.isBlank()) emptyList() else json.decodeFromString(list_serializer, raw)
    } catch (e: IllegalArgumentException) {
        emptyList()
    }

    fun to_model(entity: ScheduledMessageEntity): ScheduledMessage = ScheduledMessage(
        id = entity.id,
        thread_id = entity.thread_id,
        recipients = decode_list(entity.recipients_json),
        body = entity.body,
        attachments = decode_list(entity.attachments_json),
        sub_id = entity.sub_id,
        send_at = entity.send_at,
        state = ScheduledState.entries.firstOrNull { it.name == entity.state } ?: ScheduledState.pending,
        created_at = entity.created_at,
        subject = entity.subject,
        quote = entity.quote,
    )

    fun delay_ms(send_at: Long, now: Long): Long = (send_at - now).coerceAtLeast(0L)

    fun is_due(send_at: Long, now: Long, slack_ms: Long = 60_000L): Boolean = send_at - now <= slack_ms

    fun remaining_recipients(recipients: List<String>, sent: List<String>): List<String> {
        if (sent.isEmpty()) return recipients
        val done = sent.toSet()
        return recipients.filterNot { it in done }
    }

    fun is_stuck_sending(state: String, changed_at: Long, now: Long, threshold_ms: Long): Boolean =
        state == ScheduledState.sending.name && now - changed_at > threshold_ms

    fun require_thread(thread_id: Long?): Long {
        check(thread_id != null && thread_id > 0L) { "thread" }
        return thread_id
    }

    fun ids_for_thread(rows: List<ScheduledMessageEntity>, thread_id: Long): List<Long> =
        if (thread_id <= 0L) emptyList() else rows.filter { it.thread_id == thread_id && it.state != ScheduledState.sent.name }.map { it.id }

    fun ids_for_threads(rows: List<ScheduledMessageEntity>, thread_ids: Collection<Long>): List<Long> =
        thread_ids.distinct().flatMap { ids_for_thread(rows, it) }
}
