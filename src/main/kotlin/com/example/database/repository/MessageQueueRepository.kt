package com.example.database.repository

import com.example.database.model.QueuedMessage
import com.example.database.table.MessagesQueueTable
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.time.OffsetDateTime
import java.util.UUID

class MessageQueueRepository {
    fun enqueue(
        fromUserId: UUID,
        toUserId: UUID,
        chatId: UUID,
        nonce: ByteArray,
        ciphertext: ByteArray,
        messageId: UUID = UUID.randomUUID(),
    ): QueuedMessage {
        require(nonce.isNotEmpty()) { "nonce не может быть пустым" }
        require(ciphertext.isNotEmpty()) { "ciphertext не может быть пустым" }

        return transaction {
            val createdAt = OffsetDateTime.now()
            MessagesQueueTable.insert {
                it[MessagesQueueTable.messageId] = messageId
                it[MessagesQueueTable.fromUserId] = fromUserId
                it[MessagesQueueTable.toUserId] = toUserId
                it[MessagesQueueTable.chatId] = chatId
                it[MessagesQueueTable.nonce] = nonce
                it[MessagesQueueTable.ciphertext] = ciphertext
                it[MessagesQueueTable.createdAt] = createdAt
                it[MessagesQueueTable.deliveredAt] = null
            }

            QueuedMessage(
                messageId = messageId,
                fromUserId = fromUserId,
                toUserId = toUserId,
                chatId = chatId,
                nonce = nonce,
                ciphertext = ciphertext,
                createdAt = createdAt,
                deliveredAt = null
            )
        }
    }

    fun findPendingForRecipient(toUserId: UUID, limit: Int = 100): List<QueuedMessage> {
        require(limit > 0) { "limit должен быть > 0" }

        return transaction {
            MessagesQueueTable
                .selectAll()
                .where {
                    (MessagesQueueTable.toUserId eq toUserId) and
                            MessagesQueueTable.deliveredAt.isNull()
                }
                .orderBy(MessagesQueueTable.createdAt)
                .limit(limit)
                .map { row -> row.toQueuedMessage() }
        }
    }

    fun markDelivered(userId: UUID, messageId: UUID, deliveredAt: OffsetDateTime = OffsetDateTime.now()): Boolean {
        return transaction {
            val updated =
                MessagesQueueTable.update({ (MessagesQueueTable.messageId eq messageId) and (MessagesQueueTable.toUserId eq userId) and (MessagesQueueTable.deliveredAt.isNull()) }) {
                    it[MessagesQueueTable.deliveredAt] = deliveredAt
                }
            updated == 1
        }
    }

    fun deleteDelivered(): Int {
        return transaction {
            MessagesQueueTable.deleteWhere {
                MessagesQueueTable.deliveredAt.isNotNull()
            }
        }
    }

    private fun org.jetbrains.exposed.v1.core.ResultRow.toQueuedMessage(): QueuedMessage {
        return QueuedMessage(
            messageId = this[MessagesQueueTable.messageId],
            fromUserId = this[MessagesQueueTable.fromUserId],
            toUserId = this[MessagesQueueTable.toUserId],
            chatId = this[MessagesQueueTable.chatId],
            nonce = this[MessagesQueueTable.nonce],
            ciphertext = this[MessagesQueueTable.ciphertext],
            createdAt = this[MessagesQueueTable.createdAt],
            deliveredAt = this[MessagesQueueTable.deliveredAt]
        )
    }
}
