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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.util.SafeLog
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class ContactPhotoCache(
    private val context: Context,
    private val contacts: ContactResolver,
    private val phones: PhoneFormatter,
    private val scope: CoroutineScope,
) {
    private val bitmaps = object : LruCache<String, Bitmap>(max_bytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private val uris = ConcurrentHashMap<String, String>()
    private val misses = ConcurrentHashMap.newKeySet<String>()
    private val inflight = ConcurrentHashMap.newKeySet<String>()

    fun cached(address: String): Bitmap? {
        val key = key_of(address)
        if (key.isEmpty()) return null
        return bitmaps.get(key)
    }

    fun cached_for(address: String, photo_uri: String): Bitmap? {
        val key = key_of(address)
        if (key.isEmpty() || uris[key] != photo_uri) return null
        return bitmaps.get(key)
    }

    fun cached_uri(address: String): String? {
        val key = key_of(address)
        if (key.isEmpty()) return null
        return uris[key]
    }

    suspend fun load(address: String, photo_uri: String? = null): Bitmap? = withContext(Dispatchers.IO) {
        val key = key_of(address)
        if (key.isEmpty()) return@withContext null
        bitmaps.get(key)?.let { return@withContext it }
        val uri = photo_uri ?: uris[key] ?: contacts.lookup(address)?.photo_uri
        if (uri.isNullOrBlank()) {
            misses.add(key)
            return@withContext null
        }
        decode_into(key, uri)
    }

    fun prewarm(conversations: List<Conversation>) {
        val wanted = conversations.asSequence()
            .filter { !it.is_group && it.recipients.size == 1 && !it.photo_uri.isNullOrBlank() }
            .take(prewarm_limit)
            .map { it.recipients[0] to it.photo_uri!! }
            .toList()
        if (wanted.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            wanted.forEach { (address, uri) ->
                val key = key_of(address)
                if (key.isEmpty()) return@forEach
                if (uris[key] == uri && bitmaps.get(key) != null) return@forEach
                if (!uri.startsWith("content:") && !uri.startsWith("file:") && !uri.startsWith("android.resource:")) {
                    uris[key] = uri
                    return@forEach
                }
                if (!inflight.add(key)) return@forEach
                try {
                    decode_into(key, uri)
                } finally {
                    inflight.remove(key)
                }
            }
        }
    }

    fun invalidate() {
        bitmaps.evictAll()
        uris.clear()
        misses.clear()
    }

    private fun decode_into(key: String, uri: String): Bitmap? {
        uris[key] = uri
        val bitmap = decode(uri) ?: return null
        misses.remove(key)
        bitmaps.put(key, bitmap)
        return bitmap
    }

    private fun decode(uri: String): Bitmap? {
        val parsed = try {
            Uri.parse(uri)
        } catch (e: RuntimeException) {
            return null
        }
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= target_px && bounds.outHeight / (sample * 2) >= target_px) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, options) }
        } catch (e: IOException) {
            SafeLog.w("contact photo read failed", e)
            null
        } catch (e: RuntimeException) {
            SafeLog.w("contact photo read failed", e)
            null
        } catch (e: OutOfMemoryError) {
            bitmaps.evictAll()
            null
        }
    }

    private fun key_of(address: String): String = phones.identity(address)

    companion object {
        private const val max_bytes = 8 * 1024 * 1024
        private const val target_px = 192
        private const val prewarm_limit = 48
    }
}
