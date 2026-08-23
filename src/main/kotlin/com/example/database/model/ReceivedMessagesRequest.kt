package com.example.database.model

import kotlinx.serialization.Serializable

@Serializable
data class ReceivedMessagesRequest(
    val userId: String,
    val messageIds: List<String>,
)