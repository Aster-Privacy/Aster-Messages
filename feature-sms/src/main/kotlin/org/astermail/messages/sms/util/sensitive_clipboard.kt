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


package org.astermail.messages.sms.util

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import java.util.UUID

internal enum class clip_action { wait, clear, forget }

internal fun clip_action_for(is_ours: Boolean?, age_ms: Long, ttl_ms: Long, grace_ms: Long): clip_action = when {
    is_ours == false -> clip_action.forget
    age_ms < ttl_ms -> clip_action.wait
    is_ours == true -> clip_action.clear
    age_ms <= ttl_ms + grace_ms -> clip_action.clear
    else -> clip_action.wait
}

object sensitive_clipboard {
    internal const val ttl_ms = 60_000L
    private const val grace_ms = 10_000L
    private const val focus_settle_ms = 500L
    private const val extra_is_sensitive = "android.content.extra.IS_SENSITIVE"
    private const val extra_clip_token = "org.astermail.messages.extra.CLIP_TOKEN"

    private class pending_clip(val token: String, val copied_at: Long)

    private val handler = Handler(Looper.getMainLooper())
    private var pending: pending_clip? = null
    private var watched: Application? = null

    fun copy(context: Context, label: String, text: String): Boolean =
        copy_clip(context, ClipData.newPlainText(label, text))

    fun copy_clip(context: Context, clip: ClipData): Boolean {
        val app = context.applicationContext
        val clipboard = app.getSystemService(ClipboardManager::class.java) ?: return false
        val token = UUID.randomUUID().toString()
        clip.description.extras = PersistableBundle().apply {
            putBoolean(extra_is_sensitive, true)
            putString(extra_clip_token, token)
        }
        try {
            clipboard.setPrimaryClip(clip)
        } catch (e: RuntimeException) {
            SafeLog.w("clipboard write failed: ${e.javaClass.simpleName}")
            return false
        }
        handler.post {
            watch(app, clipboard)
            pending = pending_clip(token, SystemClock.elapsedRealtime())
            handler.postDelayed({ check(clipboard) }, ttl_ms)
        }
        return true
    }

    private fun watch(app: Context, clipboard: ClipboardManager) {
        val application = app as? Application ?: return
        if (watched === application) return
        watched = application
        clipboard.addPrimaryClipChangedListener { check(clipboard) }
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                if (pending != null) handler.postDelayed({ check(clipboard) }, focus_settle_ms)
            }

            override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    private fun check(clipboard: ClipboardManager) {
        val current = pending ?: return
        try {
            val is_ours = clipboard.primaryClipDescription?.let { it.extras?.getString(extra_clip_token) == current.token }
            val action = clip_action_for(is_ours, SystemClock.elapsedRealtime() - current.copied_at, ttl_ms, grace_ms)
            if (action == clip_action.wait) return
            pending = null
            if (action == clip_action.clear) clipboard.clearPrimaryClip()
        } catch (e: RuntimeException) {
            if (pending == null) pending = current
            SafeLog.w("clip clear denied: ${e.javaClass.simpleName}")
        }
    }
}
