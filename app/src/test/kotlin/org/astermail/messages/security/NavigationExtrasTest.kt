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

package org.astermail.messages.security

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import org.astermail.messages.ui.extra_thread_id
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationExtrasTest {
    private val deep_link_ids = "android-support-nav:controller:deepLinkIds"
    private val deep_link_args = "android-support-nav:controller:deepLinkArgs"

    @Test
    fun navigation_keys_are_found() {
        val keys = navigation_extras.navigation_keys(listOf(deep_link_ids, deep_link_args, extra_thread_id, Intent.EXTRA_TEXT, null))
        assertEquals(listOf(deep_link_ids, deep_link_args), keys)
    }

    @Test
    fun implicit_route_links_are_recognized() {
        assertTrue(navigation_extras.is_navigation_scheme("android-app"))
        assertTrue(navigation_extras.is_navigation_scheme("Android-App"))
        assertFalse(navigation_extras.is_navigation_scheme("sms"))
        assertFalse(navigation_extras.is_navigation_scheme("aster-sms"))
        assertFalse(navigation_extras.is_navigation_scheme(null))
    }

    @Test
    fun strip_removes_navigation_extras_and_keeps_the_rest() {
        val bundle = mockk<Bundle> { every { keySet() } returns setOf(deep_link_ids, deep_link_args, extra_thread_id) }
        val route = mockk<Uri> { every { scheme } returns "android-app" }
        val intent = mockk<Intent>(relaxed = true) {
            every { extras } returns bundle
            every { data } returns route
            every { removeExtra(any()) } just runs
        }
        navigation_extras.strip(intent)
        verify { intent.removeExtra(deep_link_ids) }
        verify { intent.removeExtra(deep_link_args) }
        verify(exactly = 0) { intent.removeExtra(extra_thread_id) }
        verify { intent.data = null }
    }

    @Test
    fun strip_keeps_message_links() {
        val link = mockk<Uri> { every { scheme } returns "sms" }
        val intent = mockk<Intent>(relaxed = true) {
            every { extras } returns null
            every { data } returns link
        }
        navigation_extras.strip(intent)
        verify(exactly = 0) { intent.data = any() }
    }
}
