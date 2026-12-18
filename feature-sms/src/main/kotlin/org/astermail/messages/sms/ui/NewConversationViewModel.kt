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

package org.astermail.messages.sms.ui

import android.content.Context
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.contacts.contact_match
import org.astermail.messages.sms.contacts.contact_query
import org.astermail.messages.sms.contacts.device_country_iso
import org.astermail.messages.sms.contacts.has_contacts_permission
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.ui.components.is_business_sender
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.comparison_key
import org.astermail.messages.sms.util.dialable_part
import org.astermail.messages.sms.util.is_email_address
import org.astermail.messages.sms.util.is_short_code
import org.astermail.messages.sms.util.normalize_address
import org.astermail.messages.sms.util.strip_invisible
import java.text.Normalizer
import java.util.Locale

@Immutable
data class directory_number(
    val address: String,
    val display: String,
    val label: String,
)

@Immutable
data class directory_contact(
    val id: Long,
    val name: String,
    val photo_uri: String?,
    val numbers: List<directory_number>,
) {
    val avatar_key: String get() = numbers.firstOrNull()?.address.orEmpty()
}

@Immutable
data class directory_section(
    val letter: String,
    val contacts: List<directory_contact>,
)

@Immutable
data class directory_view(
    val sections: List<directory_section>,
    val total: Int,
    val ready: Boolean,
)

@Immutable
data class picked_recipient(
    val address: String,
    val name: String,
    val photo_uri: String?,
)

object contact_directory {
    private val state = MutableStateFlow<List<directory_contact>?>(null)
    private val lock = Mutex()
    val contacts: StateFlow<List<directory_contact>?> = state

    suspend fun refresh(context: Context) {
        val app_context = context.applicationContext
        withContext(Dispatchers.IO) {
            lock.withLock {
                val loaded = load(app_context)
                if (loaded != null) state.value = loaded
            }
        }
    }

    fun invalidate() {
        state.value = null
    }

    private fun load(context: Context): List<directory_contact>? {
        if (!has_contacts_permission(context)) return emptyList()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
        )
        val grouped = LinkedHashMap<Long, directory_builder>()
        return try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
            )?.use { cursor ->
                val resources = context.resources
                val iso = device_country_iso(context)
                while (cursor.moveToNext()) {
                    val raw = dialable_part(cursor.getString(3)?.trim().orEmpty())
                    if (raw.isEmpty()) continue
                    val id = cursor.getLong(0)
                    val name = cursor.getString(1)?.trim().orEmpty().ifEmpty { raw }
                    val builder = grouped.getOrPut(id) { directory_builder(id, name, cursor.getString(2)) }
                    val key = comparison_key(raw)
                    if (!builder.keys.add(key)) continue
                    val type = if (cursor.isNull(4)) ContactsContract.CommonDataKinds.Phone.TYPE_OTHER else cursor.getInt(4)
                    val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(resources, type, cursor.getString(5)).toString()
                    builder.numbers.add(directory_number(raw, display_number(raw, iso), label))
                }
            }
            grouped.values.map { directory_contact(it.id, it.name, it.photo_uri, it.numbers.toList()) }
        } catch (e: SecurityException) {
            SafeLog.w("contact directory denied", e)
            emptyList()
        } catch (e: IllegalArgumentException) {
            SafeLog.w("contact directory query failed", e)
            null
        }
    }

    private fun display_number(raw: String, iso: String): String {
        if (raw.contains('@') || raw.any { it.isLetter() } || is_short_code(raw)) return raw
        return PhoneNumberUtils.formatNumber(raw, iso) ?: raw
    }

    private class directory_builder(val id: Long, val name: String, val photo_uri: String?) {
        val numbers = ArrayList<directory_number>()
        val keys = HashSet<String>()
    }
}

class NewConversationViewModel(
    private val graph: SmsGraph,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val query: StateFlow<String> = saved.getStateFlow(key_query, "")
    val group_mode: StateFlow<Boolean> = saved.getStateFlow(key_group, false)
    val dial_pad: StateFlow<Boolean> = saved.getStateFlow(key_dial_pad, false)

    private val _recipients = MutableStateFlow(restore_recipients())
    val recipients: StateFlow<List<picked_recipient>> = _recipients

    private val _has_permission = MutableStateFlow(has_contacts_permission(graph.app_context))
    val has_permission: StateFlow<Boolean> = _has_permission

    val directory: StateFlow<directory_view> = combine(contact_directory.contacts, query, _has_permission) { contacts, q, allowed ->
        val list = if (allowed) contacts.orEmpty() else emptyList()
        val matches = filter_contacts(list, q)
        directory_view(
            sections = build_sections(matches),
            total = list.size,
            ready = !allowed || contacts != null,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), directory_view(emptyList(), 0, false))

    val top_contacts: StateFlow<List<Conversation>> = graph.conversations.conversations
        .map { pick_top_contacts(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val conversation_matches: StateFlow<List<Conversation>> = combine(graph.conversations.conversations, query) { all, q ->
        filter_conversations(all, q)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        if (_has_permission.value) viewModelScope.launch { contact_directory.refresh(graph.app_context) }
    }

    fun set_query(value: String) {
        saved[key_query] = value
    }

    fun set_group_mode(value: Boolean) {
        saved[key_group] = value
    }

    fun toggle_dial_pad() {
        saved[key_dial_pad] = !dial_pad.value
    }

    fun refresh_permission() {
        val allowed = has_contacts_permission(graph.app_context)
        val changed = allowed != _has_permission.value
        _has_permission.value = allowed
        if (allowed) {
            if (changed) {
                graph.contacts.invalidate()
                contact_directory.invalidate()
            }
            viewModelScope.launch { contact_directory.refresh(graph.app_context) }
        }
    }

    fun is_picked(address: String): Boolean {
        val key = comparison_key(address)
        return _recipients.value.any { comparison_key(it.address) == key }
    }

    fun add(recipient: picked_recipient) {
        val key = comparison_key(recipient.address)
        if (key.isEmpty() || _recipients.value.any { comparison_key(it.address) == key }) return
        update_recipients(_recipients.value + recipient)
        set_query("")
    }

    fun add_all(list: List<picked_recipient>) {
        var next = _recipients.value
        list.forEach { recipient ->
            val key = comparison_key(recipient.address)
            if (key.isNotEmpty() && next.none { comparison_key(it.address) == key }) next = next + recipient
        }
        update_recipients(next)
        set_query("")
    }

    fun toggle(recipient: picked_recipient) {
        if (is_picked(recipient.address)) remove(recipient.address) else add(recipient)
    }

    fun remove(address: String) {
        val key = comparison_key(address)
        update_recipients(_recipients.value.filterNot { comparison_key(it.address) == key })
    }

    suspend fun resolve_thread(addresses: List<String>): Long? =
        withContext(Dispatchers.IO) { graph.repository.get_or_create_thread_id(addresses) }

    private fun update_recipients(list: List<picked_recipient>) {
        _recipients.value = list
        saved[key_addresses] = ArrayList(list.map { it.address })
        saved[key_names] = ArrayList(list.map { it.name })
        saved[key_photos] = ArrayList(list.map { it.photo_uri.orEmpty() })
    }

    private fun restore_recipients(): List<picked_recipient> {
        val addresses = saved.get<ArrayList<String>>(key_addresses) ?: return emptyList()
        val names = saved.get<ArrayList<String>>(key_names).orEmpty()
        val photos = saved.get<ArrayList<String>>(key_photos).orEmpty()
        return addresses.mapIndexed { index, address ->
            picked_recipient(
                address = address,
                name = names.getOrNull(index).orEmpty().ifEmpty { address },
                photo_uri = photos.getOrNull(index)?.ifEmpty { null },
            )
        }
    }

    companion object {
        private const val key_query = "new_query"
        private const val key_group = "new_group"
        private const val key_dial_pad = "new_dial_pad"
        private const val key_addresses = "new_addresses"
        private const val key_names = "new_names"
        private const val key_photos = "new_photos"
        private const val top_contact_limit = 12
        private const val conversation_match_limit = 8
    }

    private fun pick_top_contacts(all: List<Conversation>): List<Conversation> =
        all.asSequence()
            .filter { is_person_thread(it) }
            .sortedByDescending { it.date }
            .take(top_contact_limit)
            .toList()

    private fun filter_conversations(all: List<Conversation>, q: String): List<Conversation> {
        val parsed = contact_query.parse(q)
        if (parsed.is_empty) return emptyList()
        return all.asSequence()
            .filter { is_person_thread(it) }
            .map { it to contact_match.score(it.title, it.recipients, parsed) }
            .filter { it.second > contact_match.no_match }
            .sortedByDescending { it.second }
            .take(conversation_match_limit)
            .map { it.first }
            .toList()
    }

    private fun is_person_thread(conversation: Conversation): Boolean {
        val address = conversation.recipients.singleOrNull() ?: return false
        return !conversation.is_group && !conversation.blocked && !is_business_sender(conversation.title, address)
    }
}

fun is_typed_address(query: String): Boolean {
    val trimmed = strip_invisible(query).trim()
    if (trimmed.isEmpty()) return false
    if (trimmed.contains('@')) return is_email_address(trimmed)
    if (trimmed.any { !is_phone_symbol(it) }) return false
    return normalize_address(trimmed).count { it.isDigit() } >= 3
}

private fun is_phone_symbol(c: Char): Boolean =
    c.isDigit() || c == '+' || c == '(' || c == ')' || c == '.' || c.isWhitespace() ||
        Character.getType(c) == Character.DASH_PUNCTUATION.toInt()

fun typed_address_value(query: String): String {
    val trimmed = strip_invisible(query).trim()
    return if (trimmed.contains('@')) trimmed else normalize_address(trimmed)
}

fun pasted_addresses(text: String): List<String> {
    if (text.none { it == ',' || it == ';' || it == '\n' }) return emptyList()
    val parts = text.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.any { !is_typed_address(it) }) return emptyList()
    return parts.map(::typed_address_value)
}

data class recipient_entry(
    val addresses: List<String>,
    val remainder: String,
    val consumed: String,
)

private fun is_recipient_separator(char: Char): Boolean = char == ',' || char == ';' || char == '\n'

fun parse_recipient_entry(text: String, previous: String, consumed: String): recipient_entry {
    val stale = consumed.isNotEmpty() && text.startsWith(consumed)
    val skipped = if (stale) consumed else ""
    val fresh = if (stale) text.substring(consumed.length).trimStart() else text
    val offset = text.length - fresh.length
    val cut = fresh.indexOfLast { is_recipient_separator(it) }
    if (cut < 0) return recipient_entry(emptyList(), fresh, skipped)
    val parts = fresh.substring(0, cut).split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.any { !is_typed_address(it) }) return recipient_entry(emptyList(), fresh, skipped)
    val tail = fresh.substring(cut + 1)
    val pasted = fresh.length - previous.length > 1 && is_typed_address(tail)
    if (pasted) return recipient_entry((parts + tail).map(::typed_address_value), "", text)
    return recipient_entry(parts.map(::typed_address_value), tail.trimStart(), text.substring(0, offset + cut + 1))
}

fun section_letter(name: String): String {
    val first = name.trim().firstOrNull() ?: return "#"
    if (!first.isLetter()) return "#"
    val folded = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).firstOrNull() ?: first
    return folded.toString().uppercase(Locale.getDefault())
}

private fun filter_contacts(contacts: List<directory_contact>, q: String): List<directory_contact> {
    val parsed = contact_query.parse(q)
    if (parsed.is_empty) return if (q.isBlank()) contacts else emptyList()
    return contacts.filter { contact ->
        contact_match.matches(contact.name, contact.numbers.map { it.address }, parsed)
    }
}

private fun build_sections(contacts: List<directory_contact>): List<directory_section> {
    if (contacts.isEmpty()) return emptyList()
    val sections = ArrayList<directory_section>()
    var letter: String? = null
    var bucket = ArrayList<directory_contact>()
    contacts.forEach { contact ->
        val next = section_letter(contact.name)
        if (next != letter) {
            if (letter != null && bucket.isNotEmpty()) sections.add(directory_section(letter!!, bucket))
            letter = next
            bucket = ArrayList()
        }
        bucket.add(contact)
    }
    if (letter != null && bucket.isNotEmpty()) sections.add(directory_section(letter!!, bucket))
    return merge_sections(sections)
}

private fun merge_sections(sections: List<directory_section>): List<directory_section> {
    val merged = LinkedHashMap<String, ArrayList<directory_contact>>()
    sections.forEach { merged.getOrPut(it.letter) { ArrayList() }.addAll(it.contacts) }
    val hash = merged.remove("#")
    val result = merged.map { directory_section(it.key, it.value) }.toMutableList()
    if (hash != null) result.add(directory_section("#", hash))
    return result
}
