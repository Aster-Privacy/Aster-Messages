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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LinkPreviewCacheTest {
    @get:Rule
    val temp = TemporaryFolder()

    private var now = 1_000_000L
    private val url = "https://example.com/page"
    private val preview = link_preview(url = url, domain = "example.com", title = "Example")

    private fun cache(dir: File? = temp.root, max: Int = link_preview_cache.default_max_entries) = link_preview_cache(dir, { now }, max)

    @Test
    fun miss_when_empty() {
        assertEquals(link_preview_lookup.miss, cache().get(url))
    }

    @Test
    fun hit_after_put() {
        val cache = cache()
        cache.put(preview)
        assertEquals(link_preview_lookup.hit(preview), cache.get(url))
        assertEquals(link_preview_lookup.hit(preview), cache.peek(url))
    }

    @Test
    fun survives_restart_from_disk() {
        cache().put(preview)
        assertEquals(link_preview_lookup.hit(preview), cache().get(url))
    }

    @Test
    fun positive_entry_expires() {
        val cache = cache()
        cache.put(preview)
        now += link_preview_cache.positive_ttl_ms
        assertEquals(link_preview_lookup.miss, cache.get(url))
        assertEquals(link_preview_lookup.miss, cache().get(url))
    }

    @Test
    fun failure_is_cached_briefly() {
        val cache = cache()
        cache.put_failure(url)
        assertEquals(link_preview_lookup.failed, cache.get(url))
        now += link_preview_cache.negative_ttl_ms
        assertEquals(link_preview_lookup.miss, cache.get(url))
    }

    @Test
    fun failure_is_kept_as_long_as_a_preview() {
        val cache = cache()
        cache.put_failure(url)
        now += link_preview_cache.positive_ttl_ms - 1
        assertEquals(link_preview_lookup.failed, cache.get(url))
        assertEquals(link_preview_lookup.failed, cache().get(url))
    }

    @Test
    fun clear_removes_records_and_images() {
        val cache = cache()
        cache.put(preview)
        cache.image_file_for(url, "jpg")!!.writeBytes(byteArrayOf(1, 2, 3))
        cache.clear()
        assertEquals(link_preview_lookup.miss, cache.get(url))
        assertEquals(link_preview_lookup.miss, cache().get(url))
        assertTrue(temp.root.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun clock_going_backwards_is_a_miss() {
        val cache = cache()
        cache.put(preview)
        now -= 1
        assertEquals(link_preview_lookup.miss, cache.peek(url))
    }

    @Test
    fun memory_only_cache_works_without_dir() {
        val cache = cache(dir = null)
        cache.put(preview)
        assertEquals(link_preview_lookup.hit(preview), cache.get(url))
        assertNull(cache.image_file_for(url, "png"))
    }

    @Test
    fun evicts_least_recent_in_memory() {
        val cache = cache(dir = null, max = 2)
        cache.put(link_preview(url = "https://a.com", domain = "a.com", title = "A"))
        cache.put(link_preview(url = "https://b.com", domain = "b.com", title = "B"))
        cache.get("https://a.com")
        cache.put(link_preview(url = "https://c.com", domain = "c.com", title = "C"))
        assertEquals(link_preview_lookup.miss, cache.get("https://b.com"))
        assertTrue(cache.get("https://a.com") is link_preview_lookup.hit)
    }

    @Test
    fun corrupt_record_is_deleted() {
        val file = File(temp.root, link_preview_cache.key_for(url) + ".json")
        file.writeText("{not json")
        assertEquals(link_preview_lookup.miss, cache().get(url))
        assertFalse(file.exists())
    }

    @Test
    fun oversized_record_is_ignored() {
        File(temp.root, link_preview_cache.key_for(url) + ".json").writeText("x".repeat(20 * 1024))
        assertEquals(link_preview_lookup.miss, cache().get(url))
    }

    @Test
    fun keys_are_hashed_file_names() {
        val key = link_preview_cache.key_for("https://example.com/../../etc/passwd")
        assertEquals(64, key.length)
        assertTrue(key.all { it in '0'..'9' || it in 'a'..'f' })
    }
}
