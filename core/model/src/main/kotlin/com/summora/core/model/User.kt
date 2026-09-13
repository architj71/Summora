package com.summora.core.model

data class User(
    val id: String,
    val displayName: String?,
    val email: String?,
    val photoUrl: String?,
    val isAnonymous: Boolean,
    val createdAt: Long? = null,
    val lastLoginAt: Long? = null,
    val onboardingCompleted: Boolean = false,
)
