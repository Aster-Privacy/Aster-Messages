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

package org.astermail.messages.sms.notify

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.Toast
import org.astermail.messages.sms.R
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.sensitive_clipboard

class CopyCodeActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val close_runnable = Runnable { close() }
    private var pending_code: String? = null
    private var pending_thread_id: Long = -1L
    private var closed = false

    override fun onCreate(saved_state: Bundle?) {
        super.onCreate(saved_state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        val code = intent?.getStringExtra(extra_code)
        val thread_id = intent?.getLongExtra(extra_thread_id, -1L) ?: -1L
        val device_locked = getSystemService(KeyguardManager::class.java)?.isDeviceLocked == true
        val app_locked = try {
            MessageNotifier.read_app_lock_enabled(this)
        } catch (e: RuntimeException) {
            SafeLog.w("app lock state unavailable: ${e.javaClass.simpleName}")
            true
        }
        if (code == null || !NotificationPrivacy.copy_code_allowed(code, device_locked, app_locked)) {
            close()
            return
        }
        if (write_clip(code)) {
            on_copied(thread_id)
            close()
            return
        }
        pending_code = code
        pending_thread_id = thread_id
        handler.postDelayed(close_runnable, focus_timeout_ms)
    }

    override fun onWindowFocusChanged(has_focus: Boolean) {
        super.onWindowFocusChanged(has_focus)
        if (!has_focus) return
        val code = pending_code ?: return
        pending_code = null
        if (write_clip(code)) on_copied(pending_thread_id)
        close()
    }

    override fun onDestroy() {
        handler.removeCallbacks(close_runnable)
        pending_code = null
        super.onDestroy()
    }

    private fun write_clip(code: String): Boolean =
        sensitive_clipboard.copy(this, getString(R.string.notification_code_label), code)

    private fun on_copied(thread_id: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(applicationContext, R.string.notification_code_copied, Toast.LENGTH_SHORT).show()
        }
        if (thread_id < 0) return
        try {
            SmsGraph.from(applicationContext).notifier.cancel_thread(thread_id)
        } catch (e: RuntimeException) {
            SafeLog.w("code notification cancel failed: ${e.javaClass.simpleName}")
        }
    }

    private fun close() {
        if (closed) return
        closed = true
        handler.removeCallbacks(close_runnable)
        finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION") overridePendingTransition(0, 0)
        }
    }

    companion object {
        const val extra_code = "org.astermail.messages.extra.CODE"
        const val extra_thread_id = "org.astermail.messages.extra.THREAD_ID"
        private const val focus_timeout_ms = 1000L
    }
}
