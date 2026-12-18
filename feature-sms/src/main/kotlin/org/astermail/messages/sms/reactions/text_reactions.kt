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

package org.astermail.messages.sms.reactions

import java.util.Locale

enum class TargetKind { text, image, video, audio, attachment }

data class TextReaction(
    val emoji: String,
    val quoted: String,
    val removed: Boolean,
    val target_kind: TargetKind = TargetKind.text,
) {
    val truncated: Boolean
        get() = target_kind == TargetKind.text && truncated_prefix(normalize_for_match(quoted)) != null
}

data class ReactionBadge(val emoji: String, val from_me: Boolean, val count: Int)

data class ReactionFold(val hidden_keys: Set<String>, val badges: Map<String, List<ReactionBadge>>)

const val reaction_heart = "❤\uFE0F"
const val reaction_thumbs_up = "👍"
const val reaction_thumbs_down = "👎"
const val reaction_laugh = "😂"
const val reaction_emphasis = "‼\uFE0F"
const val reaction_question = "❓"

private const val max_reaction_body_length = 4000
private const val max_emoji_token_length = 32
private const val max_lookback_items = 200
private const val max_lookback_ms = 7L * 24L * 60L * 60L * 1000L
private const val max_outgoing_quote_code_points = 80
private const val ellipsis = "…"
private const val three_dots = "..."

private const val double_quote_chars = "\"“”„‟«»「」『』″"
private const val single_quote_chars = "'‘’‚‛‹›′"
private const val invisible_chars = "\u200B\u200C\u200E\u200F\u2060\uFEFF\uFFFC"

private val quote_class = "[" + double_quote_chars + single_quote_chars + "]"

private val attachment_words = linkedMapOf(
    "audio message" to TargetKind.audio,
    "voice message" to TargetKind.audio,
    "voice memo" to TargetKind.audio,
    "attachment" to TargetKind.attachment,
    "picture" to TargetKind.image,
    "sticker" to TargetKind.image,
    "image" to TargetKind.image,
    "photo" to TargetKind.image,
    "video" to TargetKind.video,
    "movie" to TargetKind.video,
    "audio" to TargetKind.audio,
    "file" to TargetKind.attachment,
    "contact" to TargetKind.attachment,
    "location" to TargetKind.attachment,
    "gif" to TargetKind.image,
)

private val attachment_pattern = attachment_words.keys
    .sortedByDescending { it.length }
    .joinToString("|") { it.replace(" ", "\\s+") }

private val whitespace_run = Regex("\\s+")

private class ReactionRule(prefix: String, val emoji: String?, val removed: Boolean) {
    val regex = Regex(
        "(?:$prefix)(?:\\s*$quote_class(.+)$quote_class|\\s+an?\\s+($attachment_pattern))",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
}

private val rules = listOf(
    ReactionRule("loved", reaction_heart, false),
    ReactionRule("liked", reaction_thumbs_up, false),
    ReactionRule("disliked", reaction_thumbs_down, false),
    ReactionRule("laughed\\s+at", reaction_laugh, false),
    ReactionRule("emphasi[sz]ed", reaction_emphasis, false),
    ReactionRule("questioned", reaction_question, false),
    ReactionRule("removed\\s+an?\\s+heart\\s+from", reaction_heart, true),
    ReactionRule("removed\\s+an?\\s+like\\s+from", reaction_thumbs_up, true),
    ReactionRule("removed\\s+an?\\s+dislike\\s+from", reaction_thumbs_down, true),
    ReactionRule("removed\\s+an?\\s+laugh\\s+from", reaction_laugh, true),
    ReactionRule("removed\\s+an?\\s+(?:exclamation(?:\\s+(?:mark|point))?|emphasis)\\s+from", reaction_emphasis, true),
    ReactionRule("removed\\s+an?\\s+question(?:\\s+mark)?\\s+from", reaction_question, true),
    ReactionRule("reacted\\s+with\\s+(\\S+?)\\s+to", null, false),
    ReactionRule("reacted\\s+(\\S+?)\\s+to", null, false),
    ReactionRule("removed\\s+(?:an?\\s+)?(\\S+?)(?:\\s+reaction)?\\s+from", null, true),
    ReactionRule("(\\S+?)\\s+to", null, false),
)

fun parse_text_reaction(body: String): TextReaction? {
    val text = clean_body(body)
    if (text.length < 4 || text.length > max_reaction_body_length) return null
    for (rule in rules) {
        val match = rule.regex.matchEntire(text) ?: continue
        val groups = match.groupValues
        val offset = if (rule.emoji == null) 1 else 0
        val emoji = rule.emoji ?: groups[1]
        if (rule.emoji == null && !is_emoji_token(emoji)) continue
        val quoted = groups[1 + offset]
        val attachment = groups[2 + offset]
        if (attachment.isNotEmpty()) {
            val word = attachment.replace(whitespace_run, " ").lowercase(Locale.ROOT)
            val kind = attachment_words[word] ?: continue
            return TextReaction(emoji, "", rule.removed, kind)
        }
        val trimmed = quoted.trim()
        if (trimmed.isEmpty()) continue
        return TextReaction(emoji, trimmed, rule.removed, TargetKind.text)
    }
    return null
}

fun is_text_reaction(body: String): Boolean = parse_text_reaction(body) != null

fun format_text_reaction(emoji: String, quoted_body: String, target_kind: TargetKind = TargetKind.text): String {
    val collapsed = clean_body(quoted_body).replace(whitespace_run, " ")
    if (target_kind != TargetKind.text || collapsed.isEmpty()) {
        return "Reacted $emoji to ${attachment_phrase(target_kind)}"
    }
    return "Reacted $emoji to “${truncate_quote(collapsed)}”"
}

fun format_text_reaction_removal(emoji: String, quoted_body: String, target_kind: TargetKind = TargetKind.text): String {
    val collapsed = clean_body(quoted_body).replace(whitespace_run, " ")
    if (target_kind != TargetKind.text || collapsed.isEmpty()) {
        return "Removed $emoji from ${attachment_phrase(target_kind)}"
    }
    return "Removed $emoji from “${truncate_quote(collapsed)}”"
}

fun <T> fold_text_reactions(
    items_oldest_first: List<T>,
    body: (T) -> String,
    is_outgoing: (T) -> Boolean,
    key: (T) -> String,
    kind: (T) -> TargetKind,
    date: (T) -> Long,
    has_attachments: (T) -> Boolean = { false },
    sender: (T) -> String = { "" },
): ReactionFold {
    val size = items_oldest_first.size
    val bodies = arrayOfNulls<String>(size)
    val normalized = arrayOfNulls<String>(size)
    val hidden = LinkedHashSet<String>()
    val entries = LinkedHashMap<String, MutableList<BadgeEntry>>()
    fun body_at(index: Int): String = bodies[index] ?: body(items_oldest_first[index]).also { bodies[index] = it }
    fun normalized_at(index: Int): String = normalized[index] ?: normalize_for_match(body_at(index)).also { normalized[index] = it }

    for (index in 0 until size) {
        val item = items_oldest_first[index]
        if (has_attachments(item)) continue
        val reaction = parse_text_reaction(body_at(index)) ?: continue
        val item_key = key(item)
        val from_me = is_outgoing(item)
        val sender_key = if (from_me) "" else sender(item)
        val emoji_key = emoji_key(reaction.emoji)
        fun is_same_entry(entry: BadgeEntry): Boolean =
            entry.emoji_key == emoji_key && entry.from_me == from_me && entry.sender == sender_key
        val reaction_date = date(item)
        val quote_norm = normalize_for_match(reaction.quoted)
        val prefix = truncated_prefix(quote_norm)

        fun candidate_matches(candidate: Int): Boolean {
            val target = items_oldest_first[candidate]
            if (key(target) in hidden) return false
            if (key(target) == item_key) return false
            return if (reaction.target_kind == TargetKind.text) {
                text_matches(quote_norm, prefix, normalized_at(candidate))
            } else {
                kind_matches(reaction.target_kind, kind(target))
            }
        }

        fun search(require_badge: Boolean): Int {
            var candidate = index - 1
            val floor = maxOf(0, index - max_lookback_items)
            while (candidate >= floor) {
                val target = items_oldest_first[candidate]
                if (reaction_date - date(target) > max_lookback_ms) return -1
                if (candidate_matches(candidate)) {
                    if (!require_badge) return candidate
                    val existing = entries[key(target)]
                    if (existing != null && existing.any(::is_same_entry)) return candidate
                }
                candidate--
            }
            return -1
        }

        val target_index = search(require_badge = reaction.removed)
        if (target_index < 0) continue
        val target_key = key(items_oldest_first[target_index])
        hidden += item_key
        val list = entries.getOrPut(target_key) { ArrayList() }
        if (reaction.removed) {
            val at = list.indexOfLast(::is_same_entry)
            if (at >= 0) list.removeAt(at)
        } else if (list.none(::is_same_entry)) {
            list += BadgeEntry(reaction.emoji, emoji_key, from_me, sender_key)
        }
    }

    val badges = LinkedHashMap<String, List<ReactionBadge>>()
    for ((target_key, list) in entries) {
        if (list.isEmpty()) continue
        val grouped = LinkedHashMap<String, ReactionBadge>()
        for (entry in list) {
            val current = grouped[entry.emoji_key]
            grouped[entry.emoji_key] = if (current == null) {
                ReactionBadge(entry.emoji, entry.from_me, 1)
            } else {
                current.copy(from_me = current.from_me || entry.from_me, count = current.count + 1)
            }
        }
        badges[target_key] = grouped.values.toList()
    }
    return ReactionFold(hidden, badges)
}

private class BadgeEntry(val emoji: String, val emoji_key: String, val from_me: Boolean, val sender: String)

private fun clean_body(body: String): String = body.trim { it.isWhitespace() || it in invisible_chars }

private fun is_emoji_token(token: String): Boolean {
    if (token.isEmpty() || token.length > max_emoji_token_length) return false
    val keycap = token.contains('\u20E3')
    var has_symbol = false
    var index = 0
    while (index < token.length) {
        val code_point = token.codePointAt(index)
        index += Character.charCount(code_point)
        val type = Character.getType(code_point)
        val symbol = type == Character.OTHER_SYMBOL.toInt() ||
            type == Character.MODIFIER_SYMBOL.toInt() ||
            code_point == 0x203C ||
            code_point == 0x2049 ||
            (type == Character.UNASSIGNED.toInt() && code_point >= 0x1F000) ||
            (keycap && (code_point in '0'.code..'9'.code || code_point == '#'.code || code_point == '*'.code))
        val joiner = type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt() ||
            type == Character.FORMAT.toInt()
        if (symbol) {
            has_symbol = true
        } else if (!joiner) {
            return false
        }
    }
    return has_symbol
}

private fun emoji_key(emoji: String): String = emoji.filter { it != '\uFE0F' && it != '\uFE0E' }

private fun normalize_for_match(text: String): String {
    val out = StringBuilder(text.length)
    var pending_space = false
    for (ch in text) {
        if (ch.isWhitespace()) {
            pending_space = true
            continue
        }
        if (ch in invisible_chars) continue
        if (pending_space && out.isNotEmpty()) out.append(' ')
        pending_space = false
        out.append(
            when (ch) {
                in double_quote_chars -> '"'
                in single_quote_chars -> '\''
                else -> ch
            },
        )
    }
    return out.toString().replace(ellipsis, three_dots).lowercase(Locale.ROOT)
}

private fun truncated_prefix(quote_norm: String): String? {
    if (!quote_norm.endsWith(three_dots)) return null
    val prefix = quote_norm.removeSuffix(three_dots).trimEnd()
    return prefix.takeIf { it.isNotEmpty() }
}

private fun text_matches(quote_norm: String, prefix: String?, body_norm: String): Boolean {
    if (body_norm.isEmpty() || quote_norm.isEmpty()) return false
    if (body_norm == quote_norm) return true
    return prefix != null && body_norm.startsWith(prefix)
}

private fun kind_matches(wanted: TargetKind, actual: TargetKind): Boolean = when (wanted) {
    TargetKind.text -> actual == TargetKind.text
    TargetKind.attachment -> actual != TargetKind.text
    else -> actual == wanted
}

private fun attachment_phrase(kind: TargetKind): String = when (kind) {
    TargetKind.image -> "an image"
    TargetKind.video -> "a video"
    TargetKind.audio -> "an audio message"
    TargetKind.attachment, TargetKind.text -> "an attachment"
}

private fun truncate_quote(text: String): String {
    if (text.codePointCount(0, text.length) <= max_outgoing_quote_code_points) return text
    val end = text.offsetByCodePoints(0, max_outgoing_quote_code_points)
    val cut = text.substring(0, end).trimEnd { it.isWhitespace() || it == '\u200D' }
    return cut + ellipsis
}
