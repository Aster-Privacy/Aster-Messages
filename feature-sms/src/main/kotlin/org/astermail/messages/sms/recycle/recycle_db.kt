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

package org.astermail.messages.sms.recycle

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "recycle_entry", indices = [Index(value = ["deleted_at"])])
data class RecycleEntryEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val thread_id: Long,
    val addresses: String,
    val snippet: String,
    val message_count: Int,
    val latest_date: Long,
    val deleted_at: Long,
    val has_media: Boolean,
    val partial: Boolean = false,
)

@Dao
interface RecycleEntryDao {
    @Query("SELECT * FROM recycle_entry ORDER BY deleted_at DESC")
    fun flow(): Flow<List<RecycleEntryEntity>>

    @Query("SELECT * FROM recycle_entry WHERE id = :id")
    fun get(id: String): RecycleEntryEntity?

    @Query("SELECT id FROM recycle_entry")
    fun ids(): List<String>

    @Query("SELECT id FROM recycle_entry WHERE deleted_at <= :before")
    fun expired_ids(before: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(entity: RecycleEntryEntity)

    @Query("UPDATE recycle_entry SET partial = 1 WHERE id = :id")
    fun mark_partial(id: String)

    @Query("DELETE FROM recycle_entry WHERE id = :id")
    fun delete(id: String)

    @Query("DELETE FROM recycle_entry WHERE id IN (:ids)")
    fun delete_ids(ids: List<String>): Int
}

@Database(entities = [RecycleEntryEntity::class], version = 1, exportSchema = false)
abstract class RecycleBinDb : RoomDatabase() {
    abstract fun entries(): RecycleEntryDao

    companion object {
        const val name = "recycle_bin.db"

        fun open(context: Context): RecycleBinDb =
            Room.databaseBuilder(context.applicationContext, RecycleBinDb::class.java, name)
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()
    }
}
