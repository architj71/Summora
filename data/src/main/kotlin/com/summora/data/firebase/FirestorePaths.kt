package com.summora.data.firebase

internal object FirestorePaths {
    const val CREATORS = "creators"
    const val PODCASTS = "podcasts"
    const val USERS = "users"
    const val BOOKMARKS = "bookmarks"
    const val SAVED = "saved"
    const val HISTORY = "history"
    const val FOLLOWING = "following"

    /** One document with light copies of every podcast and creator, written by the backend. */
    const val SEARCH_INDEX = "search_index"
    const val SEARCH_INDEX_PODCASTS = "podcasts"
    /** Must match SEARCH_INDEX_VERSION in backend/firestore_service.py. */
    const val SEARCH_INDEX_VERSION = 1L

    /** Small card feeds in the search_index collection. Must match FEED_VERSION in the backend. */
    const val HOME_FEED = "home"
    const val CREATOR_FEED_PREFIX = "creator_"
    const val FEED_VERSION = 1L

    /** Runtime app settings. app_config/gemini holds the Gemini API keys (field `keys`). */
    const val APP_CONFIG = "app_config"
    const val APP_CONFIG_GEMINI = "gemini"
}
