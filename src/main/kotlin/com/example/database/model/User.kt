package com.example.database.model

import java.time.OffsetDateTime
import java.util.UUID

data class User(
    val userId: UUID,
    val tag: String,
    val createdAt: OffsetDateTime
)
