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

package org.astermail.messages.sms.recycle

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.Telephony
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.astermail.messages.sms.backup.BackupMms
import org.astermail.messages.sms.backup.BackupMmsAddr
import org.astermail.messages.sms.backup.BackupMmsPart
import org.astermail.messages.sms.backup.BackupSms
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.data.DeleteCapture
import org.astermail.messages.sms.data.DeleteCaptureResult
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.data.inbound_mms_others
import org.astermail.messages.sms.role.SmsRoleManager
import org.astermail.messages.sms.settings.LocalPrefs
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.normalize_address
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

class RecycleBin(
    private val context: Context,
    private val repository: SmsRepository,
    private val contacts: ContactResolver,
    private val role: SmsRoleManager,
    private val on_changed: () -> Unit,
) : DeleteCapture {
    private val resolver get() = context.contentResolver
    private val db: RecycleBinDb by lazy { RecycleBinDb.open(context) }
    private val dao: RecycleEntryDao get() = db.entries()
    private val root: File get() = File(context.filesDir, folder_name)
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val part_uri: Uri = Uri.parse("content://mms/part")
    private val store = object : recycle_entry_store {
        override fun ids(): Set<String> = dao.ids().toHashSet()

        override fun delete_all(ids: Collection<String>) {
            db.runInTransaction { ids.chunked(delete_chunk).forEach { dao.delete_ids(it) } }
        }

        override fun remove_files(id: String) {
            if (RecycleRules.is_valid_id(id)) File(root, id).deleteRecursively()
        }
    }

    val items: Flow<List<RecycleItem>> by lazy {
        dao.flow()
            .onStart { purge() }
            .map { entries -> RecycleRules.live(entries, System.currentTimeMillis()) { it.deleted_at }.map(::to_item) }
            .flowOn(Dispatchers.IO)
    }

    override fun capture_thread(thread_id: Long): DeleteCaptureResult {
        if (thread_id <= 0L || !LocalPrefs.recycle_bin_enabled(context)) return DeleteCaptureResult.skipped
        val args = arrayOf(thread_id.toString())
        return capture(kind_thread, thread_id, "${Telephony.Sms.THREAD_ID}=?", "${Telephony.Mms.THREAD_ID}=?", args)
    }

    override fun capture_message(id: Long, is_mms: Boolean): DeleteCaptureResult {
        if (id <= 0L || !LocalPrefs.recycle_bin_enabled(context)) return DeleteCaptureResult.skipped
        val args = arrayOf(id.toString())
        return if (is_mms) {
            capture(kind_message, 0L, null, "${Telephony.Mms._ID}=?", args)
        } else {
            capture(kind_message, 0L, "${Telephony.Sms._ID}=?", null, args)
        }
    }

    override fun settle(entry_id: String?, captured: Int, deleted: Int) {
        if (entry_id == null || !RecycleRules.is_valid_id(entry_id)) return
        when (RecycleRules.settle_action(captured, deleted)) {
            SettleAction.discard -> remove_entry(entry_id)
            SettleAction.partial -> guarded(Unit) { dao.mark_partial(entry_id) }
            SettleAction.keep -> Unit
        }
    }

    suspend fun restore(id: String): RestoreOutcome = withContext(Dispatchers.IO + NonCancellable) {
        if (!RecycleRules.is_valid_id(id)) return@withContext RestoreOutcome.missing
        if (!role.is_default()) return@withContext RestoreOutcome.not_default
        mutex.withLock { restore_locked(id) }
    }

    suspend fun delete_forever(id: String) = withContext(Dispatchers.IO + NonCancellable) {
        if (!RecycleRules.is_valid_id(id)) return@withContext
        mutex.withLock { remove_entry(id) }
    }

    suspend fun delete_forever_many(ids: Collection<String>): recycle_delete_result = withContext(Dispatchers.IO + NonCancellable) {
        mutex.withLock { recycle_delete_all(store, ids) }
    }

    suspend fun empty(): recycle_delete_result = withContext(Dispatchers.IO + NonCancellable) {
        mutex.withLock { recycle_delete_all(store, guarded(emptyList()) { dao.ids() }) }
    }

    suspend fun purge(now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO + NonCancellable) {
        mutex.withLock {
            guarded(emptyList()) { dao.expired_ids(RecycleRules.purge_before(now)) }.forEach(::remove_entry)
            sweep_orphans(now)
        }
    }

    private fun restore_locked(id: String): RestoreOutcome {
        val entry = guarded(null) { dao.get(id) } ?: return RestoreOutcome.missing
        if (RecycleRules.is_expired(entry.deleted_at, System.currentTimeMillis())) {
            remove_entry(id)
            return RestoreOutcome.missing
        }
        val folder = File(root, id)
        val snapshot = read_snapshot(folder) ?: return RestoreOutcome.failed
        val inserted = ArrayList<Uri>()
        val threads = LinkedHashSet<Long>()
        val sms_addresses = HashSet<String>()
        try {
            val plan = RecycleRules.restore_plan(snapshot.sms.map { it.date }, snapshot.mms.map { it.mms.date })
            for (step in plan) {
                if (step.is_mms) {
                    val item = snapshot.mms[step.index]
                    val identified = !item.mms.m_id.isNullOrEmpty() || !item.mms.tr_id.isNullOrEmpty()
                    if (RecycleRules.should_skip_mms(entry.partial || identified, mms_exists(item.mms))) continue
                    threads.add(insert_mms(item, folder, inserted))
                } else {
                    val sms = snapshot.sms[step.index]
                    if (RecycleRules.should_skip_sms(sms_exists(sms))) continue
                    val uri = insert_sms(sms)
                    inserted.add(uri)
                    if (sms_addresses.add(sms.address)) {
                        repository.thread_id_of_message(ContentUris.parseId(uri), false)?.let(threads::add)
                    }
                }
            }
        } catch (e: IOException) {
            SafeLog.w("recycle restore failed", e)
            rollback(inserted)
            return RestoreOutcome.failed
        } catch (e: SecurityException) {
            SafeLog.w("recycle restore denied", e)
            rollback(inserted)
            return RestoreOutcome.failed
        } catch (e: RuntimeException) {
            SafeLog.w("recycle restore failed", e)
            rollback(inserted)
            return RestoreOutcome.failed
        }
        threads.forEach { thread_id ->
            guarded(Unit) {
                repository.recompute_thread(thread_id)
                repository.keep_thread_date(thread_id)
            }
        }
        remove_entry(id)
        on_changed()
        return RestoreOutcome.restored
    }

    private fun capture(kind: String, thread_hint: Long, sms_selection: String?, mms_selection: String?, args: Array<String>): DeleteCaptureResult {
        val entry_id = UUID.randomUUID().toString()
        val folder = File(root, entry_id)
        return try {
            if (!folder.mkdirs() && !folder.isDirectory) throw IOException("recycle folder unavailable")
            val sms_ids = ArrayList<Long>()
            val sms = ArrayList<BackupSms>()
            val mms_ids = ArrayList<Long>()
            val mms = ArrayList<RecycleMms>()
            var thread_id = thread_hint
            if (sms_selection != null) {
                repository.query(Telephony.Sms.CONTENT_URI, sms_projection, sms_selection, args, "${Telephony.Sms.DATE} ASC") { cursor ->
                    while (cursor.moveToNext()) {
                        sms_ids.add(cursor.getLong(0))
                        sms.add(sms_from(cursor))
                        if (thread_id <= 0L && !cursor.isNull(13)) thread_id = cursor.getLong(13)
                    }
                } ?: throw IOException("sms snapshot unavailable")
            }
            if (mms_selection != null) {
                repository.query(Telephony.Mms.CONTENT_URI, mms_projection, mms_selection, args, "${Telephony.Mms.DATE} ASC") { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        mms_ids.add(id)
                        if (thread_id <= 0L && !cursor.isNull(12)) thread_id = cursor.getLong(12)
                        if (cursor.getInt(4) == notification_ind) continue
                        mms.add(mms_from(cursor, id, folder))
                    }
                } ?: throw IOException("mms snapshot unavailable")
            }
            if (sms_ids.isEmpty() && mms_ids.isEmpty()) {
                folder.deleteRecursively()
                return DeleteCaptureResult.skipped
            }
            if (sms.isEmpty() && mms.isEmpty()) {
                folder.deleteRecursively()
                return DeleteCaptureResult.captured(null, sms_ids, mms_ids)
            }
            val snapshot = RecycleSnapshot(sms = sms, mms = mms)
            write_snapshot(folder, snapshot)
            dao.insert(entity_for(entry_id, kind, thread_id, snapshot))
            DeleteCaptureResult.captured(entry_id, sms_ids, mms_ids)
        } catch (e: CancellationException) {
            folder.deleteRecursively()
            throw e
        } catch (e: IOException) {
            SafeLog.w("recycle capture failed", e)
            folder.deleteRecursively()
            DeleteCaptureResult.failed
        } catch (e: SecurityException) {
            SafeLog.w("recycle capture denied", e)
            folder.deleteRecursively()
            DeleteCaptureResult.failed
        } catch (e: RuntimeException) {
            SafeLog.w("recycle capture failed", e)
            folder.deleteRecursively()
            DeleteCaptureResult.failed
        } catch (e: OutOfMemoryError) {
            SafeLog.w("recycle capture too large", e)
            folder.deleteRecursively()
            DeleteCaptureResult.failed
        }
    }

    private fun entity_for(entry_id: String, kind: String, thread_id: Long, snapshot: RecycleSnapshot): RecycleEntryEntity {
        val addresses = LinkedHashMap<String, String>()
        snapshot.sms.forEach { sms -> add_address(addresses, sms.address) }
        snapshot.mms.forEach { item -> RecycleRules.split_addresses(item.mms.address).forEach { add_address(addresses, it) } }
        val latest_sms = snapshot.sms.maxByOrNull { it.date }
        val latest_mms = snapshot.mms.maxByOrNull { it.mms.date }
        val latest_text = if (latest_mms != null && (latest_sms == null || latest_mms.mms.date >= latest_sms.date)) {
            latest_mms.mms.text
        } else {
            latest_sms?.body.orEmpty()
        }
        val latest_date = maxOf(latest_sms?.date ?: 0L, latest_mms?.mms?.date ?: 0L)
        return RecycleEntryEntity(
            id = entry_id,
            kind = kind,
            thread_id = thread_id,
            addresses = RecycleRules.join_addresses(addresses.values),
            snippet = RecycleRules.snippet(latest_text),
            message_count = snapshot.count,
            latest_date = latest_date,
            deleted_at = System.currentTimeMillis(),
            has_media = snapshot.mms.any { item -> item.part_files.any { it != null } },
        )
    }

    private fun add_address(target: MutableMap<String, String>, raw: String) {
        val key = normalize_address(raw)
        if (key.isNotEmpty() && key !in target) target[key] = raw
    }

    private fun to_item(entry: RecycleEntryEntity): RecycleItem {
        val addresses = RecycleRules.split_addresses(entry.addresses)
        val names = addresses.map { address ->
            val name = contacts.lookup(address)?.display_name
            (if (addresses.size > 1) name?.substringBefore(' ') else name) ?: repository.display_address(address)
        }
        return RecycleItem(
            id = entry.id,
            is_thread = entry.kind == kind_thread,
            title = names.joinToString(", "),
            avatar_key = addresses.firstOrNull().orEmpty(),
            is_group = addresses.size > 1,
            snippet = entry.snippet,
            message_count = entry.message_count,
            has_media = entry.has_media,
            deleted_at = entry.deleted_at,
        )
    }

    private fun sms_from(cursor: Cursor): BackupSms = BackupSms(
        protocol = if (cursor.isNull(1)) 0 else cursor.getInt(1),
        address = cursor.getString(2).orEmpty(),
        date = cursor.getLong(3),
        type = cursor.getInt(4),
        subject = cursor.getString(5),
        body = cursor.getString(6).orEmpty(),
        service_center = cursor.getString(7),
        read = cursor.getInt(8),
        status = if (cursor.isNull(9)) -1 else cursor.getInt(9),
        locked = cursor.getInt(10),
        date_sent = cursor.getLong(11),
        sub_id = if (cursor.isNull(12)) -1 else cursor.getInt(12),
    )

    private fun mms_from(cursor: Cursor, id: Long, folder: File): RecycleMms {
        val msg_box = cursor.getInt(3)
        val addrs = read_addrs(id)
        val parts = ArrayList<BackupMmsPart>()
        val files = ArrayList<String?>()
        read_parts(id, folder, parts, files)
        val mms = BackupMms(
            date = cursor.getLong(1) * 1000L,
            date_sent = cursor.getLong(2) * 1000L,
            msg_box = msg_box,
            address = primary_address(msg_box, addrs),
            m_type = cursor.getInt(4),
            m_id = cursor.getString(5),
            sub = cursor.getString(6),
            ct_t = cursor.getString(7),
            read = cursor.getInt(8),
            sub_id = if (cursor.isNull(9)) -1 else cursor.getInt(9),
            tr_id = cursor.getString(10),
            text_only = if (cursor.isNull(11)) 0 else cursor.getInt(11),
            parts = parts,
            addrs = addrs,
        )
        return RecycleMms(mms, files)
    }

    private fun primary_address(msg_box: Int, addrs: List<BackupMmsAddr>): String =
        if (msg_box == Telephony.Mms.MESSAGE_BOX_INBOX) {
            addrs.firstOrNull { it.type == addr_type_from }?.address ?: addrs.firstOrNull()?.address.orEmpty()
        } else {
            addrs.filter { it.type != addr_type_from }.joinToString("~") { it.address }
        }

    private fun read_addrs(mms_id: Long): List<BackupMmsAddr> {
        val out = ArrayList<BackupMmsAddr>()
        repository.query(Uri.parse("content://mms/$mms_id/addr"), arrayOf("address", "type", "charset"), null, null, null) { cursor ->
            while (cursor.moveToNext()) {
                val address = cursor.getString(0) ?: continue
                if (address == insert_address_token) continue
                out.add(BackupMmsAddr(address, cursor.getInt(1), if (cursor.isNull(2)) 106 else cursor.getInt(2)))
            }
        } ?: throw IOException("mms addresses unavailable")
        return out
    }

    private fun read_parts(mms_id: Long, folder: File, parts: MutableList<BackupMmsPart>, files: MutableList<String?>) {
        val projection = arrayOf("_id", "seq", "ct", "name", "chset", "cid", "cl", "text", "_data")
        repository.query(part_uri, projection, "mid=?", arrayOf(mms_id.toString()), "seq ASC") { cursor ->
            while (cursor.moveToNext()) {
                val part_id = cursor.getLong(0)
                val ct = cursor.getString(2) ?: "application/octet-stream"
                val has_data = !cursor.isNull(8) && ct != text_plain && ct != smil
                val file = if (has_data) copy_part(part_id, File(folder, RecycleRules.part_file_name(part_id))) else null
                parts.add(
                    BackupMmsPart(
                        seq = cursor.getInt(1),
                        ct = ct,
                        name = cursor.getString(3),
                        chset = cursor.getString(4),
                        cid = cursor.getString(5),
                        cl = cursor.getString(6),
                        text = cursor.getString(7),
                    ),
                )
                files.add(file)
            }
        } ?: throw IOException("mms parts unavailable")
    }

    private fun copy_part(part_id: Long, target: File): String? {
        val input = try {
            resolver.openInputStream(ContentUris.withAppendedId(part_uri, part_id))
        } catch (e: FileNotFoundException) {
            SafeLog.w("recycle part unreadable", e)
            null
        } ?: return null
        input.use { source ->
            FileOutputStream(target).use {
                source.copyTo(it)
                it.fd.sync()
            }
        }
        return target.name
    }

    private fun write_snapshot(folder: File, snapshot: RecycleSnapshot) {
        val temp = File(folder, "$snapshot_file.tmp")
        FileOutputStream(temp).use { out ->
            out.write(json.encodeToString(RecycleSnapshot.serializer(), snapshot).toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (!temp.renameTo(File(folder, snapshot_file))) throw IOException("recycle snapshot not saved")
    }

    private fun read_snapshot(folder: File): RecycleSnapshot? = try {
        val file = File(folder, snapshot_file)
        if (!file.isFile) null else json.decodeFromString(RecycleSnapshot.serializer(), file.readText())
    } catch (e: IOException) {
        SafeLog.w("recycle snapshot unreadable", e)
        null
    } catch (e: SerializationException) {
        SafeLog.w("recycle snapshot invalid", e)
        null
    } catch (e: IllegalArgumentException) {
        SafeLog.w("recycle snapshot invalid", e)
        null
    }

    private fun sms_exists(sms: BackupSms): Boolean =
        repository.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID),
            "${Telephony.Sms.ADDRESS}=? AND ${Telephony.Sms.DATE}=? AND ${Telephony.Sms.BODY}=?",
            arrayOf(sms.address, sms.date.toString(), sms.body),
            null,
        ) { it.count > 0 } ?: throw IOException("sms lookup unavailable")

    private fun mms_exists(mms: BackupMms): Boolean {
        val seconds = (mms.date / 1000L).toString()
        val message_id = mms.m_id
        val transaction_id = mms.tr_id
        val (selection, args) = when {
            !message_id.isNullOrEmpty() -> "${Telephony.Mms.MESSAGE_ID}=?" to arrayOf(message_id)
            !transaction_id.isNullOrEmpty() -> "${Telephony.Mms.TRANSACTION_ID}=? AND ${Telephony.Mms.DATE}=?" to arrayOf(transaction_id, seconds)
            else -> "${Telephony.Mms.DATE}=? AND ${Telephony.Mms.MESSAGE_BOX}=?" to arrayOf(seconds, mms.msg_box.toString())
        }
        return repository.query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID), selection, args, null) { it.count > 0 }
            ?: throw IOException("mms lookup unavailable")
    }

    private fun insert_sms(sms: BackupSms): Uri {
        val values = ContentValues().apply {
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
        return resolver.insert(Telephony.Sms.CONTENT_URI, values) ?: throw IOException("sms restore rejected")
    }

    private fun insert_mms(item: RecycleMms, folder: File, inserted: MutableList<Uri>): Long {
        val mms = item.mms
        val others = if (mms.msg_box == Telephony.Mms.MESSAGE_BOX_INBOX) {
            inbox_participants(mms.addrs)
        } else {
            mms.addrs
                .filter { it.type != addr_type_from }
                .map { normalize_address(it.address) }
                .filter { it.isNotEmpty() }
        }
        val thread_id = repository.get_or_create_thread_id(others) ?: throw IOException("mms thread unavailable")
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
        val uri = resolver.insert(Telephony.Mms.CONTENT_URI, values) ?: throw IOException("mms restore rejected")
        inserted.add(uri)
        val mms_id = ContentUris.parseId(uri)
        mms.parts.forEachIndexed { index, part -> insert_part(mms_id, part, item.part_files.getOrNull(index), folder) }
        mms.addrs.forEach { addr -> insert_addr(mms_id, addr) }
        return thread_id
    }

    private fun inbox_participants(addrs: List<BackupMmsAddr>): List<String> {
        fun of_type(type: Int): List<String> =
            addrs.filter { it.type == type }.map { normalize_address(it.address) }.filter { it.isNotEmpty() }
        val participants = LinkedHashSet<String>()
        participants.addAll(of_type(addr_type_from))
        participants.addAll(inbound_mms_others(of_type(addr_type_to), of_type(addr_type_cc), repository.self_numbers(), of_type(addr_type_from).firstOrNull()))
        return participants.toList()
    }

    private fun insert_part(mms_id: Long, part: BackupMmsPart, file_name: String?, folder: File) {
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
        val uri = resolver.insert(Uri.parse("content://mms/$mms_id/part"), values) ?: throw IOException("part restore rejected")
        if (file_name == null) return
        if (!RecycleRules.is_valid_part_file(file_name)) throw IOException("part file name invalid")
        val source = File(folder, file_name)
        if (!source.isFile) throw IOException("part file missing")
        val output = resolver.openOutputStream(uri) ?: throw IOException("part output unavailable")
        output.use { target -> source.inputStream().use { it.copyTo(target) } }
    }

    private fun insert_addr(mms_id: Long, addr: BackupMmsAddr) {
        val values = ContentValues().apply {
            put("msg_id", mms_id)
            put("address", addr.address)
            put("type", addr.type)
            put("charset", addr.charset)
        }
        resolver.insert(Uri.parse("content://mms/$mms_id/addr"), values) ?: throw IOException("address restore rejected")
    }

    private fun rollback(inserted: List<Uri>) {
        inserted.asReversed().forEach { uri ->
            try {
                resolver.delete(uri, null, null)
            } catch (e: SecurityException) {
                SafeLog.w("recycle rollback denied", e)
            } catch (e: RuntimeException) {
                SafeLog.w("recycle rollback failed", e)
            }
        }
    }

    private fun remove_entry(id: String) {
        if (!RecycleRules.is_valid_id(id)) return
        guarded(Unit) { dao.delete(id) }
        File(root, id).deleteRecursively()
    }

    private fun sweep_orphans(now: Long) {
        val folders = root.listFiles()?.filter { it.isDirectory }?.associate { it.name to it.lastModified() } ?: return
        val known = guarded(null) { dao.ids().toSet() } ?: return
        RecycleRules.orphan_folders(folders, known, now).forEach { name -> File(root, name).deleteRecursively() }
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

    private inline fun <T> guarded(fallback: T, block: () -> T): T = try {
        block()
    } catch (e: RuntimeException) {
        SafeLog.w("recycle store failed", e)
        fallback
    }

    companion object {
        const val folder_name = "recycle_bin"
        const val delete_chunk = 500
        const val snapshot_file = "snapshot.json"
        const val kind_thread = "thread"
        const val kind_message = "message"
        const val notification_ind = 130
        const val addr_type_from = 137
        const val addr_type_to = 151
        const val addr_type_cc = 130
        const val insert_address_token = "insert-address-token"
        const val text_plain = "text/plain"
        const val smil = "application/smil"
        private val sms_projection = arrayOf(
            Telephony.Sms._ID, Telephony.Sms.PROTOCOL, Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.TYPE,
            Telephony.Sms.SUBJECT, Telephony.Sms.BODY, Telephony.Sms.SERVICE_CENTER, Telephony.Sms.READ, Telephony.Sms.STATUS,
            Telephony.Sms.LOCKED, Telephony.Sms.DATE_SENT, Telephony.Sms.SUBSCRIPTION_ID, Telephony.Sms.THREAD_ID,
        )
        private val mms_projection = arrayOf(
            Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.DATE_SENT, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_TYPE,
            Telephony.Mms.MESSAGE_ID, Telephony.Mms.SUBJECT, Telephony.Mms.CONTENT_TYPE, Telephony.Mms.READ, Telephony.Mms.SUBSCRIPTION_ID,
            Telephony.Mms.TRANSACTION_ID, Telephony.Mms.TEXT_ONLY, Telephony.Mms.THREAD_ID,
        )
    }
}
