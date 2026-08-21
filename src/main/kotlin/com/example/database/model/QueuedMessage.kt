package com.example.database.model

import java.time.OffsetDateTime
import java.util.UUID


data class QueuedMessage(
    val messageId: UUID,
    val fromUserId: UUID,
    val toUserId: UUID,
    val chatId: UUID,
    val nonce: ByteArray,
    val ciphertext: ByteArray,
    val createdAt: OffsetDateTime,
    val deliveredAt: OffsetDateTime?
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QueuedMessage) return false
        return messageId == other.messageId &&
            fromUserId == other.fromUserId &&
            toUserId == other.toUserId &&
            chatId == other.chatId &&
            nonce.contentEquals(other.nonce) &&
            ciphertext.contentEquals(other.ciphertext) &&
            createdAt == other.createdAt &&
            deliveredAt == other.deliveredAt
    }

    override fun hashCode(): Int {
        var result = messageId.hashCode()
        result = 31 * result + fromUserId.hashCode()
        result = 31 * result + toUserId.hashCode()
        result = 31 * result + chatId.hashCode()
        result = 31 * result + nonce.contentHashCode()
        result = 31 * result + ciphertext.contentHashCode()
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + (deliveredAt?.hashCode() ?: 0)
        return result
    }
}
