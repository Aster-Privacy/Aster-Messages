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

package org.astermail.messages.account

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.LoginPinSource
import org.astermail.messages.account.api.LoginProof
import org.astermail.messages.account.api.LoginResponse
import org.astermail.messages.account.api.PendingLoginEnrollment
import org.astermail.messages.account.storage.SecretStore
import org.astermail.messages.account.storage.SecretStoreUnavailable
import org.astermail.messages.account.storage.namespaces_in
import org.astermail.messages.sms.settings.AppSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class AccountRepositorySessionTest {
    private class MemoryStore : DataStore<Preferences> {
        private val mutex = Mutex()
        private val flow = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = flow

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock { transform(flow.value).also { flow.value = it } }

        fun has_parked_accounts(): Boolean = flow.value.asMap().keys.any { it.name == "parked_accounts" }
    }

    private class MemoryPins : LoginPinSource {
        var entries: List<String> = emptyList()
        override fun is_pinned(keys: List<String>): Boolean = LoginProof.is_pinned(entries, keys)
        override fun pin(keys: List<String>) {
            entries = LoginProof.add_pins(entries, keys)
        }
    }

    @get:Rule
    val folder = TemporaryFolder()

    private val values = ConcurrentHashMap<String, String>()

    @Volatile
    private var failing_moves = 0

    private val secrets = mockk<SecretStore> {
        every { this@mockk.get(any()) } answers { values[firstArg<String>()] }
        every { require(any()) } answers { values[firstArg<String>()] }
        every { get_scoped(any(), any()) } answers { values["${firstArg<String>()}/${secondArg<String>()}"] }
        every { namespaces() } answers { namespaces_in(values.keys) }
        every { put(any(), any()) } answers {
            val value = secondArg<String?>()
            if (value == null) values.remove(firstArg<String>()) else values.put(firstArg<String>(), value)
            Unit
        }
        every { remove(any(), any()) } answers {
            val namespace = secondArg<String?>()
            firstArg<Collection<String>>().forEach { values.remove(scoped_name(namespace, it)) }
            true
        }
        every { move(any(), any(), any()) } answers {
            if (failing_moves > 0) {
                failing_moves -= 1
                throw SecretStoreUnavailable(IllegalStateException("keystore"))
            }
            firstArg<Collection<String>>().forEach { name ->
                val value = values.remove(scoped_name(secondArg(), name))
                val target = scoped_name(thirdArg(), name)
                if (value == null) values.remove(target) else values.put(target, value)
            }
            true
        }
    }

    private val client = mockk<AsterAuthClient>()
    private val store = MemoryStore()
    private val pins = MemoryPins()
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, _ -> },
    )
    private val context = mockk<Context>(relaxed = true)
    private val repo = repo_with(store)

    private fun repo_with(store: DataStore<Preferences>) = AccountRepository(
        context = context,
        settings = mockk<AppSettings>(relaxed = true),
        scope = scope,
        client = client,
        secrets = secrets,
        login_pins = pins,
        store = store,
    )

    @After
    fun tear_down() {
        scope.cancel()
    }

    private fun scoped_name(namespace: String?, name: String): String = if (namespace == null) name else "$namespace/$name"

    private fun session(id: String) = LoginResponse(
        user_id = id,
        username = id,
        email = "$id@example.org",
        csrf_token = "csrf_$id",
        access_token = "access_$id",
        refresh_token = "refresh_$id",
    )

    private suspend fun sign_in(id: String, enrollment: PendingLoginEnrollment? = null): Result<Unit> =
        repo.complete_registration(session(id), "password", "hash_$id", enrollment)

    private fun trust_device_for(id: String) {
        values["trusted_device"] = "token_$id"
        values["trusted_device_email"] = "$id@example.org"
    }

    private fun reject_session_of(id: String) {
        coEvery { client.logout("access_$id", any()) } throws AccountApiError.Unauthorized
        coEvery { client.refresh("refresh_$id", any(), any()) } throws AccountApiError.Unauthorized
    }

    @Test
    fun new_account_is_pinned_without_waiting_for_enrollment() = runBlocking {
        coEvery { client.enroll_password_v2(any(), any(), any()) } throws AccountApiError.Network
        assertTrue(sign_in("a", PendingLoginEnrollment(ByteArray(32), ByteArray(32))).isSuccess)
        assertEquals(listOf("u:a", "h:hash_a"), pins.entries)
    }

    @Test
    fun sign_out_forgets_the_trusted_device_when_the_session_is_rejected() = runBlocking {
        assertTrue(sign_in("a").isSuccess)
        trust_device_for("a")
        reject_session_of("a")
        repo.sign_out()
        assertNull(values["trusted_device"])
        assertNull(values["trusted_device_email"])
        assertEquals(AccountState.signed_out, repo.state.value)
    }

    @Test
    fun sign_out_forgets_the_trusted_device_when_another_account_takes_over() = runBlocking {
        assertTrue(sign_in("b").isSuccess)
        assertTrue(repo.begin_add_account())
        assertTrue(sign_in("a").isSuccess)
        trust_device_for("a")
        reject_session_of("a")
        repo.sign_out()
        assertNull(values["trusted_device"])
        assertNull(values["trusted_device_email"])
        assertEquals("b", values["user_id"])
    }

    @Test
    fun every_account_stays_signed_in_when_the_account_file_is_damaged() = runBlocking {
        assertTrue(sign_in("b").isSuccess)
        assertTrue(repo.begin_add_account())
        assertTrue(sign_in("a").isSuccess)
        val saved = values.toMap()
        val file = File(folder.root, "account_prefs.preferences_pb")
        file.writeBytes(ByteArray(64) { 0xFF.toByte() })
        val reopened = repo_with(
            PreferenceDataStoreFactory.create(corruptionHandler = account_corruption_handler) { file },
        )
        reopened.restore()
        assertEquals("a@example.org", (reopened.state.value as AccountState.signed_in).email_display)
        val others = withTimeout(5_000) { reopened.snapshot.first { it.others.isNotEmpty() } }.others
        assertEquals(listOf(StoredAccount(id = "b", email = "b@example.org")), others)
        assertEquals(saved, values.toMap())
    }

    @Test
    fun active_account_stays_signed_in_when_it_cannot_be_parked() = runBlocking {
        assertTrue(sign_in("a").isSuccess)
        assertTrue(repo.begin_add_account())
        failing_moves = 1
        assertTrue(sign_in("b").isFailure)
        assertEquals("refresh_a", values["refresh_token"])
        assertEquals("a", values["user_id"])
        assertFalse(store.has_parked_accounts())
        assertEquals("a@example.org", (repo.state.value as AccountState.signed_in).email_display)
    }

    @Test
    fun removed_account_stays_removed_when_it_becomes_active_meanwhile() = runBlocking {
        assertTrue(sign_in("b").isSuccess)
        assertTrue(repo.begin_add_account())
        assertTrue(sign_in("a").isSuccess)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        coEvery { client.logout("access_b", any()) } coAnswers {
            started.complete(Unit)
            release.await()
        }
        reject_session_of("a")
        val removal = async(Dispatchers.Default) { repo.remove_account("b") }
        started.await()
        assertTrue(runCatching { repo.with_session<Unit> { _, _ -> throw AccountApiError.Unauthorized } }.isFailure)
        assertEquals("b", values["user_id"])
        release.complete(Unit)
        removal.await()
        assertTrue(values.keys.none { it.endsWith("token") || it.endsWith("user_id") })
        assertFalse(store.has_parked_accounts())
        assertEquals(AccountState.signed_out, repo.state.value)
    }
}
