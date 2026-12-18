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


package org.astermail.messages.sms.util

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SensitiveClipboardTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val clipboard: ClipboardManager = app.getSystemService(ClipboardManager::class.java)
    private val main_looper = shadowOf(android.os.Looper.getMainLooper())

    private fun action(is_ours: Boolean?, age_ms: Long) = clip_action_for(is_ours, age_ms, 60_000L, 10_000L)

    @Test
    fun own_clip_is_cleared_only_after_the_delay() {
        assertEquals(clip_action.wait, action(true, 59_999L))
        assertEquals(clip_action.clear, action(true, 60_000L))
        assertEquals(clip_action.clear, action(true, 600_000L))
    }

    @Test
    fun later_clip_is_left_alone() {
        assertEquals(clip_action.forget, action(false, 1_000L))
        assertEquals(clip_action.forget, action(false, 60_000L))
    }

    @Test
    fun unreadable_clip_is_cleared_on_time_and_rechecked_when_late() {
        assertEquals(clip_action.wait, action(null, 1_000L))
        assertEquals(clip_action.clear, action(null, 60_000L))
        assertEquals(clip_action.wait, action(null, 600_000L))
    }

    @Test
    fun copied_code_leaves_the_clipboard_after_a_minute() {
        assertTrue(sensitive_clipboard.copy(app, "", "123456"))
        main_looper.idleFor(30, TimeUnit.SECONDS)
        assertEquals("123456", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        main_looper.idleFor(31, TimeUnit.SECONDS)
        assertFalse(clipboard.hasPrimaryClip())
    }

    @Test
    fun text_copied_after_the_code_stays() {
        sensitive_clipboard.copy(app, "", "123456")
        main_looper.idleFor(30, TimeUnit.SECONDS)
        clipboard.setPrimaryClip(ClipData.newPlainText("", "123456"))
        main_looper.idleFor(60, TimeUnit.SECONDS)
        assertEquals("123456", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }
}
