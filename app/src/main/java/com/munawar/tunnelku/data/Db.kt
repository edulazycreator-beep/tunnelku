package com.munawar.tunnelku.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tunnels")
data class TunnelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val configText: String,
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface TunnelDao {
    @Query("SELECT * FROM tunnels ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<TunnelEntity>>

    @Query("SELECT * FROM tunnels WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): TunnelEntity?

    @Query("SELECT * FROM tunnels WHERE id = :id")
    suspend fun getById(id: Long): TunnelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tunnel: TunnelEntity): Long

    @Query("DELETE FROM tunnels WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE tunnels SET isActive = 0")
    suspend fun clearActive()

    @Query("UPDATE tunnels SET isActive = 1 WHERE id = :id")
    suspend fun markActive(id: Long)

    @Query("UPDATE tunnels SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)
}

@Database(entities = [TunnelEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tunnelDao(): TunnelDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "tunnelku.db"
            ).fallbackToDestructiveMigration().build().also { instance = it }
        }
    }
}
