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

package org.astermail.messages.sms.data

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContactResolverTest {

    private lateinit var contacts: FakeContacts
    private lateinit var resolver: ContactResolver

    @Before
    fun setup() {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
        contacts = Robolectric.buildContentProvider(FakeContacts::class.java).create(ContactsContract.AUTHORITY).get()
        resolver = ContactResolver(app)
    }

    @Test
    fun result_read_before_a_change_is_not_kept() {
        contacts.row_address = "bob@example.com"
        contacts.row_name = "Old name"
        contacts.on_email_query = { resolver.invalidate() }
        resolver.lookup("bob@example.com")
        contacts.on_email_query = {}
        contacts.row_name = "New name"
        assertEquals("New name", resolver.lookup("bob@example.com")?.display_name)
    }

    @Test
    fun unchanged_result_is_kept() {
        contacts.row_address = "bob@example.com"
        contacts.row_name = "Bob"
        assertEquals("Bob", resolver.lookup("bob@example.com")?.display_name)
        contacts.row_name = "Robert"
        assertEquals("Bob", resolver.lookup("bob@example.com")?.display_name)
    }

    @Test
    fun row_with_another_address_is_not_used() {
        contacts.row_address = "bob@example.com"
        contacts.row_name = "Bob"
        assertNull(resolver.lookup("bob@other.example"))
    }

    class FakeContacts : ContentProvider() {
        var row_address = ""
        var row_name = ""
        var on_email_query: () -> Unit = {}

        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
            val columns = projection.orEmpty()
            val cursor = MatrixCursor(columns)
            if ("emails" !in uri.pathSegments) return cursor
            on_email_query()
            val values = mapOf(
                ContactsContract.CommonDataKinds.Email.DISPLAY_NAME_PRIMARY to row_name,
                ContactsContract.CommonDataKinds.Email.LOOKUP_KEY to "key",
                ContactsContract.CommonDataKinds.Email.ADDRESS to row_address,
            )
            cursor.addRow(columns.map { values[it] })
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0
    }
}
