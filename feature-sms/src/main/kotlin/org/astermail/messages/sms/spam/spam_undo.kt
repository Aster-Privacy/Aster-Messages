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

package org.astermail.messages.sms.spam

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalResources
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.astermail.android.design.components.app_toast
import org.astermail.android.design.components.top_toast
import org.astermail.android.design.components.top_toast_defaults
import org.astermail.android.design.components.top_toast_queue
import org.astermail.messages.sms.R
import org.astermail.messages.sms.util.SafeLog

private class undo_entry(val revert: suspend () -> Unit, val commit: suspend () -> Unit)

@Stable
class spam_undo_state internal constructor(
    private val scope: CoroutineScope,
    private val commit_scope: CoroutineScope,
    private val undo_label: String,
    private val many_label: (Int) -> String,
    private val queue: top_toast_queue = app_toast.queue,
    private val window_ms: Long = undo_window_ms,
) {
    private val pending = ArrayList<undo_entry>()
    private var job: Job? = null

    fun push(message: String, commit: suspend () -> Unit = {}, revert: suspend () -> Unit) {
        pending.add(undo_entry(revert, commit))
        val text = if (pending.size == 1) message else many_label(pending.size)
        job?.cancel()
        val choice = CompletableDeferred<Boolean>()
        val toast = top_toast(
            message = text,
            action_label = undo_label,
            on_action = { choice.complete(true) },
            on_close = { choice.complete(false) },
            duration_ms = null,
        )
        queue.show(toast)
        job = scope.launch {
            val undone = try {
                withTimeoutOrNull(window_ms) { choice.await() } ?: false
            } finally {
                queue.dismiss(toast.key)
            }
            val entries = pending.toList()
            pending.clear()
            if (undone) {
                withContext(NonCancellable) { entries.asReversed().forEach { run_safely { it.revert() } } }
            } else {
                commit_all(entries)
            }
        }
    }

    fun flush() {
        if (pending.isEmpty()) return
        val entries = pending.toList()
        pending.clear()
        job?.cancel()
        commit_all(entries)
    }

    private fun commit_all(entries: List<undo_entry>) {
        if (entries.isEmpty()) return
        commit_scope.launch { entries.forEach { run_safely { it.commit() } } }
    }

    private suspend fun run_safely(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w("undo step failed", e)
        }
    }

    companion object {
        const val undo_window_ms = top_toast_defaults.undo_ms
    }
}

@Composable
fun remember_spam_undo_state(commit_scope: CoroutineScope = spam_commit_scope): spam_undo_state {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val state = remember(scope, resources, commit_scope) {
        spam_undo_state(
            scope = scope,
            commit_scope = commit_scope,
            undo_label = resources.getString(R.string.spam_undo),
            many_label = { count -> resources.getString(R.string.spam_changes_notice, count) },
        )
    }
    DisposableEffect(state) { onDispose { state.flush() } }
    return state
}

private val spam_commit_scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
