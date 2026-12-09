package com.example.data.local.db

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

@Entity(tableName = "planet_projects")
data class PlanetProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val style: String,
    val shape: String,
    val seed: Long,
    val resolution: Int,
    val objectCount: Int,
    val triangleCount: Int,
    val storageBytes: Long,
    val worldDirPath: String,
    val thumbnailPath: String?,
    val hasAutosave: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface PlanetDao {
    @Query("SELECT * FROM planet_projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<PlanetProjectEntity>>

    @Query("SELECT * FROM planet_projects ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecentProjects(limit: Int = 6): Flow<List<PlanetProjectEntity>>

    @Query("SELECT * FROM planet_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): PlanetProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: PlanetProjectEntity)

    @Query("UPDATE planet_projects SET name = :newName, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameProject(id: String, newName: String, updatedAt: Long)

    @Query("DELETE FROM planet_projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("SELECT * FROM planet_projects WHERE hasAutosave = 1 ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestAutosaveProject(): PlanetProjectEntity?
}

@Database(entities = [PlanetProjectEntity::class], version = 1, exportSchema = false)
abstract class PlanetDatabase : RoomDatabase() {
    abstract fun planetDao(): PlanetDao

    companion object {
        @Volatile
        private var INSTANCE: PlanetDatabase? = null

        fun getInstance(context: Context): PlanetDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PlanetDatabase::class.java,
                    "mini_planet_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
