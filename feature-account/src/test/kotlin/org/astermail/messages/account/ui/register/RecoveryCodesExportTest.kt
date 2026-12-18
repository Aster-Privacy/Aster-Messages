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

package org.astermail.messages.account.ui.register

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryCodesExportTest {
    @Test
    fun clip_is_cleared_when_it_is_unchanged() {
        assertTrue(should_clear_recovery_clip(written_at = 10L, current_at = 10L))
    }

    @Test
    fun clip_is_kept_while_the_app_cannot_read_the_clipboard() {
        assertFalse(should_clear_recovery_clip(written_at = 10L, current_at = null))
        assertFalse(should_clear_recovery_clip(written_at = null, current_at = 10L))
        assertFalse(should_clear_recovery_clip(written_at = null, current_at = null))
    }

    @Test
    fun a_newer_clip_from_another_app_is_kept() {
        assertFalse(should_clear_recovery_clip(written_at = 10L, current_at = 20L))
    }
}
