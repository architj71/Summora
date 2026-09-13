package com.summora.data.source

enum class DataSourceMode {
    AUTO,
    REMOTE,
    MOCK
}

object DataSourceConfig {
    var mode: DataSourceMode = DataSourceMode.AUTO
}
