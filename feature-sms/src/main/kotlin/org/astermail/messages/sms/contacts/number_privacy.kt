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

package org.astermail.messages.sms.contacts

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.R
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.util.format_for_display

val local_hide_contact_numbers = compositionLocalOf { false }

fun hides_number(hide: Boolean, saved_name: String?): Boolean = hide && !saved_name.isNullOrBlank()

@Composable
fun remember_number_hidden(contacts: ContactResolver, address: String?): Boolean {
    val hide = local_hide_contact_numbers.current
    val hidden by produceState(initialValue = hide, hide, address) {
        value = hide && !address.isNullOrBlank() &&
            withContext(Dispatchers.IO) { hides_number(hide, contacts.lookup(address)?.display_name) }
    }
    return hidden
}

suspend fun shown_label(contacts: ContactResolver, address: String, hide: Boolean): String {
    val name = if (hide) withContext(Dispatchers.IO) { contacts.lookup(address)?.display_name } else null
    return name?.takeIf { hides_number(hide, it) } ?: format_for_display(address)
}

fun hidden_number_label(resources: Resources, label: String, address: String, sibling_labels: List<String>): String {
    if (sibling_labels.size <= 1) return label
    if (label.isNotBlank() && sibling_labels.count { it == label } == 1) return label
    val kind = label.ifBlank { resources.getString(R.string.hidden_number_fallback) }
    return resources.getString(R.string.hidden_number_ending, kind, address.filter { it.isDigit() }.takeLast(4))
}
