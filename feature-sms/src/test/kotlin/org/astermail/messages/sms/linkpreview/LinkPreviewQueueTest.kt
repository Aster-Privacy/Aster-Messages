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

import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewQueueTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fetched = Collections.synchronizedList(mutableListOf<String>())
    private val stored = Collections.synchronizedList(mutableListOf<String>())
    private val discarded = Collections.synchronizedList(mutableListOf<String>())
    private val started = CountDownLatch(1)
    private val release = CountDownLatch(1)
    private val queue = link_preview_queue<String>(
        scope = scope,
        max_parallel = 1,
        fetch = { url, _ ->
            fetched += url
            started.countDown()
            release.await(10, TimeUnit.SECONDS)
            "preview $url"
        },
        store = { url, _ -> stored += url },
        discard = { result -> discarded += result },
    )

    @After
    fun tear_down() {
        release.countDown()
        scope.cancel()
    }

    @Test
    fun clearing_drops_queued_links_and_late_results() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) { queue.load("first") }
        assertTrue(started.await(10, TimeUnit.SECONDS))
        val queued = listOf("second", "third").map { url ->
            async(start = CoroutineStart.UNDISPATCHED) { queue.load(url) }
        }
        var cleared = 0
        queue.clear { cleared++ }
        release.countDown()

        assertEquals(listOf(null, null, null), (listOf(first) + queued).awaitAll())
        assertEquals(1, cleared)
        assertEquals(listOf("first"), fetched.toList())
        assertEquals(emptyList<String>(), stored.toList())
        assertEquals(listOf("preview first"), discarded.toList())
    }

    @Test
    fun links_load_again_after_clearing() = runBlocking {
        release.countDown()
        queue.clear {}
        assertEquals("preview first", queue.load("first"))
        assertEquals(listOf("first"), stored.toList())
        assertEquals(emptyList<String>(), discarded.toList())
    }
}
