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

package org.astermail.messages.sms.logos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Proxy
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.astermail.messages.sms.data.SmsRepository
import org.astermail.messages.sms.linkpreview.link_preview_dns
import org.astermail.messages.sms.linkpreview.link_preview_fetcher
import org.astermail.messages.sms.model.Conversation
import org.astermail.messages.sms.settings.AppSettings
import org.astermail.messages.sms.ui.components.is_business_sender
import org.astermail.messages.sms.util.SafeLog
import org.astermail.messages.sms.util.is_short_code

internal const val max_logo_aspect = 4

internal fun logo_sample_size(width: Int, height: Int, target_px: Int, max_pixels: Long): Int? {
    if (width <= 0 || height <= 0) return null
    if (width.toLong() * height > max_pixels) return null
    val short_side = minOf(width, height)
    val long_side = maxOf(width, height)
    if (long_side.toLong() > short_side.toLong() * max_logo_aspect) return null
    var sample = 1
    while (short_side / (sample * 2) >= target_px) sample *= 2
    return sample
}

internal class logo_generation {
    private val value = AtomicInteger()

    fun token(): Int = value.get()

    fun invalidate() {
        value.incrementAndGet()
    }

    fun is_current(token: Int): Boolean = value.get() == token
}

fun is_logo_sender(address: String): Boolean {
    val trimmed = address.trim()
    return trimmed.isNotEmpty() && '@' !in trimmed && is_short_code(trimmed)
}

class BrandLogoRepository(
    private val context: Context,
    private val repository: SmsRepository,
    private val settings: AppSettings,
    private val scope: CoroutineScope,
) {
    private val dir = File(context.filesDir, logo_dir_name)
    private val prefs = context.getSharedPreferences(prefs_name, Context.MODE_PRIVATE)
    private val resolved = MutableStateFlow<Map<String, String>>(emptyMap())
    private val in_flight = ConcurrentHashMap.newKeySet<String>()
    private val retry_after = ConcurrentHashMap<String, Long>()
    private val permits = Semaphore(max_parallel_fetches)
    private val generation = logo_generation()
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(connect_timeout_s, TimeUnit.SECONDS)
            .readTimeout(read_timeout_s, TimeUnit.SECONDS)
            .callTimeout(call_timeout_s, TimeUnit.SECONDS)
            .dns(link_preview_dns())
            .addNetworkInterceptor(link_preview_fetcher.connected_address_check)
            .proxy(Proxy.NO_PROXY)
            .cookieJar(CookieJar.NO_COOKIES)
            .cache(null)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val enabled: Flow<Boolean> = settings.state.map { it.business_logos }.distinctUntilChanged()

    val logos: Flow<Map<String, String>> = combine(resolved, enabled) { map, on -> if (on) map else emptyMap() }
        .distinctUntilChanged()

    init {
        scope.launch(Dispatchers.IO) {
            drop_legacy_cache()
            load_saved()
        }
    }

    fun ensure(conversations: List<Conversation>) {
        val now = System.currentTimeMillis()
        val wanted = conversations.filter { conversation ->
            conversation.recipients.size == 1 &&
                conversation.photo_uri == null &&
                !conversation.blocked &&
                is_business_sender(conversation.title, conversation.recipients[0]) &&
                is_logo_sender(conversation.recipients[0]) &&
                is_stale(conversation.recipients[0], now)
        }
        if (wanted.isEmpty()) return
        val token = generation.token()
        scope.launch(Dispatchers.IO) {
            if (!enabled.first() || !generation.is_current(token)) return@launch
            wanted.forEach { conversation ->
                val address = conversation.recipients[0]
                if (!in_flight.add(address)) return@forEach
                launch {
                    try {
                        permits.withPermit {
                            if (generation.is_current(token) && enabled.first()) resolve(conversation.thread_id, address, token)
                        }
                    } finally {
                        in_flight.remove(address)
                    }
                }
            }
        }
    }

    suspend fun set_enabled(value: Boolean) {
        settings.set_business_logos(value)
        if (!value) clear()
    }

    private fun clear() {
        generation.invalidate()
        resolved.value = emptyMap()
        retry_after.clear()
        prefs.edit().clear().apply()
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun drop_legacy_cache() {
        try {
            legacy_names.forEach { name ->
                File(context.filesDir, name).takeIf { it.exists() }?.deleteRecursively()
                context.deleteSharedPreferences(name)
            }
        } catch (e: RuntimeException) {
            SafeLog.w("brand logo cache cleanup failed")
        }
    }

    private fun is_stale(address: String, now: Long): Boolean {
        if (now < (retry_after[address] ?: 0L)) return false
        val entry = read_entry(address) ?: return true
        val ttl = if (entry.domain.isEmpty()) miss_ttl_ms else hit_ttl_ms
        return now - entry.checked_at > ttl
    }

    private fun resolve(thread_id: Long, address: String, token: Int) {
        val domain = pick_sender_brand_domain(address, repository.recent_inbox_bodies(thread_id, max_bodies))
        if (!generation.is_current(token)) return
        if (domain == null) {
            write_entry(address, "")
            return
        }
        val file = logo_file(domain)
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < hit_ttl_ms
        if (!fresh) {
            val conclusive = AtomicBoolean(false)
            val bitmap = safe_fetch(domain, conclusive) { generation.is_current(token) }
            if (!generation.is_current(token)) {
                bitmap?.recycle()
                return
            }
            if (bitmap == null || !save(bitmap, file)) {
                if (conclusive.get()) {
                    write_entry(address, "")
                } else {
                    retry_after[address] = System.currentTimeMillis() + network_retry_ms
                }
                return
            }
        }
        if (!generation.is_current(token)) return
        write_entry(address, domain)
        publish(address, file)
        if (!generation.is_current(token)) clear()
    }

    private fun publish(address: String, file: File) {
        val uri = Uri.fromFile(file).buildUpon().appendQueryParameter("v", file.lastModified().toString()).build().toString()
        resolved.update { it + (address to uri) }
    }

    private fun load_saved() {
        val out = HashMap<String, String>()
        prefs.all.forEach { (address, raw) ->
            val entry = (raw as? String)?.let(::decode_entry) ?: return@forEach
            if (entry.domain.isEmpty()) return@forEach
            val file = logo_file(entry.domain)
            if (file.exists()) {
                out[address] = Uri.fromFile(file).buildUpon().appendQueryParameter("v", file.lastModified().toString()).build().toString()
            }
        }
        resolved.update { out + it }
    }

    private fun safe_fetch(domain: String, conclusive: AtomicBoolean, still_wanted: () -> Boolean): Bitmap? = try {
        fetch_logo(domain, conclusive, still_wanted)
    } catch (e: RuntimeException) {
        SafeLog.w("brand logo fetch failed")
        null
    } catch (e: OutOfMemoryError) {
        SafeLog.w("brand logo decode out of memory")
        null
    }

    private fun fetch_logo(domain: String, conclusive: AtomicBoolean, still_wanted: () -> Boolean): Bitmap? {
        val home = "https://$domain/".toHttpUrlOrNull()?.takeIf(link_preview_fetcher::is_allowed)
        if (home == null) {
            conclusive.set(true)
            return null
        }
        val candidates = ArrayList<HttpUrl>()
        var origin: HttpUrl = home
        try {
            follow(home, conclusive) { landed, response ->
                origin = landed
                val html = read_limited(response.body.byteStream(), max_html_bytes, truncate = true)?.toString(Charsets.UTF_8).orEmpty()
                parse_icon_candidates(html).mapNotNullTo(candidates) { landed.resolve(it.href) }
            }
        } catch (e: IOException) {
            SafeLog.w("brand page fetch failed")
        } catch (e: IllegalArgumentException) {
            SafeLog.w("brand page fetch failed")
        }
        origin.resolve(touch_icon_path)?.let(candidates::add)
        home.resolve(touch_icon_path)?.let(candidates::add)
        origin.resolve(favicon_path)?.let(candidates::add)
        candidates.distinct().filter(link_preview_fetcher::is_allowed).take(max_icon_attempts).forEach { url ->
            if (!still_wanted()) return null
            val bytes = download(url, conclusive) ?: return@forEach
            val bitmap = decode(bytes) ?: return@forEach
            if (minOf(bitmap.width, bitmap.height) < min_icon_px) {
                bitmap.recycle()
                return@forEach
            }
            val tile = compose_brand_tile(bitmap, logo_px, min_icon_px)
            if (tile !== bitmap) bitmap.recycle()
            if (tile != null) return tile
        }
        return null
    }

    private fun download(url: HttpUrl, conclusive: AtomicBoolean): ByteArray? = try {
        follow(url, conclusive) { _, response ->
            read_limited(response.body.byteStream(), max_icon_bytes, truncate = false)
        }
    } catch (e: IOException) {
        null
    } catch (e: RuntimeException) {
        null
    }

    private fun <T> follow(start: HttpUrl, conclusive: AtomicBoolean, on_success: (HttpUrl, Response) -> T?): T? {
        var current = start
        var hops = 0
        while (true) {
            val next = client.newCall(request(current)).execute().use { response ->
                conclusive.set(true)
                if (!response.isRedirect) return if (response.isSuccessful) on_success(current, response) else null
                val location = response.header("Location") ?: return null
                current.resolve(location)?.takeIf(link_preview_fetcher::is_allowed) ?: return null
            }
            if (hops >= link_preview_fetcher.max_redirects) return null
            hops++
            current = next
        }
    }

    private fun request(url: HttpUrl): Request = Request.Builder()
        .url(url)
        .header("User-Agent", user_agent)
        .header("Accept", "text/html,image/*;q=0.9,*/*;q=0.5")
        .build()

    private fun read_limited(input: InputStream, limit: Int, truncate: Boolean): ByteArray? {
        val buffer = ByteArray(limit)
        var total = 0
        while (total < limit) {
            val read = input.read(buffer, total, limit - total)
            if (read < 0) break
            total += read
        }
        if (total == limit && !truncate && input.read() >= 0) return null
        return buffer.copyOf(total)
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        if (!is_supported_logo_image(bytes)) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val sample = logo_sample_size(bounds.outWidth, bounds.outHeight, logo_px, max_source_pixels * 16L) ?: return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                ?.takeIf { it.width.toLong() * it.height <= max_source_pixels }
        } catch (e: RuntimeException) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    private fun save(bitmap: Bitmap, file: File): Boolean = try {
        dir.mkdirs()
        val temp = File(dir, file.name + ".tmp")
        FileOutputStream(temp).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        temp.renameTo(file) || run { temp.delete(); false }
    } catch (e: IOException) {
        false
    } catch (e: RuntimeException) {
        false
    }

    private fun logo_file(domain: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(domain.toByteArray(Charsets.UTF_8))
        val name = digest.take(hash_bytes).joinToString("") { "%02x".format(it) }
        return File(dir, "$name.png")
    }

    private data class Entry(val domain: String, val checked_at: Long)

    private fun read_entry(address: String): Entry? = prefs.getString(address, null)?.let(::decode_entry)

    private fun write_entry(address: String, domain: String) {
        prefs.edit().putString(address, "$domain|${System.currentTimeMillis()}").apply()
    }

    private fun decode_entry(raw: String): Entry? {
        val checked_at = raw.substringAfterLast('|', "").toLongOrNull() ?: return null
        return Entry(raw.substringBeforeLast('|'), checked_at)
    }

    private companion object {
        const val logo_dir_name = "brand_logos_v3"
        const val prefs_name = "brand_logos_v3"
        val legacy_names = listOf("brand_logos", "brand_logos_v2")
        const val max_source_pixels = 1024 * 1024
        const val max_parallel_fetches = 2
        const val connect_timeout_s = 8L
        const val read_timeout_s = 8L
        const val call_timeout_s = 20L
        const val max_bodies = 40
        const val max_html_bytes = 256 * 1024
        const val max_icon_bytes = 512 * 1024
        const val max_icon_attempts = 6
        const val min_icon_px = 128
        const val logo_px = 256
        const val hash_bytes = 16
        const val touch_icon_path = "/apple-touch-icon.png"
        const val favicon_path = "/favicon.ico"
        const val hit_ttl_ms = 30L * 24 * 60 * 60 * 1000
        const val miss_ttl_ms = 3L * 24 * 60 * 60 * 1000
        const val network_retry_ms = 15L * 60 * 1000
        const val user_agent = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36"
    }
}
