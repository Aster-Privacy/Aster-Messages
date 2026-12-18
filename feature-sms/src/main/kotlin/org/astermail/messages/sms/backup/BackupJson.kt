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


package org.astermail.messages.sms.backup

import android.util.JsonReader
import android.util.JsonToken
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.Reader
import java.io.Writer

object BackupJson {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encode(archive: BackupArchive): String = json.encodeToString(BackupArchive.serializer(), archive)

    fun decode(raw: String): BackupArchive = json.decodeFromString(BackupArchive.serializer(), raw)

    class StreamWriter(private val out: Writer) {
        private var section = 0
        private var first = true

        fun sms(sms: BackupSms) {
            enter(1)
            separator()
            out.write(json.encodeToString(BackupSms.serializer(), sms))
        }

        fun mms(mms: BackupMms) {
            enter(2)
            separator()
            out.write(json.encodeToString(BackupMms.serializer(), mms))
        }

        fun finish() {
            enter(2)
            out.write("]}")
            out.flush()
        }

        private fun separator() {
            if (!first) out.write(",")
            first = false
        }

        private fun enter(target: Int) {
            while (section < target) {
                when (section) {
                    0 -> out.write("{\"sms\":[")
                    1 -> out.write("],\"mms\":[")
                }
                section++
                first = true
            }
        }
    }

    fun read_stream(input: Reader, on_sms: (BackupSms) -> Unit, on_mms: (BackupMms) -> Unit) {
        val reader = JsonReader(input)
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "sms" -> read_array(reader) { on_sms(json.decodeFromJsonElement(BackupSms.serializer(), it)) }
                "mms" -> read_array(reader) { on_mms(json.decodeFromJsonElement(BackupMms.serializer(), it)) }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
    }

    private fun read_array(reader: JsonReader, on_item: (JsonElement) -> Unit) {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return
        }
        reader.beginArray()
        while (reader.hasNext()) on_item(read_element(reader))
        reader.endArray()
    }

    private fun read_element(reader: JsonReader, depth: Int = 0): JsonElement = when (reader.peek()) {
        JsonToken.BEGIN_OBJECT -> {
            check(depth < max_element_depth) { "json nested too deeply" }
            val map = LinkedHashMap<String, JsonElement>()
            reader.beginObject()
            while (reader.hasNext()) {
                val name = reader.nextName()
                map[name] = read_element(reader, depth + 1)
            }
            reader.endObject()
            JsonObject(map)
        }
        JsonToken.BEGIN_ARRAY -> {
            check(depth < max_element_depth) { "json nested too deeply" }
            val list = ArrayList<JsonElement>()
            reader.beginArray()
            while (reader.hasNext()) list.add(read_element(reader, depth + 1))
            reader.endArray()
            JsonArray(list)
        }
        JsonToken.STRING -> JsonPrimitive(reader.nextString())
        JsonToken.NUMBER -> {
            val raw = reader.nextString()
            raw.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(raw.toDouble())
        }
        JsonToken.BOOLEAN -> JsonPrimitive(reader.nextBoolean())
        JsonToken.NULL -> {
            reader.nextNull()
            JsonNull
        }
        else -> throw IllegalStateException("unexpected json token")
    }

    private const val max_element_depth = 32
}
