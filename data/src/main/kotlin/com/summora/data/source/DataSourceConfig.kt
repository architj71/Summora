package com.summora.data.source

enum class DataSourceMode {
    AUTO,
    REMOTE,
    MOCK
}

object DataSourceConfig {
    /**
     * AUTO silently swaps in bundled sample content whenever a Firestore call fails,
     * which hides real errors from users. The app sets this to REMOTE at startup
     * whenever a real Firebase project is configured; MOCK is only for builds without one.
     */
    var mode: DataSourceMode = DataSourceMode.AUTO
}
