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

package org.astermail.messages

import android.view.View
import android.view.Window
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.astermail.android.design.components.filter_window_touches
import org.astermail.android.design.components.filters_obscured_touches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class ScreenPrivacyTest {
    private val android_ns = "http://schemas.android.com/apk/res/android"

    @Test
    fun the_lock_hides_the_screen_whenever_the_app_leaves_the_foreground() {
        assertTrue(screen_wants_secure(lock_enabled = true, block_capture = false, resumed = false, sdk = 34))
        assertFalse(screen_wants_secure(lock_enabled = true, block_capture = false, resumed = true, sdk = 34))
        assertTrue(screen_wants_secure(lock_enabled = true, block_capture = false, resumed = true, sdk = 29))
        assertTrue(screen_wants_secure(lock_enabled = true, block_capture = true, resumed = true, sdk = 34))
        assertFalse(screen_wants_secure(lock_enabled = false, block_capture = false, resumed = false, sdk = 34))
    }

    @Test
    fun the_flag_set_by_a_secret_screen_is_left_alone() {
        assertEquals(true, secure_flag_change(wants = true, has = false, owned = false))
        assertEquals(false, secure_flag_change(wants = false, has = true, owned = true))
        assertNull(secure_flag_change(wants = false, has = true, owned = false))
        assertNull(secure_flag_change(wants = true, has = true, owned = false))
        assertNull(secure_flag_change(wants = false, has = false, owned = false))
    }

    @Test
    fun obscured_touches_are_filtered_before_the_system_does_it() {
        assertTrue(filters_obscured_touches(29))
        assertTrue(filters_obscured_touches(30))
        assertFalse(filters_obscured_touches(31))
    }

    @Test
    fun dialog_windows_filter_obscured_touches_like_the_activity() {
        val decor = mockk<View>(relaxed = true)
        val window = mockk<Window> { every { decorView } returns decor }
        filter_window_touches(window, sdk = 31)
        verify(exactly = 0) { decor.filterTouchesWhenObscured = true }
        filter_window_touches(window, sdk = 30)
        verify(exactly = 1) { decor.filterTouchesWhenObscured = true }
    }

    @Test
    fun shared_dialog_windows_apply_the_touch_filter() {
        val components = File("..").canonicalFile.resolve("core-design/src/main/kotlin/org/astermail/android/design/components")
        assertTrue(components.resolve("aster_dialog.kt").readText().contains("filter_window_touches(window)"))
        val sheets = components.resolve("aster_dialog_window.kt").readText().substringAfter("fun AsterEdgeToEdgeDialogWindow(")
        assertTrue(sheets.contains("filter_window_touches(window)"))
    }

    @Test
    fun exported_activities_do_not_share_the_app_task_affinity() {
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.exists() }
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val document = factory.newDocumentBuilder().parse(manifest)
        val activities = document.getElementsByTagName("activity")
        val main = (0 until activities.length).map { activities.item(it) as Element }
            .first { it.getAttributeNS(android_ns, "name") == ".MainActivity" }
        assertTrue(main.hasAttributeNS(android_ns, "taskAffinity"))
        assertEquals("", main.getAttributeNS(android_ns, "taskAffinity"))
    }
}
