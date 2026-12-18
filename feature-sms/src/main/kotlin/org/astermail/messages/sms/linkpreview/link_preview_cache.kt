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

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class link_preview(
    val url: String,
    val domain: String,
    val title: String? = null,
    val description: String? = null,
    val site_name: String? = null,
    val image_file: String? = null,
    val image_width: Int = 0,
    val image_height: Int = 0,
)

@Serializable
private data class link_preview_record(
    val stored_at: Long,
    val preview: link_preview? = null,
)

sealed interface link_preview_lookup {
    data object miss : link_preview_lookup
    data object failed : link_preview_lookup
    data class hit(val preview: link_preview) : link_preview_lookup
}

class link_preview_cache(
    private val dir: File?,
    private val clock: () -> Long,
    private val max_entries: Int = default_max_entries,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val memory = object : LinkedHashMap<String, link_preview_record>(max_entries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, link_preview_record>?): Boolean = size > max_entries
    }

    fun peek(url: String): link_preview_lookup {
        val key = key_for(url)
        val record = synchronized(memory) { memory[key] } ?: return link_preview_lookup.miss
        return if (is_fresh(record)) as_lookup(record) else link_preview_lookup.miss
    }

    fun warm() {
        val folder = dir ?: return
        val files = folder.listFiles() ?: return
        files.filter { it.name.endsWith(record_suffix) }
            .sortedByDescending { it.lastModified() }
            .take(max_entries)
            .asReversed()
            .forEach { file ->
                val key = file.name.removeSuffix(record_suffix)
                val stored = read_disk(key) ?: return@forEach
                if (!is_fresh(stored) || stored.preview != null && key_for(stored.preview.url) != key) return@forEach
                synchronized(memory) { if (!memory.containsKey(key)) memory[key] = stored }
            }
    }

    fun get(url: String): link_preview_lookup {
        val key = key_for(url)
        val cached = synchronized(memory) { memory[key] }
        if (cached != null) {
            if (is_fresh(cached)) return as_lookup(cached)
            evict(key, cached)
            return link_preview_lookup.miss
        }
        val stored = read_disk(key) ?: return link_preview_lookup.miss
        if (!is_fresh(stored) || stored.preview != null && stored.preview.url != url) {
            evict(key, stored)
            return link_preview_lookup.miss
        }
        synchronized(memory) { memory[key] = stored }
        return as_lookup(stored)
    }

    fun put(preview: link_preview) {
        store(key_for(preview.url), link_preview_record(stored_at = clock(), preview = preview))
    }

    fun put_failure(url: String) {
        store(key_for(url), link_preview_record(stored_at = clock(), preview = null))
    }

    fun clear() {
        synchronized(memory) { memory.clear() }
        val folder = dir ?: return
        folder.listFiles().orEmpty().forEach(::delete_quietly)
    }

    fun image_file_for(url: String, extension: String): File? = dir?.let { File(it, "${key_for(url)}.$extension") }

    fun prune() {
        val folder = dir ?: return
        val files = folder.listFiles() ?: return
        val live_images = HashSet<String>()
        for (file in files) {
            if (!file.name.endsWith(record_suffix)) continue
            val key = file.name.removeSuffix(record_suffix)
            val record = read_disk(key)
            if (record == null || !is_fresh(record)) {
                record?.let { evict(key, it) } ?: delete_quietly(file)
            } else {
                record.preview?.image_file?.let(live_images::add)
            }
        }
        for (file in folder.listFiles().orEmpty()) {
            if (!file.name.endsWith(record_suffix) && file.name !in live_images && clock() - file.lastModified() > positive_ttl_ms) {
                delete_quietly(file)
            }
        }
    }

    private fun is_fresh(record: link_preview_record): Boolean {
        val now = clock()
        if (now < record.stored_at) return false
        val ttl = if (record.preview == null) negative_ttl_ms else positive_ttl_ms
        return now - record.stored_at < ttl
    }

    private fun as_lookup(record: link_preview_record): link_preview_lookup =
        record.preview?.let { link_preview_lookup.hit(it) } ?: link_preview_lookup.failed

    private fun store(key: String, record: link_preview_record) {
        synchronized(memory) { memory[key] = record }
        val folder = dir ?: return
        try {
            if (!folder.exists() && !folder.mkdirs()) return
            val target = File(folder, key + record_suffix)
            val temp = File(folder, key + record_suffix + ".tmp")
            temp.writeText(json.encodeToString(link_preview_record.serializer(), record), Charsets.UTF_8)
            if (!temp.renameTo(target)) {
                delete_quietly(target)
                if (!temp.renameTo(target)) delete_quietly(temp)
            }
        } catch (e: IOException) {
            return
        } catch (e: SecurityException) {
            return
        }
    }

    private fun read_disk(key: String): link_preview_record? {
        val folder = dir ?: return null
        val file = File(folder, key + record_suffix)
        if (!file.exists() || file.length() > max_record_bytes) return null
        return try {
            json.decodeFromString(link_preview_record.serializer(), file.readText(Charsets.UTF_8))
        } catch (e: IOException) {
            null
        } catch (e: SerializationException) {
            delete_quietly(file)
            null
        } catch (e: IllegalArgumentException) {
            delete_quietly(file)
            null
        }
    }

    private fun evict(key: String, record: link_preview_record) {
        synchronized(memory) { memory.remove(key) }
        val folder = dir ?: return
        delete_quietly(File(folder, key + record_suffix))
        record.preview?.image_file?.let { delete_quietly(File(folder, it)) }
    }

    private fun delete_quietly(file: File) {
        try {
            if (file.exists()) file.delete()
        } catch (e: SecurityException) {
            return
        }
    }

    companion object {
        const val default_max_entries = 100
        const val positive_ttl_ms = 7L * 24 * 60 * 60 * 1000
        const val negative_ttl_ms = positive_ttl_ms
        private const val record_suffix = ".json"
        private const val max_record_bytes = 16L * 1024

        fun key_for(url: String): String =
            MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
