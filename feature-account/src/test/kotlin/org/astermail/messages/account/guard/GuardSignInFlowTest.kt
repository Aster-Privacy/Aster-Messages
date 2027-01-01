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


package org.astermail.messages.account.guard

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.AsterAuthClient
import org.astermail.messages.account.api.GuardChallenge
import org.astermail.messages.account.api.GuardSignInApi
import org.astermail.messages.account.api.GuardSignInComplete
import org.astermail.messages.account.api.GuardSignInStatus
import org.astermail.messages.account.api.LoginRequest
import org.astermail.messages.account.guard.FakeGuardServer.Companion.BEGIN
import org.astermail.messages.account.guard.FakeGuardServer.Companion.CODE
import org.astermail.messages.account.guard.FakeGuardServer.Companion.COMPLETE
import org.astermail.messages.account.guard.FakeGuardServer.Companion.LOGIN
import org.astermail.messages.account.guard.FakeGuardServer.Companion.RESCUE
import org.astermail.messages.account.guard.FakeGuardServer.Companion.RESCUE_STATUS
import org.astermail.messages.account.guard.FakeGuardServer.Companion.STATUS
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class GuardSignInFlowTest {
    private val request_id = "00112233-4455-6677-8899-aabbccddeeff"
    private val device_id = "a1a2a3a4-b1b2-c1c2-d1d2-e1e2e3e4e5e6"
    private val base_ms = Instant.parse("2026-12-08T10:00:00Z").toEpochMilli()
    private val five_minutes = "2026-12-08T10:05:00Z"

    private class FakeDeps(private val scheduler: TestCoroutineScheduler, private val base_ms: Long, private val secure: Boolean = true) : GuardSignInDeps {
        val created = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        val generated = mutableListOf<GuardBoxKeys>()
        val completed = mutableListOf<GuardSignInComplete>()
        var complete_result: Result<Unit> = Result.success(Unit)

        override fun new_box_keys(): GuardBoxKeys = generate_guard_box_keys().also { generated.add(it) }
        override fun new_action_alias(): String = "alias-${created.size + 1}"
        override fun create_action_key(alias: String): ByteArray {
            created.add(alias)
            return byteArrayOf(0x04) + ByteArray(32) { 0x01 } + ByteArray(32) { if (it == 31) 0x03 else 0x02 }
        }
        override fun delete_action_key(alias: String) {
            deleted.add(alias)
        }
        override fun device_name(): String = "Test Phone"
        override fun now_ms(): Long = base_ms + scheduler.currentTime
        override fun pick_number(): Int = 42
        override fun device_secure(): Boolean = secure
        override suspend fun complete(complete: GuardSignInComplete): Result<Unit> {
            completed.add(complete)
            return complete_result
        }
    }

    private fun required_body(expires_at: String) =
        """{"error":"approval needed","code":"GUARD_REQUIRED","details":{"request_id":"$request_id","guard_token":"gt-1","expires_at":"$expires_at","user_id":"u-1","methods":["number","code"]}}"""

    private fun status(value: String) = FakeReply(200, """{"status":"$value","expires_at":"$five_minutes"}""")

    private class Harness(val server: FakeGuardServer, val client: AsterAuthClient, val deps: FakeDeps, val flow: GuardSignInFlow)

    private fun TestScope.harness(expires_at: String = five_minutes, secure: Boolean = true, routes: FakeGuardServer.() -> Unit): Harness {
        val server = FakeGuardServer()
        server.on(LOGIN) { FakeReply(403, required_body(expires_at)) }
        server.routes()
        val client = server.client(StandardTestDispatcher(testScheduler))
        val deps = FakeDeps(testScheduler, base_ms, secure)
        return Harness(server, client, deps, GuardSignInFlow(client, deps, backgroundScope))
    }

    private suspend fun challenge_from_login(client: AsterAuthClient): GuardChallenge {
        val error = runCatching { client.login(LoginRequest(user_hash = "h", password_hash = "p")) }.exceptionOrNull()
        assertTrue("login should raise GuardRequired, got $error", error is AccountApiError.GuardRequired)
        return (error as AccountApiError.GuardRequired).challenge
    }

    private fun sealed_complete(deps: FakeDeps): FakeReply {
        val keys = deps.generated.last()
        val sealed = GuardContextSeal.seal(
            ByteArray(20) { 9 },
            GuardContextSeal.code_secret_aad(UUID.fromString(device_id)),
            keys.x25519_pk,
            keys.mlkem_pk,
        )
        val body = """{"user_id":"u-1","username":"alex","email":"alex@astermail.org","csrf_token":"csrf-1","access_token":"at-1","guard":{"device_id":"$device_id","code_secret_sealed":"${GuardBase64.encode(sealed)}","approval_envelope":"ignored"}}"""
        return FakeReply(200, body, listOf("aster_refresh=rt-1; Path=/; HttpOnly; Secure"))
    }

    private fun assert_keys_released(deps: FakeDeps) {
        assertEquals(deps.created, deps.deleted)
        deps.generated.forEach { keys ->
            assertTrue(keys.x25519_sk.all { it == 0.toByte() })
            assertTrue(keys.mlkem_sk.all { it == 0.toByte() })
            assertTrue(keys.ed25519_sk.all { it == 0.toByte() })
        }
    }

    @Test
    fun approval_on_another_device_completes_the_sign_in() = runTest {
        val h = harness {
            on(BEGIN) { status("pending") }
            on(STATUS) { status("pending") }
            on(STATUS) { status("approved") }
        }
        h.server.on(COMPLETE) { sealed_complete(h.deps) }
        val challenge = challenge_from_login(h.client)
        assertEquals("gt-1", challenge.guard_token)
        assertEquals("1", h.server.calls.first().request.header("x-aster-guard"))

        h.flow.start(challenge)
        runCurrent()
        val waiting = h.flow.state.value as GuardWaitState.waiting
        assertEquals(42, waiting.number)
        assertEquals(300L, waiting.seconds_left)

        val begin = h.server.calls.single { it.path.endsWith("/sign-in/begin") }
        assertEquals("gt-1", begin.request.header("x-aster-guard-token"))
        val body = begin.json()
        val device = body["device"]!!.jsonObject
        val keys = h.deps.generated.single()
        assertEquals("mobile", device["device_type"]!!.jsonPrimitive.content)
        assertEquals("Test Phone", device["name"]!!.jsonPrimitive.content)
        assertEquals(GuardBase64.encode(keys.x25519_pk), device["x25519_pk"]!!.jsonPrimitive.content)
        assertEquals(GuardBase64.encode(keys.mlkem_pk), device["mlkem_pk"]!!.jsonPrimitive.content)
        assertEquals(GuardBase64.encode(keys.ed25519_pk), device["ed25519_pk"]!!.jsonPrimitive.content)
        val action_pk = GuardBase64.decode(device["action_pk"]!!.jsonPrimitive.content)
        assertEquals(33, action_pk.size)
        assertEquals(0x03.toByte(), action_pk[0])
        assertEquals(
            GuardDigests.device_fingerprint(keys.ed25519_pk, keys.mlkem_pk, keys.x25519_pk, action_pk),
            waiting.device_fingerprint,
        )
        assertEquals(2, body["envelope_versions"]!!.jsonArray.single().jsonPrimitive.int)
        assertArrayEquals(
            GuardDigests.number_hash(UUID.fromString(request_id), 42),
            GuardBase64.decode(body["number_hash"]!!.jsonPrimitive.content),
        )

        advanceTimeBy(2_001)
        assertTrue(h.flow.state.value is GuardWaitState.waiting)
        advanceTimeBy(2_000)
        runCurrent()

        assertEquals(GuardWaitState.done, h.flow.state.value)
        val completed = h.deps.completed.single()
        assertEquals("rt-1", completed.login.refresh_token)
        assertEquals("at-1", completed.login.access_token)
        assertEquals(device_id, completed.guard!!.device_id)
        assertEquals("gt-1", h.server.calls.single { it.path.endsWith("/sign-in/complete") }.request.header("x-aster-guard-token"))
        assert_keys_released(h.deps)
    }

    @Test
    fun a_code_secret_that_does_not_open_stops_the_sign_in() = runTest {
        val h = harness {
            on(BEGIN) { status("pending") }
            on(STATUS) { status("approved") }
        }
        h.server.on(COMPLETE) {
            val body = """{"user_id":"u-1","username":"alex","email":"alex@astermail.org","csrf_token":"csrf-1","access_token":"at-1","guard":{"device_id":"$device_id","code_secret_sealed":"${GuardBase64.encode(ByteArray(64) { 7 })}","approval_envelope":"ignored"}}"""
            FakeReply(200, body, listOf("aster_refresh=rt-1; Path=/; HttpOnly; Secure"))
        }
        h.flow.start(challenge_from_login(h.client))
        runCurrent()
        advanceTimeBy(2_001)
        runCurrent()

        assertEquals(GuardWaitState.failed, h.flow.state.value)
        assertTrue(h.deps.completed.isEmpty())
        assert_keys_released(h.deps)
    }

    private fun completion_without_binding(guard_json: String?): FakeReply {
        val guard_part = guard_json?.let { ""","guard":$it""" } ?: ""
        val body = """{"user_id":"u-1","username":"alex","email":"alex@astermail.org","csrf_token":"csrf-1","access_token":"at-1"$guard_part}"""
        return FakeReply(200, body, listOf("aster_refresh=rt-1; Path=/; HttpOnly; Secure"))
    }

    private suspend fun TestScope.assert_unbound_completion_fails(guard_json: String?) {
        val h = harness {
            on(BEGIN) { status("pending") }
            on(STATUS) { status("approved") }
        }
        h.server.on(COMPLETE) { completion_without_binding(guard_json) }
        h.flow.start(challenge_from_login(h.client))
        runCurrent()
        advanceTimeBy(2_001)
        runCurrent()

        assertEquals(GuardWaitState.failed, h.flow.state.value)
        assertTrue(h.deps.completed.isEmpty())
        assert_keys_released(h.deps)
    }

    @Test
    fun a_completion_without_a_guard_object_stops_the_sign_in() = runTest {
        assert_unbound_completion_fails(null)
    }

    @Test
    fun a_completion_with_an_empty_sealed_code_secret_stops_the_sign_in() = runTest {
        assert_unbound_completion_fails("""{"device_id":"$device_id","code_secret_sealed":""}""")
    }

    @Test
    fun wrong_code_shows_a_notice_and_the_right_code_signs_in() = runTest {
        val h = harness {
            on(BEGIN) { status("pending") }
            always(STATUS) { status("pending") }
            on(CODE) { FakeReply(400, """{"error":"bad code","code":"GUARD_CODE_INVALID"}""") }
            on(CODE) { status("approved") }
        }
        h.server.on(COMPLETE) { sealed_complete(h.deps) }
        h.flow.start(challenge_from_login(h.client))
        runCurrent()

        h.flow.submit_code("ab-12c")
        runCurrent()
        val waiting = h.flow.state.value as GuardWaitState.waiting
        assertEquals(GuardWaitNotice.wrong_code, waiting.notice)
        assertEquals("AB12C", h.server.calls.last { it.path.endsWith("/sign-in/code") }.json()["code"]!!.jsonPrimitive.content)

        h.flow.submit_code("XY34Z")
        runCurrent()
        assertEquals(GuardWaitState.done, h.flow.state.value)
        assertEquals(1, h.deps.completed.size)
        assert_keys_released(h.deps)
    }

    @Test
    fun a_late_code_error_does_not_undo_an_approved_sign_in() = runTest {
        val h = harness {
            on(BEGIN) { status("pending") }
            on(STATUS) { status("approved") }
        }
        h.server.on(COMPLETE) { sealed_complete(h.deps) }
        val code_gate = CompletableDeferred<Unit>()
        val complete_gate = CompletableDeferred<Unit>()
        val api = object : GuardSignInApi by h.client {
            override suspend fun sign_in_code(token: String, code: String): GuardSignInStatus {
                withContext(NonCancellable) { code_gate.await() }
                throw AccountApiError.GuardRequestGone
            }

            override suspend fun sign_in_complete(token: String): GuardSignInComplete {
                complete_gate.await()
                return h.client.sign_in_complete(token)
            }
        }
        val flow = GuardSignInFlow(api, h.deps, backgroundScope)
        flow.start(challenge_from_login(h.client))
        runCurrent()
        flow.submit_code("AB12C")
        runCurrent()
        advanceTimeBy(GUARD_POLL_INTERVAL_MS)
        runCurrent()
        assertEquals(GuardWaitState.approved, flow.state.value)

        code_gate.complete(Unit)
        runCurrent()
        assertEquals(GuardWaitState.approved, flow.state.value)

        complete_gate.complete(Unit)
        runCurrent()
        assertEquals(GuardWaitState.done, flow.state.value)
        assertEquals(1, h.deps.completed.size)
    }

    @Test
    fun denial_stops_polling_and_releases_keys() = runTest {
        val h = harness {
            on(BEGIN) { status("pending") }
            always(STATUS) { status("denied") }
        }
        h.flow.start(challenge_from_login(h.client))
        runCurrent()
        advanceTimeBy(2_001)
        assertEquals(GuardWaitState.denied, h.flow.state.value)
        advanceTimeBy(20_000)
        assertEquals(1, h.server.count("/api/core/v1/guard/sign-in/status"))
        assertTrue(h.deps.completed.isEmpty())
        assert_keys_released(h.deps)
    }

    @Test
    fun request_times_out_when_nobody_answers() = runTest {
        val ten_seconds = "2026-12-08T10:00:10Z"
        val h = harness(expires_at = ten_seconds) {
            on(BEGIN) { FakeReply(200, """{"status":"pending","expires_at":"$ten_seconds"}""") }
            always(STATUS) { FakeReply(200, """{"status":"pending","expires_at":"$ten_seconds"}""") }
        }
        h.flow.start(challenge_from_login(h.client))
        runCurrent()
        assertEquals(10L, (h.flow.state.value as GuardWaitState.waiting).seconds_left)
        advanceTimeBy(3_001)
        assertEquals(7L, (h.flow.state.value as GuardWaitState.waiting).seconds_left)
        advanceTimeBy(8_000)
        assertEquals(GuardWaitState.expired, h.flow.state.value)
        val polls = h.server.count("/api/core/v1/guard/sign-in/status")
        advanceTimeBy(20_000)
        assertEquals(polls, h.server.count("/api/core/v1/guard/sign-in/status"))
        assert_keys_released(h.deps)
    }

    @Test
    fun rescue_code_starts_a_rescue_and_reports_when_it_applies() = runTest {
        val h = harness {
            on(BEGIN) { status("pending") }
            always(STATUS) { status("pending") }
            on(RESCUE) { FakeReply(200, """{"rescue_id":"r-1","apply_after":"2026-12-09T10:00:00Z"}""") }
            on(RESCUE_STATUS) { FakeReply(200, """{"status":"pending","apply_after":"2026-12-09T10:00:00Z"}""") }
            on(RESCUE_STATUS) { FakeReply(200, """{"status":"applied"}""") }
        }
        h.flow.start(challenge_from_login(h.client))
        runCurrent()

        h.flow.open_rescue()
        assertEquals(GuardWaitState.rescue_entry(), h.flow.state.value)
        h.flow.submit_rescue("not a code")
        runCurrent()
        assertEquals(GuardWaitState.rescue_entry(GuardRescueNotice.invalid), h.flow.state.value)
        assertEquals(0, h.server.count("/api/core/v1/guard/sign-in/rescue"))

        h.flow.submit_rescue("bcdfg-hjkmn-23456-789bc-dfghj")
        runCurrent()
        assertEquals(GuardWaitState.rescue_waiting("2026-12-09T10:00:00Z"), h.flow.state.value)
        val rescue = h.server.calls.single { it.path.endsWith("/sign-in/rescue") }
        assertEquals("BCDFGHJKMN23456789BCDFGHJ", rescue.json()["rescue_code"]!!.jsonPrimitive.content)
        assertEquals("gt-1", rescue.request.header("x-aster-guard-token"))
        val rescue_status = h.server.calls.first { it.path.endsWith("/rescue/status") }
        assertEquals("r-1", rescue_status.request.url.queryParameter("id"))
        assertNull(rescue_status.request.header("x-aster-guard-token"))
        assert_keys_released(h.deps)

        advanceTimeBy(60_001)
        assertEquals(GuardWaitState.rescue_applied, h.flow.state.value)
        assertTrue(h.deps.completed.isEmpty())
    }

    @Test
    fun cancel_stops_everything_and_releases_keys() = runTest {
        val h = harness {
            on(BEGIN) { status("pending") }
            always(STATUS) { status("pending") }
        }
        h.flow.start(challenge_from_login(h.client))
        runCurrent()
        h.flow.cancel()
        assertEquals(GuardWaitState.idle, h.flow.state.value)
        advanceTimeBy(30_000)
        assertEquals(0, h.server.count("/api/core/v1/guard/sign-in/status"))
        assert_keys_released(h.deps)
    }

    @Test
    fun paused_account_waits_then_retry_begins_again() = runTest {
        val h = harness {
            on(BEGIN) { FakeReply(429, """{"error":"paused","code":"GUARD_PAUSED","details":{"retry_after_secs":30}}""") }
            on(BEGIN) { status("pending") }
            always(STATUS) { status("pending") }
        }
        h.flow.start(challenge_from_login(h.client))
        runCurrent()
        assertEquals(GuardWaitState.paused(30), h.flow.state.value)
        assertEquals(h.deps.created, h.deps.deleted)

        h.flow.retry()
        runCurrent()
        assertTrue(h.flow.state.value is GuardWaitState.waiting)
        assertEquals(2, h.deps.created.size)
        assertEquals(2, h.deps.generated.size)
        h.flow.cancel()
        assert_keys_released(h.deps)
    }

    @Test
    fun phone_without_a_screen_lock_is_told_to_set_one() = runTest {
        val h = harness(secure = false) {
            on(BEGIN) { status("pending") }
        }
        h.flow.start(challenge_from_login(h.client))
        runCurrent()
        assertEquals(GuardWaitState.error(GuardProblem.no_lock_screen), h.flow.state.value)
        assertEquals(0, h.server.count("/api/core/v1/guard/sign-in/begin"))
        assertTrue(h.deps.created.isEmpty())
    }

    @Test
    fun local_completion_failure_ends_in_failed_and_releases_keys() = runTest {
        val h = harness {
            on(BEGIN) { status("approved") }
        }
        h.server.on(COMPLETE) { sealed_complete(h.deps) }
        h.deps.complete_result = Result.failure(AccountApiError.PendingLoginExpired)
        h.flow.start(challenge_from_login(h.client))
        runCurrent()
        assertEquals(GuardWaitState.failed, h.flow.state.value)
        assertEquals(1, h.deps.completed.size)
        assert_keys_released(h.deps)
    }
}
