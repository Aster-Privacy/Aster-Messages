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

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.BlockedNumberContract
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.settings.ParityPrefs
import org.astermail.messages.sms.contacts.has_contacts_permission
import org.astermail.messages.sms.contacts.lookup_contact
import org.astermail.messages.sms.local.BlockedAddressDao
import org.astermail.messages.sms.local.BlockedAddressEntity
import org.astermail.messages.sms.mms.MmsStore
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.addresses_match
import org.astermail.messages.sms.util.current_match_region
import org.astermail.messages.sms.util.is_short_code
import org.astermail.messages.sms.util.normalize_address
import org.astermail.messages.sms.util.to_e164

data class BlockedAddress(val address: String, val reason: String, val created_at: Long)

class BlockRepository(
    private val context: Context,
    private val dao: BlockedAddressDao,
) {
    init {
        SpamStore.init(context)
    }

    private val write_lock = Mutex()

    private val shared_flow: Flow<List<BlockedAddress>> = dao.flow()
        .map { rows -> rows.map { BlockedAddress(it.address, it.reason, it.created_at) } }
        .distinctUntilChanged()

    fun flow(): Flow<List<BlockedAddress>> = shared_flow

    suspend fun contains(address: String): Boolean = withContext(Dispatchers.IO) {
        val normalized = block_key(address)
        normalized.isNotEmpty() && dao.all().any { matches(it.address, normalized) }
    }

    suspend fun block(address: String, reason: String = "user"): Boolean = withContext(Dispatchers.IO) {
        val stored = storage_key(address)
        if (stored.isEmpty()) return@withContext false
        write_lock.withLock {
            val existing = dao.all().filter { matches(it.address, stored) }
            if (existing.isNotEmpty()) {
                system_block(existing.first().address)
                return@withLock false
            }
            dao.upsert(BlockedAddressEntity(stored, reason, System.currentTimeMillis()))
            system_block(stored)
            SafeLog.d("blocked ${SafeLog.redact_address(stored)}")
            true
        }
    }

    suspend fun unblock(address: String): Int = withContext(Dispatchers.IO) {
        val normalized = block_key(address)
        if (normalized.isEmpty()) return@withContext 0
        write_lock.withLock {
            val matches = dao.all().filter { matches(it.address, normalized) }
            matches.forEach {
                dao.delete(it)
                system_unblock(it.address)
            }
            system_unblock(normalized)
            SafeLog.d("unblocked ${matches.size} entries")
            matches.size
        }
    }

    suspend fun is_blocked(address: String): Boolean = is_blocked_incoming(address, null)

    suspend fun is_blocked_incoming(address: String, body: String?): Boolean = withContext(Dispatchers.IO) {
        val normalized = block_key(address)
        val listed = normalized.isNotEmpty() && dao.all().any { matches(it.address, normalized) }
        val settings = SpamStore.snapshot(context)
        IncomingBlockRules.blocked(
            normalized = normalized,
            listed = { listed },
            not_spam = { settings.is_not_spam(normalized) },
            body_blocked = { ParityPrefs.blocks_body(context, body) },
            pattern_blocked = { settings.pattern_blocks(normalized) },
            block_unknown = { settings.block_unknown },
            plain_code = { body != null && SpamScorer.is_plain_code(body) },
            unknown = { is_unknown_number(normalized) },
        )
    }

    fun syncs_with_system(): Boolean = can_use_system()

    fun blocks_body(body: String?): Boolean = ParityPrefs.blocks_body(context, body)

    private fun is_unknown_number(normalized: String): Boolean {
        if (normalized.none { it.isDigit() } || normalized.any { it.isLetter() } || is_short_code(normalized)) return false
        if (!has_contacts_permission(context)) return false
        if (lookup_contact(context, normalized) != null) return false
        return !has_sent_to(normalized)
    }

    private fun has_sent_to(normalized: String): Boolean = try {
        val digits = normalized.filter { it.isDigit() }
        if (digits.length < 7) {
            false
        } else {
            val tail = "%${digits.takeLast(sent_lookup_tail)}"
            has_sent_sms(normalized, tail) || has_sent_mms(normalized, tail)
        }
    } catch (e: SecurityException) {
        SafeLog.w("sent lookup denied", e)
        true
    } catch (e: Exception) {
        SafeLog.w("sent lookup failed", e)
        true
    }

    private fun has_sent_sms(normalized: String, tail: String): Boolean {
        val sent_types = "${Telephony.Sms.MESSAGE_TYPE_SENT},${Telephony.Sms.MESSAGE_TYPE_OUTBOX},${Telephony.Sms.MESSAGE_TYPE_FAILED},${Telephony.Sms.MESSAGE_TYPE_QUEUED}"
        return context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS),
            "${Telephony.Sms.TYPE} IN ($sent_types) AND ${Telephony.Sms.ADDRESS} LIKE ?",
            arrayOf(tail),
            null,
        )?.use { cursor ->
            var found = false
            while (!found && cursor.moveToNext()) {
                val sent = cursor.getString(0)
                if (sent != null && addresses_match(sent, normalized)) found = true
            }
            found
        } ?: false
    }

    private fun has_sent_mms(normalized: String, tail: String): Boolean {
        val recipient_ids = context.contentResolver.query(
            canonical_addresses_uri,
            arrayOf(Telephony.CanonicalAddressesColumns.ADDRESS, "_id"),
            "${Telephony.CanonicalAddressesColumns.ADDRESS} LIKE ?",
            arrayOf(tail),
            null,
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val address = cursor.getString(0)
                    if (address != null && addresses_match(address, normalized)) add(cursor.getLong(1).toString())
                }
            }
        }.orEmpty()
        if (recipient_ids.isEmpty()) return false
        val placeholders = recipient_ids.joinToString(",") { "?" }
        val thread_ids = context.contentResolver.query(
            simple_threads_uri,
            arrayOf(Telephony.Threads._ID),
            "${Telephony.Threads.RECIPIENT_IDS} IN ($placeholders)",
            recipient_ids.toTypedArray(),
            null,
        )?.use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getLong(0)) }
        }.orEmpty()
        if (thread_ids.isEmpty()) return false
        val boxes = "${Telephony.Mms.MESSAGE_BOX_SENT},${Telephony.Mms.MESSAGE_BOX_OUTBOX},${MmsStore.box_failed}"
        return context.contentResolver.query(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID),
            "${Telephony.Mms.MESSAGE_BOX} IN ($boxes) AND ${Telephony.Mms.THREAD_ID} IN (${thread_ids.joinToString(",")})",
            null,
            null,
        )?.use { it.moveToFirst() } ?: false
    }

    suspend fun blocked_addresses(): List<String> = withContext(Dispatchers.IO) { dao.all().map { it.address } }

    suspend fun import_system_blocks() = withContext(Dispatchers.IO) {
        if (!can_use_system()) return@withContext
        val numbers = system_blocked_numbers()
        if (numbers.isEmpty()) return@withContext
        write_lock.withLock {
            val known = dao.all().map { it.address }.toMutableList()
            var imported = 0
            numbers.forEach { number ->
                val key = storage_key(number)
                if (key.isEmpty() || known.any { matches(it, key) }) return@forEach
                dao.upsert(BlockedAddressEntity(key, "system", System.currentTimeMillis()))
                known.add(key)
                imported++
            }
            if (imported > 0) SafeLog.d("imported $imported system blocks")
        }
    }

    private fun system_blocked_numbers(): List<String> = try {
        val projection = arrayOf(
            BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER,
            BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER,
        )
        context.contentResolver.query(BlockedNumberContract.BlockedNumbers.CONTENT_URI, projection, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val e164 = cursor.getString(1)
                    val original = cursor.getString(0)
                    val number = if (!e164.isNullOrBlank()) e164 else original
                    if (!number.isNullOrBlank()) add(number)
                }
            }
        } ?: emptyList()
    } catch (e: SecurityException) {
        SafeLog.w("system block list denied", e)
        emptyList()
    } catch (e: UnsupportedOperationException) {
        SafeLog.w("system block list unsupported", e)
        emptyList()
    }

    fun matches(stored: String, candidate: String): Boolean {
        if (addresses_match(stored, candidate)) return true
        val key = storage_key(stored)
        return key.isNotEmpty() && key == storage_key(candidate)
    }

    private fun storage_key(address: String): String = block_storage_key(address)

    private companion object {
        const val sent_lookup_tail = 4
        val canonical_addresses_uri: Uri = Uri.parse("content://mms-sms/canonical-addresses")
        val simple_threads_uri: Uri = Telephony.Threads.CONTENT_URI.buildUpon().appendQueryParameter("simple", "true").build()
    }

    private fun can_use_system(): Boolean = try {
        BlockedNumberContract.canCurrentUserBlockNumbers(context)
    } catch (e: SecurityException) {
        SafeLog.w("system block check denied", e)
        false
    }

    private fun system_block(address: String) {
        if (!can_use_system()) return
        try {
            val values = ContentValues().apply {
                put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, address)
                if (address.startsWith("+")) put(BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER, address)
            }
            context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, values)
        } catch (e: SecurityException) {
            SafeLog.w("system block denied", e)
        } catch (e: IllegalArgumentException) {
            SafeLog.w("system block rejected", e)
        } catch (e: UnsupportedOperationException) {
            SafeLog.w("system block unsupported", e)
        }
    }

    private fun system_unblock(address: String) {
        if (!can_use_system()) return
        try {
            val projection = arrayOf(
                BlockedNumberContract.BlockedNumbers.COLUMN_ID,
                BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER,
                BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER,
            )
            val ids = context.contentResolver.query(BlockedNumberContract.BlockedNumbers.CONTENT_URI, projection, null, null, null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val candidates = listOfNotNull(cursor.getString(1), cursor.getString(2)).filter { it.isNotBlank() }
                        if (candidates.any { matches(it, address) }) add(cursor.getLong(0))
                    }
                }
            }.orEmpty()
            ids.forEach { id ->
                context.contentResolver.delete(
                    BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                    "${BlockedNumberContract.BlockedNumbers.COLUMN_ID}=?",
                    arrayOf(id.toString()),
                )
            }
            if (ids.isEmpty()) BlockedNumberContract.unblock(context, address)
        } catch (e: SecurityException) {
            SafeLog.w("system unblock denied", e)
        } catch (e: IllegalArgumentException) {
            SafeLog.w("system unblock rejected", e)
        } catch (e: UnsupportedOperationException) {
            SafeLog.w("system unblock unsupported", e)
        }
    }
}

fun block_key(address: String): String = normalize_address(address).ifEmpty { symbol_sender_key(address) }

fun block_storage_key(address: String, country_iso: String = current_match_region()): String {
    val normalized = block_key(address)
    return to_e164(normalized, country_iso) ?: normalized
}

object IncomingBlockRules {
    fun blocked(
        normalized: String,
        listed: () -> Boolean,
        not_spam: () -> Boolean,
        body_blocked: () -> Boolean,
        pattern_blocked: () -> Boolean,
        block_unknown: () -> Boolean,
        plain_code: () -> Boolean,
        unknown: () -> Boolean,
    ): Boolean {
        if (normalized.isEmpty()) return body_blocked()
        if (listed()) return true
        if (not_spam()) return false
        if (body_blocked()) return true
        if (pattern_blocked()) return true
        if (!block_unknown()) return false
        if (plain_code()) return false
        return unknown()
    }
}
