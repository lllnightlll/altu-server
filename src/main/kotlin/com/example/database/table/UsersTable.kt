package com.example.database.table

import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.datetime.timestampWithTimeZone
import org.jetbrains.exposed.v1.core.java.javaUUID
import java.time.OffsetDateTime

object UsersTable : Table("users") {
    /** Постоянный UUID пользователя. */
    val userId = javaUUID("user_id")

    /** Уникальный публичный тег пользователя. */
    val tag = text("tag").uniqueIndex()

    /** Время регистрации (TIMESTAMPTZ). */
    val createdAt = timestampWithTimeZone("created_at")
        .clientDefault { OffsetDateTime.now() }

    override val primaryKey = PrimaryKey(userId)
}
