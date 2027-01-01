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

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.astermail.messages.account.api.AccountApiError
import org.astermail.messages.account.api.GUARD_DEVICE_TYPE_MOBILE
import org.astermail.messages.account.api.GUARD_ENVELOPE_VERSION
import org.astermail.messages.account.api.GuardChallenge
import org.astermail.messages.account.api.GuardDeviceKeys
import org.astermail.messages.account.api.GuardSignInApi
import org.astermail.messages.account.api.GuardSignInBegin
import org.astermail.messages.account.api.GuardSignInComplete
import java.time.Instant
import java.util.UUID

interface GuardSignInDeps {
    fun new_box_keys(): GuardBoxKeys
    fun new_action_alias(): String
    fun create_action_key(alias: String): ByteArray
    fun delete_action_key(alias: String)
    fun device_name(): String
    fun now_ms(): Long
    fun pick_number(): Int
    fun device_secure(): Boolean
    suspend fun complete(complete: GuardSignInComplete): Result<Unit>
}

enum class GuardProblem { network, unavailable, generic, no_lock_screen }

sealed interface GuardWaitNotice {
    data object wrong_code : GuardWaitNotice
    data class retry(val retry_after_secs: Long) : GuardWaitNotice
    data object network : GuardWaitNotice
}

sealed interface GuardRescueNotice {
    data object invalid : GuardRescueNotice
    data class retry(val retry_after_secs: Long) : GuardRescueNotice
    data object network : GuardRescueNotice
}

sealed interface GuardWaitState {
    data object idle : GuardWaitState
    data object starting : GuardWaitState
    data class waiting(
        val number: Int,
        val seconds_left: Long,
        val device_fingerprint: String,
        val notice: GuardWaitNotice? = null,
    ) : GuardWaitState
    data class retry(val retry_after_secs: Long) : GuardWaitState
    data class paused(val retry_after_secs: Long) : GuardWaitState
    data class error(val problem: GuardProblem) : GuardWaitState
    data object approved : GuardWaitState
    data object done : GuardWaitState
    data object denied : GuardWaitState
    data object expired : GuardWaitState
    data class held(val apply_after: String) : GuardWaitState
    data object failed : GuardWaitState
    data class rescue_entry(val notice: GuardRescueNotice? = null, val busy: Boolean = false) : GuardWaitState
    data class rescue_waiting(val apply_after: String) : GuardWaitState
    data object rescue_applied : GuardWaitState
    data object rescue_stopped : GuardWaitState
}

const val GUARD_POLL_INTERVAL_MS = 2_000L
const val GUARD_RESCUE_POLL_INTERVAL_MS = 60_000L
const val GUARD_TICK_MS = 1_000L
const val GUARD_DEFAULT_WINDOW_MS = 5 * 60_000L

class GuardSignInFlow(
    private val api: GuardSignInApi,
    private val deps: GuardSignInDeps,
    private val scope: CoroutineScope,
) {
    private val state_flow = MutableStateFlow<GuardWaitState>(GuardWaitState.idle)
    val state: StateFlow<GuardWaitState> = state_flow.asStateFlow()

    private var challenge: GuardChallenge? = null
    private var keys: GuardBoxKeys? = null
    private var action_alias: String? = null
    private var number: Int = 0
    private var device_fingerprint: String = ""
    private var expires_at_ms: Long = 0
    private var begin_job: Job? = null
    private var poll_job: Job? = null
    private var rescue_job: Job? = null
    private var action_job: Job? = null
    private var finish_job: Job? = null
    private var finishing = false

    fun start(challenge: GuardChallenge) {
        if (state_flow.value != GuardWaitState.idle) return
        this.challenge = challenge
        state_flow.value = GuardWaitState.starting
        begin_job = scope.launch { begin(challenge) }
    }

    fun retry() {
        val current = state_flow.value
        if (current !is GuardWaitState.retry && current !is GuardWaitState.paused && current !is GuardWaitState.error) return
        val c = challenge ?: return
        state_flow.value = GuardWaitState.starting
        begin_job = scope.launch { begin(c) }
    }

    fun open_rescue() {
        if (state_flow.value !is GuardWaitState.waiting) return
        poll_job?.cancel()
        state_flow.value = GuardWaitState.rescue_entry()
    }

    fun close_rescue() {
        val current = state_flow.value as? GuardWaitState.rescue_entry ?: return
        if (current.busy) return
        start_polling()
    }

    fun submit_rescue(input: String) {
        val current = state_flow.value as? GuardWaitState.rescue_entry ?: return
        if (current.busy) return
        val c = challenge ?: return
        val normalized = GuardCode.normalize_rescue(input)
        if (normalized == null) {
            state_flow.value = current.copy(notice = GuardRescueNotice.invalid)
            return
        }
        state_flow.value = current.copy(busy = true, notice = null)
        action_job = scope.launch {
            try {
                val result = api.sign_in_rescue(c.guard_token, normalized)
                challenge = null
                release_keys()
                watch_rescue(result.rescue_id, result.apply_after)
            } catch (t: CancellationException) {
                throw t
            } catch (t: AccountApiError.GuardRetry) {
                state_flow.value = GuardWaitState.rescue_entry(GuardRescueNotice.retry(t.retry_after_secs))
            } catch (t: AccountApiError.GuardRequestGone) {
                stop_with(GuardWaitState.expired)
            } catch (t: AccountApiError.Network) {
                state_flow.value = GuardWaitState.rescue_entry(GuardRescueNotice.network)
            } catch (t: Throwable) {
                state_flow.value = GuardWaitState.rescue_entry(GuardRescueNotice.invalid)
            }
        }
    }

    fun submit_code(code: String) {
        if (state_flow.value !is GuardWaitState.waiting) return
        val c = challenge ?: return
        val normalized = GuardCode.normalize_code(code)
        if (normalized.isEmpty()) return
        action_job?.cancel()
        action_job = scope.launch {
            try {
                val status = api.sign_in_code(c.guard_token, normalized).status
                if (status == STATUS_APPROVED || is_waiting()) apply_status(status, null)
            } catch (t: CancellationException) {
                throw t
            } catch (t: AccountApiError.GuardRetry) {
                set_notice(GuardWaitNotice.retry(t.retry_after_secs))
            } catch (t: AccountApiError.GuardWrongCode) {
                set_notice(GuardWaitNotice.wrong_code)
            } catch (t: AccountApiError.Network) {
                set_notice(GuardWaitNotice.network)
            } catch (t: Throwable) {
                if (is_waiting()) handle_error(t)
            }
        }
    }

    fun cancel() {
        begin_job?.cancel()
        poll_job?.cancel()
        rescue_job?.cancel()
        action_job?.cancel()
        finish_job?.cancel()
        challenge = null
        release_keys()
        finishing = false
        state_flow.value = GuardWaitState.idle
    }

    private suspend fun begin(c: GuardChallenge) {
        val request_id = runCatching { UUID.fromString(c.request_id) }.getOrNull()
        if (request_id == null) {
            stop_with(GuardWaitState.failed)
            return
        }
        if (!deps.device_secure()) {
            stop_with(GuardWaitState.error(GuardProblem.no_lock_screen))
            return
        }
        number = deps.pick_number()
        expires_at_ms = parse_ms(c.expires_at)
        val number_hash = GuardBase64.encode(GuardDigests.number_hash(request_id, number))
        try {
            release_keys()
            val fresh = deps.new_box_keys()
            keys = fresh
            val alias = deps.new_action_alias()
            action_alias = alias
            val action_pk = GuardDigests.compress_p256(deps.create_action_key(alias))
            device_fingerprint = GuardDigests.device_fingerprint(
                fresh.ed25519_pk,
                fresh.mlkem_pk,
                fresh.x25519_pk,
                action_pk,
            )
            val response = api.sign_in_begin(
                c.guard_token,
                GuardSignInBegin(
                    device = GuardDeviceKeys(
                        ed25519_pk = GuardBase64.encode(fresh.ed25519_pk),
                        mlkem_pk = GuardBase64.encode(fresh.mlkem_pk),
                        x25519_pk = GuardBase64.encode(fresh.x25519_pk),
                        action_pk = GuardBase64.encode(action_pk),
                        device_type = GUARD_DEVICE_TYPE_MOBILE,
                        name = deps.device_name(),
                    ),
                    envelope_versions = listOf(GUARD_ENVELOPE_VERSION),
                    number_hash = number_hash,
                ),
            )
            if (response.expires_at.isNotBlank()) expires_at_ms = parse_ms(response.expires_at)
            if (!apply_status(response.status, null)) start_polling()
        } catch (t: CancellationException) {
            throw t
        } catch (t: AccountApiError.GuardRetry) {
            release_keys()
            state_flow.value = if (t.code == PAUSED_CODE) {
                GuardWaitState.paused(t.retry_after_secs)
            } else {
                GuardWaitState.retry(t.retry_after_secs)
            }
        } catch (t: Throwable) {
            handle_error(t)
        }
    }

    private fun start_polling() {
        poll_job?.cancel()
        state_flow.value = GuardWaitState.waiting(number, seconds_left(), device_fingerprint)
        poll_job = scope.launch {
            var elapsed = 0L
            while (true) {
                delay(GUARD_TICK_MS)
                elapsed += GUARD_TICK_MS
                if (deps.now_ms() >= expires_at_ms) {
                    stop_with(GuardWaitState.expired)
                    return@launch
                }
                val current = state_flow.value
                if (current is GuardWaitState.waiting) {
                    state_flow.value = current.copy(seconds_left = seconds_left())
                }
                if (elapsed % GUARD_POLL_INTERVAL_MS != 0L) continue
                val c = challenge ?: return@launch
                try {
                    val status = api.sign_in_status(c.guard_token)
                    if (status.status == STATUS_APPROVED) action_job?.cancel()
                    if (apply_status(status.status, status.apply_after)) return@launch
                } catch (t: CancellationException) {
                    throw t
                } catch (t: AccountApiError.GuardRetry) {
                    delay(t.retry_after_secs.coerceIn(1, 60) * 1000)
                } catch (t: Throwable) {
                    if (t is AccountApiError.GuardDevicePending || t is AccountApiError.GuardRequestGone) {
                        handle_error(t)
                        return@launch
                    }
                }
            }
        }
    }

    private fun watch_rescue(rescue_id: String, apply_after: String) {
        rescue_job?.cancel()
        state_flow.value = GuardWaitState.rescue_waiting(apply_after)
        rescue_job = scope.launch {
            while (true) {
                try {
                    val status = api.rescue_status(rescue_id)
                    when (status.status) {
                        RESCUE_APPLIED -> {
                            state_flow.value = GuardWaitState.rescue_applied
                            return@launch
                        }
                        RESCUE_VETOED, RESCUE_CANCELLED -> {
                            state_flow.value = GuardWaitState.rescue_stopped
                            return@launch
                        }
                        else -> if (status.apply_after.isNotBlank()) {
                            state_flow.value = GuardWaitState.rescue_waiting(status.apply_after)
                        }
                    }
                } catch (t: CancellationException) {
                    throw t
                } catch (t: Throwable) {
                    if (t is AccountApiError.GuardRequestGone || t is AccountApiError.GuardDisabled) {
                        state_flow.value = GuardWaitState.expired
                        return@launch
                    }
                }
                delay(GUARD_RESCUE_POLL_INTERVAL_MS)
            }
        }
    }

    private fun apply_status(status: String, apply_after: String?): Boolean = when (status) {
        STATUS_APPROVED -> {
            poll_job?.cancel()
            if (finish_job?.isActive != true) finish_job = scope.launch { finish() }
            true
        }
        STATUS_DENIED -> {
            stop_with(GuardWaitState.denied)
            true
        }
        STATUS_EXPIRED, STATUS_COMPLETED -> {
            stop_with(GuardWaitState.expired)
            true
        }
        STATUS_RESCUE_PENDING -> {
            stop_with(GuardWaitState.held(apply_after.orEmpty()))
            true
        }
        else -> false
    }

    private suspend fun finish() {
        val c = challenge ?: return
        if (finishing) return
        finishing = true
        state_flow.value = GuardWaitState.approved
        try {
            val complete = api.sign_in_complete(c.guard_token)
            if (!binding_holds(complete)) {
                stop_with(GuardWaitState.failed)
                return
            }
            val result = deps.complete(complete)
            val failure = result.exceptionOrNull()
            if (failure == null) stop_with(GuardWaitState.done) else handle_error(failure)
        } catch (t: CancellationException) {
            throw t
        } catch (t: Throwable) {
            handle_error(t)
        } finally {
            finishing = false
        }
    }

    private fun binding_holds(complete: GuardSignInComplete): Boolean {
        val guard = complete.guard ?: return false
        val sealed = guard.code_secret_sealed.takeIf { it.isNotEmpty() } ?: return false
        val k = keys ?: return false
        val device_id = runCatching { UUID.fromString(guard.device_id) }.getOrNull() ?: return false
        val secret = runCatching {
            GuardContextSeal.open(
                GuardBase64.decode(sealed),
                GuardContextSeal.code_secret_aad(device_id),
                k.x25519_sk,
                k.mlkem_sk,
            )
        }.getOrNull() ?: return false
        secret.fill(0)
        return true
    }

    private fun handle_error(t: Throwable) {
        when (t) {
            is AccountApiError.GuardDevicePending -> stop_with(GuardWaitState.held(t.activates_at))
            is AccountApiError.GuardRequestGone -> stop_with(GuardWaitState.expired)
            is AccountApiError.GuardDisabled -> stop_with(GuardWaitState.error(GuardProblem.unavailable))
            is AccountApiError.Network -> stop_with(GuardWaitState.error(GuardProblem.network))
            is AccountApiError.Server -> stop_with(GuardWaitState.error(GuardProblem.generic))
            else -> stop_with(GuardWaitState.failed)
        }
    }

    private fun set_notice(notice: GuardWaitNotice) {
        val current = state_flow.value
        if (current is GuardWaitState.waiting) state_flow.value = current.copy(notice = notice)
    }

    private fun is_waiting(): Boolean = state_flow.value is GuardWaitState.waiting

    private fun seconds_left(): Long = ((expires_at_ms - deps.now_ms()) / 1000).coerceAtLeast(0)

    private fun stop_with(next: GuardWaitState) {
        poll_job?.cancel()
        release_keys()
        state_flow.value = next
    }

    private fun release_keys() {
        keys?.wipe()
        keys = null
        action_alias?.let { runCatching { deps.delete_action_key(it) } }
        action_alias = null
    }

    private fun parse_ms(value: String): Long =
        runCatching { Instant.parse(value).toEpochMilli() }.getOrDefault(deps.now_ms() + GUARD_DEFAULT_WINDOW_MS)

    companion object {
        const val STATUS_APPROVED = "approved"
        const val STATUS_DENIED = "denied"
        const val STATUS_EXPIRED = "expired"
        const val STATUS_COMPLETED = "completed"
        const val STATUS_RESCUE_PENDING = "rescue_pending"
        const val RESCUE_APPLIED = "applied"
        const val RESCUE_VETOED = "vetoed"
        const val RESCUE_CANCELLED = "cancelled"
        const val PAUSED_CODE = "GUARD_PAUSED"
    }
}
