package com.summora.core.model

data class FollowingCreator(
    val creatorId: String,
    val creatorName: String,
    val profileImageUrl: String,
    val subscriberCount: String,
    val followedAt: Long
)
