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

import android.provider.Telephony
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import org.astermail.messages.sms.R
import org.astermail.messages.sms.data.MessagePage
import org.astermail.messages.sms.data.MmsReader
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.model.Attachment
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.send.MmsDeliveryAggregate

class MmsProviderReader(
    private val store: MmsStore,
    private val repository: SmsRepository,
) : MmsReader {
    private val sender_cache = ConcurrentHashMap<String, String>()

    override fun messages(thread_id: Long): List<Message> {
        if (!repository.can_read()) return emptyList()
        return build(thread_id, store.rows_for_thread(thread_id))
    }

    override fun recent_messages(thread_id: Long, limit: Int): MessagePage {
        if (!repository.can_read()) return MessagePage(emptyList(), true)
        return visible_page(thread_id, limit, store.recent_rows(thread_id, limit))
    }

    override fun messages_before(thread_id: Long, before_date: Long, before_id: Long, limit: Int): MessagePage {
        if (!repository.can_read()) return MessagePage(emptyList(), true)
        return visible_page(thread_id, limit, store.rows_before(thread_id, before_date, before_id, limit))
    }

    private fun visible_page(thread_id: Long, limit: Int, newest: List<MmsRow>): MessagePage {
        var rows = newest
        var messages = build(thread_id, rows)
        var rounds = 1
        while (rows.size >= limit && messages.size < limit && rounds < max_page_rounds) {
            val oldest = rows.first()
            rows = store.rows_before(thread_id, oldest.date_ms, oldest.id, limit)
            messages = build(thread_id, rows) + messages
            rounds++
        }
        val anchor = page_anchor(rows, limit, messages.size, messages.firstOrNull()?.id)
        if (anchor != null) messages = listOfNotNull(anchor_message(thread_id, anchor)) + messages
        return MessagePage(messages, rows.size < limit)
    }

    private fun anchor_message(thread_id: Long, row: MmsRow): Message? {
        val recipients = repository.thread_members(thread_id)
        val message = to_message(row, store.parts_for(row.id), recipients, recipients.singleOrNull(), keep_empty = true) ?: return null
        return if (message.body.isBlank() && message.attachments.isEmpty()) {
            message.copy(body = repository.label(R.string.mms_unsupported_message))
        } else {
            message
        }
    }

    private fun build(thread_id: Long, all_rows: List<MmsRow>): List<Message> {
        val rows = all_rows.filter { visible(it) }
        if (rows.isEmpty()) return emptyList()
        val parts = store.parts(rows.map { it.id })
        val recipients = repository.thread_members(thread_id)
        val single = recipients.singleOrNull()
        val pending = if (single != null) emptyList() else rows.filter { needs_sender_lookup(it, recipients) && sender_cache[sender_key(it)] == null }
        val prefetched = if (pending.isEmpty()) null else Prefetched(pending.mapTo(HashSet()) { it.id }, store.addresses_for(pending.map { it.id }))
        return rows.mapNotNull { row -> to_message(row, parts[row.id].orEmpty(), recipients, single, keep_empty = false, prefetched = prefetched) }
    }

    private class Prefetched(val requested: Set<Long>, val addresses: Map<Long, List<MmsAddress>>)

    private fun needs_sender_lookup(row: MmsRow, recipients: List<String>): Boolean =
        box_from(row.box) == MessageBox.inbox || recipients.isEmpty()

    private fun sender_key(row: MmsRow): String = "${row.id}:${row.date_ms}"

    fun message_by_id(message_id: Long): Message? {
        val row = store.row(message_id) ?: return null
        if (!visible(row)) return null
        val keep_empty = row.box == Telephony.Mms.MESSAGE_BOX_OUTBOX || row.box == MmsStore.box_failed
        return to_message(row, store.parts_for(message_id), emptyList(), null, keep_empty)
    }

    fun attachments_for(message_id: Long): List<Attachment> =
        store.parts_for(message_id).filter { is_media(it) }.map { to_attachment(it) }

    private fun visible(row: MmsRow): Boolean =
        row.box != Telephony.Mms.MESSAGE_BOX_DRAFTS &&
            (row.message_type == MmsPduConstants.message_type_retrieve_conf ||
                row.message_type == MmsPduConstants.message_type_send_req ||
                row.message_type == MmsPduConstants.message_type_notification_ind)

    private fun to_message(
        row: MmsRow,
        parts: List<MmsPartRow>,
        recipients: List<String>,
        single: String?,
        keep_empty: Boolean,
        prefetched: Prefetched? = null,
    ): Message? {
        val needs_download = row.message_type == MmsPduConstants.message_type_notification_ind
        val summary = MmsText.summarize(row.subject, parts.map { part -> MmsPartContent(part.content_type, payload_for(part)) })
        if (hides_mms_row(row.box, needs_download, keep_empty, summary.renderable)) return null
        val box = box_from(row.box)
        val placeholder = shows_unsupported_label(row.box, needs_download, summary.renderable, summary.text.isEmpty(), summary.unsupported)
        val body = if (placeholder) repository.label(R.string.mms_unsupported_message) else summary.text
        val address = single ?: address_for(row, box, recipients, prefetched)
        return Message(
            id = row.id,
            thread_id = row.thread_id,
            address = address,
            body = body,
            date = row.date_ms,
            date_sent = row.date_sent_ms,
            box = box,
            delivery = MmsDeliveryAggregate.delivery_state(box, row.delivery_report, row.status),
            read = row.read,
            sub_id = row.sub_id,
            is_mms = true,
            error_code = if (box == MessageBox.failed) row.response_status else 0,
            attachments = parts.filter { is_media(it) }.map { to_attachment(it) },
            locked = row.locked,
            needs_download = needs_download,
        )
    }

    private fun payload_for(part: MmsPartRow): String? {
        if (!MmsText.needs_payload(part.content_type)) return null
        return text_from_part(part.text, part.content_type, part.charset) { store.part_bytes(part.id, MmsText.max_text_bytes, truncate = true) }
    }

    private fun address_for(row: MmsRow, box: MessageBox, recipients: List<String>, prefetched: Prefetched?): String {
        if (box != MessageBox.inbox && recipients.isNotEmpty()) return recipients.first()
        val key = sender_key(row)
        sender_cache[key]?.let { return it }
        val addresses = if (prefetched != null && row.id in prefetched.requested) {
            prefetched.addresses[row.id].orEmpty()
        } else {
            store.addresses(row.id)
        }
        val found = if (box == MessageBox.inbox) {
            group_sender.pick(addresses, repository.self_numbers())
        } else {
            addresses.firstOrNull { it.type == MmsStore.type_to }?.address ?: addresses.firstOrNull()?.address
        }
        if (found != null) {
            if (sender_cache.size > sender_cache_limit) sender_cache.clear()
            sender_cache[key] = found
            return found
        }
        val members = recipients.ifEmpty { repository.thread_members(row.thread_id) }
        if (box == MessageBox.inbox && members.size > 1) return ""
        return members.firstOrNull() ?: ""
    }

    private fun is_media(part: MmsPartRow): Boolean = MmsText.kind_of(part.content_type) == MmsPartKind.media

    private fun to_attachment(part: MmsPartRow): Attachment = Attachment(
        part_id = part.id,
        content_type = part.content_type,
        uri = part.uri.toString(),
        file_name = part.name,
        text = part.text,
    )

    companion object {
        private const val sender_cache_limit = 20_000
        private const val max_page_rounds = 25

        internal fun page_anchor(last_rows: List<MmsRow>, limit: Int, shown: Int, oldest_shown_id: Long?): MmsRow? {
            if (last_rows.size < limit || shown >= limit) return null
            val oldest = last_rows.first()
            return oldest.takeIf { it.id != oldest_shown_id }
        }

        fun box_from(box: Int): MessageBox = when (box) {
            Telephony.Mms.MESSAGE_BOX_INBOX -> MessageBox.inbox
            Telephony.Mms.MESSAGE_BOX_SENT -> MessageBox.sent
            Telephony.Mms.MESSAGE_BOX_OUTBOX -> MessageBox.outbox
            Telephony.Mms.MESSAGE_BOX_DRAFTS -> MessageBox.draft
            MmsStore.box_failed -> MessageBox.failed
            else -> MessageBox.inbox
        }

        fun text_from_part(column: String?, content_type: String, charset_code: Int = 0, load_bytes: () -> ByteArray?): String? {
            val direct = column?.takeIf { it.isNotBlank() }
            if (direct != null) return MmsText.bounded(direct)
            val bytes = try {
                load_bytes()
            } catch (e: Exception) {
                null
            } ?: return null
            if (bytes.isEmpty()) return null
            val decoded = MmsText.bounded(MmsText.decode(bytes, content_type, charset_code)).trimEnd(' ', '\u0000')
            return decoded.takeIf { it.isNotBlank() }
        }

        fun join_subject_and_text(subject: String?, text: String): String {
            val clean = subject?.trim().orEmpty()
            return when {
                clean.isEmpty() -> text
                text.isEmpty() -> clean
                else -> "$clean\n$text"
            }
        }

        fun charset_from(content_type: String): Charset = MmsText.declared_charset(content_type) ?: Charsets.UTF_8
    }
}

internal fun hides_mms_row(box: Int, needs_download: Boolean, keep_empty: Boolean, renderable: Boolean): Boolean =
    !needs_download && !keep_empty && !renderable && box != Telephony.Mms.MESSAGE_BOX_INBOX

internal fun shows_unsupported_label(box: Int, needs_download: Boolean, renderable: Boolean, text_empty: Boolean, unsupported: Boolean): Boolean =
    (text_empty && unsupported) || (!needs_download && !renderable && box == Telephony.Mms.MESSAGE_BOX_INBOX)
