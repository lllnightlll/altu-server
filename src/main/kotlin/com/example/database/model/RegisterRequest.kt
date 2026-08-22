package com.example.database.model

import kotlinx.serialization.Serializable

@Serializable
data class RegisterRequest(
    val userId: String,
    val tag: String,
    val publicKey: String,
)
