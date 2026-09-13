package com.summora.app.di

import com.summora.app.BuildConfig
import com.summora.core.common.di.GeminiApiKey
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @GeminiApiKey
    fun provideGeminiApiKey(): String = BuildConfig.GEMINI_API_KEY

    @Provides
    @com.summora.core.common.di.GeminiBackupApiKey
    fun provideGeminiBackupApiKey(): String = BuildConfig.GEMINI_API_KEY_BACKUP
}
