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

package org.astermail.messages.sms.send

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SendRetryTest {
    @Test
    fun only_transient_errors_retry() {
        assertTrue(RetryPolicy.is_transient(SmsSender.error_code_no_service))
        assertTrue(RetryPolicy.is_transient(SmsSender.error_code_radio_off))
        assertFalse(RetryPolicy.is_transient(SmsSender.error_code_invalid))
        assertFalse(RetryPolicy.is_transient(SmsSender.error_code_denied))
    }

    @Test
    fun backoff_doubles_and_caps() {
        assertEquals(30_000L, RetryPolicy.delay_ms(0))
        assertEquals(60_000L, RetryPolicy.delay_ms(1))
        assertEquals(120_000L, RetryPolicy.delay_ms(2))
        assertEquals(RetryPolicy.max_delay_ms, RetryPolicy.delay_ms(40))
    }

    @Test
    fun ledger_stops_after_max_attempts() {
        var now = 1_000L
        val ledger = RetryLedger(MemoryRetryLedgerStore()) { now }
        val delays = (1..RetryPolicy.max_attempts_no_service).map { ledger.plan(7L, SmsSender.error_code_no_service) }
        assertTrue(delays.all { it != null })
        assertEquals(RetryPolicy.max_attempts_no_service, ledger.attempts(7L))
        now += 1_000L
        assertNull(ledger.plan(7L, SmsSender.error_code_no_service))
    }

    @Test
    fun age_check_rejects_old_and_future_failures() {
        val failed_at = 10_000L
        assertTrue(RetryPolicy.is_within_age(failed_at, failed_at))
        assertTrue(RetryPolicy.is_within_age(failed_at, failed_at + RetryPolicy.max_age_ms))
        assertFalse(RetryPolicy.is_within_age(failed_at, failed_at + RetryPolicy.max_age_ms + 1))
        assertFalse(RetryPolicy.is_within_age(failed_at, failed_at - 1))
    }

    @Test
    fun ledger_remembers_first_failure() {
        var now = 5_000L
        val ledger = RetryLedger(MemoryRetryLedgerStore()) { now }
        assertNull(ledger.first_failed_at(8L))
        ledger.plan(8L, SmsSender.error_code_no_service)
        now += 60_000L
        ledger.plan(8L, SmsSender.error_code_no_service)
        assertEquals(5_000L, ledger.first_failed_at(8L))
    }

    @Test
    fun ledger_never_retries_permanent_errors() {
        val ledger = RetryLedger(MemoryRetryLedgerStore()) { 0L }
        assertNull(ledger.plan(3L, SmsSender.error_code_invalid))
        assertEquals(0, ledger.attempts(3L))
    }

    @Test
    fun clearing_resets_attempts() {
        val ledger = RetryLedger(MemoryRetryLedgerStore()) { 0L }
        ledger.plan(4L, SmsSender.error_code_no_service)
        ledger.clear(4L)
        assertEquals(0, ledger.attempts(4L))
    }

    @Test
    fun guard_blocks_double_dispatch() {
        val guard = DispatchGuard()
        assertTrue(guard.try_acquire(1L))
        assertFalse(guard.try_acquire(1L))
        assertTrue(guard.is_busy(1L))
        var ran = 0
        val inner = guard.with_lock(1L, busy = false) {
            ran++
            true
        }
        assertFalse(inner)
        assertEquals(0, ran)
        guard.release(1L)
        assertTrue(
            guard.with_lock(1L, busy = false) {
                ran++
                true
            },
        )
        assertEquals(1, ran)
        assertFalse(guard.is_busy(1L))
    }

    @Test
    fun guard_releases_after_exception() {
        val guard = DispatchGuard()
        val thrown = runCatching { guard.with_lock(2L, busy = Unit) { throw IllegalStateException() } }
        assertTrue(thrown.isFailure)
        assertFalse(guard.is_busy(2L))
    }
}
