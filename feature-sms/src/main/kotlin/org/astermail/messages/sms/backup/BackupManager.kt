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


package org.astermail.messages.sms.backup

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Telephony
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.data.inbound_mms_others
import org.astermail.messages.sms.role.SmsRoleManager
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.normalize_address
import org.xmlpull.v1.XmlPullParserException
import java.io.BufferedInputStream
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

class BackupManager(
    private val context: Context,
    private val repository: SmsRepository,
    private val contacts: ContactResolver,
    private val role: SmsRoleManager,
    private val kdf: BackupKdf = argon2_backup_kdf,
) {
    private val resolver get() = context.contentResolver
    private val mms_uri = Telephony.Mms.CONTENT_URI
    private val part_uri: Uri = Uri.parse("content://mms/part")

    suspend fun export_to_uri(uri: Uri, format: BackupFormat, passphrase: CharArray? = null): ExportResult = withContext(Dispatchers.IO) {
        guarded {
            val dir = File(context.cacheDir, temp_dir).apply { mkdirs() }
            purge_old_temp(dir)
            val temp = File.createTempFile("export_", ".tmp", dir)
            var opened = false
            try {
                val result = if (passphrase != null) {
                    temp.outputStream().buffered().use { raw ->
                        BackupCrypto.encrypting_stream(raw, passphrase, kdf).use { export_json(it) }
                    }
                } else {
                    temp.outputStream().buffered().use { out ->
                        when (format) {
                            BackupFormat.json -> export_json(out)
                            BackupFormat.xml -> export_xml(out)
                        }
                    }
                }
                opened = true
                val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException("open")
                stream.use { out ->
                    temp.inputStream().use { it.copyTo(out) }
                    out.flush()
                }
                result
            } catch (e: Throwable) {
                if (opened) discard_document(uri)
                throw e
            } finally {
                temp.delete()
            }
        }
    }

    private fun discard_document(uri: Uri) {
        try {
            DocumentsContract.deleteDocument(resolver, uri)
        } catch (e: Exception) {
            SafeLog.w("failed export left in place", e)
        }
    }

    suspend fun import_from_uri(uri: Uri, passphrase: CharArray? = null): ImportResult = withContext(Dispatchers.IO) {
        guarded {
            if (is_encrypted(uri)) {
                if (passphrase == null) throw BackupPassphraseRequired()
                val stream = resolver.openInputStream(uri) ?: throw IOException("open")
                stream.use { raw ->
                    BackupCrypto.decrypting_stream(raw, passphrase, kdf).use { import_plain(BufferedInputStream(it)) }
                }
            } else {
                val format = if (uri.toString().lowercase().endsWith(".json") || sniff_json(uri)) BackupFormat.json else BackupFormat.xml
                val stream = resolver.openInputStream(uri) ?: throw IOException("open")
                stream.use { input ->
                    when (format) {
                        BackupFormat.json -> import_json(input)
                        BackupFormat.xml -> import_xml(input)
                    }
                }
            }
        }
    }

    suspend fun is_encrypted_backup(uri: Uri): Boolean = withContext(Dispatchers.IO) { is_encrypted(uri) }

    private fun import_plain(input: BufferedInputStream): ImportResult {
        input.mark(sniff_length)
        val head = ByteArray(sniff_length)
        val n = input.read(head).coerceAtLeast(0)
        input.reset()
        val json = String(head, 0, n, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("{")
        return if (json) import_json(input) else import_xml(input)
    }

    private fun is_encrypted(uri: Uri): Boolean = try {
        resolver.openInputStream(uri)?.use { input ->
            val head = ByteArray(sniff_length)
            var n = 0
            while (n < head.size) {
                val read = input.read(head, n, head.size - n)
                if (read < 0) break
                n += read
            }
            BackupCrypto.is_encrypted(head, n)
        } ?: false
    } catch (e: IOException) {
        SafeLog.w("backup sniff failed", e)
        false
    }

    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: XmlPullParserException) {
        throw IOException("backup xml invalid", e)
    } catch (e: SerializationException) {
        throw IOException("backup json invalid", e)
    } catch (e: IllegalArgumentException) {
        throw IOException("backup invalid", e)
    } catch (e: IllegalStateException) {
        throw IOException("backup invalid", e)
    } catch (e: OutOfMemoryError) {
        throw IOException("backup too large", e)
    }

    private fun purge_old_temp(dir: File) {
        val cutoff = System.currentTimeMillis() - temp_max_age_ms
        dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
    }

    fun export_json(out: OutputStream): ExportResult {
        val writer = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8))
        val stream = BackupJson.StreamWriter(writer)
        val sms = each_sms { stream.sms(it) }
        val mms = each_mms { stream.mms(it) }
        stream.finish()
        return ExportResult(sms, mms)
    }

    fun export_xml(out: OutputStream): ExportResult {
        val serializer = Xml.newSerializer()
        serializer.setOutput(out, "UTF-8")
        BackupXml.begin(serializer, count_rows(Telephony.Sms.CONTENT_URI) + count_rows(mms_uri))
        val sms = each_sms { BackupXml.write_sms(it, serializer) }
        val mms = each_mms { BackupXml.write_mms(it, serializer) }
        BackupXml.end(serializer)
        out.flush()
        return ExportResult(sms, mms)
    }

    fun import_json(input: InputStream): ImportResult {
        if (!role.state.value.is_default) return ImportResult(0, 0)
        val sink = ImportSink()
        try {
            BackupJson.read_stream(InputStreamReader(input, Charsets.UTF_8).buffered(), sink::add_sms, sink::add_mms)
        } catch (e: Exception) {
            return partial_or_throw(sink.finish(), e)
        }
        return sink.finish()
    }

    fun import_xml(input: InputStream): ImportResult {
        if (!role.state.value.is_default) return ImportResult(0, 0)
        val parser = Xml.newPullParser()
        parser.setInput(DeclarationRejectingStream(input), null)
        val sink = ImportSink()
        try {
            BackupXml.read(parser, sink::add_sms, sink::add_mms)
        } catch (e: Exception) {
            return partial_or_throw(sink.finish(), e)
        }
        return sink.finish()
    }

    private fun partial_or_throw(partial: ImportResult, cause: Exception): ImportResult {
        if (cause is CancellationException || partial.imported + partial.skipped == 0) throw cause
        SafeLog.w("import stopped early", cause)
        return partial.copy(incomplete = true)
    }

    private fun sniff_json(uri: Uri): Boolean = try {
        resolver.openInputStream(uri)?.use { input ->
            val head = ByteArray(64)
            val n = input.read(head)
            n > 0 && String(head, 0, n, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("{")
        } ?: false
    } catch (e: IOException) {
        SafeLog.w("backup sniff failed", e)
        false
    }

    private fun count_rows(uri: Uri): Int =
        repository.query(uri, arrayOf("_id"), null, null, null) { it.count } ?: 0

    private fun readable(date_ms: Long): String =
        SimpleDateFormat("MMM d, yyyy h:mm:ss a", Locale.US).format(Date(date_ms))

    private fun contact_name(address: String): String = contacts.lookup(address)?.display_name ?: unknown_contact

    private inline fun emit_safely(block: () -> Unit) {
        try {
            block()
        } catch (e: IllegalArgumentException) {
            throw IOException("backup write rejected", e)
        }
    }

    private fun each_sms(emit: (BackupSms) -> Unit): Int {
        val projection = arrayOf(
            Telephony.Sms.PROTOCOL, Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.SUBJECT,
            Telephony.Sms.BODY, Telephony.Sms.SERVICE_CENTER, Telephony.Sms.READ, Telephony.Sms.STATUS, Telephony.Sms.LOCKED,
            Telephony.Sms.DATE_SENT, Telephony.Sms.SUBSCRIPTION_ID,
        )
        return repository.query(Telephony.Sms.CONTENT_URI, projection, null, null, "${Telephony.Sms.DATE} ASC") { cursor ->
            var count = 0
            while (cursor.moveToNext()) {
                val sms = sms_from(cursor)
                emit_safely { emit(sms) }
                count++
            }
            count
        } ?: throw IOException("sms read failed")
    }

    private fun sms_from(cursor: Cursor): BackupSms {
        val address = cursor.getString(1).orEmpty()
        val date = cursor.getLong(2)
        return BackupSms(
            protocol = if (cursor.isNull(0)) 0 else cursor.getInt(0),
            address = address,
            date = date,
            type = cursor.getInt(3),
            subject = cursor.getString(4),
            body = cursor.getString(5).orEmpty(),
            service_center = cursor.getString(6),
            read = cursor.getInt(7),
            status = cursor.getInt(8),
            locked = cursor.getInt(9),
            date_sent = cursor.getLong(10),
            sub_id = if (cursor.isNull(11)) -1 else cursor.getInt(11),
            readable_date = readable(date),
            contact_name = contact_name(address),
        )
    }

    private fun primary_address(msg_box: Int, addrs: List<BackupMmsAddr>): String =
        if (msg_box == Telephony.Mms.MESSAGE_BOX_INBOX) {
            addrs.firstOrNull { it.type == addr_type_from }?.address ?: addrs.firstOrNull()?.address.orEmpty()
        } else {
            addrs.filter { it.type != addr_type_from }.joinToString("~") { it.address }
        }

    private fun each_mms(emit: (BackupMms) -> Unit): Int {
        val projection = arrayOf(
            Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.DATE_SENT, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_TYPE,
            Telephony.Mms.MESSAGE_ID, Telephony.Mms.SUBJECT, Telephony.Mms.CONTENT_TYPE, Telephony.Mms.READ, Telephony.Mms.SUBSCRIPTION_ID,
            Telephony.Mms.TRANSACTION_ID, Telephony.Mms.TEXT_ONLY,
        )
        return repository.query(mms_uri, projection, null, null, "${Telephony.Mms.DATE} ASC") { cursor ->
            var count = 0
            while (cursor.moveToNext()) {
                if (cursor.getInt(4) == mms_type_notification) continue
                val mms = mms_from(cursor)
                emit_safely { emit(mms) }
                count++
            }
            count
        } ?: throw IOException("mms read failed")
    }

    private fun mms_from(cursor: Cursor): BackupMms {
        val id = cursor.getLong(0)
        val date = cursor.getLong(1) * 1000L
        val msg_box = cursor.getInt(3)
        val addrs = read_addrs(id)
        val address = primary_address(msg_box, addrs)
        return BackupMms(
            date = date,
            date_sent = cursor.getLong(2) * 1000L,
            msg_box = msg_box,
            address = address,
            m_type = cursor.getInt(4),
            m_id = cursor.getString(5),
            sub = cursor.getString(6),
            ct_t = cursor.getString(7),
            read = cursor.getInt(8),
            sub_id = if (cursor.isNull(9)) -1 else cursor.getInt(9),
            tr_id = cursor.getString(10),
            text_only = if (cursor.isNull(11)) 0 else cursor.getInt(11),
            readable_date = readable(date),
            contact_name = contact_name(address.substringBefore('~')),
            parts = read_parts(id),
            addrs = addrs,
        )
    }

    private fun read_addrs(mms_id: Long): List<BackupMmsAddr> {
        val out = ArrayList<BackupMmsAddr>()
        val uri = Uri.parse("content://mms/$mms_id/addr")
        repository.query(uri, arrayOf("address", "type", "charset"), null, null, null) { cursor ->
            while (cursor.moveToNext()) {
                val address = cursor.getString(0) ?: continue
                if (address == insert_address_token) continue
                out.add(BackupMmsAddr(address, cursor.getInt(1), if (cursor.isNull(2)) 106 else cursor.getInt(2)))
            }
        }
        return out
    }

    private fun read_parts(mms_id: Long): List<BackupMmsPart> {
        val out = ArrayList<BackupMmsPart>()
        val projection = arrayOf("_id", "seq", "ct", "name", "chset", "cid", "cl", "text", "_data")
        repository.query(part_uri, projection, "mid=?", arrayOf(mms_id.toString()), "seq ASC") { cursor ->
            while (cursor.moveToNext()) {
                val part_id = cursor.getLong(0)
                val ct = cursor.getString(2) ?: "application/octet-stream"
                val text = cursor.getString(7)
                val has_data = !cursor.isNull(8)
                val data = if (has_data && ct != text_plain && ct != "application/smil") read_part_data(part_id) else null
                out.add(
                    BackupMmsPart(
                        seq = cursor.getInt(1),
                        ct = ct,
                        name = cursor.getString(3),
                        chset = cursor.getString(4),
                        cid = cursor.getString(5),
                        cl = cursor.getString(6),
                        text = text,
                        data = data,
                    ),
                )
            }
        }
        return out
    }

    private fun read_part_data(part_id: Long): String? = try {
        resolver.openInputStream(ContentUris.withAppendedId(part_uri, part_id))?.use { input ->
            Base64.getEncoder().encodeToString(input.readBytes())
        }
    } catch (e: IOException) {
        SafeLog.w("part read failed", e)
        null
    } catch (e: SecurityException) {
        SafeLog.w("part read denied", e)
        null
    }

    private inner class ImportSink {
        private val mms_filter = MmsImportFilter()
        private val existing = existing_keys(mms_filter)
        private val now = System.currentTimeMillis()
        private var imported = 0
        private var skipped = 0
        private var failed = 0
        private val batch = ArrayList<ContentValues>(batch_size)

        fun add_sms(raw: BackupSms) {
            val sms = BackupDates.sms(raw, now)
            val key = BackupKeys.sms_key(sms.address, sms.date, sms.body)
            if (!existing.add(key)) {
                skipped++
                return
            }
            batch.add(sms_values(sms))
            if (batch.size >= batch_size) flush()
        }

        fun add_mms(raw: BackupMms) {
            val mms = BackupDates.mms(raw, now)
            val stored_addrs = (if (mms.addrs.isNotEmpty()) mms.addrs else synthesized_addrs(mms))
                .filter { it.address != insert_address_token }
            val key_address = primary_address(mms.msg_box, stored_addrs).ifEmpty { mms.address }
            val key = BackupKeys.mms_key(key_address, mms.date / 1000L * 1000L, mms.text)
            if (mms.m_type == mms_type_notification || !mms_filter.accept(key, mms)) {
                skipped++
                return
            }
            if (insert_mms(mms)) imported++ else failed++
        }

        fun finish(): ImportResult {
            flush()
            SafeLog.d("import done: $imported new, $skipped skipped, $failed failed")
            return ImportResult(imported, skipped, failed)
        }

        private fun flush() {
            if (batch.isEmpty()) return
            val inserted = try {
                resolver.bulkInsert(Telephony.Sms.CONTENT_URI, batch.toTypedArray())
            } catch (e: SecurityException) {
                SafeLog.e("sms import denied", e)
                0
            } catch (e: IllegalArgumentException) {
                SafeLog.e("sms import rejected", e)
                0
            }
            imported += inserted
            failed += batch.size - inserted
            batch.clear()
        }
    }

    private fun existing_keys(mms_filter: MmsImportFilter): HashSet<String> {
        val keys = HashSet<String>()
        repository.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.BODY), null, null, null) { cursor ->
            while (cursor.moveToNext()) {
                keys.add(BackupKeys.sms_key(cursor.getString(0).orEmpty(), cursor.getLong(1), cursor.getString(2).orEmpty()))
            }
        }
        val texts = HashMap<Long, MutableList<String>>()
        repository.query(part_uri, arrayOf("mid", "text"), "ct=?", arrayOf(text_plain), "mid ASC, seq ASC") { cursor ->
            while (cursor.moveToNext()) {
                val text = cursor.getString(1) ?: continue
                texts.getOrPut(cursor.getLong(0)) { ArrayList(1) }.add(text)
            }
        }
        val projection = arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX)
        repository.query(mms_uri, projection, null, null, null) { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val address = primary_address(cursor.getInt(2), read_addrs(id))
                val text = texts[id]?.joinToString(" ").orEmpty()
                mms_filter.note_existing(BackupKeys.mms_key(address, cursor.getLong(1) * 1000L, text))
            }
        }
        return keys
    }

    private fun sms_values(sms: BackupSms): ContentValues = ContentValues().apply {
        put(Telephony.Sms.ADDRESS, sms.address)
        put(Telephony.Sms.DATE, sms.date)
        put(Telephony.Sms.DATE_SENT, sms.date_sent)
        put(Telephony.Sms.TYPE, safe_sms_type(sms.type))
        put(Telephony.Sms.BODY, sms.body)
        put(Telephony.Sms.READ, sms.read)
        put(Telephony.Sms.SEEN, 1)
        put(Telephony.Sms.STATUS, sms.status)
        put(Telephony.Sms.LOCKED, sms.locked)
        put(Telephony.Sms.PROTOCOL, sms.protocol)
        if (!sms.subject.isNullOrEmpty()) put(Telephony.Sms.SUBJECT, sms.subject)
        if (!sms.service_center.isNullOrEmpty()) put(Telephony.Sms.SERVICE_CENTER, sms.service_center)
        if (sms.sub_id >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, sms.sub_id)
    }

    private fun safe_sms_type(type: Int): Int = when (type) {
        Telephony.Sms.MESSAGE_TYPE_INBOX,
        Telephony.Sms.MESSAGE_TYPE_SENT,
        Telephony.Sms.MESSAGE_TYPE_DRAFT,
        Telephony.Sms.MESSAGE_TYPE_FAILED -> type
        else -> Telephony.Sms.MESSAGE_TYPE_FAILED
    }

    private fun safe_msg_box(box: Int): Int = when (box) {
        Telephony.Mms.MESSAGE_BOX_INBOX,
        Telephony.Mms.MESSAGE_BOX_SENT,
        Telephony.Mms.MESSAGE_BOX_DRAFTS,
        Telephony.Mms.MESSAGE_BOX_FAILED -> box
        else -> Telephony.Mms.MESSAGE_BOX_FAILED
    }

    private fun safe_part_name(raw: String): String =
        raw.substringAfterLast('/').substringAfterLast('\\').replace("..", "_").filter { it >= ' ' }.take(255)

    private fun inbox_participants(addrs: List<BackupMmsAddr>): List<String> {
        fun of_type(type: Int): List<String> =
            addrs.filter { it.type == type }.map { normalize_address(it.address) }.filter { it.isNotEmpty() }
        val participants = LinkedHashSet<String>()
        participants.addAll(of_type(addr_type_from))
        participants.addAll(inbound_mms_others(of_type(addr_type_to), of_type(addr_type_cc), repository.self_numbers(), of_type(addr_type_from).firstOrNull()))
        return participants.toList()
    }

    private fun insert_mms(mms: BackupMms): Boolean {
        val addrs = if (mms.addrs.isNotEmpty()) mms.addrs else synthesized_addrs(mms)
        val others = if (mms.msg_box == Telephony.Mms.MESSAGE_BOX_INBOX) {
            inbox_participants(addrs)
        } else {
            addrs.filter { it.type != addr_type_from }.map { normalize_address(it.address) }.filter { it.isNotEmpty() }
        }
        val thread_id = repository.get_or_create_thread_id(others) ?: return false
        val values = ContentValues().apply {
            put(Telephony.Mms.THREAD_ID, thread_id)
            put(Telephony.Mms.DATE, mms.date / 1000L)
            put(Telephony.Mms.DATE_SENT, mms.date_sent / 1000L)
            put(Telephony.Mms.MESSAGE_BOX, safe_msg_box(mms.msg_box))
            put(Telephony.Mms.MESSAGE_TYPE, if (mms.m_type > 0) mms.m_type else if (mms.msg_box == Telephony.Mms.MESSAGE_BOX_INBOX) 132 else 128)
            put(Telephony.Mms.READ, mms.read)
            put(Telephony.Mms.SEEN, 1)
            put(Telephony.Mms.TEXT_ONLY, mms.text_only)
            put(Telephony.Mms.CONTENT_TYPE, mms.ct_t ?: "application/vnd.wap.multipart.related")
            put(Telephony.Mms.MMS_VERSION, 18)
            if (!mms.m_id.isNullOrEmpty()) put(Telephony.Mms.MESSAGE_ID, mms.m_id)
            if (!mms.sub.isNullOrEmpty()) put(Telephony.Mms.SUBJECT, mms.sub)
            if (!mms.tr_id.isNullOrEmpty()) put(Telephony.Mms.TRANSACTION_ID, mms.tr_id)
            if (mms.sub_id >= 0) put(Telephony.Mms.SUBSCRIPTION_ID, mms.sub_id)
        }
        val inserted = try {
            resolver.insert(mms_uri, values)
        } catch (e: SecurityException) {
            SafeLog.e("mms import denied", e)
            null
        } catch (e: IllegalArgumentException) {
            SafeLog.e("mms import rejected", e)
            null
        } ?: return false
        val mms_id = ContentUris.parseId(inserted)
        BackupPartLimits.admit(mms.parts).forEach { part -> insert_part(mms_id, part) }
        addrs.forEach { addr -> insert_addr(mms_id, addr) }
        return true
    }

    private fun synthesized_addrs(mms: BackupMms): List<BackupMmsAddr> {
        val listed = mms.address.split('~').map { it.trim() }.filter { it.isNotEmpty() }
        return if (mms.msg_box == Telephony.Mms.MESSAGE_BOX_INBOX) {
            listed.take(1).map { BackupMmsAddr(it, addr_type_from) } + listed.drop(1).map { BackupMmsAddr(it, addr_type_to) }
        } else {
            listed.map { BackupMmsAddr(it, addr_type_to) }
        }
    }

    private fun insert_part(mms_id: Long, part: BackupMmsPart) {
        val uri = Uri.parse("content://mms/$mms_id/part")
        val values = ContentValues().apply {
            put("mid", mms_id)
            put("seq", part.seq)
            put("ct", part.ct)
            if (!part.name.isNullOrEmpty()) put("name", safe_part_name(part.name))
            if (!part.chset.isNullOrEmpty()) put("chset", part.chset)
            if (!part.cid.isNullOrEmpty()) put("cid", part.cid)
            if (!part.cl.isNullOrEmpty()) put("cl", safe_part_name(part.cl))
            if (part.text != null) put("text", part.text)
        }
        val inserted = try {
            resolver.insert(uri, values)
        } catch (e: SecurityException) {
            SafeLog.e("part import denied", e)
            null
        } catch (e: IllegalArgumentException) {
            SafeLog.e("part import rejected", e)
            null
        } ?: return
        val data = part.data ?: return
        try {
            val bytes = Base64.getDecoder().decode(data)
            resolver.openOutputStream(inserted)?.use { it.write(bytes) }
        } catch (e: IOException) {
            SafeLog.w("part data write failed", e)
        } catch (e: IllegalArgumentException) {
            SafeLog.w("part data invalid", e)
        }
    }

    private fun insert_addr(mms_id: Long, addr: BackupMmsAddr) {
        val uri = Uri.parse("content://mms/$mms_id/addr")
        val values = ContentValues().apply {
            put("msg_id", mms_id)
            put("address", addr.address)
            put("type", addr.type)
            put("charset", addr.charset)
        }
        try {
            resolver.insert(uri, values)
        } catch (e: SecurityException) {
            SafeLog.e("addr import denied", e)
        } catch (e: IllegalArgumentException) {
            SafeLog.e("addr import rejected", e)
        }
    }

    companion object {
        const val batch_size = 200
        const val addr_type_from = 137
        const val addr_type_to = 151
        const val addr_type_cc = 130
        const val mms_type_notification = 130
        const val unknown_contact = "(Unknown)"
        const val insert_address_token = "insert-address-token"
        const val text_plain = "text/plain"
        const val temp_dir = "backup"
        const val temp_max_age_ms = 60L * 60L * 1000L
        const val sniff_length = 64
    }
}
