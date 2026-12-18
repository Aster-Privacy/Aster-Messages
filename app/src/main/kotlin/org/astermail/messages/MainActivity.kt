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

package org.astermail.messages

import android.content.Context
import org.astermail.android.design.components.app_toast
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.astermail.messages.account.AccountGraph
import org.astermail.messages.security.inbound_intent_guard
import org.astermail.messages.security.navigation_extras
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.notify.ThreadLaunchToken
import org.astermail.messages.ui.AsterMessagesRoot
import org.astermail.messages.ui.LaunchTarget

private const val first_frame_hold_ms = 700L
private const val first_frame_poll_ms = 16L
private const val saved_target_thread_id = "pending_target_thread_id"
private const val saved_target_compose = "pending_target_compose"
private const val saved_target_address = "pending_target_address"
private const val saved_target_body = "pending_target_body"
private const val saved_target_attachment = "pending_target_attachment"
private const val saved_target_more_attachments = "pending_target_more_attachments"

class MainActivity : ComponentActivity() {

    private var pending_target by mutableStateOf<LaunchTarget?>(null)

    override fun attachBaseContext(new_base: Context) {
        super.attachBaseContext(themed_base_context(new_base))
    }

    override fun onCreate(saved_instance_state: Bundle?) {
        navigation_extras.strip(intent)
        super.onCreate(saved_instance_state)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        pending_target = if (saved_instance_state == null) {
            inbound_intent_guard.read(intent, packageName, ThreadLaunchToken.token(this)).also { notify_attachment_limit() }
        } else {
            restore_pending_target(saved_instance_state)
        }
        observe_screen_privacy()
        filter_obscured_touches()
        if (saved_instance_state == null) hold_first_frame_until_inbox_ready()
        setContent {
            AsterMessagesRoot(
                graph = SmsGraph.from(this),
                account = AccountGraph.from(this),
                launch_target = pending_target,
                on_launch_target_consumed = { pending_target = null },
            )
        }
    }

    override fun onSaveInstanceState(out_state: Bundle) {
        super.onSaveInstanceState(out_state)
        when (val target = pending_target) {
            is LaunchTarget.Thread -> out_state.putLong(saved_target_thread_id, target.thread_id)
            is LaunchTarget.Compose -> {
                out_state.putBoolean(saved_target_compose, true)
                out_state.putString(saved_target_address, target.address)
                out_state.putString(saved_target_body, target.body)
                out_state.putString(saved_target_attachment, target.attachment)
                out_state.putStringArrayList(saved_target_more_attachments, ArrayList(target.more_attachments))
            }
            null -> Unit
        }
    }

    private fun restore_pending_target(saved: Bundle): LaunchTarget? {
        val thread_id = saved.getLong(saved_target_thread_id, -1L)
        if (thread_id > 0) return LaunchTarget.Thread(thread_id)
        if (!saved.getBoolean(saved_target_compose, false)) return null
        val target = LaunchTarget.Compose(
            address = saved.getString(saved_target_address),
            body = saved.getString(saved_target_body),
            attachment = saved.getString(saved_target_attachment),
            more_attachments = saved.getStringArrayList(saved_target_more_attachments).orEmpty(),
        )
        return inbound_intent_guard.sanitize(target, packageName)
    }

    private fun hold_first_frame_until_inbox_ready() {
        val graph = SmsGraph.from(this)
        graph.begin_first_frame()
        if (graph.first_frame_ready()) return
        graph.first_frame_held = true
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                private var deadline = 0L

                override fun onPreDraw(): Boolean {
                    if (deadline == 0L) deadline = SystemClock.uptimeMillis() + first_frame_hold_ms
                    if (!graph.first_frame_ready() && SystemClock.uptimeMillis() < deadline) {
                        content.postDelayed({ content.invalidate() }, first_frame_poll_ms)
                        return false
                    }
                    graph.first_frame_held = false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
    }

    override fun onStart() {
        AccountGraph.from(this).lock.lock_if_due()
        super.onStart()
    }

    override fun onNewIntent(intent: Intent) {
        navigation_extras.strip(intent)
        super.onNewIntent(intent)
        setIntent(intent)
        pending_target = inbound_intent_guard.read(intent, packageName, ThreadLaunchToken.token(this))
        notify_attachment_limit()
    }

    private fun notify_attachment_limit() {
        if (!inbound_intent_guard.take_over_limit()) return
        val limit = inbound_intent_guard.max_shared_attachments
        app_toast.show(this, resources.getQuantityString(R.plurals.share_attachment_limit, limit, limit), long = true)
    }
}
