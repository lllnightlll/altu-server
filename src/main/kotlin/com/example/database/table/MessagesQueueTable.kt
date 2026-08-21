package com.example.database.table

import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.datetime.timestampWithTimeZone
import org.jetbrains.exposed.v1.core.java.javaUUID
import java.time.OffsetDateTime

object MessagesQueueTable : Table("messages_queue") {
    /** UUID сообщения на сервере. */
    val messageId = javaUUID("message_id")

    /** UUID отправителя. */
    val fromUserId = javaUUID("from_user_id")

    /** UUID получателя. */
    val toUserId = javaUUID("to_user_id")

    /** UUID чата. */
    val chatId = javaUUID("chat_id")

    /** Одноразовый параметр шифрования (BYTEA). */
    val nonce = binary("nonce")

    /** Зашифрованное содержимое сообщения (BYTEA). */
    val ciphertext = binary("ciphertext")

    /** Время создания на сервере. */
    val createdAt = timestampWithTimeZone("created_at")
        .clientDefault { OffsetDateTime.now() }

    /** Время подтверждения доставки; `null`, пока не доставлено. */
    val deliveredAt = timestampWithTimeZone("delivered_at").nullable()

    override val primaryKey = PrimaryKey(messageId)
}
