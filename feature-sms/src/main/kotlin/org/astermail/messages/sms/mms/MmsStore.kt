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
import android.net.Uri
import android.provider.Telephony
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.data.mms_before_selection
import org.astermail.messages.sms.util.SafeLog
import java.io.IOException
import java.nio.charset.Charset

class MmsRow(
    val id: Long,
    val thread_id: Long,
    val date_ms: Long,
    val date_sent_ms: Long,
    val box: Int,
    val message_type: Int,
    val read: Boolean,
    val sub_id: Int,
    val subject: String?,
    val transaction_id: String?,
    val content_location: String?,
    val response_status: Int,
    val locked: Boolean,
    val expiry_seconds: Long,
    val delivery_report: Int = 0,
    val status: Int = 0,
)

class MmsPartRow(
    val id: Long,
    val message_id: Long,
    val sequence: Int,
    val content_type: String,
    val content_id: String?,
    val name: String?,
    val text: String?,
    val charset: Int = 0,
) {
    val uri: Uri
        get() = ContentUris.withAppendedId(Uri.parse("content://mms/part"), id)
}

class MmsAddress(val address: String, val type: Int)

class OutgoingPart(
    val content_type: String,
    val content_id: String,
    val name: String,
    val text: String?,
    val data: ByteArray?,
)

class MmsStore(
    private val context: Context,
    private val repository: SmsRepository,
) {
    private val resolver get() = context.contentResolver

    private val row_projection = arrayOf(
        Telephony.Mms._ID, Telephony.Mms.THREAD_ID, Telephony.Mms.DATE, Telephony.Mms.DATE_SENT, Telephony.Mms.MESSAGE_BOX,
        Telephony.Mms.MESSAGE_TYPE, Telephony.Mms.READ, Telephony.Mms.SUBSCRIPTION_ID, Telephony.Mms.SUBJECT,
        Telephony.Mms.TRANSACTION_ID, Telephony.Mms.CONTENT_LOCATION, Telephony.Mms.RESPONSE_STATUS, Telephony.Mms.LOCKED,
        Telephony.Mms.EXPIRY, Telephony.Mms.DELIVERY_REPORT, Telephony.Mms.STATUS,
    )

    private fun row_from(cursor: android.database.Cursor): MmsRow = try {
        full_row(cursor)
    } catch (e: RuntimeException) {
        SafeLog.w("mms row read without text columns", e)
        mms_row_without_text(cursor)
    }

    private fun full_row(cursor: android.database.Cursor): MmsRow = MmsRow(
        id = cursor.getLong(0),
        thread_id = cursor.getLong(1),
        date_ms = cursor.getLong(2) * 1000L,
        date_sent_ms = cursor.getLong(3) * 1000L,
        box = cursor.getInt(4),
        message_type = cursor.getInt(5),
        read = cursor.getInt(6) == 1,
        sub_id = if (cursor.isNull(7)) -1 else cursor.getInt(7),
        subject = cursor.getString(8),
        transaction_id = cursor.getString(9),
        content_location = cursor.getString(10),
        response_status = if (cursor.isNull(11)) 0 else cursor.getInt(11),
        locked = cursor.getInt(12) == 1,
        expiry_seconds = if (cursor.isNull(13)) 0L else cursor.getLong(13),
        delivery_report = if (cursor.isNull(14)) 0 else cursor.getInt(14),
        status = if (cursor.isNull(15)) 0 else cursor.getInt(15),
    )

    fun rows_for_thread(thread_id: Long): List<MmsRow> {
        val out = ArrayList<MmsRow>()
        repository.query(Telephony.Mms.CONTENT_URI, row_projection, "${Telephony.Mms.THREAD_ID}=?", arrayOf(thread_id.toString()), "${Telephony.Mms.DATE} ASC, ${Telephony.Mms._ID} ASC") { cursor ->
            out.addAll(read_each(cursor, Int.MAX_VALUE) { row_from(it) })
        }
        return out
    }

    fun recent_rows(thread_id: Long, limit: Int): List<MmsRow> {
        val out = ArrayList<MmsRow>()
        repository.query_limited(
            Telephony.Mms.CONTENT_URI,
            row_projection,
            "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.MESSAGE_BOX}!=${Telephony.Mms.MESSAGE_BOX_DRAFTS}",
            arrayOf(thread_id.toString()),
            "${Telephony.Mms.DATE} DESC, ${Telephony.Mms._ID} DESC",
            limit,
        ) { cursor ->
            out.addAll(read_each(cursor, limit) { row_from(it) })
        }
        out.reverse()
        return out
    }

    fun rows_before(thread_id: Long, before_date_ms: Long, before_id: Long, limit: Int): List<MmsRow> {
        val out = ArrayList<MmsRow>()
        val (before, before_args) = mms_before_selection(before_date_ms, before_id)
        repository.query_limited(
            Telephony.Mms.CONTENT_URI,
            row_projection,
            "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.MESSAGE_BOX}!=${Telephony.Mms.MESSAGE_BOX_DRAFTS} AND $before",
            arrayOf(thread_id.toString()) + before_args,
            "${Telephony.Mms.DATE} DESC, ${Telephony.Mms._ID} DESC",
            limit,
        ) { cursor ->
            out.addAll(read_each(cursor, limit) { row_from(it) })
        }
        out.reverse()
        return out
    }

    fun row(message_id: Long): MmsRow? {
        var found: MmsRow? = null
        repository.query(ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, message_id), row_projection, null, null, null) { cursor ->
            if (cursor.moveToFirst()) found = row_from(cursor)
        }
        return found
    }

    fun find_by_transaction(transaction_id: String, content_location: String? = null): Long? {
        var found: Long? = null
        val (selection, args) = duplicate_selection(transaction_id, content_location)
        repository.query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID), selection, args, null) { cursor ->
            if (cursor.moveToFirst()) found = cursor.getLong(0)
        }
        return found
    }

    fun update_content_location(message_id: Long, content_location: String) {
        val values = ContentValues().apply { put(Telephony.Mms.CONTENT_LOCATION, content_location) }
        try {
            resolver.update(ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, message_id), values, null, null)
        } catch (e: SecurityException) {
            SafeLog.e("mms location update denied", e)
        } catch (e: IllegalArgumentException) {
            SafeLog.e("mms location update failed", e)
        }
    }

    fun parts(message_ids: Collection<Long>): Map<Long, List<MmsPartRow>> {
        if (message_ids.isEmpty()) return emptyMap()
        val out = HashMap<Long, MutableList<MmsPartRow>>()
        val projection = arrayOf(
            Telephony.Mms.Part._ID, Telephony.Mms.Part.MSG_ID, Telephony.Mms.Part.SEQ, Telephony.Mms.Part.CONTENT_TYPE,
            Telephony.Mms.Part.CONTENT_ID, Telephony.Mms.Part.NAME, Telephony.Mms.Part.CONTENT_LOCATION, Telephony.Mms.Part.FILENAME,
            Telephony.Mms.Part.TEXT, Telephony.Mms.Part.CHARSET,
        )
        message_ids.chunked(in_batch).forEach { chunk ->
            val selection = "${Telephony.Mms.Part.MSG_ID} IN (${chunk.joinToString(",")})"
            repository.query(Uri.parse("content://mms/part"), projection, selection, null, "${Telephony.Mms.Part.SEQ} ASC, ${Telephony.Mms.Part._ID} ASC") { cursor ->
                read_each(cursor, Int.MAX_VALUE) { part_from(it) }.forEach { part ->
                    out.getOrPut(part.message_id) { ArrayList() }.add(part)
                }
            }
        }
        return out
    }

    fun parts_for(message_id: Long): List<MmsPartRow> = parts(listOf(message_id))[message_id].orEmpty()

    fun part_bytes(part_id: Long, limit: Int = MmsFiles.max_pdu_bytes, truncate: Boolean = false): ByteArray? = try {
        resolver.openInputStream(ContentUris.withAppendedId(Uri.parse("content://mms/part"), part_id))?.use { MmsFiles.read_capped(it, limit, truncate) }
    } catch (e: IOException) {
        SafeLog.w("part read failed", e)
        null
    } catch (e: SecurityException) {
        SafeLog.w("part read denied", e)
        null
    }

    fun addresses(message_id: Long): List<MmsAddress> {
        val out = ArrayList<MmsAddress>()
        val uri = Uri.parse("content://mms/$message_id/addr")
        repository.query(uri, arrayOf(Telephony.Mms.Addr.ADDRESS, Telephony.Mms.Addr.TYPE), null, null, null) { cursor ->
            while (cursor.moveToNext()) {
                val address = cursor.getString(0).orEmpty()
                if (address.isNotBlank() && address != insert_address_token) out.add(MmsAddress(address, cursor.getInt(1)))
            }
        }
        return out
    }

    fun sender_of(message_id: Long): String? = addresses(message_id).firstOrNull { it.type == type_from }?.address

    fun addresses_for(message_ids: Collection<Long>): Map<Long, List<MmsAddress>> {
        if (message_ids.isEmpty()) return emptyMap()
        val out = HashMap<Long, MutableList<MmsAddress>>()
        val ids = message_ids.distinct()
        if (bulk_addr_supported) {
            val projection = arrayOf(Telephony.Mms.Addr.MSG_ID, Telephony.Mms.Addr.ADDRESS, Telephony.Mms.Addr.TYPE)
            for (chunk in ids.chunked(in_batch)) {
                val done = repository.query(bulk_addr_uri, projection, "${Telephony.Mms.Addr.MSG_ID} IN (${chunk.joinToString(",")})", null, null) { cursor ->
                    while (cursor.moveToNext()) {
                        val address = cursor.getString(1).orEmpty()
                        if (address.isNotBlank() && address != insert_address_token) {
                            out.getOrPut(cursor.getLong(0)) { ArrayList() }.add(MmsAddress(address, cursor.getInt(2)))
                        }
                    }
                    true
                }
                if (done != true) {
                    bulk_addr_supported = false
                    out.clear()
                    break
                }
            }
            if (bulk_addr_supported) return out
        }
        ids.forEach { id ->
            val found = addresses(id)
            if (found.isNotEmpty()) out[id] = found.toMutableList()
        }
        return out
    }

    fun insert_notification(ind: NotificationInd, from: String?, thread_id: Long?, sub_id: Int): Long? {
        val now_seconds = System.currentTimeMillis() / 1000L
        val values = ContentValues().apply {
            put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_INBOX)
            put(Telephony.Mms.MESSAGE_TYPE, MmsPduConstants.message_type_notification_ind)
            put(Telephony.Mms.MMS_VERSION, MmsPduConstants.mms_version_1_2)
            put(Telephony.Mms.TRANSACTION_ID, ind.transaction_id)
            put(Telephony.Mms.CONTENT_LOCATION, ind.content_location)
            put(Telephony.Mms.MESSAGE_SIZE, ind.message_size)
            put(Telephony.Mms.EXPIRY, ind.expiry)
            put(Telephony.Mms.DATE, now_seconds)
            put(Telephony.Mms.DATE_SENT, 0L)
            put(Telephony.Mms.READ, 0)
            put(Telephony.Mms.SEEN, 0)
            put(Telephony.Mms.CONTENT_TYPE, "application/vnd.wap.mms-message")
            MmsText.bounded_subject(ind.subject)?.let { put(Telephony.Mms.SUBJECT, it) }
            if (sub_id >= 0) put(Telephony.Mms.SUBSCRIPTION_ID, sub_id)
            if (thread_id != null && thread_id > 0) put(Telephony.Mms.THREAD_ID, thread_id)
        }
        val id = insert_pdu(values) ?: return null
        if (!from.isNullOrBlank()) write_address(id, from, type_from)
        return id
    }

    fun insert_retrieved(conf: RetrieveConf, from: String?, thread_id: Long?, sub_id: Int, content_location: String? = null): Long? {
        val now_seconds = System.currentTimeMillis() / 1000L
        val text_only = conf.parts.all { it.content_type.is_text || it.mime.equals(MmsPduConstants.mime_smil, ignoreCase = true) }
        val values = ContentValues().apply {
            put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_INBOX)
            put(Telephony.Mms.MESSAGE_TYPE, MmsPduConstants.message_type_retrieve_conf)
            put(Telephony.Mms.MMS_VERSION, MmsPduConstants.mms_version_1_2)
            put(Telephony.Mms.DATE, now_seconds)
            put(Telephony.Mms.DATE_SENT, if (conf.date > 0) conf.date else 0L)
            put(Telephony.Mms.READ, 0)
            put(Telephony.Mms.SEEN, 0)
            put(Telephony.Mms.CONTENT_TYPE, conf.content_type.mime)
            put(Telephony.Mms.TEXT_ONLY, if (text_only) 1 else 0)
            put(Telephony.Mms.RETRIEVE_STATUS, conf.retrieve_status)
            conf.transaction_id?.let { put(Telephony.Mms.TRANSACTION_ID, it) }
            conf.message_id?.let { put(Telephony.Mms.MESSAGE_ID, it) }
            content_location?.takeIf { it.isNotBlank() }?.let { put(Telephony.Mms.CONTENT_LOCATION, it) }
            MmsText.bounded_subject(conf.subject)?.takeIf { it.isNotBlank() }?.let {
                put(Telephony.Mms.SUBJECT, it)
                put(Telephony.Mms.SUBJECT_CHARSET, MmsPduConstants.charset_utf8)
            }
            if (sub_id >= 0) put(Telephony.Mms.SUBSCRIPTION_ID, sub_id)
            if (thread_id != null && thread_id > 0) put(Telephony.Mms.THREAD_ID, thread_id)
        }
        val id = insert_pdu(values) ?: return null
        val parts_written = conf.parts.withIndex().all { (index, part) ->
            val inline = stored_inline_text(part.text, part.data, part.mime, MmsPduConstants.charset_for(part.content_type.charset))
            val name = part.name?.let { mms_part_name(it) }?.takeIf { it.isNotBlank() } ?: "part$index"
            write_part(id, index, part.mime, part.content_id ?: "part$index", name, inline, if (inline != null) null else part.data)
        }
        if (!parts_written) {
            SafeLog.w("mms retrieved insert incomplete")
            delete(id)
            return null
        }
        val addresses = buildList {
            if (!from.isNullOrBlank()) add(from to type_from)
            conf.to.forEach { add(it to type_to) }
            conf.cc.forEach { add(it to type_cc) }
        }
        if (!write_addresses(id, addresses)) {
            SafeLog.w("mms retrieved addresses incomplete")
            delete(id)
            return null
        }
        return id
    }

    fun insert_outgoing(recipients: List<String>, subject: String?, parts: List<OutgoingPart>, thread_id: Long?, sub_id: Int, related: Boolean, delivery_report: Boolean = false): Long? {
        val now_seconds = System.currentTimeMillis() / 1000L
        val text_only = parts.all { it.data == null }
        val values = ContentValues().apply {
            put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_OUTBOX)
            put(Telephony.Mms.MESSAGE_TYPE, MmsPduConstants.message_type_send_req)
            put(Telephony.Mms.MMS_VERSION, MmsPduConstants.mms_version_1_2)
            put(Telephony.Mms.DATE, now_seconds)
            put(Telephony.Mms.DATE_SENT, 0L)
            put(Telephony.Mms.READ, 1)
            put(Telephony.Mms.SEEN, 1)
            put(Telephony.Mms.CONTENT_TYPE, if (related) MmsPduConstants.mime_multipart_related else MmsPduConstants.mime_multipart_mixed)
            put(Telephony.Mms.TEXT_ONLY, if (text_only) 1 else 0)
            put(Telephony.Mms.EXPIRY, default_expiry_seconds)
            put(Telephony.Mms.PRIORITY, MmsPduConstants.priority_normal)
            put(Telephony.Mms.DELIVERY_REPORT, if (delivery_report) MmsPduConstants.value_yes else MmsPduConstants.value_no)
            put(Telephony.Mms.READ_REPORT, MmsPduConstants.value_no)
            put(Telephony.Mms.RESPONSE_STATUS, 0)
            subject?.takeIf { it.isNotBlank() }?.let {
                put(Telephony.Mms.SUBJECT, it)
                put(Telephony.Mms.SUBJECT_CHARSET, MmsPduConstants.charset_utf8)
            }
            if (sub_id >= 0) put(Telephony.Mms.SUBSCRIPTION_ID, sub_id)
            if (thread_id != null && thread_id > 0) put(Telephony.Mms.THREAD_ID, thread_id)
        }
        val id = insert_pdu(values) ?: return null
        val parts_written = parts.withIndex().all { (index, part) ->
            write_part(id, index, part.content_type, part.content_id, part.name, part.text, part.data)
        }
        if (!parts_written) {
            SafeLog.w("mms outgoing insert incomplete")
            delete(id)
            return null
        }
        val addresses = listOf(insert_address_token to type_from) + recipients.map { it to type_to }
        if (!write_addresses(id, addresses)) {
            SafeLog.w("mms outgoing addresses incomplete")
            delete(id)
            return null
        }
        return id
    }

    private fun insert_pdu(values: ContentValues): Long? = try {
        resolver.insert(Telephony.Mms.CONTENT_URI, values)?.let { ContentUris.parseId(it) }
    } catch (e: SecurityException) {
        SafeLog.e("mms insert denied", e)
        null
    } catch (e: IllegalArgumentException) {
        SafeLog.e("mms insert failed", e)
        null
    } catch (e: android.database.sqlite.SQLiteException) {
        SafeLog.e("mms insert failed", e)
        null
    }

    private fun write_part(message_id: Long, sequence: Int, content_type: String, content_id: String, name: String, text: String?, data: ByteArray?): Boolean {
        val values = ContentValues().apply {
            put(Telephony.Mms.Part.MSG_ID, message_id)
            put(Telephony.Mms.Part.SEQ, sequence)
            put(Telephony.Mms.Part.CONTENT_TYPE, content_type)
            put(Telephony.Mms.Part.CONTENT_ID, "<$content_id>")
            put(Telephony.Mms.Part.CONTENT_LOCATION, name)
            put(Telephony.Mms.Part.NAME, name)
            if (text != null) {
                put(Telephony.Mms.Part.CHARSET, MmsPduConstants.charset_utf8)
                put(Telephony.Mms.Part.TEXT, text)
            }
        }
        return try {
            val uri = resolver.insert(Uri.parse("content://mms/$message_id/part"), values) ?: return false
            if (data != null) {
                val stream = resolver.openOutputStream(uri) ?: return false
                stream.use { it.write(data) }
            }
            true
        } catch (e: SecurityException) {
            SafeLog.e("mms part write denied", e)
            false
        } catch (e: RuntimeException) {
            SafeLog.e("mms part write failed", e)
            false
        } catch (e: IOException) {
            SafeLog.e("mms part write failed", e)
            false
        }
    }


    private fun write_addresses(message_id: Long, addresses: List<Pair<String, Int>>): Boolean =
        addresses.all { (address, type) -> write_address(message_id, address, type) }

    private fun write_address(message_id: Long, address: String, type: Int): Boolean {
        val values = ContentValues().apply {
            put(Telephony.Mms.Addr.MSG_ID, message_id)
            put(Telephony.Mms.Addr.ADDRESS, address)
            put(Telephony.Mms.Addr.TYPE, type)
            put(Telephony.Mms.Addr.CHARSET, MmsPduConstants.charset_utf8)
        }
        return try {
            resolver.insert(Uri.parse("content://mms/$message_id/addr"), values) != null
        } catch (e: SecurityException) {
            SafeLog.e("mms addr write denied", e)
            false
        } catch (e: IllegalArgumentException) {
            SafeLog.e("mms addr write failed", e)
            false
        } catch (e: android.database.sqlite.SQLiteException) {
            SafeLog.e("mms addr write failed", e)
            false
        }
    }

    fun update_box(message_id: Long, box: Int, response_status: Int = 0, message_token: String? = null, refresh_date: Boolean = false, only_if_box: Int? = null): Boolean {
        val values = ContentValues().apply {
            put(Telephony.Mms.MESSAGE_BOX, box)
            if (refresh_date) put(Telephony.Mms.DATE, System.currentTimeMillis() / 1000L)
            put(Telephony.Mms.RESPONSE_STATUS, response_status)
            if (box == Telephony.Mms.MESSAGE_BOX_SENT) put(Telephony.Mms.DATE_SENT, System.currentTimeMillis() / 1000L)
            message_token?.let { put(Telephony.Mms.MESSAGE_ID, it) }
        }
        return try {
            resolver.update(ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, message_id), values, only_if_box?.let { "${Telephony.Mms.MESSAGE_BOX}=$it" }, null) > 0
        } catch (e: SecurityException) {
            SafeLog.e("mms box update denied", e)
            false
        } catch (e: IllegalArgumentException) {
            SafeLog.e("mms box update failed", e)
            false
        }
    }

    fun delete(message_id: Long): Boolean = try {
        resolver.delete(ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, message_id), null, null) > 0
    } catch (e: SecurityException) {
        SafeLog.e("mms delete denied", e)
        false
    } catch (e: IllegalArgumentException) {
        SafeLog.e("mms delete failed", e)
        false
    }

    fun stuck_outbox_ids(older_than_ms: Long): List<Long> {
        val out = ArrayList<Long>()
        val cutoff = (System.currentTimeMillis() - older_than_ms) / 1000L
        repository.query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID), "${Telephony.Mms.MESSAGE_BOX}=${Telephony.Mms.MESSAGE_BOX_OUTBOX} AND ${Telephony.Mms.DATE}<?", arrayOf(cutoff.toString()), null) { cursor ->
            while (cursor.moveToNext()) out.add(cursor.getLong(0))
        }
        return out
    }

    companion object {
        @Volatile
        private var bulk_addr_supported = true
        private val bulk_addr_uri: Uri by lazy { Uri.parse("content://mms/addr") }
        const val in_batch = 500
        const val type_from = 137
        const val type_to = 151
        const val type_cc = 130
        const val box_failed = 5
        const val insert_address_token = "insert-address-token"
        const val default_expiry_seconds = 604_800L

        fun duplicate_selection(transaction_id: String, content_location: String?): Pair<String, Array<String>> {
            val inbound = "${Telephony.Mms.MESSAGE_TYPE} IN " +
                "(${MmsPduConstants.message_type_notification_ind},${MmsPduConstants.message_type_retrieve_conf})"
            return if (content_location.isNullOrBlank() || content_location.endsWith('=')) {
                "$inbound AND ${Telephony.Mms.TRANSACTION_ID}=?" to arrayOf(transaction_id)
            } else {
                "$inbound AND (${Telephony.Mms.TRANSACTION_ID}=? OR ${Telephony.Mms.CONTENT_LOCATION}=?)" to
                    arrayOf(transaction_id, content_location)
            }
        }
    }
}

internal fun is_inline_mime(mime: String): Boolean =
    mime.equals(MmsPduConstants.mime_smil, ignoreCase = true) || mime.equals("text/html", ignoreCase = true)

internal fun stored_inline_text(text: String?, data: ByteArray, mime: String, charset: Charset): String? {
    if (text == null && !is_inline_mime(mime)) return null
    if (text == null && data.size > MmsText.max_text_bytes) return null
    val inline = text ?: String(data, charset)
    return inline.takeIf { it.length <= MmsText.max_text_chars }
}

internal fun <T> read_each(cursor: android.database.Cursor, limit: Int, read: (android.database.Cursor) -> T?): List<T> {
    val out = ArrayList<T>()
    var scanned = 0
    while (scanned < limit && cursor.moveToNext()) {
        scanned++
        val item = try {
            read(cursor)
        } catch (e: RuntimeException) {
            SafeLog.w("mms row skipped", e)
            null
        }
        if (item != null) out.add(item)
    }
    return out
}

internal fun mms_row_without_text(cursor: android.database.Cursor): MmsRow = MmsRow(
    id = cursor.getLong(0),
    thread_id = cursor.getLong(1),
    date_ms = cursor.getLong(2) * 1000L,
    date_sent_ms = cursor.getLong(3) * 1000L,
    box = cursor.getInt(4),
    message_type = cursor.getInt(5),
    read = cursor.getInt(6) == 1,
    sub_id = if (cursor.isNull(7)) -1 else cursor.getInt(7),
    subject = null,
    transaction_id = null,
    content_location = null,
    response_status = if (cursor.isNull(11)) 0 else cursor.getInt(11),
    locked = cursor.getInt(12) == 1,
    expiry_seconds = if (cursor.isNull(13)) 0L else cursor.getLong(13),
    delivery_report = if (cursor.isNull(14)) 0 else cursor.getInt(14),
    status = if (cursor.isNull(15)) 0 else cursor.getInt(15),
)

internal fun part_from(cursor: android.database.Cursor): MmsPartRow {
    val text = try {
        cursor.getString(8)
    } catch (e: RuntimeException) {
        SafeLog.w("mms part text unreadable", e)
        null
    }
    return MmsPartRow(
        id = cursor.getLong(0),
        message_id = cursor.getLong(1),
        sequence = cursor.getInt(2),
        content_type = cursor.getString(3).orEmpty(),
        content_id = cursor.getString(4),
        name = cursor.getString(5) ?: cursor.getString(6) ?: cursor.getString(7),
        text = text,
        charset = if (cursor.isNull(9)) 0 else cursor.getInt(9),
    )
}
