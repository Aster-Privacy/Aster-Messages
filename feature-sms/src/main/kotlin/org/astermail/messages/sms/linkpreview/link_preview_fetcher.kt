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

import java.io.IOException
import java.io.InputStream
import java.net.Proxy
import java.nio.charset.Charset
import java.util.Locale
import java.util.concurrent.TimeUnit
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

data class link_preview_page(val final_url: HttpUrl, val meta: link_preview_meta)

class link_preview_fetcher {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(link_preview_dns())
            .proxy(Proxy.NO_PROXY)
            .cookieJar(CookieJar.NO_COOKIES)
            .cache(null)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectTimeout(timeout_ms, TimeUnit.MILLISECONDS)
            .readTimeout(timeout_ms, TimeUnit.MILLISECONDS)
            .writeTimeout(timeout_ms, TimeUnit.MILLISECONDS)
            .callTimeout(timeout_ms, TimeUnit.MILLISECONDS)
            .addNetworkInterceptor(connected_address_check)
            .build()
    }

    fun fetch_page(url: String): link_preview_page? {
        val start = parse_allowed(url) ?: return null
        return follow(start, accept_html) { landed, response ->
            if (!is_media_type(response, "text/html")) return@follow null
            val bytes = read_limited(response.body.byteStream(), max_html_bytes, truncate = true) ?: return@follow null
            val declared = try {
                response.body.contentType()?.charset()
            } catch (e: IllegalArgumentException) {
                null
            }
            val charset = declared ?: sniff_charset(bytes)
            val meta = link_preview_parser.parse(String(bytes, charset)) ?: return@follow null
            link_preview_page(landed, meta)
        }
    }

    fun fetch_image(url: HttpUrl): ByteArray? {
        if (!is_allowed(url)) return null
        return follow(url, accept_image) { _, response ->
            val type = response.body.contentType()
            if (type == null || type.type.lowercase(Locale.ROOT) != "image" || type.subtype.lowercase(Locale.ROOT).startsWith("svg")) {
                return@follow null
            }
            val declared = response.body.contentLength()
            if (declared > max_image_bytes) return@follow null
            read_limited(response.body.byteStream(), max_image_bytes, truncate = false)
        }
    }

    private fun <T> follow(start: HttpUrl, accept: String, on_success: (HttpUrl, Response) -> T?): T? {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeout_ms)
        var current = start
        var hops = 0
        while (System.nanoTime() < deadline) {
            val request = Request.Builder()
                .url(current)
                .header("User-Agent", user_agent)
                .header("Accept", accept)
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (response.isRedirect) {
                        val location = response.header("Location") ?: return null
                        val next = current.resolve(location) ?: return null
                        if (!is_allowed(next) || hops >= max_redirects) return null
                        hops++
                        current = next
                    } else {
                        if (!response.isSuccessful) return null
                        return on_success(current, response)
                    }
                }
            } catch (e: IOException) {
                return null
            } catch (e: IllegalArgumentException) {
                return null
            } catch (e: IllegalStateException) {
                return null
            } catch (e: SecurityException) {
                return null
            }
        }
        return null
    }

    private fun is_media_type(response: Response, expected: String): Boolean {
        val type = response.body.contentType() ?: return false
        return "${type.type}/${type.subtype}".lowercase(Locale.ROOT) == expected
    }

    companion object {
        const val timeout_ms = 5_000L
        const val max_redirects = 3
        const val max_html_bytes = 512 * 1024
        const val max_image_bytes = 1024 * 1024
        private const val charset_sniff_bytes = 2048
        private val meta_charset = Regex("charset=[\"']?([\\w-]+)", RegexOption.IGNORE_CASE)
        private const val https_port = 443
        private const val accept_html = "text/html"
        private const val accept_image = "image/avif,image/webp,image/png,image/jpeg,image/*;q=0.8"
        private const val user_agent = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36"

        val connected_address_check = Interceptor { chain ->
            val address = chain.connection()?.socket()?.inetAddress
            if (address == null || link_preview_guard.is_blocked_address(address)) throw IOException("address not allowed")
            chain.proceed(chain.request())
        }

        fun parse_allowed(raw: String): HttpUrl? {
            if (!raw.regionMatches(0, "https://", 0, 8, ignoreCase = true)) return null
            val url = raw.toHttpUrlOrNull() ?: return null
            return url.takeIf { is_allowed(it) }
        }

        fun is_allowed(url: HttpUrl): Boolean =
            url.isHttps &&
                url.port == https_port &&
                url.username.isEmpty() &&
                url.password.isEmpty() &&
                !link_preview_guard.is_blocked_host_name(url.host)

        fun sniff_charset(bytes: ByteArray): Charset {
            val head = String(bytes, 0, minOf(bytes.size, charset_sniff_bytes), Charsets.ISO_8859_1)
            val name = meta_charset.find(head)?.groupValues?.get(1) ?: return Charsets.UTF_8
            return try {
                if (Charset.isSupported(name)) Charset.forName(name) else Charsets.UTF_8
            } catch (e: IllegalArgumentException) {
                Charsets.UTF_8
            }
        }

        fun read_limited(input: InputStream, limit: Int, truncate: Boolean): ByteArray? {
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
    }
}
