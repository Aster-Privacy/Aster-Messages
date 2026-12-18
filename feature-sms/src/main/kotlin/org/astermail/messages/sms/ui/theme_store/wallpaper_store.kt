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

package org.astermail.messages.sms.ui.theme_store

import android.content.Context
import android.graphics.BitmapFactory
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request

enum class wallpaper_kind(val folder: String, val max_edge_px: Int) {
    thumb("thumb", 2_048),
    full("full", 8_192),
}

internal const val max_wallpaper_pixels = 24L * 1024 * 1024
internal const val max_wallpaper_stretch = 4

internal fun wallpaper_size_ok(width: Int, height: Int, kind: wallpaper_kind): Boolean {
    if (width <= 0 || height <= 0) return false
    if (width > kind.max_edge_px || height > kind.max_edge_px) return false
    if (width.toLong() * height.toLong() > max_wallpaper_pixels) return false
    val long_edge = maxOf(width, height).toLong()
    val short_edge = minOf(width, height).toLong()
    return long_edge <= short_edge * max_wallpaper_stretch
}

object wallpaper_store {
    const val base_url = "https://aster-wallpapers.pages.dev"

    private const val cache_budget_bytes = 128L * 1024 * 1024
    private const val retry_backoff_ms = 20_000L
    private const val max_entry_bytes = 12L * 1024 * 1024
    private const val parallel_downloads = 4
    private const val max_slug_length = 64

    private val locks = ConcurrentHashMap<String, Mutex>()
    private val failures = ConcurrentHashMap<String, Long>()
    private val gate = Semaphore(parallel_downloads)
    private val background_scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val failed_state = MutableStateFlow<Set<String>>(emptySet())
    val failed: StateFlow<Set<String>> = failed_state.asStateFlow()

    private val ready_state = MutableStateFlow(0L)
    val ready: StateFlow<Long> = ready_state.asStateFlow()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(CookieJar.NO_COOKIES)
            .cache(null)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun is_valid_slug(slug: String?): Boolean =
        !slug.isNullOrEmpty() && slug.length <= max_slug_length && slug.all { it.isDigit() || it in 'a'..'z' || it == '_' }

    fun key_of(slug: String, kind: wallpaper_kind): String = "${kind.folder}/$slug"

    private fun root(context: Context): File = File(File(context.noBackupFilesDir, "wallpapers"), "remote")

    fun file_for(context: Context, slug: String, kind: wallpaper_kind): File =
        File(File(root(context), kind.folder), "$slug.webp")

    fun cached(context: Context, slug: String, kind: wallpaper_kind): File? {
        if (!is_valid_slug(slug)) return null
        return file_for(context, slug, kind).takeIf { it.isFile && it.length() > 0L }
    }

    private val touched = ConcurrentHashMap.newKeySet<String>()

    fun best_cached(context: Context, slug: String): File? {
        val found = cached(context, slug, wallpaper_kind.full) ?: cached(context, slug, wallpaper_kind.thumb) ?: return null
        if (touched.add(found.path)) found.setLastModified(System.currentTimeMillis())
        return found
    }

    fun clear_failure(slug: String, kind: wallpaper_kind) {
        val key = key_of(slug, kind)
        failures.remove(key)
        failed_state.update { it - key }
    }

    fun prefetch(context: Context, slug: String, kind: wallpaper_kind) {
        val app = context.applicationContext
        background_scope.launch { ensure(app, slug, kind) }
    }

    suspend fun ensure(context: Context, slug: String, kind: wallpaper_kind): File? = withContext(Dispatchers.IO) {
        if (!is_valid_slug(slug)) return@withContext null
        val target = file_for(context, slug, kind)
        if (target.isFile && target.length() > 0L) {
            target.setLastModified(System.currentTimeMillis())
            return@withContext target
        }
        val key = key_of(slug, kind)
        val failed_at = failures[key]
        if (failed_at != null && System.currentTimeMillis() - failed_at < retry_backoff_ms) return@withContext null
        val lock = locks.getOrPut(key) { Mutex() }
        lock.withLock {
            if (target.isFile && target.length() > 0L) return@withLock target
            gate.withPermit {
                try {
                    download(target, "$base_url/${kind.folder}/$slug.webp", check = { image_fits(it, kind) })
                    failures.remove(key)
                    failed_state.update { it - key }
                    prune(context)
                    ready_state.update { it + 1 }
                    target
                } catch (error: IOException) {
                    failures[key] = System.currentTimeMillis()
                    failed_state.update { it + key }
                    null
                }
            }
        }
    }

    fun fetch_to_file(target: File, path: String, max_bytes: Long) {
        download(target, "$base_url/$path", max_bytes, "application/json")
    }

    private fun image_fits(file: File, kind: wallpaper_kind): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return wallpaper_size_ok(bounds.outWidth, bounds.outHeight, kind)
    }

    private fun download(
        target: File,
        url: String,
        limit: Long = max_entry_bytes,
        accept: String = "image/webp",
        check: ((File) -> Boolean)? = null,
    ) {
        target.parentFile?.mkdirs()
        val staging = File(target.parentFile, "${target.name}.part")
        staging.delete()
        val request = Request.Builder().url(url).header("Accept", accept).build()
        try {
            fetch_into(staging, request, limit)
        } catch (error: Throwable) {
            staging.delete()
            throw error
        }
        if (staging.length() <= 0L) {
            staging.delete()
            throw IOException("zero length")
        }
        if (check != null && !check(staging)) {
            staging.delete()
            throw IOException("unusable image")
        }
        if (!staging.renameTo(target)) {
            staging.delete()
            throw IOException("rename failed")
        }
    }

    private fun fetch_into(staging: File, request: Request, limit: Long) {
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("http ${response.code}")
            val body = response.body
            val declared = body.contentLength()
            if (declared > limit) throw IOException("oversize")
            staging.outputStream().use { sink ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                body.byteStream().use { source ->
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > limit) throw IOException("oversize")
                        sink.write(buffer, 0, read)
                    }
                }
            }
        }
    }

    private fun prune(context: Context) {
        val entries = listOf(wallpaper_kind.thumb, wallpaper_kind.full)
            .flatMap { File(root(context), it.folder).listFiles()?.toList().orEmpty() }
            .asSequence().filter { it.isFile && !it.name.endsWith(".part") }.toList()
        var total = entries.sumOf { it.length() }
        if (total <= cache_budget_bytes) return
        entries.sortedBy { it.lastModified() }.forEach { candidate ->
            if (total <= cache_budget_bytes) return
            val size = candidate.length()
            if (candidate.delete()) total -= size
        }
    }
}
