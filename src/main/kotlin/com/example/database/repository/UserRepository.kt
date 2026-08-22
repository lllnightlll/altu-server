package com.example.database.repository

import com.example.database.model.User
import com.example.database.table.UsersTable
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

class UserRepository {
    fun create(
        tag: String,
        publicKey: ByteArray,
        userId: UUID = UUID.randomUUID(),
    ): User {
        require(tag.isNotBlank()) { "tag не может быть пустым" }
        require(publicKey.size == 32) { "publicKey должен быть 32 байта (Ed25519)" }

        return transaction {
            val createdAt = OffsetDateTime.now()
            UsersTable.insert {
                it[UsersTable.userId] = userId
                it[UsersTable.tag] = tag
                it[UsersTable.publicKey] = publicKey
                it[UsersTable.createdAt] = createdAt
            }

            User(
                userId = userId,
                tag = tag,
                publicKey = publicKey,
                createdAt = createdAt,
            )
        }
    }

    fun findByTag(tag: String): User? {
        return transaction {
            UsersTable
                .selectAll()
                .where { UsersTable.tag eq tag }
                .limit(1)
                .map { row -> row.toUser() }
                .singleOrNull()
        }
    }

    fun findById(userId: UUID): User? {
        return transaction {
            UsersTable
                .selectAll()
                .where { UsersTable.userId eq userId }
                .limit(1)
                .map { row -> row.toUser() }
                .singleOrNull()
        }
    }

    fun count(): Long {
        return transaction {
            UsersTable.selectAll().count()
        }
    }

    private fun org.jetbrains.exposed.v1.core.ResultRow.toUser(): User {
        return User(
            userId = this[UsersTable.userId],
            tag = this[UsersTable.tag],
            publicKey = this[UsersTable.publicKey],
            createdAt = this[UsersTable.createdAt],
        )
    }
}
