package com.example.database.model

import java.util.Base64
import kotlinx.serialization.Serializable

@Serializable
data class QueuedMessageDto(
    val messageId: String,
    val fromUserId: String,
    val toUserId: String,
    val chatId: String,
    val nonce: String,
    val ciphertext: String,
    val createdAt: String,
)

fun QueuedMessage.toDto(): QueuedMessageDto {
    val encoder = Base64.getEncoder()
    return QueuedMessageDto(
        messageId = messageId.toString(),
        fromUserId = fromUserId.toString(),
        toUserId = toUserId.toString(),
        chatId = chatId.toString(),
        nonce = encoder.encodeToString(nonce),
        ciphertext = encoder.encodeToString(ciphertext),
        createdAt = createdAt.toString(),
    )
}
