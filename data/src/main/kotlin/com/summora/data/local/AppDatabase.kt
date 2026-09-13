package com.summora.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.summora.data.local.dao.PodcastDao
import com.summora.data.local.entity.PodcastEntity

@Database(entities = [PodcastEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun podcastDao(): PodcastDao
}
