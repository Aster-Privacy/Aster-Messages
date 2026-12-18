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

package org.astermail.messages.ui

internal const val max_route_text_chars = 2_000

internal data class forwarded_text(val body: String?, val key: String?)

internal class forwarded_texts(private val kept: Int = 4) {
    private val held = LinkedHashMap<String, String>()
    private var next = 0L

    fun offer(text: String): forwarded_text {
        if (text.length <= max_route_text_chars) return forwarded_text(text, null)
        val key = (next++).toString()
        held[key] = text
        while (held.size > kept) held.remove(held.keys.first())
        return forwarded_text(null, key)
    }

    fun text(key: String?): String? = key?.let { held[it] }
}
