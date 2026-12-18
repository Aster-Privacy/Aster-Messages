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

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.comparison_key
import org.astermail.messages.sms.util.current_match_region
import org.astermail.messages.sms.util.normalize_address

@Immutable
data class spam_settings(
    val not_spam: Set<String> = emptySet(),
    val marked_spam: Set<String> = emptySet(),
    val patterns: List<String> = emptyList(),
    val block_unknown: Boolean = false,
    val detect_spam: Boolean = true,
    val country_iso: String = "",
) {
    fun is_not_spam(address: String): Boolean = spam_key(address).let { it.isNotEmpty() && it in not_spam }
    fun is_marked_spam(address: String): Boolean = spam_key(address).let { it.isNotEmpty() && it in marked_spam }
    fun pattern_blocks(address: String): Boolean = BlockPatterns.matches_any(patterns, address, country_iso)
}

enum class pattern_add_result { added, invalid, duplicate, full }

object SpamStore {
    private const val prefs_name = "aster_spam"
    private const val key_not_spam = "not_spam"
    private const val key_marked_spam = "marked_spam"
    private const val key_not_spam_order = "not_spam_order"
    private const val key_marked_spam_order = "marked_spam_order"
    private const val key_patterns = "patterns"
    private const val key_block_unknown = "block_unknown"
    private const val key_detect_spam = "detect_spam"
    private const val max_entries = 2000
    const val max_patterns = 100

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val loaded = MutableStateFlow<spam_settings?>(null)
    @Volatile private var prefs: SharedPreferences? = null

    val state: StateFlow<spam_settings?> = loaded.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        scope.launch { ensure(app) }
    }

    suspend fun snapshot(context: Context): spam_settings = ensure(context.applicationContext)

    suspend fun current(): spam_settings = loaded.filterNotNull().first()

    suspend fun mark_not_spam(context: Context, address: String) = edit(context) { s ->
        val key = spam_key(address)
        if (key.isEmpty()) s else s.copy(not_spam = (s.not_spam - key + key).cap(), marked_spam = s.marked_spam - key)
    }

    suspend fun mark_spam(context: Context, address: String) = edit(context) { s ->
        val key = spam_key(address)
        if (key.isEmpty()) s else s.copy(marked_spam = (s.marked_spam - key + key).cap(), not_spam = s.not_spam - key)
    }

    suspend fun clear_marks(context: Context, address: String) = edit(context) { s ->
        val key = spam_key(address)
        s.copy(not_spam = s.not_spam - key, marked_spam = s.marked_spam - key)
    }

    suspend fun add_pattern(context: Context, raw: String): Boolean = add_pattern_result(context, raw) == pattern_add_result.added

    suspend fun add_pattern_result(context: Context, raw: String): pattern_add_result {
        val clean = BlockPatterns.clean(raw) ?: return pattern_add_result.invalid
        var result = pattern_add_result.added
        edit(context) { s ->
            when {
                clean in s.patterns -> {
                    result = pattern_add_result.duplicate
                    s
                }
                s.patterns.size >= max_patterns -> {
                    result = pattern_add_result.full
                    s
                }
                else -> {
                    result = pattern_add_result.added
                    s.copy(patterns = s.patterns + clean)
                }
            }
        }
        return result
    }

    suspend fun remove_pattern(context: Context, pattern: String) = edit(context) { s -> s.copy(patterns = s.patterns.filter { it != pattern }) }

    suspend fun set_block_unknown(context: Context, enabled: Boolean) = edit(context) { s -> s.copy(block_unknown = enabled) }

    suspend fun set_detect_spam(context: Context, enabled: Boolean) = edit(context) { s -> s.copy(detect_spam = enabled) }

    suspend fun rewrite_keys(context: Context, rewrite: (List<String>) -> List<String>) = edit(context) { s ->
        val (allowed, flagged) = LegacyNumberKeys.resolve_lists(rewrite(s.not_spam.toList()), rewrite(s.marked_spam.toList()))
        s.copy(
            not_spam = allowed.toCollection(LinkedHashSet()).cap(),
            marked_spam = flagged.toCollection(LinkedHashSet()).cap(),
        )
    }

    private fun Set<String>.cap(): Set<String> = if (size <= max_entries) this else toList().takeLast(max_entries).toSet()

    private suspend fun edit(context: Context, change: (spam_settings) -> spam_settings) {
        val app = context.applicationContext
        ensure(app)
        lock.withLock {
            val before = loaded.value ?: spam_settings()
            val after = change(before)
            if (after == before) return@withLock
            withContext(Dispatchers.IO) { write(app, after) }
            loaded.value = after
        }
    }

    private suspend fun ensure(context: Context): spam_settings {
        loaded.value?.let { return it }
        return lock.withLock {
            loaded.value ?: withContext(Dispatchers.IO) { read(context) }.also { loaded.value = it }
        }
    }

    private fun preferences(context: Context): SharedPreferences =
        prefs ?: context.getSharedPreferences(prefs_name, Context.MODE_PRIVATE).also { prefs = it }

    private fun read(context: Context): spam_settings = try {
        val p = preferences(context)
        spam_settings(
            not_spam = ordered_keys(p, key_not_spam_order, key_not_spam),
            marked_spam = ordered_keys(p, key_marked_spam_order, key_marked_spam),
            patterns = p.getString(key_patterns, "").orEmpty().split('\n').filter { it.isNotBlank() }.distinct(),
            block_unknown = p.getBoolean(key_block_unknown, false),
            detect_spam = p.getBoolean(key_detect_spam, true),
            country_iso = home_country(context),
        )
    } catch (e: Exception) {
        SafeLog.w("spam settings read failed", e)
        spam_settings(country_iso = home_country(context))
    }

    private fun ordered_keys(p: SharedPreferences, order_key: String, legacy_key: String): Set<String> {
        val ordered = p.getString(order_key, null)
        val keys = ordered?.split('\n') ?: p.getStringSet(legacy_key, emptySet()).orEmpty().toList()
        return keys.filter { it.isNotEmpty() }.toCollection(LinkedHashSet())
    }

    private fun home_country(context: Context): String = try {
        current_match_region()
    } catch (e: RuntimeException) {
        SafeLog.w("country lookup failed", e)
        ""
    }

    private fun write(context: Context, value: spam_settings) {
        try {
            preferences(context).edit()
                .putString(key_not_spam_order, value.not_spam.joinToString("\n"))
                .putString(key_marked_spam_order, value.marked_spam.joinToString("\n"))
                .remove(key_not_spam)
                .remove(key_marked_spam)
                .putString(key_patterns, value.patterns.joinToString("\n"))
                .putBoolean(key_block_unknown, value.block_unknown)
                .putBoolean(key_detect_spam, value.detect_spam)
                .apply()
        } catch (e: Exception) {
            SafeLog.w("spam settings write failed", e)
        }
    }
}

fun symbol_sender_key(address: String): String {
    val trimmed = address.trim()
    return if (trimmed.isNotEmpty() && normalize_address(trimmed).isEmpty()) trimmed else ""
}

fun spam_key(address: String): String = comparison_key(address).ifEmpty { symbol_sender_key(address) }
