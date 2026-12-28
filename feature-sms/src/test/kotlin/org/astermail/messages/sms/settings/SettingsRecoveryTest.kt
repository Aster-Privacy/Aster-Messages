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

package org.astermail.messages.sms.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsRecoveryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val show_previews = booleanPreferencesKey("show_previews")
    private val auto_download_mms = booleanPreferencesKey("auto_download_mms")
    private val auto_download_mms_mobile = booleanPreferencesKey("auto_download_mms_mobile")
    private val send_on_enter = booleanPreferencesKey("send_on_enter")

    @Test
    fun unreadable_file_is_replaced_with_private_choices() = runBlocking {
        val file = File(folder.root, "app_settings.preferences_pb")
        file.writeBytes(ByteArray(64) { 0xFF.toByte() })
        val store = PreferenceDataStoreFactory.create(corruptionHandler = settings_corruption_handler) { file }

        val recovered = store.data.first()
        assertEquals(false, recovered[show_previews])
        assertEquals(false, recovered[auto_download_mms])
        assertEquals(false, recovered[auto_download_mms_mobile])
        assertEquals(true, recovered[booleanPreferencesKey("hide_contact_numbers")])

        store.edit { it[send_on_enter] = true }
        assertEquals(true, store.data.first()[send_on_enter])
        assertEquals(false, store.data.first()[show_previews])
    }
}
