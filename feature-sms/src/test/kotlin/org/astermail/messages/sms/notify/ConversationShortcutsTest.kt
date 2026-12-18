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

package org.astermail.messages.sms.notify

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConversationShortcutsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(ShortcutManager::class.java)

    @Before
    fun set_up() {
        val launcher = ComponentName(context.packageName, "org.astermail.messages.Launcher")
        val filter = IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val packages = shadowOf(context.packageManager)
        packages.addActivityIfNotPresent(launcher)
        packages.addIntentFilterForActivity(launcher, filter)
    }

    private fun pin(thread_id: Long, name: String) {
        val info = ShortcutInfo.Builder(context, ConversationShortcuts.shortcut_id(thread_id))
            .setShortLabel(name)
            .setIntent(Intent(Intent.ACTION_VIEW))
            .build()
        manager.requestPinShortcut(info, null)
    }

    private fun pinned_names(): List<String> = manager.pinnedShortcuts.map { it.shortLabel.toString() }.filter { it == "Alex" || it == "Sam" }.sorted()

    @Test
    fun removing_every_shortcut_clears_pinned_names() {
        pin(1L, "Alex")
        pin(2L, "Sam")
        assertEquals(listOf("Alex", "Sam"), pinned_names())
        ConversationShortcuts.remove_all(context)
        assertEquals(emptyList<String>(), pinned_names())
    }

    @Test
    fun removing_one_shortcut_leaves_other_pinned_names() {
        pin(1L, "Alex")
        pin(2L, "Sam")
        ConversationShortcuts.remove(context, 1L)
        assertEquals(listOf("Sam"), pinned_names())
    }

    @Test
    fun only_conversation_shortcuts_have_a_thread() {
        assertEquals(12L, ConversationShortcuts.thread_id_of("thread_12"))
        assertNull(ConversationShortcuts.thread_id_of("thread_"))
        assertNull(ConversationShortcuts.thread_id_of("compose"))
    }
}
