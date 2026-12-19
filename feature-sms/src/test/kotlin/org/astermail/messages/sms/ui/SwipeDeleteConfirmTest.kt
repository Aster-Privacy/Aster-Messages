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

package org.astermail.messages.sms.ui

import org.astermail.messages.sms.settings.AppSettingsState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeDeleteConfirmTest {
    @Test
    fun swipe_confirmation_is_on_by_default() {
        assertTrue(AppSettingsState.default.confirm_swipe)
    }

    @Test
    fun swipe_delete_skips_the_dialog_when_swipe_confirmation_is_off() {
        assertFalse(delete_needs_confirm(1, confirm_delete = true, from_swipe = true, confirm_swipe = false))
    }

    @Test
    fun swipe_delete_asks_when_swipe_confirmation_is_on() {
        assertTrue(delete_needs_confirm(1, confirm_delete = false, from_swipe = true, confirm_swipe = true))
    }

    @Test
    fun menu_delete_still_follows_the_delete_setting() {
        assertTrue(delete_needs_confirm(1, confirm_delete = true, from_swipe = false, confirm_swipe = false))
        assertFalse(delete_needs_confirm(1, confirm_delete = false, from_swipe = false, confirm_swipe = true))
        assertTrue(delete_needs_confirm(3, confirm_delete = false, from_swipe = false, confirm_swipe = false))
    }
}
