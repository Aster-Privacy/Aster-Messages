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

package org.astermail.messages.sms.search

import android.net.Uri
import android.provider.Telephony
import android.util.Patterns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.model.message_key
import org.astermail.messages.sms.util.OtpDetector
import org.astermail.messages.sms.util.SafeLog
import java.util.concurrent.ConcurrentHashMap

class IndexEntry(
    val id: Long,
    val thread_id: Long,
    val date: Long,
    val folded: String,
    val bits: Int,
    val address: String?,
) {
    val is_mms: Boolean
        get() = (bits and SearchIndex.bit_mms) != 0
    val outgoing: Boolean
        get() = (bits and SearchIndex.bit_outgoing) != 0

    val key: String
        get() = message_key(id, is_mms)

    fun has(bit: Int): Boolean = (bits and bit) != 0
}

class IndexSnapshot(
    val entries: Array<IndexEntry>,
    val max_sms: Long,
    val max_mms: Long,
)

class SearchIndex(private val repository: SmsRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    @Volatile
    var snapshot: IndexSnapshot? = null
        private set

    @Volatile
    private var stale = false

    @Volatile
    private var failed = false

    @Volatile
    private var built_at = 0L
    private var job: Job? = null
    private val tombstones = ConcurrentHashMap<String, Long>()

    val ready: Boolean
        get() = snapshot != null

    fun warm() {
        if (snapshot != null && !stale) return
        launch_update()
    }

    fun mark_changed() {
        if (snapshot == null) return
        stale = true
        launch_update()
    }

    fun forget(keys: Collection<String>, now: Long = System.currentTimeMillis()) {
        if (keys.isEmpty()) return
        keys.forEach { tombstones[it] = now }
        val current = snapshot ?: return
        val gone = keys.toHashSet()
        val kept = current.entries.filter { it.key !in gone }
        if (kept.size != current.entries.size) {
            snapshot = IndexSnapshot(kept.toTypedArray(), current.max_sms, current.max_mms)
            _version.value = _version.value + 1
        }
        stale = true
        launch_update()
    }

    @Synchronized
    private fun launch_update() {
        if (job?.isActive == true) return
        job = scope.launch {
            lock.withLock {
                while (true) {
                    val current = snapshot
                    if (current != null && !stale) break
                    stale = false
                    val now = System.currentTimeMillis()
                    val base = if (current != null && now - built_at > full_rebuild_ms) null else current
                    val next = runCatching { build(base) }.getOrNull()
                    if (next != null && base == null) tombstones.entries.removeIf { it.value < now }
                    if (next == null) {
                        if (current == null) {
                            failed = true
                            _version.value = _version.value + 1
                        }
                        break
                    }
                    failed = false
                    if (base == null) built_at = now
                    snapshot = next
                    _version.value = _version.value + 1
                }
            }
        }
    }

    suspend fun await(): IndexSnapshot {
        snapshot?.let { return it }
        val started = _version.value
        warm()
        version.first { snapshot != null || (failed && it != started) }
        return snapshot ?: IndexSnapshot(emptyArray(), 0L, 0L)
    }

    private fun build(previous: IndexSnapshot?): IndexSnapshot {
        val after_sms = previous?.max_sms ?: 0L
        val after_mms = previous?.max_mms ?: 0L
        val reload_mms = (after_mms - mms_reload_window).coerceAtLeast(0L)
        val reload_sms = (after_sms - sms_reload_window).coerceAtLeast(0L)
        val fresh = ArrayList<IndexEntry>()
        var max_sms = if (previous == null) 0L else reload_sms
        var max_mms = after_mms
        load_sms(if (previous == null) 0L else reload_sms) { entry ->
            fresh.add(entry)
            if (entry.id > max_sms) max_sms = entry.id
        }
        load_mms(if (previous == null) 0L else reload_mms) { entry ->
            fresh.add(entry)
            if (entry.id > max_mms) max_mms = entry.id
        }
        val old = previous?.entries ?: emptyArray()
        val merged = ArrayList<IndexEntry>(old.size + fresh.size)
        old.forEach { if (it.id <= (if (it.is_mms) reload_mms else reload_sms) && !tombstones.containsKey(it.key)) merged.add(it) }
        if (previous != null) fresh.forEach { if (!tombstones.containsKey(it.key)) merged.add(it) } else merged.addAll(fresh)
        merged.sortByDescending { it.date }
        val capped = if (merged.size > max_entries) merged.subList(0, max_entries) else merged
        return IndexSnapshot(capped.toTypedArray(), max_sms, max_mms)
    }

    private fun load_sms(after: Long, sink: (IndexEntry) -> Unit) {
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.DATE,
            Telephony.Sms.BODY,
            Telephony.Sms.TYPE,
            Telephony.Sms.ADDRESS,
        )
        val selection = "${Telephony.Sms.TYPE}!=${Telephony.Sms.MESSAGE_TYPE_DRAFT} AND ${Telephony.Sms._ID}>?"
        repository.query(Telephony.Sms.CONTENT_URI, projection, selection, arrayOf(after.toString()), "${Telephony.Sms._ID} DESC") { cursor ->
            var count = 0
            while (count < max_entries && cursor.moveToNext()) {
                val body = cursor.getString(3).orEmpty().take(max_index_chars)
                val type = cursor.getInt(4)
                var bits = text_bits(body)
                if (type != Telephony.Sms.MESSAGE_TYPE_INBOX) bits = bits or bit_outgoing
                sink(IndexEntry(cursor.getLong(0), cursor.getLong(1), cursor.getLong(2), index_text(body), bits, cursor.getString(5)))
                count++
            }
        }
    }

    private fun load_mms(after: Long, sink: (IndexEntry) -> Unit) {
        val texts = HashMap<Long, StringBuilder>()
        val media = HashMap<Long, Int>()
        repository.query(Uri.parse("content://mms/part"), arrayOf("mid", "ct", "text"), "mid>?", arrayOf(after.toString()), null) { cursor ->
            while (cursor.moveToNext()) {
                val mid = cursor.getLong(0)
                val ct = cursor.getString(1).orEmpty().lowercase()
                when {
                    ct == "text/plain" -> {
                        val builder = texts[mid]
                        if (builder == null || builder.length < max_index_chars) {
                            val text = cursor.getString(2).orEmpty()
                            if (text.isNotEmpty()) append_part(texts.getOrPut(mid) { StringBuilder() }, text)
                        }
                    }
                    ct.startsWith("image/") -> media[mid] = (media[mid] ?: 0) or bit_photo
                    ct.startsWith("video/") -> media[mid] = (media[mid] ?: 0) or bit_video
                }
            }
        }
        val projection = arrayOf(Telephony.Mms._ID, Telephony.Mms.THREAD_ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX)
        val selection = "${Telephony.Mms.MESSAGE_BOX}!=${Telephony.Mms.MESSAGE_BOX_DRAFTS} AND ${Telephony.Mms._ID}>?"
        repository.query(Telephony.Mms.CONTENT_URI, projection, selection, arrayOf(after.toString()), "${Telephony.Mms._ID} DESC") { cursor ->
            var count = 0
            while (count < max_entries && cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val body = texts[id]?.toString().orEmpty()
                var bits = text_bits(body) or bit_mms or (media[id] ?: 0)
                if (cursor.getInt(3) != Telephony.Mms.MESSAGE_BOX_INBOX) bits = bits or bit_outgoing
                sink(IndexEntry(id, cursor.getLong(1), cursor.getLong(2) * 1000L, index_text(body), bits, null))
                count++
            }
        }
    }

    companion object {
        const val bit_mms = 1
        const val bit_outgoing = 2
        const val bit_link = 4
        const val bit_place = 8
        const val bit_code = 16
        const val bit_photo = 32
        const val bit_video = 64
        const val max_entries = 200_000
        const val max_index_chars = 16_384
        const val max_bits_chars = 8_192
        const val max_link_chars = 2_048
        private const val max_place_suffix = 32
        private const val min_code_digits = 4
        private const val mms_reload_window = 20L
        private const val sms_reload_window = 50L
        private const val full_rebuild_ms = 15 * 60 * 1000L

        private val place_pattern = Regex(
            """(?i)(geo:-?\d|maps\.google\.|google\.[a-z.]{1,$max_place_suffix}/maps|maps\.app\.goo\.gl|goo\.gl/maps|maps\.apple\.com|openstreetmap\.org|osm\.org|waze\.com|bing\.com/maps|wego\.here\.com|plus\.codes|what3words\.com|w3w\.co|///[a-z]+\.[a-z]+\.[a-z]+)""",
        )
        private val scheme_link_pattern = Regex("""(?i)\bhttps?://[a-z0-9-]+\.[a-z0-9]""")
        private val coordinate_pattern = Regex("""(?<![\d.])-?(?:[1-8]?\d|90)\.\d{3,},\s*-?(?:1[0-7]\d|[1-9]?\d|180)\.\d{3,}(?![\d.])""")
        private val street_pattern = Regex(
            """(?i)\b\d{1,5}[a-z]?\s+(?:[\p{L}'.-]+\s+){0,4}(?:st|street|ave|avenue|rd|road|blvd|boulevard|dr|drive|ln|lane|way|ct|court|pl|place|hwy|highway|pkwy|parkway|ter|terrace|cir|circle|sq|square|plaza|trail|trl)\b\.?""",
        )
        private val unit_pattern = Regex("""(?i)\b(?:suite|ste|apt|apartment|unit|floor|fl|room|rm)\.?\s*#?\d+[a-z]?\b""")

        internal fun append_part(builder: StringBuilder, text: String) {
            if (builder.isNotEmpty()) builder.append(' ')
            val room = max_index_chars - builder.length
            if (room > 0) builder.append(text, 0, minOf(text.length, room))
        }

        internal fun index_text(body: String): String = SearchText.fold(body.take(max_index_chars))

        fun contains_link(body: String): Boolean {
            val text = body.take(max_link_chars)
            if (text.isBlank() || !text.contains('.')) return false
            if (scheme_link_pattern.containsMatchIn(text)) return true
            return guarded { Patterns.WEB_URL.matcher(text).find() }
        }

        fun contains_place(full_body: String): Boolean {
            val body = full_body.take(max_bits_chars)
            if (body.isBlank()) return false
            return guarded {
                when {
                    place_pattern.containsMatchIn(body) -> true
                    body.none { it.isDigit() } -> false
                    else -> coordinate_pattern.containsMatchIn(body) || street_pattern.containsMatchIn(body) || unit_pattern.containsMatchIn(body)
                }
            }
        }

        private inline fun guarded(check: () -> Boolean): Boolean = try {
            check()
        } catch (e: RuntimeException) {
            SafeLog.w("search text check failed")
            false
        } catch (e: StackOverflowError) {
            SafeLog.w("search text check overflowed")
            false
        }

        fun text_bits(full_body: String): Int {
            val body = full_body.take(max_bits_chars)
            if (body.isBlank()) return 0
            var bits = 0
            if (contains_link(body)) bits = bits or bit_link
            if (contains_place(body)) bits = bits or bit_place
            if (body.count { it.isDigit() } >= min_code_digits && guarded { OtpDetector.is_otp(body) }) bits = bits or bit_code
            return bits
        }
    }
}
