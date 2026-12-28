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

import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.contacts.hides_number
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.util.comparison_key
import org.astermail.messages.sms.util.dialable_part
import org.astermail.messages.sms.util.format_for_display
import org.astermail.messages.sms.util.strip_bidi
import java.util.PriorityQueue

enum class search_filter { unread, unknown, photos, videos, links, places, codes }

enum class media_kind { none, photo, video }

@Immutable
data class ConversationHit(
    val thread_id: Long,
    val title: String,
    val subtitle: String,
    val subtitle_is_number: Boolean,
    val date: Long,
    val avatar_key: String,
    val photo_uri: String?,
    val is_group: Boolean,
    val member_names: List<String>,
    val unread_count: Int,
    val flagged: Boolean = false,
    val matched_number: String? = null,
)

@Immutable
data class MessageHit(
    val thread_id: Long,
    val message_id: Long,
    val is_mms: Boolean,
    val title: String,
    val sender: String?,
    val outgoing: Boolean,
    val snippet: String,
    val date: Long,
    val avatar_key: String,
    val photo_uri: String?,
    val is_group: Boolean,
    val member_names: List<String>,
    val media: media_kind,
    val flagged: Boolean = false,
) {
    val key: String
        get() = if (is_mms) "mms:$message_id" else "sms:$message_id"
}

@Immutable
data class PersonHit(
    val name: String,
    val address: String,
    val display_number: String,
    val photo_uri: String?,
)

@Immutable
data class MessagePage(
    val hits: List<MessageHit>,
    val total: Int,
    val complete: Boolean,
)

internal fun is_flagged(conversation: Conversation, flagged: Set<Long>): Boolean =
    conversation.blocked || conversation.thread_id in flagged

internal fun recent_pool(threads: List<Conversation>, limit: Int, flagged: Set<Long> = emptySet()): List<Conversation> =
    threads.asSequence().filter { !it.archived && !is_flagged(it, flagged) }.sortedByDescending { it.date }.take(limit).toList()

class SearchRepository(
    private val repository: SmsRepository,
    private val contacts: ContactResolver,
    private val title_overrides: () -> Map<Long, String> = { emptyMap() },
    private val flagged_threads: suspend () -> Set<Long> = { emptySet() },
    private val hide_numbers: suspend () -> Boolean = { false },
) {
    private val index = SearchIndex(repository)
    private val thread_lock = Any()
    private var thread_cache: List<Conversation>? = null

    val index_version: StateFlow<Int>
        get() = index.version

    init {
        contacts.add_listener { invalidate() }
    }

    fun warm() {
        index.warm()
    }

    fun invalidate() {
        synchronized(thread_lock) { thread_cache = null }
    }

    fun on_messages_changed() {
        invalidate()
        index.mark_changed()
    }

    fun forget_messages(keys: Collection<String>) {
        invalidate()
        index.forget(keys)
    }

    private fun threads(): List<Conversation> {
        val list = synchronized(thread_lock) { thread_cache } ?: repository.conversations(include_archived = true).also { loaded ->
            synchronized(thread_lock) { thread_cache = loaded }
        }
        val titles = title_overrides()
        if (titles.isEmpty()) return list
        return list.map { conversation -> titles[conversation.thread_id]?.let { conversation.copy(title = it) } ?: conversation }
    }

    private fun thread_map(): Map<Long, Conversation> = threads().associateBy { it.thread_id }

    private fun display_title(conversation: Conversation): String =
        conversation.title.ifEmpty { conversation.recipients.joinToString(", ") { format_for_display(it) } }

    private fun avatar_key(conversation: Conversation): String =
        conversation.recipients.firstOrNull().orEmpty().ifEmpty { conversation.title }

    internal fun conversation_hit(conversation: Conversation, query: SearchQuery?, flagged: Set<Long> = emptySet(), hide: Boolean = false): ConversationHit {
        val title = strip_bidi(display_title(conversation))
        val number = query?.digits?.let { digits ->
            conversation.recipients.firstOrNull { PhoneMatch.score(it, digits) > 0 }
        }
        val shown = if (query != null && number != null && SearchRanking.name_score(title, query.terms) == 0) number else null
        val visible = shown?.takeUnless { hide && hides_number(hide, contacts.lookup(it)?.display_name) }
        val subtitle = if (visible != null) format_for_display(visible) else strip_bidi(conversation.snippet).replace('\n', ' ')
        return ConversationHit(
            thread_id = conversation.thread_id,
            title = title,
            subtitle = subtitle,
            subtitle_is_number = visible != null,
            matched_number = shown,
            date = conversation.date,
            avatar_key = avatar_key(conversation),
            photo_uri = conversation.photo_uri,
            is_group = conversation.is_group,
            member_names = conversation.member_names,
            unread_count = conversation.unread_count,
            flagged = is_flagged(conversation, flagged),
        )
    }

    private fun matches_filter(conversation: Conversation, filter: search_filter?): Boolean = when (filter) {
        search_filter.unread -> conversation.unread_count > 0
        search_filter.unknown -> !conversation.is_known_contact
        else -> true
    }

    suspend fun recent_conversations(limit: Int): List<ConversationHit> = withContext(Dispatchers.IO) {
        recent_pool(threads(), limit, flagged_threads()).map { conversation_hit(it, null) }
    }

    suspend fun conversations(query: SearchQuery, filter: search_filter?, now: Long = System.currentTimeMillis()): List<ConversationHit> =
        withContext(Dispatchers.IO) {
            val pool = threads().filter { matches_filter(it, filter) }
            if (query.is_empty) {
                if (filter != search_filter.unread && filter != search_filter.unknown) return@withContext emptyList()
                val flagged = flagged_threads()
                return@withContext pool.sortedByDescending { it.date }.map { conversation_hit(it, null, flagged) }
            }
            ensureActive()
            val exact = rank_conversations(pool, query, now, fuzzy = false)
            val ranked = if (exact.size < fuzzy_threshold && query.terms.any { it.length >= fuzzy_min_length }) {
                val seen = exact.mapTo(HashSet()) { it.first.thread_id }
                exact + rank_conversations(pool.filter { it.thread_id !in seen }, query, now, fuzzy = true)
            } else {
                exact
            }
            if (ranked.isEmpty()) return@withContext emptyList()
            val flagged = flagged_threads()
            val hide = hide_numbers()
            ranked.map { conversation_hit(it.first, query, flagged, hide) }
        }

    private fun rank_conversations(pool: List<Conversation>, query: SearchQuery, now: Long, fuzzy: Boolean): List<Pair<Conversation, Double>> =
        pool.mapNotNull { conversation ->
            val names = if (conversation.is_group) conversation.member_names else emptyList()
            val score = SearchRanking.conversation_score(
                title = display_title(conversation),
                member_names = names,
                addresses = conversation.recipients,
                query = query,
                date = conversation.date,
                message_count = conversation.message_count,
                now = now,
                fuzzy = fuzzy,
            )
            if (score > 0.0) conversation to score else null
        }.sortedByDescending { it.second }

    suspend fun people(query: SearchQuery, limit: Int = people_limit): List<PersonHit> = withContext(Dispatchers.IO) {
        if (query.is_empty || !contacts.has_permission()) return@withContext emptyList()
        val one_to_one = threads().filter { !it.is_group }.flatMapTo(HashSet()) { conversation -> conversation.recipients.map { comparison_key(it) } }
        val found = LinkedHashMap<String, Pair<PersonHit, Int>>()
        val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(query.text))
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
        )
        repository.query(uri, projection, null, null, null) { cursor ->
            var read = 0
            while (read < people_scan && cursor.moveToNext()) {
                read++
                val name = cursor.getString(0).orEmpty()
                val number = dialable_part(cursor.getString(1).orEmpty())
                if (name.isBlank() || number.isBlank()) continue
                if (comparison_key(number) in one_to_one) continue
                val score = maxOf(SearchRanking.name_score(name, query.terms), SearchRanking.phone_score(number, query.digits))
                if (score <= 0) continue
                val key = person_dedupe_key(name, number)
                val existing = found[key]
                if (existing == null || existing.second < score) {
                    found[key] = PersonHit(name, number, format_for_display(number), cursor.getString(2)) to score
                }
            }
        }
        found.values.sortedByDescending { it.second }.distinctBy { person_dedupe_key(it.first.name, it.first.address) }
            .take(limit).map { it.first }
    }

    private fun filter_bit(filter: search_filter?): Int = when (filter) {
        search_filter.photos -> SearchIndex.bit_photo
        search_filter.videos -> SearchIndex.bit_video
        search_filter.links -> SearchIndex.bit_link
        search_filter.places -> SearchIndex.bit_place
        search_filter.codes -> SearchIndex.bit_code
        else -> 0
    }

    private class Scored(val entry: IndexEntry, val score: Double)

    suspend fun messages(query: SearchQuery, filter: search_filter?, limit: Int = message_limit, now: Long = System.currentTimeMillis()): MessagePage =
        withContext(Dispatchers.Default) {
            val bit = filter_bit(filter)
            if (query.is_empty && bit == 0) return@withContext MessagePage(emptyList(), 0, true)
            index.warm()
            val snapshot = index.snapshot ?: if (bit != 0 || query.is_empty) index.await() else null
            if (snapshot == null) return@withContext fallback(query, filter, now)
            val by_thread = withContext(Dispatchers.IO) { thread_map() }
            val allowed: Set<Long>? = when (filter) {
                search_filter.unread, search_filter.unknown -> by_thread.values.filter { matches_filter(it, filter) }.mapTo(HashSet()) { it.thread_id }
                else -> null
            }
            val heap = PriorityQueue<Scored>(limit + 1, compareBy { it.score })
            var total = 0
            val entries = snapshot.entries
            for (i in entries.indices) {
                if ((i and cancel_mask) == 0) ensureActive()
                val entry = entries[i]
                if (bit != 0 && !entry.has(bit)) continue
                if (allowed != null && entry.thread_id !in allowed) continue
                val score = if (query.is_empty) {
                    entry.date.toDouble()
                } else {
                    if (!SearchRanking.contains_all(entry.folded, query.terms)) continue
                    val count = by_thread[entry.thread_id]?.message_count ?: 0
                    SearchRanking.message_score(entry.folded, query, entry.date, count, now)
                }
                if (score <= 0.0) continue
                total++
                if (heap.size < limit) {
                    heap.add(Scored(entry, score))
                } else if (heap.peek()!!.score < score) {
                    heap.poll()
                    heap.add(Scored(entry, score))
                }
            }
            val ranked = ArrayList<Scored>(heap.size)
            while (heap.isNotEmpty()) ranked.add(heap.poll()!!)
            ranked.reverse()
            val flagged = if (ranked.isEmpty()) emptySet() else flagged_threads()
            val hits = withContext(Dispatchers.IO) { materialize(ranked.map { it.entry }, query, by_thread, flagged) }
            MessagePage(hits, total - (ranked.size - hits.size), true)
        }

    private fun materialize(entries: List<IndexEntry>, query: SearchQuery, by_thread: Map<Long, Conversation>, flagged: Set<Long>): List<MessageHit> {
        if (entries.isEmpty()) return emptyList()
        val sms_ids = entries.filter { !it.is_mms }.map { it.id }
        val mms_ids = entries.filter { it.is_mms }.map { it.id }
        val sms_bodies = sms_bodies(sms_ids)
        val mms_present = mms_existing(mms_ids)
        val mms_texts = mms_texts(mms_ids)
        val names = HashMap<String, String>()
        return entries.mapNotNull { entry ->
            val conversation = by_thread[entry.thread_id] ?: return@mapNotNull null
            val body = if (entry.is_mms) {
                if (entry.id !in mms_present) return@mapNotNull null
                mms_texts[entry.id].orEmpty()
            } else {
                sms_bodies[entry.id] ?: return@mapNotNull null
            }
            val address = when {
                !conversation.is_group || entry.outgoing -> null
                entry.is_mms -> mms_sender(entry.id)
                else -> entry.address
            }
            val sender = if (!address.isNullOrBlank()) {
                names.getOrPut(address) { contacts.lookup(address)?.display_name ?: format_for_display(address) }
            } else {
                null
            }
            MessageHit(
                thread_id = entry.thread_id,
                message_id = entry.id,
                is_mms = entry.is_mms,
                title = display_title(conversation),
                sender = sender,
                outgoing = entry.outgoing,
                snippet = SearchText.snippet_for_terms(body, query.terms, snippet_radius),
                date = entry.date,
                avatar_key = avatar_key(conversation),
                photo_uri = conversation.photo_uri,
                is_group = conversation.is_group,
                member_names = conversation.member_names,
                media = when {
                    entry.has(SearchIndex.bit_video) -> media_kind.video
                    entry.has(SearchIndex.bit_photo) -> media_kind.photo
                    else -> media_kind.none
                },
                flagged = is_flagged(conversation, flagged),
            )
        }
    }

    private fun mms_sender(id: Long): String? =
        repository.query(Uri.parse("content://mms/$id/addr"), arrayOf(Telephony.Mms.Addr.ADDRESS), "${Telephony.Mms.Addr.TYPE}=$pdu_from", null, null) { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.takeIf { it.isNotBlank() && it != insert_address_token }

    private fun sms_bodies(ids: List<Long>): Map<Long, String> {
        val out = HashMap<Long, String>()
        ids.chunked(id_chunk).forEach { chunk ->
            val selection = "${Telephony.Sms._ID} IN (${chunk.joinToString(",")})"
            repository.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.BODY), selection, null, null) { cursor ->
                while (cursor.moveToNext()) out[cursor.getLong(0)] = cursor.getString(1).orEmpty()
            }
        }
        return out
    }

    private fun mms_existing(ids: List<Long>): Set<Long> {
        val out = HashSet<Long>()
        ids.chunked(id_chunk).forEach { chunk ->
            val selection = "${Telephony.Mms._ID} IN (${chunk.joinToString(",")})"
            repository.query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID), selection, null, null) { cursor ->
                while (cursor.moveToNext()) out.add(cursor.getLong(0))
            }
        }
        return out
    }

    private fun mms_texts(ids: List<Long>): Map<Long, String> {
        val out = HashMap<Long, StringBuilder>()
        ids.chunked(id_chunk).forEach { chunk ->
            val selection = "ct='text/plain' AND mid IN (${chunk.joinToString(",")})"
            repository.query(Uri.parse("content://mms/part"), arrayOf("mid", "text"), selection, null, null) { cursor ->
                while (cursor.moveToNext()) {
                    val text = cursor.getString(1).orEmpty()
                    if (text.isEmpty()) continue
                    out.getOrPut(cursor.getLong(0)) { StringBuilder() }.let { if (it.isNotEmpty()) it.append(' '); it.append(text) }
                }
            }
        }
        return out.mapValues { it.value.toString() }
    }

    private suspend fun fallback(query: SearchQuery, filter: search_filter?, now: Long): MessagePage = withContext(Dispatchers.IO) {
        val longest = query.terms.maxByOrNull { it.length } ?: return@withContext MessagePage(emptyList(), 0, false)
        val by_thread = thread_map()
        val allowed = when (filter) {
            search_filter.unread, search_filter.unknown -> by_thread.values.filter { matches_filter(it, filter) }.mapTo(HashSet()) { it.thread_id }
            else -> null
        }
        val entries = LinkedHashMap<Long, IndexEntry>()
        val projection = arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.DATE, Telephony.Sms.BODY, Telephony.Sms.TYPE, Telephony.Sms.ADDRESS)
        val not_draft = "${Telephony.Sms.TYPE}!=${Telephony.Sms.MESSAGE_TYPE_DRAFT}"
        val collect: (Cursor) -> Unit = { cursor ->
            while (cursor.moveToNext()) {
                val body = cursor.getString(3).orEmpty()
                val bits = if (cursor.getInt(4) != Telephony.Sms.MESSAGE_TYPE_INBOX) SearchIndex.bit_outgoing else 0
                val id = cursor.getLong(0)
                entries[id] = IndexEntry(id, cursor.getLong(1), cursor.getLong(2), SearchText.fold(body), bits, cursor.getString(5))
            }
        }
        val selection = "${Telephony.Sms.BODY} LIKE ? ESCAPE '${SearchText.escape_char}' AND $not_draft"
        val order = "${Telephony.Sms.DATE} DESC LIMIT $fallback_limit"
        repository.query(Telephony.Sms.CONTENT_URI, projection, selection, arrayOf(SearchText.like_pattern(longest)), order, collect)
        if (longest.any { it.isLetter() }) repository.query(Telephony.Sms.CONTENT_URI, projection, not_draft, null, order, collect)
        val scored = entries.values.asSequence()
            .filter { allowed == null || it.thread_id in allowed }
            .filter { SearchRanking.contains_all(it.folded, query.terms) }
            .map { it to SearchRanking.message_score(it.folded, query, it.date, by_thread[it.thread_id]?.message_count ?: 0, now) }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .map { it.first }
            .toList()
        val flagged = if (scored.isEmpty()) emptySet() else flagged_threads()
        val hits = materialize(scored, query, by_thread, flagged)
        MessagePage(hits, hits.size, false)
    }

    companion object {
        const val message_limit = 300
        const val people_limit = 12
        private const val people_scan = 200
        private const val fuzzy_threshold = 3
        private const val fuzzy_min_length = 3
        private const val cancel_mask = 4095
        private const val id_chunk = 400
        private const val fallback_limit = 300
        private const val snippet_radius = 48
        private const val pdu_from = 137
        private const val insert_address_token = "insert-address-token"
    }
}

internal fun person_dedupe_key(name: String, number: String): String = SearchText.fold(name) + "|" + comparison_key(number)
