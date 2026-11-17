package com.summora.data.di

import com.summora.data.firebase.FirebaseAuthRepository
import com.summora.data.repository.AiRepositoryImpl
import com.summora.data.repository.CreatorRepositoryImpl
import com.summora.data.repository.PodcastRepositoryImpl
import com.summora.domain.repository.AiRepository
import com.summora.domain.repository.AuthRepository
import com.summora.domain.repository.CreatorRepository
import com.summora.domain.repository.PodcastRepository
import com.summora.domain.repository.PreferencesRepository
import com.summora.data.preferences.DataStorePreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindAuthRepository(implementation: FirebaseAuthRepository): AuthRepository

    @Binds
    @Singleton
    abstract fun bindCreatorRepository(implementation: CreatorRepositoryImpl): CreatorRepository

    @Binds
    @Singleton
    abstract fun bindPodcastRepository(implementation: PodcastRepositoryImpl): PodcastRepository


    
    @Binds
    @Singleton
    abstract fun bindAiRepository(implementation: AiRepositoryImpl): AiRepository

    @Binds
    @Singleton
    abstract fun bindLibraryRepository(implementation: com.summora.data.repository.LibraryRepositoryImpl): com.summora.domain.repository.LibraryRepository

    @Binds
    @Singleton
    abstract fun bindSearchRepository(implementation: com.summora.data.repository.SearchRepositoryImpl): com.summora.domain.repository.SearchRepository

    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(implementation: DataStorePreferencesRepository): PreferencesRepository

    @Binds
    @Singleton
    abstract fun bindAnalyticsTracker(implementation: com.summora.data.analytics.FirebaseAnalyticsTracker): com.summora.domain.analytics.AnalyticsTracker
}
