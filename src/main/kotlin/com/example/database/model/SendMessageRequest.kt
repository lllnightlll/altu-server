package com.example.database.model

import kotlinx.serialization.Serializable

@Serializable
data class SendMessageRequest(
    val fromUserId: String,
    val toUserId: String,
    val chatId: String,
    val nonce: String,
    val ciphertext: String
)