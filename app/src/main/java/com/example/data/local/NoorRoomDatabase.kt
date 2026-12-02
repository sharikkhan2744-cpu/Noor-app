package com.example.data.local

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

@Entity(tableName = "offline_surahs")
data class OfflineSurahEntity(
    @PrimaryKey val number: Int,
    val arabicName: String,
    val englishName: String,
    val englishNameTranslation: String,
    val numberOfAyahs: Int,
    val revelationType: String,
    val downloadedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_ayahs")
data class OfflineAyahEntity(
    @PrimaryKey val id: String, // "{surah}:{ayah}:{translationEdition}"
    val surahNumber: Int,
    val numberInSurah: Int,
    val globalNumber: Int,
    val arabicText: String,
    val transliterationText: String = "",
    val translationText: String,
    val translationEdition: String,
    val tafsirText: String,
    val tafsirEdition: String,
    val audioUrl: String,
    val localAudioPath: String? = null,
    val juz: Int = 0,
    val manzil: Int = 0,
    val page: Int = 0,
    val ruku: Int = 0
)

@Entity(tableName = "offline_hadith_books")
data class OfflineHadithBookEntity(
    @PrimaryKey val collectionId: String,
    val title: String,
    val arabicTitle: String,
    val compiler: String,
    val hadithCount: Int,
    val downloadedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_hadiths")
data class OfflineHadithEntity(
    @PrimaryKey val id: String, // "{collectionId}:{hadithNumber}"
    val collectionId: String,
    val collectionTitle: String,
    val hadithNumber: String,
    val chapterTitle: String,
    val arabicText: String,
    val englishText: String,
    val urduText: String,
    val gradeText: String,
    val referenceText: String
)

@Dao
interface QuranOfflineDao {
    @Query("SELECT * FROM offline_surahs ORDER BY number ASC")
    fun observeDownloadedSurahs(): Flow<List<OfflineSurahEntity>>

    @Query("SELECT number FROM offline_surahs")
    fun observeDownloadedSurahNumbers(): Flow<List<Int>>

    @Query("SELECT * FROM offline_ayahs WHERE surahNumber = :surahNumber ORDER BY numberInSurah ASC")
    suspend fun getAyahsForSurah(surahNumber: Int): List<OfflineAyahEntity>

    @Query("SELECT * FROM offline_ayahs WHERE arabicText LIKE '%' || :query || '%' OR translationText LIKE '%' || :query || '%' LIMIT 60")
    suspend fun searchOfflineAyahs(query: String): List<OfflineAyahEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSurah(surah: OfflineSurahEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAyahs(ayahs: List<OfflineAyahEntity>)

    @Query("DELETE FROM offline_surahs WHERE number = :surahNumber")
    suspend fun deleteSurah(surahNumber: Int)

    @Query("DELETE FROM offline_ayahs WHERE surahNumber = :surahNumber")
    suspend fun deleteAyahsBySurah(surahNumber: Int)
}

@Dao
interface HadithOfflineDao {
    @Query("SELECT * FROM offline_hadith_books ORDER BY downloadedAt DESC")
    fun observeDownloadedBooks(): Flow<List<OfflineHadithBookEntity>>

    @Query("SELECT collectionId FROM offline_hadith_books")
    fun observeDownloadedBookIds(): Flow<List<String>>

    @Query("SELECT * FROM offline_hadiths WHERE collectionId = :collectionId LIMIT 200")
    suspend fun getHadithsForCollection(collectionId: String): List<OfflineHadithEntity>

    @Query("SELECT * FROM offline_hadiths WHERE englishText LIKE '%' || :query || '%' OR urduText LIKE '%' || :query || '%' OR arabicText LIKE '%' || :query || '%' OR hadithNumber LIKE '%' || :query || '%' LIMIT 60")
    suspend fun searchOfflineHadiths(query: String): List<OfflineHadithEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: OfflineHadithBookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHadiths(hadiths: List<OfflineHadithEntity>)

    @Query("DELETE FROM offline_hadith_books WHERE collectionId = :collectionId")
    suspend fun deleteBook(collectionId: String)

    @Query("DELETE FROM offline_hadiths WHERE collectionId = :collectionId")
    suspend fun deleteHadithsByBook(collectionId: String)
}

@Entity(tableName = "video_generation_tasks")
data class VideoGenerationTaskEntity(
    @PrimaryKey val taskId: String,
    val projectId: String,
    val prompt: String,
    val aspectRatio: String,
    val durationSec: Int,
    val style: String,
    val providerEndpoint: String,
    val status: String,
    val progress: Float = 0f,
    val statusUrl: String? = null,
    val remoteVideoUrl: String? = null,
    val localVideoPath: String? = null,
    val thumbnailUrl: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface VideoGenerationTaskDao {
    @Query("SELECT * FROM video_generation_tasks ORDER BY updatedAt DESC")
    fun observeAllTasks(): Flow<List<VideoGenerationTaskEntity>>

    @Query("SELECT * FROM video_generation_tasks WHERE projectId = :projectId ORDER BY updatedAt DESC")
    fun observeTasksForProject(projectId: String): Flow<List<VideoGenerationTaskEntity>>

    @Query("SELECT * FROM video_generation_tasks WHERE taskId = :taskId LIMIT 1")
    fun observeTask(taskId: String): Flow<VideoGenerationTaskEntity?>

    @Query("SELECT * FROM video_generation_tasks WHERE taskId = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: String): VideoGenerationTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: VideoGenerationTaskEntity)

    @Query(
        "UPDATE video_generation_tasks SET status = :status, progress = :progress, " +
            "remoteVideoUrl = COALESCE(:remoteVideoUrl, remoteVideoUrl), " +
            "errorMessage = :errorMessage, updatedAt = :updatedAt WHERE taskId = :taskId"
    )
    suspend fun updateTaskStatus(
        taskId: String,
        status: String,
        progress: Float,
        remoteVideoUrl: String?,
        errorMessage: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE video_generation_tasks SET status = 'COMPLETED', progress = 1.0, " +
            "localVideoPath = :localVideoPath, " +
            "remoteVideoUrl = COALESCE(:remoteVideoUrl, remoteVideoUrl), " +
            "thumbnailUrl = COALESCE(:thumbnailUrl, thumbnailUrl), " +
            "errorMessage = NULL, updatedAt = :updatedAt WHERE taskId = :taskId"
    )
    suspend fun updateCompletedLocalVideo(
        taskId: String,
        localVideoPath: String,
        remoteVideoUrl: String?,
        thumbnailUrl: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM video_generation_tasks WHERE taskId = :taskId")
    suspend fun deleteTask(taskId: String)
}

@Database(
    entities = [
        OfflineSurahEntity::class,
        OfflineAyahEntity::class,
        OfflineHadithBookEntity::class,
        OfflineHadithEntity::class,
        VideoGenerationTaskEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class NoorRoomDatabase : RoomDatabase() {
    abstract fun quranOfflineDao(): QuranOfflineDao
    abstract fun hadithOfflineDao(): HadithOfflineDao
    abstract fun videoGenerationTaskDao(): VideoGenerationTaskDao

    companion object {
        @Volatile
        private var INSTANCE: NoorRoomDatabase? = null

        fun getInstance(context: Context): NoorRoomDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NoorRoomDatabase::class.java,
                    "noor_studio_offline.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
