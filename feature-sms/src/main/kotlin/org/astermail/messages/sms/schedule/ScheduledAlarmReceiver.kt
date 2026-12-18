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

package org.astermail.messages.sms.schedule

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.util.SafeLog

class ScheduledAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            action_fire -> {
                val id = intent.getLongExtra(ScheduledSendWorker.key_id, -1L)
                if (id < 0) return
                try {
                    ScheduledSendManager.enqueue_alarm_work(context, id)
                } catch (e: IllegalStateException) {
                    SafeLog.w("scheduled alarm enqueue failed", e)
                }
            }
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> reschedule(context, refresh_notifications = false)
            Intent.ACTION_MY_PACKAGE_REPLACED -> reschedule(context, refresh_notifications = true)
        }
    }

    private fun reschedule(context: Context, refresh_notifications: Boolean) {
        val pending = goAsync()
        val graph = SmsGraph.from(context)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                graph.scheduled.reschedule_all()
            } catch (e: CancellationException) {
                SafeLog.w("scheduled reschedule canceled", e)
            } catch (e: Exception) {
                SafeLog.e("scheduled reschedule failed", e)
            }
            try {
                if (refresh_notifications) graph.notifier.refresh_after_update()
            } catch (e: CancellationException) {
                SafeLog.w("notification refresh canceled", e)
            } catch (e: Exception) {
                SafeLog.e("notification refresh failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val action_fire = "org.astermail.messages.action.SCHEDULED_ALARM"
    }
}
