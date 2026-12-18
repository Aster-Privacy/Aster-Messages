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


package org.astermail.messages.account.guard

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.astermail.messages.account.api.AsterAuthClient

internal class FakeReply(val code: Int, val body: String, val set_cookies: List<String> = emptyList())

internal class FakeCall(val request: Request, val body: String) {
    val path: String get() = request.url.encodedPath
    fun json(): JsonObject = Json.parseToJsonElement(body).jsonObject
}

internal class FakeGuardServer {
    val calls = mutableListOf<FakeCall>()
    private val routes = mutableMapOf<String, ArrayDeque<(FakeCall) -> FakeReply>>()
    private val sticky = mutableMapOf<String, (FakeCall) -> FakeReply>()

    fun on(route: String, reply: (FakeCall) -> FakeReply) {
        routes.getOrPut(route) { ArrayDeque() }.addLast(reply)
    }

    fun always(route: String, reply: (FakeCall) -> FakeReply) {
        sticky[route] = reply
    }

    fun count(path: String): Int = calls.count { it.path == path }

    private val interceptor = Interceptor { chain ->
        val request = chain.request()
        val buffer = Buffer()
        request.body?.writeTo(buffer)
        val call = FakeCall(request, buffer.readUtf8())
        calls.add(call)
        val route = "${request.method} ${request.url.encodedPath}"
        val handler = routes[route]?.removeFirstOrNull() ?: sticky[route]
        val reply = handler?.invoke(call) ?: FakeReply(404, """{"error":"not found","code":"NOT_FOUND"}""")
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(reply.code)
            .message("fake")
            .body(reply.body.toResponseBody("application/json".toMediaType()))
        reply.set_cookies.forEach { builder.addHeader("Set-Cookie", it) }
        builder.build()
    }

    fun client(io: CoroutineDispatcher): AsterAuthClient = AsterAuthClient(
        http = OkHttpClient.Builder().addInterceptor(interceptor).build(),
        base_url = "https://app.astermail.org",
        device_id = { "0123456789abcdef0123456789abcdef" },
        io = io,
    )

    companion object {
        const val LOGIN = "POST /api/core/v1/auth/login"
        const val BEGIN = "POST /api/core/v1/guard/sign-in/begin"
        const val STATUS = "GET /api/core/v1/guard/sign-in/status"
        const val CODE = "POST /api/core/v1/guard/sign-in/code"
        const val COMPLETE = "POST /api/core/v1/guard/sign-in/complete"
        const val RESCUE = "POST /api/core/v1/guard/sign-in/rescue"
        const val RESCUE_STATUS = "GET /api/core/v1/guard/sign-in/rescue/status"
    }
}
