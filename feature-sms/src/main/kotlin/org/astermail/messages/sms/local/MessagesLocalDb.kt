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
package org.astermail.messages.sms.local

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "thread_pref")
data class ThreadPrefEntity(
    @PrimaryKey val thread_id: Long,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val sub_id: Int = -1,
    val wallpaper_uri: String? = null,
    val updated_at: Long = 0L,
    val theme_background: String? = null,
    val theme_color: String? = null,
    val custom_title: String? = null,
)

@Entity(tableName = "blocked_address")
data class BlockedAddressEntity(
    @PrimaryKey val address: String,
    val reason: String = "",
    val created_at: Long = 0L,
)

@Entity(tableName = "scheduled_message")
data class ScheduledMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val thread_id: Long,
    val recipients_json: String,
    val body: String,
    val attachments_json: String,
    val sub_id: Int,
    val send_at: Long,
    val state: String,
    val created_at: Long = 0L,
    @ColumnInfo(defaultValue = "0") val state_changed_at: Long = 0L,
    @ColumnInfo(defaultValue = "''") val sent_json: String = "",
    @ColumnInfo(defaultValue = "''") val subject: String = "",
    @ColumnInfo(defaultValue = "''") val quote: String = "",
)

@Entity(tableName = "unknown_decision")
data class UnknownDecisionEntity(
    @PrimaryKey val address: String,
    val marked_known: Boolean,
    val updated_at: Long = 0L,
)

@Entity(tableName = "starred_message", indices = [Index(value = ["thread_id"])])
data class StarredMessageEntity(
    @PrimaryKey val message_key: String,
    val thread_id: Long,
    val message_id: Long,
    val is_mms: Boolean,
    val date: Long,
    val starred_at: Long,
)

@Dao
interface ThreadPrefDao {
    @Query("SELECT * FROM thread_pref WHERE thread_id = :thread_id")
    fun flow(thread_id: Long): Flow<ThreadPrefEntity?>

    @Query("SELECT * FROM thread_pref")
    fun all(): Flow<List<ThreadPrefEntity>>

    @Query("SELECT * FROM thread_pref WHERE thread_id = :thread_id")
    suspend fun get(thread_id: Long): ThreadPrefEntity?

    @Upsert
    suspend fun upsert(entity: ThreadPrefEntity)

    @Query("DELETE FROM thread_pref WHERE thread_id = :thread_id")
    suspend fun delete(thread_id: Long)
}

@Dao
interface BlockedAddressDao {
    @Query("SELECT * FROM blocked_address ORDER BY created_at DESC")
    fun flow(): Flow<List<BlockedAddressEntity>>

    @Query("SELECT * FROM blocked_address")
    suspend fun all(): List<BlockedAddressEntity>

    @Upsert
    suspend fun upsert(entity: BlockedAddressEntity)

    @Delete
    suspend fun delete(entity: BlockedAddressEntity)
}

@Dao
interface ScheduledMessageDao {
    @Query("SELECT * FROM scheduled_message WHERE thread_id = :thread_id AND state = 'pending' ORDER BY send_at ASC")
    fun pending_for_thread(thread_id: Long): Flow<List<ScheduledMessageEntity>>

    @Query("SELECT * FROM scheduled_message WHERE state = 'pending' ORDER BY send_at ASC")
    fun pending_flow(): Flow<List<ScheduledMessageEntity>>

    @Query("SELECT * FROM scheduled_message WHERE state = 'pending' ORDER BY send_at ASC")
    suspend fun pending(): List<ScheduledMessageEntity>

    @Query("SELECT * FROM scheduled_message WHERE state IN ('pending', 'sending', 'failed')")
    suspend fun retained(): List<ScheduledMessageEntity>

    @Query("SELECT * FROM scheduled_message WHERE id = :id")
    suspend fun get(id: Long): ScheduledMessageEntity?

    @Upsert
    suspend fun upsert(entity: ScheduledMessageEntity): Long

    @Query("UPDATE scheduled_message SET state = :state, state_changed_at = :now WHERE id = :id")
    suspend fun set_state(id: Long, state: String, now: Long)

    @Query("UPDATE scheduled_message SET state = :to, state_changed_at = :now WHERE id = :id AND state = :from")
    suspend fun transition(id: Long, from: String, to: String, now: Long): Int

    @Query("UPDATE scheduled_message SET sent_json = :sent_json WHERE id = :id")
    suspend fun set_sent(id: Long, sent_json: String)

    @Query("UPDATE scheduled_message SET attachments_json = :attachments_json WHERE id = :id")
    suspend fun set_attachments(id: Long, attachments_json: String)

    @Query("SELECT * FROM scheduled_message WHERE state = 'sending' AND state_changed_at < :before")
    suspend fun stuck_sending(before: Long): List<ScheduledMessageEntity>

    @Query("DELETE FROM scheduled_message WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT id FROM scheduled_message WHERE state IN ('sent', 'canceled', 'failed') AND send_at < :before AND state_changed_at < :before")
    suspend fun finished_ids(before: Long): List<Long>

    @Query("DELETE FROM scheduled_message WHERE state IN ('sent', 'canceled', 'failed') AND send_at < :before AND state_changed_at < :before")
    suspend fun purge_finished(before: Long)
}

@Dao
interface UnknownDecisionDao {
    @Query("SELECT * FROM unknown_decision")
    fun flow(): Flow<List<UnknownDecisionEntity>>

    @Query("SELECT * FROM unknown_decision WHERE address = :address")
    suspend fun get(address: String): UnknownDecisionEntity?

    @Query("SELECT * FROM unknown_decision")
    suspend fun all(): List<UnknownDecisionEntity>

    @Upsert
    suspend fun upsert(entity: UnknownDecisionEntity)

    @Query("DELETE FROM unknown_decision WHERE address = :address")
    suspend fun delete(address: String)
}

@Dao
interface StarredMessageDao {
    @Query("SELECT message_key FROM starred_message")
    fun keys(): Flow<List<String>>

    @Query("SELECT message_key FROM starred_message WHERE thread_id = :thread_id")
    fun thread_keys(thread_id: Long): Flow<List<String>>

    @Query("SELECT * FROM starred_message ORDER BY date DESC")
    fun all(): Flow<List<StarredMessageEntity>>

    @Query("SELECT message_key FROM starred_message")
    suspend fun key_list(): List<String>

    @Query("SELECT COUNT(*) FROM starred_message WHERE message_key = :message_key")
    suspend fun count(message_key: String): Int

    @Upsert
    suspend fun upsert(entity: StarredMessageEntity)

    @Query("DELETE FROM starred_message WHERE message_key = :message_key")
    suspend fun delete(message_key: String)

    @Query("DELETE FROM starred_message WHERE thread_id = :thread_id")
    suspend fun delete_thread(thread_id: Long)
}

@Database(
    entities = [ThreadPrefEntity::class, BlockedAddressEntity::class, ScheduledMessageEntity::class, UnknownDecisionEntity::class, StarredMessageEntity::class],
    version = 6,
    exportSchema = false,
)
abstract class MessagesLocalDb : RoomDatabase() {
    abstract fun thread_prefs(): ThreadPrefDao
    abstract fun blocked_addresses(): BlockedAddressDao
    abstract fun scheduled_messages(): ScheduledMessageDao
    abstract fun unknown_decisions(): UnknownDecisionDao
    abstract fun starred_messages(): StarredMessageDao

    companion object {
        const val name = "messages_local.db"

        val migration_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE thread_pref ADD COLUMN theme_background TEXT")
                db.execSQL("ALTER TABLE thread_pref ADD COLUMN theme_color TEXT")
            }
        }

        val migration_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scheduled_message ADD COLUMN state_changed_at INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE scheduled_message ADD COLUMN sent_json TEXT NOT NULL DEFAULT ''")
            }
        }

        val migration_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS starred_message (message_key TEXT NOT NULL, thread_id INTEGER NOT NULL, message_id INTEGER NOT NULL, is_mms INTEGER NOT NULL, date INTEGER NOT NULL, starred_at INTEGER NOT NULL, PRIMARY KEY(message_key))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_starred_message_thread_id ON starred_message (thread_id)")
            }
        }

        val migration_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE thread_pref ADD COLUMN custom_title TEXT")
            }
        }

        val migration_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scheduled_message ADD COLUMN subject TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE scheduled_message ADD COLUMN quote TEXT NOT NULL DEFAULT ''")
            }
        }

        fun open(context: Context): MessagesLocalDb =
            Room.databaseBuilder(context.applicationContext, MessagesLocalDb::class.java, name)
                .addMigrations(migration_1_2, migration_2_3, migration_3_4, migration_4_5, migration_5_6)
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()
    }
}
