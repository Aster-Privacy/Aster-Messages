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

package org.astermail.messages.sms.receiver

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.send.OutgoingRequest
import org.astermail.messages.sms.send.SendResult
import org.astermail.messages.sms.send.send_pipeline
import org.astermail.messages.sms.util.SafeLog

class HeadlessSmsSendService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, start_id: Int): Int {
        if (intent == null || intent.action != TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
            stopSelf(start_id)
            return START_NOT_STICKY
        }
        val body = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val recipients = intent.data?.schemeSpecificPart.orEmpty()
            .substringBefore('?')
            .split(',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (body.isBlank() || recipients.isEmpty()) {
            stopSelf(start_id)
            return START_NOT_STICKY
        }
        val call_sub_id = intent.getIntExtra(extra_subscription, -1)
        val graph = SmsGraph.from(this)
        scope.launch {
            try {
                val settings = graph.settings.state.first()
                val sub_id = call_sub_id.takeIf { it >= 0 } ?: settings.default_sub_id
                when (val result = graph.send_pipeline.send_in_background(OutgoingRequest(recipients, body, sub_id = sub_id))) {
                    is SendResult.Queued -> SafeLog.d("respond via message sent to ${recipients.size} recipient(s)")
                    is SendResult.Failed -> SafeLog.w("respond via message failed: ${result.reason}")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w("respond via message failed", e)
            } finally {
                stopSelf(start_id)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

private const val extra_subscription = "subscription"
