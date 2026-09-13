package com.summora.data.dto

data class FollowingCreatorDto(
    var creatorId: String = "",
    var creatorName: String = "",
    var profileImageUrl: String = "",
    var subscriberCount: String = "",
    var followedAt: Long = 0L
)
