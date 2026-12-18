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

package org.astermail.messages.sms.ui.theme_store

internal const val max_json_depth = 16

internal fun json_depth_within(raw: String, max_depth: Int = max_json_depth): Boolean {
    var depth = 0
    var in_string = false
    var escaped = false
    raw.forEach { c ->
        if (in_string) {
            when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == '"' -> in_string = false
            }
        } else {
            when (c) {
                '"' -> in_string = true
                '{', '[' -> {
                    depth++
                    if (depth > max_depth) return false
                }
                '}', ']' -> depth--
            }
        }
    }
    return true
}
