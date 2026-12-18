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

package org.astermail.messages.sms.ui.composer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange

private const val pushed_memory = 32

@Stable
class composer_text_state internal constructor(initial: String) {
    val field: TextFieldState = TextFieldState(initial, TextRange(initial.length))
    private val pushed = ArrayDeque<String>()
    private var last_known: String = initial

    val text: String get() = this.field.text.toString()

    fun insert(value: String) {
        if (value.isEmpty()) return
        field.edit {
            val selection = selection
            val range = insert_range(asCharSequence(), selection.start, selection.end)
            replace(range.first, range.last, value)
            this.selection = TextRange(range.first + value.length)
        }
    }

    fun backspace() {
        field.edit {
            val selection = selection
            val range = delete_range_before(asCharSequence(), selection.start, selection.end) ?: return@edit
            replace(range.first, range.last, "")
            this.selection = TextRange(range.first)
        }
    }

    fun clear() {
        field.edit {
            replace(0, length, "")
            selection = TextRange(0)
        }
    }

    internal fun should_push(value: String): Boolean {
        if (value == last_known) return false
        last_known = value
        pushed.addLast(value)
        while (pushed.size > pushed_memory) pushed.removeFirst()
        return true
    }

    internal fun accept_external(draft: String) {
        val current = text
        val index = pushed.indexOf(draft)
        if (index >= 0) {
            repeat(index + 1) { pushed.removeFirst() }
            return
        }
        if (draft == last_known) return
        last_known = draft
        pushed.clear()
        if (draft != current) field.setTextAndPlaceCursorAtEnd(draft)
    }
}

@Composable
fun remember_composer_text(draft: String, on_draft_change: (String) -> Unit): composer_text_state {
    val state = remember { composer_text_state(draft) }
    val latest_change by rememberUpdatedState(on_draft_change)
    LaunchedEffect(state) {
        snapshotFlow { state.text }.collect { value ->
            if (state.should_push(value)) latest_change(value)
        }
    }
    LaunchedEffect(state, draft) { state.accept_external(draft) }
    return state
}
