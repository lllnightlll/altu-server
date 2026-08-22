package com.example.database.model

import java.time.OffsetDateTime
import java.util.UUID

data class User(
    val userId: UUID,
    val tag: String,
    val publicKey: ByteArray,
    val createdAt: OffsetDateTime,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is User) return false
        return userId == other.userId &&
            tag == other.tag &&
            publicKey.contentEquals(other.publicKey) &&
            createdAt == other.createdAt
    }

    override fun hashCode(): Int {
        var result = userId.hashCode()
        result = 31 * result + tag.hashCode()
        result = 31 * result + publicKey.contentHashCode()
        result = 31 * result + createdAt.hashCode()
        return result
    }
}
