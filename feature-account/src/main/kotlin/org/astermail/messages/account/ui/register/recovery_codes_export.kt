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

package org.astermail.messages.account.ui.register

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.net.Uri
import android.provider.DocumentsContract
import org.astermail.messages.account.R

internal const val recovery_codes_file_name = "aster-recovery-codes.txt"
private const val clipboard_clear_delay_ms = 60_000L
private const val clipboard_focus_delay_ms = 1_000L
private const val clipboard_sensitive_extra = "android.content.extra.IS_SENSITIVE"

internal fun should_clear_recovery_clip(written_at: Long?, current_at: Long?): Boolean =
    written_at != null && written_at == current_at

internal fun copy_recovery_codes(context: Context, codes: List<String>): Boolean {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    val clip = ClipData.newPlainText(
        context.getString(R.string.register_recovery_codes),
        codes.joinToString("\n"),
    )
    clip.description.extras = PersistableBundle().apply {
        putBoolean(clipboard_sensitive_extra, true)
    }
    if (!runCatching { clipboard.setPrimaryClip(clip) }.isSuccess) return false
    val written_at = runCatching { clipboard.primaryClipDescription?.timestamp }.getOrNull()
    val handler = Handler(Looper.getMainLooper())
    handler.postDelayed({
        if (!settle_recovery_clip(clipboard, written_at)) {
            settle_recovery_clip_on_return(context, clipboard, written_at, handler)
        }
    }, clipboard_clear_delay_ms)
    return true
}

private fun settle_recovery_clip(clipboard: ClipboardManager, written_at: Long?): Boolean {
    val current_at = runCatching { clipboard.primaryClipDescription?.timestamp }.getOrNull() ?: return false
    if (should_clear_recovery_clip(written_at, current_at)) runCatching { clipboard.clearPrimaryClip() }
    return true
}

private fun settle_recovery_clip_on_return(
    context: Context,
    clipboard: ClipboardManager,
    written_at: Long?,
    handler: Handler,
) {
    val application = context.applicationContext as? Application ?: return
    application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            handler.postDelayed({
                if (settle_recovery_clip(clipboard, written_at)) {
                    application.unregisterActivityLifecycleCallbacks(this)
                }
            }, clipboard_focus_delay_ms)
        }

        override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    })
}

internal fun write_recovery_codes(context: Context, target: Uri, codes: List<String>): Boolean {
    val bytes = codes.joinToString("\n").toByteArray()
    return try {
        val stream = context.contentResolver.openOutputStream(target, "wt") ?: return false
        stream.use { it.write(bytes) }
        true
    } catch (_: Exception) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
        false
    } finally {
        bytes.fill(0)
    }
}
