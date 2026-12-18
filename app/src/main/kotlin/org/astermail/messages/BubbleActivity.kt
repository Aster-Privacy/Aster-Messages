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
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.astermail.messages.account.AccountGraph
import org.astermail.messages.security.navigation_extras
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.ui.AsterMessagesRoot
import org.astermail.messages.ui.LaunchTarget
import org.astermail.messages.ui.extra_thread_id

class BubbleActivity : ComponentActivity() {

    private var pending_target by mutableStateOf<LaunchTarget?>(null)

    override fun attachBaseContext(new_base: Context) {
        super.attachBaseContext(themed_base_context(new_base))
    }

    override fun onCreate(saved_instance_state: Bundle?) {
        navigation_extras.strip(intent)
        super.onCreate(saved_instance_state)
        val target = read_bubble_target(intent)
        if (target == null) {
            finish()
            return
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (saved_instance_state == null || saved_instance_state.getBoolean(saved_target_pending, false)) pending_target = target
        observe_screen_privacy()
        filter_obscured_touches()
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
        out_state.putBoolean(saved_target_pending, pending_target != null)
    }

    override fun onNewIntent(intent: Intent) {
        navigation_extras.strip(intent)
        super.onNewIntent(intent)
        setIntent(intent)
        read_bubble_target(intent)?.let { pending_target = it }
    }

    private fun read_bubble_target(intent: Intent?): LaunchTarget.Thread? {
        if (intent?.action != action_bubble_thread) return null
        val thread_id = intent.getLongExtra(extra_thread_id, -1L)
        return if (thread_id > 0) LaunchTarget.Thread(thread_id) else null
    }

    companion object {
        const val action_bubble_thread = "org.astermail.messages.action.BUBBLE_THREAD"
        private const val saved_target_pending = "pending_target"
    }
}
