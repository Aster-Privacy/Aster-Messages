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

package org.astermail.messages.sms.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import org.robolectric.shadows.ShadowContentResolver

class FakeTelephonyProvider : ContentProvider() {
    val db: SQLiteDatabase = SQLiteDatabase.create(null)
    val failing = HashSet<String>()
    var queries = 0
    var on_insert: (Uri, ContentValues) -> Uri? = { _, _ -> null }

    init {
        db.execSQL("CREATE TABLE sms (_id INTEGER PRIMARY KEY, thread_id INTEGER, address TEXT, body TEXT, date INTEGER, type INTEGER, read INTEGER DEFAULT 1)")
        db.execSQL("CREATE TABLE pdu (_id INTEGER PRIMARY KEY, thread_id INTEGER, date INTEGER, msg_box INTEGER, m_type INTEGER DEFAULT 132, sub TEXT, read INTEGER DEFAULT 1, resp_st INTEGER, date_sent INTEGER, m_id TEXT)")
        db.execSQL("CREATE TABLE part (_id INTEGER PRIMARY KEY, mid INTEGER, seq INTEGER DEFAULT 0, ct TEXT, text TEXT, chset INTEGER)")
        db.execSQL("CREATE TABLE threads (_id INTEGER PRIMARY KEY, date INTEGER, message_count INTEGER, recipient_ids TEXT, snippet TEXT, read INTEGER DEFAULT 1, archived INTEGER DEFAULT 0, type INTEGER DEFAULT 0, error INTEGER DEFAULT 0)")
        db.execSQL("CREATE TABLE canonical_addresses (_id INTEGER PRIMARY KEY, address TEXT)")
    }

    fun register() {
        listOf("sms", "mms", "mms-sms").forEach { ShadowContentResolver.registerProviderInternal(it, this) }
    }

    fun add(table: String, vararg values: Pair<String, Any?>) {
        val names = values.joinToString(",") { it.first }
        db.execSQL("INSERT INTO $table ($names) VALUES (${values.joinToString(",") { "?" }})", values.map { it.second }.toTypedArray())
    }

    fun count(table: String): Int = db.rawQuery("SELECT COUNT(*) FROM $table", null).use {
        it.moveToFirst()
        it.getInt(0)
    }

    private fun table_for(uri: Uri): Pair<String, String?>? {
        val segments = uri.pathSegments
        return when (uri.authority) {
            "sms" -> when {
                segments.isEmpty() -> "sms" to null
                segments[0] == "draft" -> "sms" to "type=3"
                segments[0] == "conversations" -> "sms" to "thread_id=${segments[1]}"
                segments[0].toLongOrNull() != null -> "sms" to "_id=${segments[0]}"
                else -> null
            }
            "mms" -> when {
                segments.isEmpty() -> "pdu" to null
                segments[0] == "part" -> "part" to segments.getOrNull(1)?.let { "_id=$it" }
                segments.size == 1 && segments[0].toLongOrNull() != null -> "pdu" to "_id=${segments[0]}"
                else -> null
            }
            "mms-sms" -> when {
                segments.firstOrNull() == "canonical-addresses" -> "canonical_addresses" to null
                segments.firstOrNull() == "conversations" -> "threads" to segments.getOrNull(1)?.let { "_id=$it" }
                else -> null
            }
            else -> null
        }
    }

    private fun where(first: String?, second: String?): String? =
        listOfNotNull(first, second).takeIf { it.isNotEmpty() }?.joinToString(" AND ") { "($it)" }

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor? {
        queries++
        val (table, row) = table_for(uri) ?: return null
        if (table in failing) return null
        return db.query(table, projection, where(row, selection), args, null, null, sort)
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = on_insert(uri, values ?: ContentValues())

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int {
        val (table, row) = table_for(uri) ?: return 0
        return db.delete(table, where(row, selection), args)
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int {
        val (table, row) = table_for(uri) ?: return 0
        return db.update(table, values ?: return 0, where(row, selection), args)
    }
}
