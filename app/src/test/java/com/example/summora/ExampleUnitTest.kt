package com.summora.app

import org.junit.Test

import org.junit.Assert.assertEquals

class AppConfigurationTest {
    @Test
    fun packageName_isProductionPackage() {
        assertEquals("com.summora.app", BuildConfig.APPLICATION_ID.removeSuffix(".debug"))
    }
}
