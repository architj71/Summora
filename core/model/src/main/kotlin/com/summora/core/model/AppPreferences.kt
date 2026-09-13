package com.summora.core.model

data class AppPreferences(
    val language: String = "English",
    val theme: AppTheme = AppTheme.SYSTEM,
    val downloadsPreference: DownloadsPreference = DownloadsPreference.WIFI_ONLY,
    val notificationsEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false
)

enum class AppTheme {
    LIGHT,
    DARK,
    SYSTEM
}

enum class DownloadsPreference {
    WIFI_ONLY,
    MOBILE_AND_WIFI,
    NEVER
}
