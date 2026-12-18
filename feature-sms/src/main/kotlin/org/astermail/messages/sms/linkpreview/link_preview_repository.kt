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

package org.astermail.messages.sms.linkpreview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.astermail.messages.sms.settings.AppSettings
import org.astermail.messages.sms.util.SafeLog

class link_preview_repository private constructor(context: Context) {
    private val dir = File(context.cacheDir, cache_dir_name)
    private val cache = link_preview_cache(dir, System::currentTimeMillis)
    private val fetcher = link_preview_fetcher()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = link_preview_queue(scope, max_parallel_fetches, ::fetch, ::store, ::discard)
    private val pruned = AtomicBoolean(false)
    private val connectivity: ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)

    init {
        scope.launch {
            try {
                cache.warm()
            } catch (e: RuntimeException) {
                SafeLog.w("link preview warm failed")
            }
        }
        scope.launch {
            try {
                AppSettings(context).link_previews.collect { enabled -> if (!enabled) clear() }
            } catch (e: RuntimeException) {
                SafeLog.w("link preview setting watch failed")
            }
        }
    }

    fun clear() {
        try {
            queue.clear(cache::clear)
        } catch (e: RuntimeException) {
            SafeLog.w("link preview clear failed")
        }
    }

    private fun is_offline(): Boolean = try {
        connectivity != null && connectivity.activeNetwork == null
    } catch (e: SecurityException) {
        false
    }

    fun peek(url: String): link_preview? = (cache.peek(url) as? link_preview_lookup.hit)?.preview

    fun lookup_now(url: String): link_preview_lookup = cache.peek(url)

    fun image_file(preview: link_preview): File? = preview.image_file?.let { File(dir, it) }?.takeIf { it.exists() }

    suspend fun load(url: String): link_preview? = withContext(Dispatchers.IO) {
        if (pruned.compareAndSet(false, true)) scope.launch { cache.prune() }
        when (val cached = cache.get(url)) {
            is link_preview_lookup.hit -> return@withContext cached.preview
            link_preview_lookup.failed -> return@withContext null
            link_preview_lookup.miss -> Unit
        }
        queue.load(url)
    }

    private fun store(url: String, result: link_preview?) {
        if (result != null) cache.put(result) else if (!is_offline()) cache.put_failure(url)
    }

    private fun discard(result: link_preview) {
        if (cache.peek(result.url) !is link_preview_lookup.hit) image_file(result)?.delete()
    }

    private fun fetch(url: String, is_current: () -> Boolean): link_preview? {
        val requested = url.toHttpUrlOrNull() ?: return null
        val page = fetcher.fetch_page(url) ?: return null
        if (!is_same_site(requested.host, page.final_url.host)) return null
        if (!is_current()) return null
        val domain = display_domain(requested.host)
        val image = page.meta.image_url?.let { page.final_url.resolve(it) }?.let { store_image(url, it) }
        return link_preview(
            url = url,
            domain = domain,
            title = page.meta.title,
            description = page.meta.description,
            site_name = page.meta.site_name,
            image_file = image?.name,
            image_width = image?.width ?: 0,
            image_height = image?.height ?: 0,
        )
    }

    private class stored_image(val name: String, val width: Int, val height: Int)

    private fun store_image(url: String, image_url: HttpUrl): stored_image? {
        val bytes = fetcher.fetch_image(image_url) ?: return null
        val bitmap = decode(bytes) ?: return null
        val format = if (bitmap.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val target = cache.image_file_for(url, if (bitmap.hasAlpha()) "png" else "jpg") ?: return null
        return try {
            if (!dir.exists() && !dir.mkdirs()) return null
            val temp = File(dir, target.name + ".tmp")
            FileOutputStream(temp).use { bitmap.compress(format, jpeg_quality, it) }
            if (!temp.renameTo(target)) {
                temp.delete()
                return null
            }
            stored_image(target.name, bitmap.width, bitmap.height)
        } catch (e: IOException) {
            null
        } finally {
            bitmap.recycle()
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        if (bounds.outWidth.toLong() * bounds.outHeight > max_source_pixels) return null
        if (bounds.outWidth < min_image_px || bounds.outHeight < min_image_px) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > max_image_px) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (e: RuntimeException) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    companion object {
        private const val cache_dir_name = "link_previews"
        private const val max_parallel_fetches = 3
        private const val max_image_px = 600
        private const val min_image_px = 48
        private const val max_source_pixels = 40_000_000L
        private const val jpeg_quality = 85

        @Volatile
        private var instance: link_preview_repository? = null

        fun get(context: Context): link_preview_repository =
            instance ?: synchronized(this) {
                instance ?: link_preview_repository(context.applicationContext).also { instance = it }
            }

        private const val max_card_domain_chars = 32

        fun display_domain(host: String): String = without_label(host.lowercase(Locale.ROOT), "www.")

        private fun without_label(host: String, label: String): String {
            val rest = host.removePrefix(label)
            return if ('.' in rest.trimEnd('.')) rest else host
        }

        private fun site_key(host: String): String = without_label(display_domain(host).trimEnd('.'), "m.")

        fun is_same_site(requested_host: String, final_host: String): Boolean {
            val requested = site_key(requested_host)
            val landed = site_key(final_host)
            if (requested.isEmpty() || landed.isEmpty()) return false
            return landed == requested || landed.endsWith(".$requested")
        }

        fun card_domain(host: String): String {
            val domain = display_domain(host)
            if (domain.length <= max_card_domain_chars) return domain
            val labels = domain.split('.')
            var kept = labels.last()
            if (kept.length >= max_card_domain_chars) return "\u2026" + kept.takeLast(max_card_domain_chars - 1)
            for (index in labels.size - 2 downTo 0) {
                val candidate = labels[index] + "." + kept
                if (candidate.length + 1 > max_card_domain_chars) break
                kept = candidate
            }
            return "\u2026" + kept
        }
    }
}
