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

import android.annotation.SuppressLint
import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import org.astermail.messages.sms.mms.MmsProviderReader
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import org.astermail.messages.sms.R
import org.astermail.messages.sms.local.LocalThreadState
import org.astermail.messages.sms.mms.MmsPartContent
import org.astermail.messages.sms.mms.MmsPduConstants
import org.astermail.messages.sms.mms.MmsStore
import org.astermail.messages.sms.mms.MmsText
import org.astermail.messages.sms.model.Contact
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.model.DeliveryState
import org.astermail.messages.sms.model.Message
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.receiver.InboundDedupe
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.comparison_key
import org.astermail.messages.sms.util.is_thread_for_address
import org.astermail.messages.sms.util.normalize_address
import org.astermail.messages.sms.util.readable_address
import org.astermail.messages.sms.util.recipients_without_self
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class SmsRepository(
    private val context: Context,
    private val contacts: ContactResolver,
    val phones: PhoneFormatter = PhoneFormatter(context),
    val local_state: LocalThreadState = LocalThreadState(context),
) : pending_delete_target {
    private val resolver get() = context.contentResolver
    private val satellite_sends by lazy { context.getSharedPreferences("satellite_sends", Context.MODE_PRIVATE) }

    fun record_satellite_send(id: Long) {
        val now = System.currentTimeMillis()
        val editor = satellite_sends.edit()
        satellite_sends.all.forEach { (key, time) ->
            if (time !is Long || now - time > 24 * 60 * 60_000L) editor.remove(key)
        }
        editor.putLong(id.toString(), now).apply()
    }

    fun clear_satellite_send(id: Long) {
        if (satellite_sends.contains(id.toString())) satellite_sends.edit().remove(id.toString()).apply()
    }

    fun satellite_start(id: Long): Long = satellite_sends.getLong(id.toString(), 0L)

    private fun satellite_pending(id: Long, date: Long): Boolean =
        is_pending_satellite_send(date, satellite_start(id), System.currentTimeMillis())

    private val canonical_cache = ConcurrentHashMap<Long, String>()
    private val rcs_members_cache = ConcurrentHashMap<Long, RcsMembersEntry>()
    private val snippet_cache = ConcurrentHashMap<Long, SnippetEntry>()

    @Volatile
    private var self_entry: SelfEntry? = null
    private var active_sub_ids: Set<Int>? = null

    private class SimNumbers(val numbers: Set<String>, val complete: Boolean)

    private class SelfEntry(val numbers: Set<String>, val granted: Boolean, val at: Long)

    @Volatile
    private var limit_supported = true

    @Volatile
    private var last_unread: Map<Long, Int> = emptyMap()

    @Volatile
    var delete_capture: DeleteCapture? = null

    private class RcsMembersEntry(val stamp: Long, val members: List<String>)

    private class SnippetEntry(val stamp: String, val snippet: String, val attachment_type: String?, val box: MessageBox?, val blank_rows: Int = 0) {
        val is_empty: Boolean
            get() = snippet.isEmpty() && attachment_type == null && box == null
        val is_settled: Boolean
            get() = box != MessageBox.failed && box != MessageBox.outbox && box != MessageBox.queued
    }

    private class SnippetRow(val id: Long, val date_ms: Long, val box: Int, val message_type: Int, val subject: String?)

    private class SnippetPart(val id: Long, val content_type: String, val text: String?, val charset: Int)

    private class SmsHead(val body: String, val date_ms: Long, val type: Int)

    fun label(res_id: Int): String = context.getString(res_id)

    private fun has_permission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun can_read(): Boolean = has_permission(Manifest.permission.READ_SMS)

    fun phone_numbers_granted(): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= 33) has_permission(Manifest.permission.READ_PHONE_NUMBERS) else has_permission(Manifest.permission.READ_PHONE_STATE)

    fun self_numbers(): Set<String> {
        val granted = phone_numbers_granted()
        val now = System.currentTimeMillis()
        val cached = self_entry
        if (cached != null && cached.granted == granted && SelfNumbers.is_fresh(now - cached.at)) return cached.numbers
        val sims = subscription_numbers()
        val numbers = SelfNumbers.merge(sims.numbers, inferred_self_numbers(trust_inbox = !sims.complete))
        if (cached != null && cached.numbers != numbers) rcs_members_cache.clear()
        self_entry = SelfEntry(numbers, granted, now)
        return numbers
    }

    private fun cached_self_numbers(): Set<String> = self_numbers()

    fun invalidate_self_numbers() {
        self_entry = null
        rcs_members_cache.clear()
    }

    @SuppressLint("MissingPermission")
    fun on_subscriptions_changed(): Boolean {
        val ids = try {
            context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty().mapTo(HashSet()) { it.subscriptionId }
        } catch (e: RuntimeException) {
            SafeLog.w("subscription lookup denied", e)
            return false
        }
        val previous = active_sub_ids
        active_sub_ids = ids
        if (previous == null || previous == ids) return false
        invalidate_self_numbers()
        return true
    }

    @SuppressLint("MissingPermission", "HardwareIds")
    private fun subscription_numbers(): SimNumbers {
        val out = mutableSetOf<String>()
        if (!has_permission(Manifest.permission.READ_PHONE_STATE)) return SimNumbers(out, false)
        val modern = android.os.Build.VERSION.SDK_INT >= 33
        if (modern && !has_permission(Manifest.permission.READ_PHONE_NUMBERS)) return SimNumbers(out, false)
        val subs = try {
            context.getSystemService(SubscriptionManager::class.java)
        } catch (e: RuntimeException) {
            null
        }
        val infos = try {
            subs?.activeSubscriptionInfoList.orEmpty()
        } catch (e: RuntimeException) {
            SafeLog.w("subscription lookup denied", e)
            emptyList()
        }
        var reporting = 0
        infos.forEach { info ->
            try {
                @Suppress("DEPRECATION")
                val number = if (modern) subs?.getPhoneNumber(info.subscriptionId) else info.number
                if (!number.isNullOrBlank()) {
                    out.add(normalize_address(number))
                    if (SelfNumbers.is_usable(number)) reporting++
                }
            } catch (e: RuntimeException) {
                SafeLog.w("self number lookup denied", e)
            }
        }
        try {
            val tm = context.getSystemService(TelephonyManager::class.java)
            @Suppress("DEPRECATION")
            tm?.line1Number?.takeIf { it.isNotBlank() }?.let { out.add(normalize_address(it)) }
        } catch (e: RuntimeException) {
            SafeLog.w("line number lookup denied", e)
        }
        return SimNumbers(out, SelfNumbers.sims_complete(infos.size, reporting, out.any(SelfNumbers::is_usable)))
    }

    private fun inferred_self_numbers(trust_inbox: Boolean): Set<String> {
        if (!can_read()) return emptySet()
        val ids = ArrayList<Pair<Long, Boolean>>()
        query_limited(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID, Telephony.Mms.MESSAGE_BOX),
            "${Telephony.Mms.MESSAGE_BOX}!=${Telephony.Mms.MESSAGE_BOX_DRAFTS}",
            null,
            "${Telephony.Mms.DATE} DESC, ${Telephony.Mms._ID} DESC",
            self_scan_rows,
        ) { cursor ->
            while (ids.size < self_scan_rows && cursor.moveToNext()) {
                ids.add(cursor.getLong(0) to (cursor.getInt(1) != Telephony.Mms.MESSAGE_BOX_INBOX))
            }
        }
        if (ids.isEmpty()) return emptySet()
        return SelfNumbers.infer(
            ids.map { (id, outgoing) -> RcsAddrMessage(outgoing, mms_addresses(id)) },
            trust_inbox,
            is_contact = { contacts.lookup(it) != null },
        )
    }

    fun preload_canonical_addresses() {
        if (canonical_cache.isNotEmpty()) return
        query(Uri.parse("content://mms-sms/canonical-addresses"), arrayOf("_id", "address"), null, null, null) { cursor ->
            while (cursor.moveToNext()) {
                canonical_cache[cursor.getLong(0)] = cursor.getString(1) ?: ""
            }
        }
    }

    fun canonical_addresses(ids: List<Long>): List<String> {
        val missing = ids.filter { !canonical_cache.containsKey(it) }
        if (missing.isNotEmpty()) {
            val uri = Uri.parse("content://mms-sms/canonical-addresses")
            val selection = "_id IN (${missing.joinToString(",")})"
            query(uri, arrayOf("_id", "address"), selection, null, null) { cursor ->
                while (cursor.moveToNext()) {
                    canonical_cache[cursor.getLong(0)] = cursor.getString(1) ?: ""
                }
            }
        }
        return ids.mapNotNull { canonical_cache[it] }.filter { it.isNotEmpty() }
    }

    fun known_addresses(): List<String> =
        query(Uri.parse("content://mms-sms/canonical-addresses"), arrayOf("address"), null, null, null) { cursor ->
            val out = ArrayList<String>()
            while (cursor.moveToNext()) {
                val address = cursor.getString(0)
                if (!address.isNullOrEmpty()) out += address
            }
            out
        }.orEmpty()

    fun conversations(include_archived: Boolean = false): List<Conversation> {
        if (!can_read()) return emptyList()
        val uri = Uri.parse("content://mms-sms/conversations?simple=true")
        val projection = arrayOf("_id", "date", "message_count", "recipient_ids", "snippet", "read", "archived", "type", "error")
        preload_canonical_addresses()
        contacts.preload()
        val unread = unread_counts() ?: last_unread
        val local_drafts = local_state.draft_threads()
        val provider_drafts = draft_threads()
        val drafts = provider_drafts.keys + local_drafts.keys
        val marked_unread = local_state.marked_unread()
        val restored_dates = local_state.restored_dates()
        var reordered = false
        val out = ArrayList<Conversation>()
        query(uri, projection, if (include_archived) null else "archived=0", null, "date DESC") { cursor ->
            val col_id = cursor.getColumnIndex("_id")
            val col_date = cursor.getColumnIndex("date")
            val col_count = cursor.getColumnIndex("message_count")
            val col_recipients = cursor.getColumnIndex("recipient_ids")
            val col_snippet = cursor.getColumnIndex("snippet")
            val col_archived = cursor.getColumnIndex("archived")
            val col_error = cursor.getColumnIndex("error")
            while (cursor.moveToNext()) {
                val thread_id = cursor.getLong(col_id)
                val recipient_ids = cursor.getString(col_recipients).orEmpty()
                    .split(" ").mapNotNull { it.trim().toLongOrNull() }
                val raw_recipients = canonical_addresses(recipient_ids)
                if (raw_recipients.isEmpty()) continue
                val count = if (col_count >= 0) cursor.getInt(col_count) else -1
                if (count == 0 && !drafts.contains(thread_id)) continue
                val listed_date = cursor.getLong(col_date)
                val restored_date = restored_dates[thread_id]?.takeIf { it.first == listed_date }?.second
                if (restored_date != null) reordered = true
                val date = restored_date ?: listed_date
                val rcs_group = is_rcs_group_thread(raw_recipients)
                val recipients = if (rcs_group) rcs_members(thread_id, raw_recipients, date) else raw_recipients
                val group = rcs_group || recipients.size > 1
                val known = recipients.map { contacts.lookup(it) }
                val draft = drafts.contains(thread_id)
                val failed_count = if (col_error >= 0) cursor.getInt(col_error) else 0
                val provider_snippet = cursor.getString(col_snippet).orEmpty()
                out.add(
                    Conversation(
                        thread_id = thread_id,
                        recipients = recipients,
                        title = conversation_title(recipients, known),
                        snippet = local_drafts[thread_id]
                            ?: provider_drafts[thread_id]?.takeIf { it.isNotBlank() }
                            ?: if (draft) provider_snippet else MmsText.plain_text(provider_snippet).orEmpty(),
                        date = date,
                        unread_count = unread[thread_id] ?: 0,
                        message_count = count.coerceAtLeast(0),
                        is_group = group,
                        archived = col_archived >= 0 && cursor.getInt(col_archived) == 1,
                        has_draft = draft,
                        last_box = if (failed_count != 0) MessageBox.failed else MessageBox.inbox,
                        failed_count = failed_count,
                        is_known_contact = all_members_known(known.map { it != null }),
                        photo_uri = if (!group) known[0]?.photo_uri else null,
                        member_names = if (group) recipients.mapIndexed { i, r -> known[i]?.display_name ?: display_address(r) } else emptyList(),
                        marked_unread = marked_unread.contains(thread_id),
                        identity_key = if (group) phones.group_identity(recipients) else phones.identity(recipients[0]),
                    ),
                )
            }
        }
        if (reordered) out.sortByDescending { it.date }
        return fill_latest_snippets(out).map { it.copy(snippet = cap_snippet(it.snippet)) }.filter { !it.has_draft || it.message_count != 0 || it.snippet.isNotBlank() }
    }

    fun keep_thread_date(thread_id: Long) {
        if (thread_id <= 0L) return
        var listed: Long? = null
        query(Uri.parse("content://mms-sms/conversations?simple=true"), arrayOf("_id", "date"), "_id=?", arrayOf(thread_id.toString()), null) { cursor ->
            if (cursor.moveToFirst()) listed = cursor.getLong(1)
        }
        val listed_date = listed ?: return
        var failed = false
        val actual_date = maxOf(
            latest_sms(thread_id) { failed = true }?.date_ms ?: 0L,
            latest_mms_rows(thread_id) { failed = true }.firstOrNull()?.date_ms ?: 0L,
        )
        if (failed) return
        if (actual_date <= 0L || actual_date == listed_date) {
            local_state.clear_restored_date(thread_id)
        } else {
            local_state.set_restored_date(thread_id, listed_date, actual_date)
        }
    }

    private fun conversation_title(recipients: List<String>, known: List<Contact?>): String {
        if (recipients.size == 1) return known[0]?.display_name ?: display_address(recipients[0])
        return recipients.mapIndexed { i, r -> known[i]?.display_name?.substringBefore(' ') ?: display_address(r) }.joinToString(", ")
    }

    fun display_address(address: String): String = when {
        RcsAddresses.is_rcs_bot(address) -> RcsAddresses.bot_display_name(address) ?: label(R.string.rcs_business_chat)
        RcsAddresses.is_rcs_group(address) -> label(R.string.rcs_group_chat)
        address == unknown_sender_address -> label(R.string.data_unknown_sender)
        else -> readable_address(address)?.let(phones::format) ?: label(R.string.data_unknown_sender)
    }

    fun thread_title(thread_id: Long): String {
        val recipients = thread_members(thread_id)
        if (recipients.isEmpty()) return ""
        return conversation_title(recipients, recipients.map { contacts.lookup(it) })
    }

    fun is_rcs_group_thread(recipients: List<String>): Boolean =
        recipients.size == 1 && RcsAddresses.is_rcs_group(recipients[0])

    fun thread_members(thread_id: Long): List<String> {
        val raw = thread_recipients(thread_id)
        if (!is_rcs_group_thread(raw)) return raw
        rcs_members_cache[thread_id]?.let { return it.members.ifEmpty { raw } }
        return rcs_members(thread_id, raw, no_stamp)
    }

    private fun rcs_members(thread_id: Long, raw: List<String>, stamp: Long): List<String> {
        val cached = rcs_members_cache[thread_id]
        if (cached != null && cached.stamp == stamp) return cached.members.ifEmpty { raw }
        val members = load_rcs_members(thread_id)
        rcs_members_cache[thread_id] = RcsMembersEntry(stamp, members)
        return members.ifEmpty { raw }
    }

    private fun load_rcs_members(thread_id: Long): List<String> {
        val ids = ArrayList<Pair<Long, Boolean>>()
        query_limited(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID, Telephony.Mms.MESSAGE_BOX),
            "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.MESSAGE_BOX}!=${Telephony.Mms.MESSAGE_BOX_DRAFTS}",
            arrayOf(thread_id.toString()),
            "${Telephony.Mms.DATE} DESC, ${Telephony.Mms._ID} DESC",
            rcs_member_scan_rows,
        ) { cursor ->
            while (ids.size < rcs_member_scan_rows && cursor.moveToNext()) {
                ids.add(cursor.getLong(0) to (cursor.getInt(1) != Telephony.Mms.MESSAGE_BOX_INBOX))
            }
        }
        if (ids.isEmpty()) return emptyList()
        val messages = ids.map { (id, outgoing) -> RcsAddrMessage(outgoing, mms_addresses(id)) }
        return RcsAddresses.group_members(messages, cached_self_numbers())
    }

    private fun mms_addresses(message_id: Long): List<RcsAddrRow> {
        val out = ArrayList<RcsAddrRow>()
        query(Uri.parse("content://mms/$message_id/addr"), arrayOf(Telephony.Mms.Addr.ADDRESS, Telephony.Mms.Addr.TYPE), null, null, null) { cursor ->
            while (cursor.moveToNext()) {
                val address = cursor.getString(0).orEmpty()
                if (address.isNotBlank()) out.add(RcsAddrRow(address, cursor.getInt(1)))
            }
        }
        return out
    }

    private fun fill_latest_snippets(list: ArrayList<Conversation>): List<Conversation> {
        val failed_mms = failed_mms_threads()
        val unclear = list.filter { !it.has_draft && (it.snippet.isBlank() || it.last_box == MessageBox.failed || it.thread_id in failed_mms) }
        if (unclear.isEmpty()) return list
        val resolved = HashMap<Long, SnippetEntry>()
        val pending = ArrayList<Conversation>()
        unclear.forEach { conversation ->
            val cached = snippet_cache[conversation.thread_id]
            if (cached != null && cached.stamp == snippet_stamp(conversation)) resolved[conversation.thread_id] = cached else pending.add(conversation)
        }
        if (pending.isNotEmpty()) {
            compute_snippets(pending).forEach { (thread_id, entry) ->
                if (entry.is_settled) snippet_cache[thread_id] = entry else snippet_cache.remove(thread_id)
                resolved[thread_id] = entry
            }
        }
        if (resolved.isEmpty()) return list
        return list.mapNotNull { conversation ->
            val entry = resolved[conversation.thread_id] ?: return@mapNotNull conversation
            if (entry.is_empty && conversation.snippet.isNotBlank()) return@mapNotNull conversation
            if (entry.is_empty && !keeps_blank_conversation(conversation.has_draft, conversation.message_count, entry.blank_rows)) return@mapNotNull null
            conversation.copy(
                snippet = entry.snippet,
                attachment_type = entry.attachment_type,
                last_box = entry.box ?: conversation.last_box,
            )
        }
    }

    private fun failed_mms_threads(): Set<Long> {
        val out = HashSet<Long>()
        query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms.THREAD_ID), "${Telephony.Mms.MESSAGE_BOX}=${MmsStore.box_failed}", null, null) { cursor ->
            while (cursor.moveToNext()) out.add(cursor.getLong(0))
        }
        return out
    }

    private fun snippet_stamp(conversation: Conversation): String = "${conversation.date}:${conversation.message_count}:${conversation.failed_count}"

    private fun compute_snippets(pending: List<Conversation>): Map<Long, SnippetEntry> {
        val batched_sms = batched_latest_sms(pending)
        val batched_mms = batched_latest_mms(pending)
        val first: Map<Long, SnippetEntry> = if (batched_sms == null || batched_mms == null) emptyMap() else resolve_snippets(pending, batched_sms, batched_mms, false)
        val unresolved = pending.filter { !first.containsKey(it.thread_id) }
        if (unresolved.isEmpty()) return first
        val sms_heads = HashMap<Long, SmsHead>()
        val mms_rows = HashMap<Long, List<SnippetRow>>()
        val failed = HashSet<Long>()
        unresolved.forEach { conversation ->
            val thread_id = conversation.thread_id
            latest_sms(thread_id) { failed.add(thread_id) }?.let { sms_heads[thread_id] = it }
            mms_rows[thread_id] = latest_mms_rows(thread_id) { failed.add(thread_id) }
        }
        return first + resolve_snippets(unresolved.filter { it.thread_id !in failed }, sms_heads, mms_rows, true)
    }

    private fun resolve_snippets(
        pending: List<Conversation>,
        sms_heads: Map<Long, SmsHead>,
        mms_rows: Map<Long, List<SnippetRow>>,
        allow_empty: Boolean,
    ): Map<Long, SnippetEntry> {
        val unread_rows = HashSet<Long>()
        val parts = snippet_parts(pending.flatMap { mms_rows[it.thread_id].orEmpty() }.map { it.id }, unread_rows)
        val out = HashMap<Long, SnippetEntry>()
        pending.forEach { conversation ->
            if (mms_rows[conversation.thread_id].orEmpty().any { it.id in unread_rows }) return@forEach
            val stamp = snippet_stamp(conversation)
            val sms = sms_heads[conversation.thread_id]
            var mms_entry: SnippetEntry? = null
            var mms_date = Long.MIN_VALUE
            for (row in mms_rows[conversation.thread_id].orEmpty()) {
                val entry = mms_snippet(stamp, row, parts[row.id].orEmpty()) ?: continue
                mms_entry = entry
                mms_date = row.date_ms
                break
            }
            val entry = when {
                mms_entry != null && (sms == null || mms_date >= sms.date_ms) -> mms_entry
                sms != null -> SnippetEntry(stamp, MmsText.plain_text(sms.body).orEmpty(), null, box_from_sms_type(sms.type))
                allow_empty -> SnippetEntry(stamp, "", null, null, mms_rows[conversation.thread_id].orEmpty().size)
                else -> null
            }
            if (entry != null) out[conversation.thread_id] = entry
        }
        return out
    }

    private fun batched_latest_sms(pending: List<Conversation>): Map<Long, SmsHead>? {
        val out = HashMap<Long, SmsHead>()
        pending.chunked(snippet_batch).forEach { chunk ->
            val windows = chunk.joinToString(" OR ") { "(${Telephony.Sms.THREAD_ID}=${it.thread_id} AND ${Telephony.Sms.DATE}>=${it.date - snippet_window_ms})" }
            query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
                "${Telephony.Sms.TYPE}!=${Telephony.Sms.MESSAGE_TYPE_DRAFT} AND ($windows)",
                null,
                "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
            ) { cursor ->
                while (cursor.moveToNext()) {
                    val thread_id = cursor.getLong(0)
                    if (out.containsKey(thread_id)) continue
                    out[thread_id] = SmsHead(cursor.getString(1).orEmpty(), cursor.getLong(2), cursor.getInt(3))
                }
            } ?: return null
        }
        return out
    }

    private fun batched_latest_mms(pending: List<Conversation>): Map<Long, List<SnippetRow>>? {
        val out = HashMap<Long, MutableList<SnippetRow>>()
        pending.chunked(snippet_batch).forEach { chunk ->
            val windows = chunk.joinToString(" OR ") { "(${Telephony.Mms.THREAD_ID}=${it.thread_id} AND ${Telephony.Mms.DATE}>=${it.date / 1000L - 1L})" }
            query(
                Telephony.Mms.CONTENT_URI,
                arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_TYPE, Telephony.Mms.SUBJECT, Telephony.Mms.THREAD_ID),
                "${Telephony.Mms.MESSAGE_BOX}!=${Telephony.Mms.MESSAGE_BOX_DRAFTS} AND ${Telephony.Mms.MESSAGE_TYPE} IN ($snippet_mms_types) AND ($windows)",
                null,
                "${Telephony.Mms.DATE} DESC, ${Telephony.Mms._ID} DESC",
            ) { cursor ->
                while (cursor.moveToNext()) {
                    val rows = out.getOrPut(cursor.getLong(5)) { ArrayList() }
                    if (rows.size >= snippet_scan_rows) continue
                    rows.add(SnippetRow(cursor.getLong(0), cursor.getLong(1) * 1000L, cursor.getInt(2), cursor.getInt(3), cursor.getString(4)))
                }
            } ?: return null
        }
        return out
    }

    private fun mms_snippet(stamp: String, row: SnippetRow, parts: List<SnippetPart>): SnippetEntry? {
        val summary = MmsText.summarize(
            row.subject,
            parts.map { part ->
                val payload = if (MmsText.needs_payload(part.content_type)) {
                    MmsProviderReader.text_from_part(part.text, part.content_type, part.charset) { part_bytes(part.id) }
                } else {
                    null
                }
                MmsPartContent(part.content_type, payload)
            },
        )
        val box = MmsProviderReader.box_from(row.box)
        if (row.message_type == MmsPduConstants.message_type_notification_ind) {
            return SnippetEntry(stamp, summary.text, if (summary.text.isEmpty()) mms_notification_type else null, box)
        }
        if (!summary.renderable) return if (box == MessageBox.failed) SnippetEntry(stamp, "", null, box) else null
        val text = if (summary.text.isEmpty() && summary.unsupported) label(R.string.mms_unsupported_message) else summary.text
        return SnippetEntry(stamp, text, summary.attachment_type, box)
    }

    private fun latest_sms(thread_id: Long, on_failed: () -> Unit): SmsHead? {
        var found: SmsHead? = null
        query_limited(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE}!=${Telephony.Sms.MESSAGE_TYPE_DRAFT}",
            arrayOf(thread_id.toString()),
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
            1,
        ) { cursor ->
            if (cursor.moveToFirst()) found = SmsHead(cursor.getString(0).orEmpty(), cursor.getLong(1), cursor.getInt(2))
            true
        } ?: on_failed()
        return found
    }

    private fun latest_mms_rows(thread_id: Long, on_failed: () -> Unit): List<SnippetRow> {
        val out = ArrayList<SnippetRow>()
        query_limited(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_TYPE, Telephony.Mms.SUBJECT),
            "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.MESSAGE_BOX}!=${Telephony.Mms.MESSAGE_BOX_DRAFTS} AND ${Telephony.Mms.MESSAGE_TYPE} IN ($snippet_mms_types)",
            arrayOf(thread_id.toString()),
            "${Telephony.Mms.DATE} DESC, ${Telephony.Mms._ID} DESC",
            snippet_scan_rows,
        ) { cursor ->
            while (out.size < snippet_scan_rows && cursor.moveToNext()) {
                out.add(SnippetRow(cursor.getLong(0), cursor.getLong(1) * 1000L, cursor.getInt(2), cursor.getInt(3), cursor.getString(4)))
            }
            true
        } ?: on_failed()
        return out
    }

    private fun snippet_parts(message_ids: List<Long>, failed: MutableSet<Long>): Map<Long, List<SnippetPart>> {
        if (message_ids.isEmpty()) return emptyMap()
        val out = HashMap<Long, MutableList<SnippetPart>>()
        message_ids.chunked(200).forEach { chunk ->
            query(
                Uri.parse("content://mms/part"),
                arrayOf(Telephony.Mms.Part._ID, Telephony.Mms.Part.MSG_ID, Telephony.Mms.Part.CONTENT_TYPE, Telephony.Mms.Part.TEXT, Telephony.Mms.Part.CHARSET),
                "${Telephony.Mms.Part.MSG_ID} IN (${chunk.joinToString(",")})",
                null,
                "${Telephony.Mms.Part.SEQ} ASC, ${Telephony.Mms.Part._ID} ASC",
            ) { cursor ->
                while (cursor.moveToNext()) {
                    val part = SnippetPart(
                        id = cursor.getLong(0),
                        content_type = cursor.getString(2).orEmpty(),
                        text = cursor.getString(3),
                        charset = if (cursor.isNull(4)) 0 else cursor.getInt(4),
                    )
                    out.getOrPut(cursor.getLong(1)) { ArrayList() }.add(part)
                }
                true
            } ?: failed.addAll(chunk)
        }
        return out
    }

    private fun part_bytes(part_id: Long): ByteArray? = try {
        resolver.openInputStream(ContentUris.withAppendedId(Uri.parse("content://mms/part"), part_id))?.use { read_at_most(it, snippet_part_limit) }
    } catch (e: IOException) {
        SafeLog.w("part read failed", e)
        null
    } catch (e: RuntimeException) {
        SafeLog.w("part read failed", e)
        null
    }

    fun unread_counts(): Map<Long, Int>? {
        val incoming = ArrayList<UnreadRow>()
        query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.DATE), "${Telephony.Sms.READ}=0 AND ${Telephony.Sms.TYPE}=${Telephony.Sms.MESSAGE_TYPE_INBOX}", null, null) { cursor ->
            while (cursor.moveToNext()) incoming.add(UnreadRow(cursor.getLong(0), cursor.getLong(1)))
        } ?: return null
        query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms.THREAD_ID, Telephony.Mms.DATE), "${Telephony.Mms.READ}=0 AND ${Telephony.Mms.MESSAGE_BOX}=${Telephony.Mms.MESSAGE_BOX_INBOX} AND ${Telephony.Mms.MESSAGE_TYPE} IN ($unread_mms_types)", null, null) { cursor ->
            while (cursor.moveToNext()) incoming.add(UnreadRow(cursor.getLong(0), cursor.getLong(1) * 1000L))
        } ?: return null
        val counts: Map<Long, Int> = if (incoming.isEmpty()) emptyMap() else unread_after_reply(incoming, last_outgoing_dates(incoming))
        last_unread = counts
        return counts
    }

    private fun last_outgoing_dates(incoming: List<UnreadRow>): Map<Long, Long> {
        val earliest = HashMap<Long, Long>()
        incoming.forEach { row -> if (row.thread_id > 0) earliest[row.thread_id] = minOf(earliest[row.thread_id] ?: Long.MAX_VALUE, row.date_ms) }
        val out = HashMap<Long, Long>()
        fun note(thread_id: Long, date_ms: Long) {
            if (date_ms > (out[thread_id] ?: Long.MIN_VALUE)) out[thread_id] = date_ms
        }
        earliest.keys.chunked(unread_in_batch).forEach { chunk ->
            val since_ms = chunk.minOf { earliest.getValue(it) }
            val ids = chunk.joinToString(",")
            query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.DATE),
                "${Telephony.Sms.THREAD_ID} IN ($ids) AND ${Telephony.Sms.TYPE} IN ($sms_outgoing_types) AND ${Telephony.Sms.DATE}>=?",
                arrayOf(since_ms.toString()),
                null,
            ) { cursor ->
                while (cursor.moveToNext()) note(cursor.getLong(0), cursor.getLong(1))
            }
            query(
                Telephony.Mms.CONTENT_URI,
                arrayOf(Telephony.Mms.THREAD_ID, Telephony.Mms.DATE),
                "${Telephony.Mms.THREAD_ID} IN ($ids) AND ${Telephony.Mms.MESSAGE_BOX} IN ($mms_outgoing_boxes) AND ${Telephony.Mms.DATE}>=?",
                arrayOf(Math.floorDiv(since_ms, 1000L).toString()),
                null,
            ) { cursor ->
                while (cursor.moveToNext()) note(cursor.getLong(0), cursor.getLong(1) * 1000L)
            }
        }
        return out
    }

    fun total_unread(): Int? = if (can_read()) unread_counts()?.values?.sum() else 0

    private fun draft_threads(): Map<Long, String> {
        val rows = ArrayList<provider_draft>()
        query(
            Telephony.Sms.Draft.CONTENT_URI,
            arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.BODY, Telephony.Sms.DATE),
            null,
            null,
            "${Telephony.Sms.DATE} ASC",
        ) { cursor ->
            while (cursor.moveToNext()) rows.add(provider_draft(cursor.getLong(0), cursor.getString(1).orEmpty(), cursor.getLong(2)))
        }
        if (rows.isEmpty()) return emptyMap()
        val latest = rows.asSequence()
            .filter { it.body.isNotBlank() }
            .map { it.thread_id }
            .distinct()
            .associateWith { latest_message_date(it) }
        return live_provider_drafts(rows, latest)
    }

    private fun latest_message_date(thread_id: Long): Long {
        var newest = 0L
        latest_sms(thread_id) { }?.let { newest = it.date_ms }
        query_limited(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms.DATE),
            "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.MESSAGE_BOX}!=${Telephony.Mms.MESSAGE_BOX_DRAFTS}",
            arrayOf(thread_id.toString()),
            "${Telephony.Mms.DATE} DESC",
            1,
        ) { cursor ->
            if (cursor.moveToFirst()) newest = maxOf(newest, cursor.getLong(0) * 1000L)
            true
        }
        return newest
    }

    private val sms_projection = arrayOf(
        Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE,
        Telephony.Sms.DATE_SENT, Telephony.Sms.TYPE, Telephony.Sms.STATUS, Telephony.Sms.READ, Telephony.Sms.SUBSCRIPTION_ID,
        Telephony.Sms.ERROR_CODE, Telephony.Sms.LOCKED,
    )

    private fun sms_from(cursor: Cursor): Message {
        val type = cursor.getInt(6)
        return Message(
            id = cursor.getLong(0),
            thread_id = cursor.getLong(1),
            address = cursor.getString(2).orEmpty(),
            body = cursor.getString(3).orEmpty(),
            date = cursor.getLong(4),
            date_sent = cursor.getLong(5),
            box = box_from_sms_type(type),
            delivery = delivery_from_status(cursor.getInt(7), type),
            read = cursor.getInt(8) == 1,
            sub_id = cursor.getInt(9),
            is_mms = false,
            error_code = cursor.getInt(10),
            locked = cursor.getInt(11) == 1,
            satellite_pending = type == Telephony.Sms.MESSAGE_TYPE_OUTBOX && satellite_pending(cursor.getLong(0), cursor.getLong(4)),
        )
    }

    fun messages(thread_id: Long): List<Message> {
        if (!can_read()) return emptyList()
        val out = ArrayList<Message>()
        query(Telephony.Sms.CONTENT_URI, sms_projection, "${Telephony.Sms.THREAD_ID}=?", arrayOf(thread_id.toString()), "${Telephony.Sms.DATE} ASC, ${Telephony.Sms._ID} ASC") { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getInt(6) == Telephony.Sms.MESSAGE_TYPE_DRAFT) continue
                out.add(sms_from(cursor))
            }
        }
        return out
    }

    fun recent_messages(thread_id: Long, limit: Int): MessagePage {
        if (!can_read()) return MessagePage(emptyList(), true)
        val out = ArrayList<Message>()
        query_limited(
            Telephony.Sms.CONTENT_URI,
            sms_projection,
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE}!=${Telephony.Sms.MESSAGE_TYPE_DRAFT}",
            arrayOf(thread_id.toString()),
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
            limit,
        ) { cursor ->
            while (out.size < limit && cursor.moveToNext()) out.add(sms_from(cursor))
        }
        out.reverse()
        return MessagePage(out, out.size < limit)
    }

    fun messages_before(thread_id: Long, before_date: Long, before_id: Long, limit: Int): MessagePage {
        if (!can_read()) return MessagePage(emptyList(), true)
        val out = ArrayList<Message>()
        val (before, before_args) = sms_before_selection(before_date, before_id)
        query_limited(
            Telephony.Sms.CONTENT_URI,
            sms_projection,
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE}!=${Telephony.Sms.MESSAGE_TYPE_DRAFT} AND $before",
            arrayOf(thread_id.toString()) + before_args,
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
            limit,
        ) { cursor ->
            while (out.size < limit && cursor.moveToNext()) out.add(sms_from(cursor))
        }
        out.reverse()
        return MessagePage(out, out.size < limit)
    }

    fun recent_inbox_bodies(thread_id: Long, limit: Int): List<String> {
        val out = ArrayList<String>()
        query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.BODY),
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE}=${Telephony.Sms.MESSAGE_TYPE_INBOX}",
            arrayOf(thread_id.toString()),
            "${Telephony.Sms.DATE} DESC",
        ) { cursor ->
            while (out.size < limit && cursor.moveToNext()) {
                cursor.getString(0)?.takeIf { it.isNotBlank() }?.let(out::add)
            }
        }
        return out
    }

    fun draft_for(thread_id: Long): String? {
        local_state.draft(thread_id)?.let { return it }
        val rows = ArrayList<provider_draft>()
        query(Telephony.Sms.Draft.CONTENT_URI, arrayOf(Telephony.Sms.BODY, Telephony.Sms.DATE), "${Telephony.Sms.THREAD_ID}=?", arrayOf(thread_id.toString()), "${Telephony.Sms.DATE} ASC") { cursor ->
            while (cursor.moveToNext()) rows.add(provider_draft(thread_id, cursor.getString(0).orEmpty(), cursor.getLong(1)))
        }
        if (rows.none { it.body.isNotBlank() }) return null
        return live_provider_drafts(rows, mapOf(thread_id to latest_message_date(thread_id)))[thread_id]
    }

    fun save_draft(thread_id: Long, address: String, body: String) {
        val readable = can_read()
        if (body.isBlank()) {
            local_state.set_draft(thread_id, null)
            if (readable) delete_sms_ids(draft_ids(thread_id))
            return
        }
        val stale = if (readable) draft_ids(thread_id) else emptyList()
        var written = -1L
        val saved = readable && write("draft write", false) {
            val values = ContentValues().apply {
                put(Telephony.Sms.THREAD_ID, thread_id)
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, System.currentTimeMillis())
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            val uri = resolver.insert(Telephony.Sms.Draft.CONTENT_URI, values)
            if (uri != null) written = ContentUris.parseId(uri)
            uri != null
        }
        if (saved) delete_sms_ids(stale.filter { it != written })
        local_state.set_draft(thread_id, if (saved) null else body)
    }

    fun thread_exists(thread_id: Long): Boolean {
        if (thread_id <= 0L) return false
        return query(Uri.parse("content://mms-sms/conversations?simple=true"), arrayOf("_id"), "_id=?", arrayOf(thread_id.toString()), null) { it.count > 0 } ?: true
    }

    fun live_thread_id(thread_id: Long, recipients: Collection<String>): Long {
        if (thread_exists(thread_id)) return thread_id
        return get_or_create_thread_id(recipients)?.takeIf { it > 0 } ?: thread_id
    }

    private fun draft_ids(thread_id: Long): List<Long> {
        val out = ArrayList<Long>()
        query(Telephony.Sms.Draft.CONTENT_URI, arrayOf(Telephony.Sms._ID), "${Telephony.Sms.THREAD_ID}=?", arrayOf(thread_id.toString()), null) { cursor ->
            while (cursor.moveToNext()) out.add(cursor.getLong(0))
        }
        return out
    }

    fun recompute_thread(thread_id: Long) {
        if (thread_id <= 0L) return
        write("thread refresh", 0) {
            resolver.delete(ContentUris.withAppendedId(Telephony.Sms.Conversations.CONTENT_URI, thread_id), "${Telephony.Sms._ID}=-1", null)
        }
    }

    fun mark_thread_read(thread_id: Long) {
        local_state.set_marked_unread(thread_id, false)
        if (!can_read()) return
        val values = ContentValues().apply {
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
        }
        write("mark read", 0) {
            resolver.update(Telephony.Sms.CONTENT_URI, values, "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.READ}=0", arrayOf(thread_id.toString())) +
                resolver.update(Telephony.Mms.CONTENT_URI, values, "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.READ}=0", arrayOf(thread_id.toString()))
        }
    }

    fun mark_thread_unread(thread_id: Long): Boolean {
        local_state.set_marked_unread(thread_id, true)
        if (!can_read()) return true
        var sms: Pair<Long, Long>? = null
        query_limited(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.DATE),
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE}=${Telephony.Sms.MESSAGE_TYPE_INBOX}",
            arrayOf(thread_id.toString()),
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
            1,
        ) { cursor -> if (cursor.moveToFirst()) sms = cursor.getLong(0) to cursor.getLong(1) }
        var mms: Pair<Long, Long>? = null
        query_limited(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE),
            "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.MESSAGE_BOX}=${Telephony.Mms.MESSAGE_BOX_INBOX}",
            arrayOf(thread_id.toString()),
            "${Telephony.Mms.DATE} DESC, ${Telephony.Mms._ID} DESC",
            1,
        ) { cursor -> if (cursor.moveToFirst()) mms = cursor.getLong(0) to cursor.getLong(1) * 1000L }
        val target = unread_target(sms, mms) ?: return true
        val uri = ContentUris.withAppendedId(if (target.second) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI, target.first)
        val values = ContentValues().apply { put(Telephony.Sms.READ, 0) }
        write("mark unread", 0) { resolver.update(uri, values, null, null) }
        return true
    }

    override fun received_since(thread_id: Long, since: Long): Boolean {
        val sms = query_limited(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID),
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE}=${Telephony.Sms.MESSAGE_TYPE_INBOX} AND ${Telephony.Sms.DATE}>?",
            arrayOf(thread_id.toString(), since.toString()),
            "${Telephony.Sms.DATE} DESC",
            1,
        ) { it.moveToFirst() } ?: true
        if (sms) return true
        return query_limited(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID),
            "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.MESSAGE_BOX}=${Telephony.Mms.MESSAGE_BOX_INBOX} AND ${Telephony.Mms.DATE}>=?",
            arrayOf(thread_id.toString(), Math.floorDiv(since, 1000L).toString()),
            "${Telephony.Mms.DATE} DESC",
            1,
        ) { it.moveToFirst() } ?: true
    }

    override fun delete_thread(thread_id: Long): Boolean {
        val capture = delete_capture
        var thread_gone = false
        when (val result = capture?.capture_thread(thread_id) ?: DeleteCaptureResult.skipped) {
            DeleteCaptureResult.failed -> Unit
            DeleteCaptureResult.skipped -> thread_gone = write("delete thread", false) {
                val uri = ContentUris.withAppendedId(Uri.parse("content://mms-sms/conversations"), thread_id)
                resolver.delete(uri, null, null) > 0
            }
            is DeleteCaptureResult.captured -> {
                val removed = delete_captured(capture, result, thread_id)
                if (removed > 0 && thread_is_empty(thread_id)) {
                    thread_gone = true
                    write("delete thread", 0) {
                        resolver.delete(ContentUris.withAppendedId(Uri.parse("content://mms-sms/conversations"), thread_id), null, null)
                    }
                }
            }
        }
        if (thread_gone) local_state.forget(thread_id)
        return thread_gone
    }

    override fun delete_message(id: Long, is_mms: Boolean): Boolean {
        val capture = delete_capture
        val thread_id = if (is_mms) thread_id_of_message(id, true) ?: 0L else 0L
        return when (val result = capture?.capture_message(id, is_mms) ?: DeleteCaptureResult.skipped) {
            DeleteCaptureResult.failed -> false
            DeleteCaptureResult.skipped -> write("delete message", false) {
                val uri = ContentUris.withAppendedId(if (is_mms) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI, id)
                resolver.delete(uri, null, null) > 0
            }.also { if (it) recompute_thread(thread_id) }
            is DeleteCaptureResult.captured -> delete_captured(capture, result, thread_id) > 0
        }
    }

    private fun delete_captured(capture: DeleteCapture?, result: DeleteCaptureResult.captured, thread_id: Long): Int {
        var removed = 0
        val sms_ids = result.sms_ids.distinct()
        if (thread_id > 0L) {
            val uri = ContentUris.withAppendedId(Telephony.Sms.Conversations.CONTENT_URI, thread_id)
            sms_ids.chunked(delete_batch).forEach { chunk ->
                removed += write("delete messages", 0) {
                    resolver.delete(uri, "${Telephony.Sms._ID} IN (${chunk.joinToString(",")})", null)
                }
            }
        } else {
            removed += delete_sms_ids(sms_ids)
        }
        val mms_ids = result.mms_ids.distinct()
        mms_ids.chunked(delete_batch).forEach { chunk ->
            removed += write("delete messages", 0) {
                resolver.delete(Telephony.Mms.CONTENT_URI, "${Telephony.Mms._ID} IN (${chunk.joinToString(",")})", null)
            }
        }
        if (mms_ids.isNotEmpty()) recompute_thread(thread_id)
        try {
            capture?.settle(result.entry_id, result.total, removed)
        } catch (e: RuntimeException) {
            SafeLog.w("recycle settle failed", e)
        }
        return removed
    }

    override fun thread_has_messages(thread_id: Long): Boolean = !thread_is_empty(thread_id)

    override fun message_exists(id: Long, is_mms: Boolean): Boolean {
        val uri = ContentUris.withAppendedId(if (is_mms) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI, id)
        return query(uri, arrayOf(if (is_mms) Telephony.Mms._ID else Telephony.Sms._ID), null, null, null) { it.count > 0 } ?: true
    }

    private fun thread_is_empty(thread_id: Long): Boolean {
        val args = arrayOf(thread_id.toString())
        val sms_empty = query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID), "${Telephony.Sms.THREAD_ID}=?", args, null) { it.count == 0 } ?: false
        if (!sms_empty) return false
        return query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID), "${Telephony.Mms.THREAD_ID}=?", args, null) { it.count == 0 } ?: false
    }

    fun delete_sms_ids(ids: List<Long>): Int {
        if (ids.isEmpty()) return 0
        var total = 0
        ids.distinct().forEach { id ->
            total += write("delete messages", 0) {
                resolver.delete(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id), null, null)
            }
        }
        return total
    }

    fun mms_part_owner(part_uri: String): Long? {
        val uri = Uri.parse(part_uri) ?: return null
        var found: Long? = null
        query(uri, arrayOf(Telephony.Mms.Part.MSG_ID), null, null, null) { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) found = cursor.getLong(0)
        }
        return found
    }

    fun thread_id_of_message(id: Long, is_mms: Boolean): Long? {
        val uri = ContentUris.withAppendedId(if (is_mms) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI, id)
        var found: Long? = null
        query(uri, arrayOf(if (is_mms) Telephony.Mms.THREAD_ID else Telephony.Sms.THREAD_ID), null, null, null) { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) found = cursor.getLong(0)
        }
        return found
    }

    private inline fun <T> write(label: String, fallback: T, block: () -> T): T = try {
        block()
    } catch (e: SecurityException) {
        SafeLog.w("$label denied", e)
        fallback
    } catch (e: RuntimeException) {
        SafeLog.w("$label failed", e)
        fallback
    }

    fun set_archived(thread_id: Long, archived: Boolean): Boolean = write("archive", false) {
        val uri = Uri.parse("content://mms-sms/conversations")
        val values = ContentValues().apply { put("archived", if (archived) 1 else 0) }
        resolver.update(uri, values, "_id=?", arrayOf(thread_id.toString())) > 0
    }

    fun get_or_create_thread_id(recipients: Collection<String>): Long? {
        val filtered = recipients_without_self(recipients, self_numbers())
        if (filtered.isEmpty()) return null
        return try {
            Telephony.Threads.getOrCreateThreadId(context, filtered.toSet())
        } catch (e: IllegalArgumentException) {
            SafeLog.w("thread id lookup failed", e)
            null
        } catch (e: SecurityException) {
            SafeLog.w("thread id lookup denied", e)
            null
        } catch (e: RuntimeException) {
            SafeLog.w("thread id lookup failed", e)
            null
        }
    }

    fun find_duplicate_inbox(address: String, body: String, date_sent: Long): Boolean {
        if (date_sent <= 0L) return false
        var found = false
        val since = System.currentTimeMillis() - 60_000L
        query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.DATE_SENT), "${Telephony.Sms.BODY}=? AND ${Telephony.Sms.DATE}>?", arrayOf(body, since.toString()), null) { cursor ->
            while (cursor.moveToNext()) {
                val row_address = cursor.getString(1).orEmpty()
                val row_sent = cursor.getLong(2)
                if (InboundDedupe.is_duplicate(row_address, row_sent, address, date_sent)) {
                    found = true
                    break
                }
            }
        }
        return found
    }

    fun insert_inbox(address: String, body: String, date: Long, date_sent: Long, sub_id: Int, read: Boolean = false): Uri? {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, date)
            put(Telephony.Sms.DATE_SENT, date_sent)
            put(Telephony.Sms.READ, if (read) 1 else 0)
            put(Telephony.Sms.SEEN, if (read) 1 else 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            if (sub_id >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, sub_id)
        }
        return try {
            resolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
        } catch (e: SecurityException) {
            SafeLog.e("inbox insert denied", e)
            null
        } catch (e: RuntimeException) {
            SafeLog.e("inbox insert failed", e)
            null
        }
    }

    fun insert_outgoing(address: String, body: String, sub_id: Int, thread_id: Long?, delivery_report: Boolean): Long? {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            put(Telephony.Sms.STATUS, if (delivery_report) Telephony.Sms.STATUS_PENDING else Telephony.Sms.STATUS_NONE)
            if (sub_id >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, sub_id)
            if (thread_id != null && thread_id > 0) put(Telephony.Sms.THREAD_ID, thread_id)
        }
        val inserted = try {
            resolver.insert(Telephony.Sms.CONTENT_URI, values)?.let { ContentUris.parseId(it) }
        } catch (e: SecurityException) {
            SafeLog.e("outbox insert denied", e)
            null
        } catch (e: RuntimeException) {
            SafeLog.e("outbox insert failed", e)
            null
        }
        if (inserted != null && thread_id != null) note_reply(thread_id)
        return inserted
    }

    fun is_marked_unread(thread_id: Long): Boolean = thread_id > 0 && local_state.marked_unread().contains(thread_id)

    fun note_reply(thread_id: Long) {
        if (thread_id > 0 && local_state.marked_unread().contains(thread_id)) local_state.set_marked_unread(thread_id, false)
    }

    fun update_sms_type(id: Long, type: Int, error_code: Int = 0, only_if_type: Int? = null) {
        val values = ContentValues().apply {
            put(Telephony.Sms.TYPE, type)
            put(Telephony.Sms.ERROR_CODE, error_code)
            if (type == Telephony.Sms.MESSAGE_TYPE_SENT) put(Telephony.Sms.DATE_SENT, System.currentTimeMillis())
        }
        val changed = write("sms type update", 0) {
            resolver.update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id), values, only_if_type?.let { "${Telephony.Sms.TYPE}=$it" }, null)
        }
        if (changed > 0 && type != Telephony.Sms.MESSAGE_TYPE_OUTBOX) clear_satellite_send(id)
    }

    fun update_sms_status(id: Long, status: Int) {
        val values = ContentValues().apply { put(Telephony.Sms.STATUS, status) }
        write("sms status update", 0) {
            resolver.update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id), values, null, null)
        }
    }

    fun message_by_id(id: Long): Message? {
        var found: Message? = null
        val projection = arrayOf(
            Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE,
            Telephony.Sms.DATE_SENT, Telephony.Sms.TYPE, Telephony.Sms.STATUS, Telephony.Sms.READ, Telephony.Sms.SUBSCRIPTION_ID,
            Telephony.Sms.ERROR_CODE,
        )
        query(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id), projection, null, null, null) { cursor ->
            if (cursor.moveToFirst()) {
                val type = cursor.getInt(6)
                found = Message(
                    id = cursor.getLong(0),
                    thread_id = cursor.getLong(1),
                    address = cursor.getString(2).orEmpty(),
                    body = cursor.getString(3).orEmpty(),
                    date = cursor.getLong(4),
                    date_sent = cursor.getLong(5),
                    box = box_from_sms_type(type),
                    delivery = delivery_from_status(cursor.getInt(7), type),
                    read = cursor.getInt(8) == 1,
                    sub_id = cursor.getInt(9),
                    is_mms = false,
                    error_code = cursor.getInt(10),
                    satellite_pending = type == Telephony.Sms.MESSAGE_TYPE_OUTBOX && satellite_pending(id, cursor.getLong(4)),
                )
            }
        }
        return found
    }

    fun stuck_outbox_ids(older_than_ms: Long): List<Long> {
        val out = ArrayList<Long>()
        val cutoff = System.currentTimeMillis() - older_than_ms
        query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.DATE), "${Telephony.Sms.TYPE}=${Telephony.Sms.MESSAGE_TYPE_OUTBOX} AND ${Telephony.Sms.DATE}<?", arrayOf(cutoff.toString()), null) { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                if (!satellite_pending(id, cursor.getLong(1))) out.add(id)
            }
        }
        return out
    }

    fun thread_recipients(thread_id: Long): List<String> {
        var ids: List<Long> = emptyList()
        query(Uri.parse("content://mms-sms/conversations?simple=true"), arrayOf("_id", "recipient_ids"), "_id=?", arrayOf(thread_id.toString()), null) { cursor ->
            if (cursor.moveToFirst()) {
                ids = cursor.getString(1).orEmpty().split(" ").mapNotNull { it.trim().toLongOrNull() }
            }
        }
        return canonical_addresses(ids)
    }

    fun thread_id_for_address(address: String): Long? {
        if (comparison_key(address).isEmpty()) return null
        var found: Long? = null
        query(Uri.parse("content://mms-sms/conversations?simple=true"), arrayOf("_id", "recipient_ids"), null, null, "date DESC") { cursor ->
            while (cursor.moveToNext()) {
                val ids = cursor.getString(1).orEmpty().split(" ").mapNotNull { it.trim().toLongOrNull() }
                if (ids.size != 1) continue
                if (is_thread_for_address(address, canonical_addresses(ids))) {
                    found = cursor.getLong(0)
                    break
                }
            }
        }
        return found
    }

    fun <T> query_limited(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        args: Array<String>?,
        sort: String,
        limit: Int,
        block: (Cursor) -> T,
    ): T? {
        if (!can_read()) return null
        if (limit_supported) {
            val cursor = try {
                resolver.query(uri, projection, selection, args, "$sort LIMIT $limit")
            } catch (e: SecurityException) {
                SafeLog.w("query denied", e)
                return null
            } catch (e: IllegalArgumentException) {
                limit_supported = false
                SafeLog.w("limited query unsupported", e)
                null
            } catch (e: android.database.sqlite.SQLiteException) {
                limit_supported = false
                SafeLog.w("limited query unsupported", e)
                null
            } catch (e: RuntimeException) {
                SafeLog.w("query failed", e)
                return null
            }
            if (limit_supported) {
                return try {
                    cursor?.use(block)
                } catch (e: SecurityException) {
                    SafeLog.w("query denied", e)
                    null
                } catch (e: IllegalArgumentException) {
                    SafeLog.w("query failed", e)
                    null
                } catch (e: android.database.sqlite.SQLiteException) {
                    SafeLog.w("query failed", e)
                    null
                } catch (e: RuntimeException) {
                    SafeLog.w("query failed", e)
                    null
                }
            }
        }
        return query(uri, projection, selection, args, sort, block)
    }

    fun <T> query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        args: Array<String>?,
        sort: String?,
        block: (Cursor) -> T,
    ): T? {
        if (!can_read()) return null
        return try {
            resolver.query(uri, projection, selection, args, sort)?.use(block)
        } catch (e: SecurityException) {
            SafeLog.w("query denied", e)
            null
        } catch (e: IllegalArgumentException) {
            SafeLog.w("query failed", e)
            null
        } catch (e: android.database.sqlite.SQLiteException) {
            SafeLog.w("query failed", e)
            null
        } catch (e: RuntimeException) {
            SafeLog.w("query failed", e)
            null
        }
    }

    companion object {
        internal const val satellite_wait_ms = 30 * 60_000L

        internal fun is_pending_satellite_send(date: Long, started: Long, now: Long): Boolean =
            started > 0L && date in 1..started && started - date < satellite_wait_ms && now - started in 0 until satellite_wait_ms

        const val unknown_sender_address = "\u02BCUNKNOWN_SENDER!\u02BC"
        private const val no_stamp = -1L
        private const val rcs_member_scan_rows = 8
        private const val snippet_scan_rows = 16
        private const val snippet_batch = 50
        private const val snippet_window_ms = 1_000L
        private const val delete_batch = 200
        private const val unread_in_batch = 500
        private const val self_scan_rows = 24

        fun unread_target(sms: Pair<Long, Long>?, mms: Pair<Long, Long>?): Pair<Long, Boolean>? = when {
            sms == null && mms == null -> null
            mms == null -> sms!!.first to false
            sms == null || mms.second > sms.second -> mms.first to true
            else -> sms.first to false
        }
        private const val snippet_mms_types = "128,130,132"
        private const val mms_notification_type = "application/vnd.wap.mms-message"

        fun box_from_sms_type(type: Int): MessageBox = when (type) {
            Telephony.Sms.MESSAGE_TYPE_INBOX -> MessageBox.inbox
            Telephony.Sms.MESSAGE_TYPE_SENT -> MessageBox.sent
            Telephony.Sms.MESSAGE_TYPE_OUTBOX -> MessageBox.outbox
            Telephony.Sms.MESSAGE_TYPE_FAILED -> MessageBox.failed
            Telephony.Sms.MESSAGE_TYPE_QUEUED -> MessageBox.queued
            Telephony.Sms.MESSAGE_TYPE_DRAFT -> MessageBox.draft
            else -> MessageBox.inbox
        }

        fun delivery_from_status(status: Int, type: Int): DeliveryState {
            if (type == Telephony.Sms.MESSAGE_TYPE_INBOX) return DeliveryState.none
            return when {
                status == Telephony.Sms.STATUS_NONE -> DeliveryState.none
                status == Telephony.Sms.STATUS_COMPLETE -> DeliveryState.delivered
                status >= Telephony.Sms.STATUS_FAILED -> DeliveryState.failed
                else -> DeliveryState.pending
            }
        }
    }
}

internal const val snippet_max_chars = 1024

internal fun cap_snippet(text: String): String {
    if (text.length <= snippet_max_chars) return text
    val cut = if (Character.isHighSurrogate(text[snippet_max_chars - 1])) snippet_max_chars - 1 else snippet_max_chars
    return text.substring(0, cut)
}

internal fun all_members_known(known: List<Boolean>): Boolean = known.isNotEmpty() && known.all { it }

internal data class provider_draft(val thread_id: Long, val body: String, val date: Long)

internal fun live_provider_drafts(rows: List<provider_draft>, latest_message_dates: Map<Long, Long>): Map<Long, String> {
    val newest = HashMap<Long, provider_draft>()
    for (row in rows) {
        val current = newest[row.thread_id]
        if (current == null || row.date >= current.date) newest[row.thread_id] = row
    }
    return newest.values
        .filter { it.body.isNotBlank() }
        .filter { it.date >= (latest_message_dates[it.thread_id] ?: 0L) }
        .associate { it.thread_id to it.body }
}

internal fun keeps_blank_conversation(has_draft: Boolean, message_count: Int, blank_rows: Int): Boolean =
    has_draft || message_count > blank_rows

internal const val snippet_part_limit = 256 * 1024

internal fun read_at_most(input: java.io.InputStream, limit: Int): ByteArray? {
    val out = java.io.ByteArrayOutputStream(minOf(limit, 8192))
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        total += n
        if (total > limit) return null
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
