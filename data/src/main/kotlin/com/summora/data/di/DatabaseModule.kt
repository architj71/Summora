package com.summora.data.di

import android.content.Context
import androidx.room.Room
import com.summora.data.local.AppDatabase
import com.summora.data.local.dao.PodcastDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "summora_db"
        ).build()
    }

    @Provides
    fun providePodcastDao(database: AppDatabase): PodcastDao {
        return database.podcastDao()
    }
}
