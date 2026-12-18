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

package org.astermail.messages.sms.emoji

import android.content.Context
import android.graphics.Paint
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.astermail.messages.sms.R

enum class emoji_group(val id: String) {
    smileys("smileys"),
    people("people"),
    animals("animals"),
    food("food"),
    travel("travel"),
    activities("activities"),
    objects("objects"),
    symbols("symbols"),
    flags("flags"),
}

@Immutable
class emoji_entry(val glyph: String, val name: String, val keywords: String, val tones: List<String>) {
    val name_lower: String = name.lowercase()
    val search_text: String = (name_lower + " " + keywords.lowercase()).trim()
    val search_words: List<String> = search_text.split(' ', ':', ',', '-').filter { it.isNotEmpty() }
}

@Immutable
class emoji_section(val group: emoji_group, val entries: List<emoji_entry>)

@Serializable
private class emoji_file(val version: String, val groups: List<emoji_file_group>)

@Serializable
private class emoji_file_group(val id: String, val emoji: List<List<String>>)

@Immutable
class emoji_catalog(val sections: List<emoji_section>) {
    private val all: List<emoji_entry> = sections.flatMap { it.entries }
    private val by_glyph: Map<String, emoji_entry> = all.associateBy { it.glyph }

    fun find(glyph: String): emoji_entry? = by_glyph[glyph]

    fun search(raw_query: String, limit: Int = max_results): List<emoji_entry> {
        val terms = raw_query.lowercase().split(' ').map { it.trim() }.filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()
        val scored = ArrayList<Pair<Int, emoji_entry>>()
        for (entry in all) {
            var score = 0
            var matched = true
            for (term in terms) {
                val term_score = score_term(entry, term)
                if (term_score < 0) {
                    matched = false
                    break
                }
                score += term_score
            }
            if (matched) scored.add(score to entry)
        }
        scored.sortBy { it.first }
        return scored.asSequence().map { it.second }.take(limit).toList()
    }

    private fun score_term(entry: emoji_entry, term: String): Int = when {
        entry.name_lower.startsWith(term) -> 0
        entry.search_words.any { it.startsWith(term) } -> 1
        entry.name_lower.contains(term) -> 2
        entry.search_text.contains(term) -> 3
        else -> -1
    }

    companion object {
        const val max_results = 240
        private val json = Json { ignoreUnknownKeys = true }
        private val load_mutex = Mutex()

        @Volatile
        private var cached: emoji_catalog? = null

        fun peek(): emoji_catalog? = cached

        suspend fun load(context: Context): emoji_catalog {
            cached?.let { return it }
            return load_mutex.withLock {
                cached?.let { return it }
                val app = context.applicationContext
                val built = withContext(Dispatchers.Default) { parse(app) }
                cached = built
                built
            }
        }

        private fun parse(context: Context): emoji_catalog {
            val text = context.resources.openRawResource(R.raw.emoji).bufferedReader().use { it.readText() }
            val file = json.decodeFromString(emoji_file.serializer(), text)
            val paint = Paint()
            val sections = emoji_group.entries.mapNotNull { group ->
                val rows = file.groups.firstOrNull { it.id == group.id }?.emoji ?: return@mapNotNull null
                val entries = rows.mapNotNull { row -> to_entry(row, paint) }
                if (entries.isEmpty()) null else emoji_section(group, entries)
            }
            return emoji_catalog(sections)
        }

        private fun to_entry(row: List<String>, paint: Paint): emoji_entry? {
            val glyph = row.getOrNull(0) ?: return null
            if (!paint.hasGlyph(glyph)) return null
            val name = row.getOrNull(1).orEmpty()
            val keywords = row.getOrNull(2).orEmpty()
            val tones = row.getOrNull(3)?.let { split_tones(it) }.orEmpty()
            val supported_tones = if (tones.all { paint.hasGlyph(it) }) tones else emptyList()
            return emoji_entry(glyph, name, keywords, supported_tones)
        }

        private fun split_tones(joined: String): List<String> = joined.split('|').filter { it.isNotEmpty() }
    }
}
