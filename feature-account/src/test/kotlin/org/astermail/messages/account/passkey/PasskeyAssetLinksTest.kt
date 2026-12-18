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

package org.astermail.messages.account.passkey

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.security.MessageDigest
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PasskeyAssetLinksTest {
    private val package_name = "org.astermail.messages"
    private val cert_bytes = ByteArray(64) { (it * 7).toByte() }
    private val fingerprint = MessageDigest.getInstance("SHA-256").digest(cert_bytes).joinToString(":") { "%02X".format(it) }
    private val other_fingerprint = (0 until 32).joinToString(":") { "%02X".format((it * 11) and 0xFF) }
    private val requests = mutableListOf<Request>()

    private fun statement(
        relation: String = "[\"$passkey_asset_links_relation\"]",
        namespace: String = "android_app",
        package_value: String = package_name,
        fingerprints: String = "[\"$fingerprint\"]",
    ): String =
        "{\"relation\":$relation,\"target\":{\"namespace\":\"$namespace\",\"package_name\":\"$package_value\",\"sha256_cert_fingerprints\":$fingerprints}}"

    private fun context_with(signers: Array<Signature>?): Context {
        val signing = mockk<SigningInfo> { every { apkContentsSigners } returns signers }
        val info = mockk<PackageInfo>(relaxed = true).also { it.signingInfo = signing }
        val manager = mockk<PackageManager> { every { getPackageInfo(any<String>(), any<Int>()) } returns info }
        return mockk {
            every { packageName } returns package_name
            every { packageManager } returns manager
        }
    }

    private fun signer(): Signature = mockk { every { toByteArray() } returns cert_bytes }

    private fun http_with(code: Int, body: String, location: String? = null): OkHttpClient {
        val interceptor = Interceptor { chain ->
            val request = chain.request()
            requests.add(request)
            val builder = Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("recorded")
                .body(body.toResponseBody("application/json".toMediaType()))
            location?.let { builder.header("Location", it) }
            builder.build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build()
    }

    @Test
    fun matching_statement_grants_passkeys() {
        assertTrue(asset_links_grant_passkeys("[${statement()}]", package_name, fingerprint))
    }

    @Test
    fun fingerprints_are_compared_after_normalization() {
        val lower = fingerprint.lowercase()
        val bare = fingerprint.replace(":", "")
        assertTrue(asset_links_grant_passkeys("[${statement(fingerprints = "[\"$lower\"]")}]", package_name, bare))
        assertTrue(asset_links_grant_passkeys("[${statement()}]", package_name, " $lower "))
        assertEquals(bare, normalize_cert_fingerprint(" $lower "))
    }

    @Test
    fun wrong_relation_namespace_package_or_fingerprint_is_rejected() {
        listOf(
            statement(relation = "[\"delegate_permission/common.handle_all_urls\"]"),
            statement(relation = "\"$passkey_asset_links_relation\""),
            statement(relation = "[]"),
            statement(namespace = "web"),
            statement(namespace = "ANDROID_APP"),
            statement(package_value = "org.astermail.messages.evil"),
            statement(package_value = "ORG.ASTERMAIL.MESSAGES"),
            statement(package_value = "org.astermail"),
            statement(fingerprints = "[\"$other_fingerprint\"]"),
            statement(fingerprints = "[]"),
            statement(fingerprints = "\"$fingerprint\""),
        ).forEach { assertFalse(it, asset_links_grant_passkeys("[$it]", package_name, fingerprint)) }
    }

    @Test
    fun one_matching_statement_among_many_is_enough() {
        val json = "[${statement(namespace = "web")},{},null,7,${statement(fingerprints = "[\"$other_fingerprint\",\"$fingerprint\"]")}]"
        assertTrue(asset_links_grant_passkeys(json, package_name, fingerprint))
    }

    @Test
    fun empty_wanted_fingerprint_never_matches() {
        val json = "[${statement(fingerprints = "[\"\",\":::\"]")}]"
        listOf("", " ", ":::", " : ").forEach { assertFalse("'$it'", asset_links_grant_passkeys(json, package_name, it)) }
    }

    @Test
    fun malformed_documents_are_rejected() {
        listOf("", " ", "null", "{}", statement(), "[", "[{\"relation\":", "<html></html>", "\u0000", "[\"x\"]", "[[]]")
            .forEach { assertFalse(it.take(40), asset_links_grant_passkeys(it, package_name, fingerprint)) }
    }

    @Test
    fun seeded_random_documents_never_throw() {
        val random = Random(20261003)
        val pieces = listOf("[", "]", "{", "}", ",", ":", "\"", "relation", "target", "namespace", "android_app", "package_name", package_name,
            "sha256_cert_fingerprints", fingerprint, passkey_asset_links_relation, "null", "1", " ", "\\", "\u0000")
        repeat(3_000) {
            val json = buildString { repeat(random.nextInt(0, 40)) { append(pieces[random.nextInt(pieces.size)]) } }
            assertTrue(json, runCatching { asset_links_grant_passkeys(json, package_name, fingerprint) }.isSuccess)
        }
    }

    @Test
    fun asset_links_url_only_allows_the_known_relying_parties() {
        assertEquals("https://astermail.org/.well-known/assetlinks.json", asset_links_url("astermail.org"))
        assertEquals("https://app.astermail.org/.well-known/assetlinks.json", asset_links_url(" APP.AsterMail.org "))
        listOf(
            "", "evil.astermail.org", "astermail.org.example.com", "example.com", "astermail.org/", "astermail.org:443",
            "astermail.org.", "user@astermail.org", "astermail.org/../x", "astermail.org#x", "127.0.0.1", "localhost", "astermail.org\u0000",
        ).forEach { assertNull(it, asset_links_url(it)) }
    }

    @Test
    fun signing_fingerprint_is_colon_separated_uppercase_sha256() {
        val fingerprints = signing_cert_fingerprints(context_with(arrayOf(signer())))
        assertEquals(listOf(fingerprint), fingerprints)
        assertTrue(fingerprints.single().matches(Regex("^([0-9A-F]{2}:){31}[0-9A-F]{2}$")))
    }

    @Test
    fun missing_package_or_signers_yields_no_fingerprints() {
        val manager = mockk<PackageManager> { every { getPackageInfo(any<String>(), any<Int>()) } throws PackageManager.NameNotFoundException() }
        val context = mockk<Context> {
            every { packageName } returns package_name
            every { packageManager } returns manager
        }
        assertTrue(signing_cert_fingerprints(context).isEmpty())
        assertTrue(signing_cert_fingerprints(context_with(null)).isEmpty())
    }

    @Test
    fun verified_when_the_published_file_lists_this_app() = runTest {
        val result = passkeys_verified_for_app(context_with(arrayOf(signer())), "app.astermail.org", http_with(200, "[${statement()}]"))
        assertEquals(true, result)
        assertEquals("https://app.astermail.org/.well-known/assetlinks.json", requests.single().url.toString())
    }

    @Test
    fun unknown_relying_party_is_never_fetched() = runTest {
        listOf("example.com", "evil.astermail.org", "127.0.0.1").forEach { rp ->
            assertNull(rp, passkeys_verified_for_app(context_with(arrayOf(signer())), rp, http_with(200, "[${statement()}]")))
        }
        assertTrue(requests.isEmpty())
    }

    @Test
    fun redirects_and_errors_are_not_trusted() = runTest {
        listOf(301, 302, 307, 308).forEach { code ->
            val http = http_with(code, "[${statement()}]", "https://example.com/.well-known/assetlinks.json")
            assertNull("$code", passkeys_verified_for_app(context_with(arrayOf(signer())), "astermail.org", http))
        }
        listOf(404, 500).forEach { code ->
            assertNull("$code", passkeys_verified_for_app(context_with(arrayOf(signer())), "astermail.org", http_with(code, "[${statement()}]")))
        }
        assertTrue(requests.all { it.url.host == "astermail.org" })
    }

    @Test
    fun oversized_documents_are_refused() = runTest {
        val valid = "[${statement()}]"
        val padded = valid + " ".repeat((asset_links_max_bytes + 1 - valid.length).toInt())
        assertNull(passkeys_verified_for_app(context_with(arrayOf(signer())), "astermail.org", http_with(200, padded)))
        val exact = valid + " ".repeat((asset_links_max_bytes - valid.length).toInt())
        assertEquals(true, passkeys_verified_for_app(context_with(arrayOf(signer())), "astermail.org", http_with(200, exact)))
    }

    @Test
    fun documents_for_another_app_are_not_verified() = runTest {
        val body = "[${statement(fingerprints = "[\"$other_fingerprint\"]")}]"
        assertEquals(false, passkeys_verified_for_app(context_with(arrayOf(signer())), "astermail.org", http_with(200, body)))
    }

    @Test
    fun transport_failure_and_missing_signers_are_unknown() = runTest {
        val failing = OkHttpClient.Builder().addInterceptor(Interceptor { throw IOException("reset") }).build()
        assertNull(passkeys_verified_for_app(context_with(arrayOf(signer())), "astermail.org", failing))
        assertNull(passkeys_verified_for_app(context_with(emptyArray()), "astermail.org", http_with(200, "[${statement()}]")))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun deeply_nested_asset_links_are_refused_without_parsing() {
        assertFalse(asset_links_grant_passkeys("[".repeat(200_000), package_name, fingerprint))
        assertFalse(asset_links_grant_passkeys("[{\"a\":".repeat(50_000), package_name, fingerprint))
    }

    @Test
    fun nesting_check_ignores_brackets_inside_strings() {
        assertTrue(json_depth_within("[\"[[[[[[[[[[[[[[[[[[[[\\\"[[[[\"]", 2))
        assertFalse(json_depth_within("[[[", 2))
        assertTrue(json_depth_within("[[]]", 2))
    }
}
