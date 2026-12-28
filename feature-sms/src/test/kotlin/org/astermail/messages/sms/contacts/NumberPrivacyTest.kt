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

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.astermail.android.design.AsterTheme
import org.astermail.messages.sms.model.Contact
import org.astermail.messages.sms.data.ContactResolver
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.model.MessageBox
import org.astermail.messages.sms.search.PersonHit
import org.astermail.messages.sms.search.SearchQuery
import org.astermail.messages.sms.search.SearchRepository
import org.astermail.messages.sms.ui.components.person_cell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NumberPrivacyTest {
    @get:Rule
    val rule = createComposeRule()

    private val saved = "+14155551234"
    private val unsaved = "+14155559876"

    private fun contacts(): ContactResolver = mockk(relaxed = true) {
        every { lookup(any()) } returns null
        every { lookup(saved) } returns Contact("Alex", null, null)
    }

    @Test
    fun a_number_hides_only_for_a_saved_name_with_the_setting_on() {
        assertTrue(hides_number(true, "Alex"))
        assertFalse(hides_number(false, "Alex"))
        assertFalse(hides_number(true, null))
        assertFalse(hides_number(true, " "))
    }

    @Test
    fun shown_label_keeps_the_number_for_unsaved_people() = runBlocking {
        assertEquals("Alex", shown_label(contacts(), saved, true))
        assertTrue(shown_label(contacts(), saved, false).contains("1234"))
        assertTrue(shown_label(contacts(), unsaved, true).contains("9876"))
    }

    @Test
    fun several_numbers_stay_distinguishable_without_showing_them_in_full() {
        val resources = ApplicationProvider.getApplicationContext<Context>().resources
        assertEquals("Mobile", hidden_number_label(resources, "Mobile", saved, listOf("Mobile")))
        assertEquals("", hidden_number_label(resources, "", saved, listOf("")))
        assertEquals("Work", hidden_number_label(resources, "Work", saved, listOf("Mobile", "Work")))
        assertEquals("Mobile ending in 1234", hidden_number_label(resources, "Mobile", saved, listOf("Mobile", "Mobile")))
        assertEquals("Number ending in 9876", hidden_number_label(resources, "", unsaved, listOf("", "Work")))
    }

    private fun hit(address: String, title: String, hide: Boolean) =
        SearchRepository(mockk(relaxed = true), contacts()).conversation_hit(
            Conversation(
                thread_id = 1L,
                recipients = listOf(address),
                title = title,
                snippet = "see you",
                date = 1L,
                unread_count = 0,
                message_count = 1,
                is_group = false,
                archived = false,
                has_draft = false,
                last_box = MessageBox.inbox,
            ),
            SearchQuery(address.takeLast(7)),
            hide = hide,
        )

    @Test
    fun search_row_hides_the_matched_number_of_a_saved_contact() {
        val row = hit(saved, "Alex", true)
        assertFalse(row.subtitle_is_number)
        assertEquals("see you", row.subtitle)
        assertEquals(saved, row.matched_number)
    }

    @Test
    fun search_row_keeps_the_number_when_off_or_unsaved() {
        assertTrue(hit(saved, "Alex", false).subtitle_is_number)
        assertTrue(hit(unsaved, "Renamed", true).subtitle_is_number)
    }

    private fun person_row(hide: Boolean) {
        rule.setContent {
            AsterTheme {
                CompositionLocalProvider(local_hide_contact_numbers provides hide) {
                    person_cell(PersonHit("Alex", saved, "(415) 555-1234", null), emptyList(), on_click = {})
                }
            }
        }
    }

    @Test
    fun person_row_reads_only_the_name_when_hidden() {
        person_row(true)
        rule.onNodeWithContentDescription("Alex").assertExists()
        rule.onNodeWithContentDescription("555-1234", substring = true).assertDoesNotExist()
    }

    @Test
    fun person_row_reads_the_number_when_off() {
        person_row(false)
        rule.onNodeWithContentDescription("Alex, (415) 555-1234").assertExists()
    }
}
