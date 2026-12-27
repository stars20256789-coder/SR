package com.example.data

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
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "zip_projects")
data class ZipProjectEntity(
    @PrimaryKey val id: String,
    val sourceFileName: String,
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val projectTypeKey: String,
    val readinessScore: Int,
    val missingRequiredCount: Int,
    val missingRecommendedCount: Int,
    val totalFiles: Int,
    val totalBytes: Long,
    val extractedDirPath: String,
    val rootSubPath: String,
    val entryPointPath: String?,
    val primaryColorHex: String,
    val orientation: String,
    val fullscreen: Boolean,
    val enableJs: Boolean,
    val enableDomStorage: Boolean,
    val enableZoom: Boolean,
    val allowInternet: Boolean,
    val customIconPath: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface ZipProjectDao {
    @Query("SELECT * FROM zip_projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<ZipProjectEntity>>

    @Query("SELECT * FROM zip_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ZipProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ZipProjectEntity)

    @Update
    suspend fun updateProject(project: ZipProjectEntity)

    @Query("DELETE FROM zip_projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)
}

@Database(entities = [ZipProjectEntity::class], version = 1, exportSchema = false)
abstract class ZipForgeDatabase : RoomDatabase() {
    abstract fun zipProjectDao(): ZipProjectDao

    companion object {
        @Volatile
        private var INSTANCE: ZipForgeDatabase? = null

        fun getInstance(context: Context): ZipForgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZipForgeDatabase::class.java,
                    "zipforge_local.db"
                ).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
        }
    }
}
