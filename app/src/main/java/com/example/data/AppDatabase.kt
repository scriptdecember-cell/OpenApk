package com.example.data

import android.content.Context
import androidx.room.*
import com.example.data.entities.CustomKeystore
import com.example.data.entities.Project
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun getAllProjects(): Flow<List<Project>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): Project?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: Project)

    @Update
    suspend fun updateProject(project: Project)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)
}

@Dao
interface KeystoreDao {
    @Query("SELECT * FROM custom_keystores ORDER BY createdAt DESC")
    fun getAllKeystores(): Flow<List<CustomKeystore>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKeystore(keystore: CustomKeystore)

    @Query("DELETE FROM custom_keystores WHERE id = :id")
    suspend fun deleteKeystoreById(id: String)
}

@Database(entities = [Project::class, CustomKeystore::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun keystoreDao(): KeystoreDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "apk_editor_db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
