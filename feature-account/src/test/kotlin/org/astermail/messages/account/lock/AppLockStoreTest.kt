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

package org.astermail.messages.account.lock

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AppLockStoreTest {
    private class FailingStore(override val data: Flow<Preferences>) : DataStore<Preferences> {
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            throw IOException("no space")
    }

    @get:Rule
    val folder = TemporaryFolder()

    private val flags = mutableMapOf<String, Boolean>()
    private val editor = mockk<SharedPreferences.Editor>(relaxed = true)
    private val preferences = mockk<SharedPreferences>()
    private val context = mockk<Context>()

    init {
        every { context.applicationContext } returns context
        every { context.getSharedPreferences(any(), any()) } returns preferences
        every { preferences.getBoolean(any(), any()) } answers { flags[firstArg<String>()] ?: secondArg<Boolean>() }
        every { preferences.edit() } returns editor
        every { editor.putBoolean(any(), any()) } answers {
            flags.put(firstArg<String>(), secondArg<Boolean>())
            editor
        }
    }

    private fun lock_with(data: Flow<Preferences>) = AppLock(
        context = context,
        scope = CoroutineScope(Job() + Dispatchers.Unconfined),
        clock = { 0L },
        store = FailingStore(data),
    )

    @Test
    fun missing_stored_value_keeps_the_lock_on() {
        flags["enabled"] = true
        val lock = lock_with(flowOf(emptyPreferences()))
        runBlocking { lock.follow_stored_value() }
        assertTrue(lock.enabled.value)
        assertTrue(lock.locked.value)
    }

    @Test
    fun unreadable_store_keeps_the_lock_on() {
        flags["enabled"] = true
        val lock = lock_with(flow<Preferences> { throw IOException("unreadable") })
        runBlocking { lock.follow_stored_value() }
        assertTrue(lock.enabled.value)
        assertTrue(lock.locked.value)
    }

    @Test
    fun damaged_file_is_replaced_and_keeps_the_lock_on() {
        flags["enabled"] = true
        val file = File(folder.root, "app_lock.preferences_pb")
        file.writeBytes(ByteArray(64) { 0xFF.toByte() })
        val store = PreferenceDataStoreFactory.create(corruptionHandler = lock_corruption_handler) { file }
        val key = booleanPreferencesKey("enabled")
        runBlocking {
            val lock = lock_with(flowOf(store.data.first()))
            lock.follow_stored_value()
            assertTrue(lock.enabled.value)
            assertTrue(lock.locked.value)
            store.edit { it[key] = true }
            assertEquals(true, store.data.first()[key])
        }
    }

    @Test
    fun failed_write_restores_the_previous_value() {
        val lock = lock_with(flowOf(emptyPreferences()))
        runBlocking { lock.set_enabled(true) }
        assertFalse(lock.enabled.value)
        assertFalse(flags.getValue("enabled"))
    }
}
