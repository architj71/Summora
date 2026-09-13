package com.summora.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.summora.data.local.entity.PodcastEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PodcastDao {
    @Query("SELECT * FROM bookmarked_podcasts ORDER BY publishedAtEpochMillis DESC")
    fun getBookmarkedPodcasts(): Flow<List<PodcastEntity>>

    @Query("SELECT * FROM bookmarked_podcasts WHERE id = :id LIMIT 1")
    suspend fun getPodcastById(id: String): PodcastEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPodcast(podcast: PodcastEntity)

    @Delete
    suspend fun deletePodcast(podcast: PodcastEntity)
}
