package com.summora.app

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.summora.data.source.DataSourceConfig
import com.summora.data.source.DataSourceMode
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SummoraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Real Firebase project: always show real data (errors surface as error/empty states).
        // No google-services.json: fall back to bundled sample content for local development.
        DataSourceConfig.mode = if (BuildConfig.FIREBASE_CONFIGURED) DataSourceMode.REMOTE else DataSourceMode.MOCK

        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(
                this,
                FirebaseOptions.Builder()
                    .setApplicationId("1:1234567890:android:abcdef123456")
                    .setProjectId("summora-mock-project")
                    .setApiKey("AIzaSyMockApiKey1234567890")
                    .build()
            )
        }
        
        // Initialize Firebase App Check
        val firebaseAppCheck = FirebaseAppCheck.getInstance()
        if (BuildConfig.DEBUG) {
            firebaseAppCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
        } else {
            firebaseAppCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
        }
    }
}
