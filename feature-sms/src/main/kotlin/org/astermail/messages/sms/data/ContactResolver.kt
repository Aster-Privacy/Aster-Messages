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

package org.astermail.messages.sms.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import org.astermail.messages.sms.model.Contact
import org.astermail.messages.sms.contacts.email_lookup_row_matches
import org.astermail.messages.sms.contacts.is_phone_lookup_candidate
import org.astermail.messages.sms.contacts.phone_lookup_row_matches
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.comparison_key
import org.astermail.messages.sms.util.dialable_part
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class ContactResolver(private val context: Context) {
    private val cache = ConcurrentHashMap<String, Optional>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val observing = AtomicBoolean(false)
    private val main_handler by lazy { Handler(Looper.getMainLooper()) }
    private val change_runnable = Runnable {
        invalidate()
        listeners.forEach { it() }
    }
    private var observer: ContentObserver? = null

    fun add_listener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun observe() {
        if (!observing.compareAndSet(false, true)) return
        val handler = main_handler
        val obs = object : ContentObserver(handler) {
            override fun onChange(self_change: Boolean) {
                handler.removeCallbacks(change_runnable)
                handler.postDelayed(change_runnable, change_debounce_ms)
            }
        }
        try {
            context.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, obs)
            observer = obs
        } catch (e: SecurityException) {
            SafeLog.w("contacts observer denied", e)
            observing.set(false)
        }
    }

    fun stop_observing() {
        val obs = observer ?: return
        observer = null
        main_handler.removeCallbacks(change_runnable)
        try {
            context.contentResolver.unregisterContentObserver(obs)
        } catch (e: IllegalStateException) {
            SafeLog.w("contacts observer already gone", e)
        }
        observing.set(false)
    }

    private class Optional(val contact: Contact?)

    fun has_permission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    @Volatile
    private var preloaded = false

    private val generation = AtomicInteger(0)

    fun invalidate() {
        generation.incrementAndGet()
        cache.clear()
        preloaded = false
    }

    private val preload_lock = Any()

    fun preload() {
        if (!has_permission()) return
        observe()
        if (preloaded) return
        synchronized(preload_lock) {
            if (preloaded) return
            load_all()
        }
    }

    private fun load_all() {
        val started = generation.get()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
        )
        try {
            context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(2)
                    if (name.isNullOrBlank()) continue
                    val contact = Contact(name, cursor.getString(3), cursor.getString(4))
                    val raw = dialable_part(cursor.getString(0).orEmpty())
                    val normalized = cursor.getString(1).orEmpty()
                    for (candidate in listOf(raw, normalized)) {
                        if (candidate.isBlank()) continue
                        val key = comparison_key(candidate)
                        if (key.isNotEmpty()) cache.putIfAbsent(key, Optional(contact))
                    }
                }
            }
            preloaded = true
            if (generation.get() != started) {
                preloaded = false
                cache.clear()
            }
        } catch (e: SecurityException) {
            SafeLog.w("contact preload denied", e)
        } catch (e: IllegalArgumentException) {
            SafeLog.w("contact preload failed", e)
        }
    }

    fun lookup(address: String): Contact? {
        if (address.isBlank() || !has_permission()) return null
        val started = generation.get()
        preload()
        val key = comparison_key(address)
        cache[key]?.let { return it.contact }
        val email = address.contains('@')
        val found = when {
            !email && !is_phone_lookup_candidate(address) -> null
            preloaded && !email -> null
            else -> query(address)
        }
        val entry = Optional(found)
        cache[key] = entry
        if (generation.get() != started) cache.remove(key, entry)
        return found
    }

    private fun query(address: String): Contact? {
        val is_email = address.contains('@')
        val uri = if (is_email) {
            Uri.withAppendedPath(ContactsContract.CommonDataKinds.Email.CONTENT_LOOKUP_URI, Uri.encode(address.trim()))
        } else {
            Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
        }
        val projection = if (is_email) {
            arrayOf(
                ContactsContract.CommonDataKinds.Email.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Email.LOOKUP_KEY,
                ContactsContract.CommonDataKinds.Email.PHOTO_THUMBNAIL_URI,
                ContactsContract.CommonDataKinds.Email.ADDRESS,
            )
        } else {
            arrayOf(
                ContactsContract.PhoneLookup.DISPLAY_NAME,
                ContactsContract.PhoneLookup.LOOKUP_KEY,
                ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI,
                ContactsContract.PhoneLookup.NUMBER,
                ContactsContract.PhoneLookup.NORMALIZED_NUMBER,
            )
        }
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                var match: Contact? = null
                while (match == null && cursor.moveToNext()) {
                    val matches = if (is_email) {
                        email_lookup_row_matches(address, cursor.getString(3))
                    } else {
                        phone_lookup_row_matches(address, cursor.getString(3), cursor.getString(4))
                    }
                    if (!matches) continue
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) match = Contact(name, cursor.getString(1), cursor.getString(2))
                }
                match
            }
        } catch (e: SecurityException) {
            SafeLog.w("contact lookup denied", e)
            null
        } catch (e: IllegalArgumentException) {
            SafeLog.w("contact lookup failed", e)
            null
        }
    }

    private companion object {
        const val change_debounce_ms = 1_000L
    }
}
