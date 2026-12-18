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

package org.astermail.messages.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.backup.BackupFormat
import org.astermail.messages.sms.backup.BackupPassphraseRequired
import org.astermail.messages.sms.backup.BackupPassphraseWrong
import org.astermail.messages.sms.util.SafeLog
import java.util.Arrays

sealed class BackupNotice {
    data class exported(val total: Int) : BackupNotice()
    data class imported(val imported: Int, val skipped: Int, val incomplete: Boolean = false) : BackupNotice()
    data object failed : BackupNotice()
}

data class BackupPassphrasePrompt(val uri: Uri, val wrong: Boolean)

class BackupViewModel(private val graph: SmsGraph) : ViewModel() {
    private val busy_flow = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = busy_flow

    private val notice_flow = MutableStateFlow<BackupNotice?>(null)
    val notice: StateFlow<BackupNotice?> = notice_flow

    private val prompt_flow = MutableStateFlow<BackupPassphrasePrompt?>(null)
    val prompt: StateFlow<BackupPassphrasePrompt?> = prompt_flow

    private var export_passphrase: CharArray? = null

    fun hold_export_passphrase(passphrase: CharArray) {
        export_passphrase?.let { Arrays.fill(it, ' ') }
        export_passphrase = passphrase
    }

    fun take_export_passphrase(): CharArray? {
        val held = export_passphrase
        export_passphrase = null
        return held
    }

    override fun onCleared() {
        take_export_passphrase()?.let { Arrays.fill(it, ' ') }
    }

    fun export(uri: Uri, format: BackupFormat, passphrase: CharArray? = null) {
        run_job("backup export failed", passphrase) {
            val result = withContext(Dispatchers.IO) { graph.backup.export_to_uri(uri, format, passphrase) }
            BackupNotice.exported(result.total)
        }
    }

    fun import(uri: Uri, passphrase: CharArray? = null) {
        run_job("backup import failed", passphrase) {
            try {
                val result = withContext(Dispatchers.IO) { graph.backup.import_from_uri(uri, passphrase) }
                graph.conversations.refresh_async()
                if (result.imported == 0 && result.failed > 0) BackupNotice.failed else BackupNotice.imported(result.imported, result.skipped, result.incomplete)
            } catch (e: BackupPassphraseRequired) {
                prompt_flow.value = BackupPassphrasePrompt(uri, wrong = false)
                null
            } catch (e: BackupPassphraseWrong) {
                prompt_flow.value = BackupPassphrasePrompt(uri, wrong = true)
                null
            }
        }
    }

    fun report_failed() {
        notice_flow.value = BackupNotice.failed
    }

    fun dismiss_prompt() {
        prompt_flow.value = null
    }

    private fun run_job(failure_log: String, passphrase: CharArray?, block: suspend () -> BackupNotice?) {
        if (busy_flow.value) {
            passphrase?.let { Arrays.fill(it, ' ') }
            return
        }
        busy_flow.value = true
        prompt_flow.value = null
        notice_flow.value = null
        graph.scope.launch {
            try {
                val next = try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SafeLog.w(failure_log, e)
                    BackupNotice.failed
                } catch (e: OutOfMemoryError) {
                    SafeLog.w(failure_log, e)
                    BackupNotice.failed
                }
                if (next != null) notice_flow.value = next
            } finally {
                passphrase?.let { Arrays.fill(it, ' ') }
                busy_flow.value = false
            }
        }
    }
}
