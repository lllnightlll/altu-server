package com.example

import com.example.auth.Ed25519
import com.example.config.DatabaseSettings
import com.example.config.EnvLoader
import com.example.database.DatabaseManager
import com.example.database.model.ReceivedMessagesRequest
import com.example.database.model.RegisterRequest
import com.example.database.model.SendMessageRequest
import com.example.database.model.toDto
import com.example.database.repository.MessageQueueRepository
import com.example.database.repository.UserRepository
import com.example.jobs.DeliveredMessagesCleanupJob
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.request.header
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.IgnoreTrailingSlash
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import java.util.Base64
import java.util.UUID
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

fun main() {
    val env = EnvLoader()
    val serverPort = env.get("PORT")?.toIntOrNull() ?: 8081
    val databaseSettings = DatabaseSettings.from(env)
    val databaseManager = DatabaseManager(databaseSettings)

    val userRepository = UserRepository()
    val messageQueueRepository = MessageQueueRepository()
    val deliveredMessagesCleanupJob = DeliveredMessagesCleanupJob(messageQueueRepository)

    embeddedServer(
        factory = Netty,
        port = serverPort,
        host = "0.0.0.0",
        module = {
            configureApp(
                databaseManager = databaseManager,
                userRepository = userRepository,
                messageQueueRepository = messageQueueRepository,
                deliveredMessagesCleanupJob = deliveredMessagesCleanupJob,
            )
        }
    ).start(wait = true)
}

inline fun <reified T> decodeJsonBody(json: String): Result<T> {
    if (json.isBlank()) {
        return Result.failure(IllegalArgumentException("request body is required"))
    }
    return try {
        Result.success(Json.decodeFromString<T>(json))
    } catch (_: SerializationException) {
        Result.failure(IllegalArgumentException("invalid json body"))
    }
}

fun requireNonBlank(value: String, fieldName: String): Result<String> {
    if (value.isBlank()) {
        return Result.failure(IllegalArgumentException("$fieldName is required"))
    }
    return Result.success(value)
}

fun parseUuid(value: String, fieldName: String): Result<UUID> {
    return requireNonBlank(value, fieldName).mapCatching { raw ->
        try {
            UUID.fromString(raw)
        } catch (_: IllegalArgumentException) {
            error("invalid $fieldName format: $raw")
        }
    }
}

fun parseBase64(value: String, fieldName: String): Result<ByteArray> {
    return requireNonBlank(value, fieldName).mapCatching { raw ->
        try {
            Base64.getDecoder().decode(raw)
        } catch (_: IllegalArgumentException) {
            error("invalid $fieldName format: $raw")
        }
    }
}

fun parseEd25519PublicKey(value: String): Result<ByteArray> {
    return parseBase64(value, "publicKey").mapCatching { bytes ->
        if (bytes.size != Ed25519.PUBLIC_KEY_SIZE) {
            error("publicKey must be ${Ed25519.PUBLIC_KEY_SIZE} raw bytes (Ed25519)")
        }
        bytes
    }
}

fun parseEd25519Signature(value: String): Result<ByteArray> {
    return parseBase64(value, "X-Signature").mapCatching { bytes ->
        if (bytes.size != Ed25519.SIGNATURE_SIZE) {
            error("X-Signature must be ${Ed25519.SIGNATURE_SIZE} bytes (Ed25519)")
        }
        bytes
    }
}

fun Application.configureApp(
    databaseManager: DatabaseManager,
    userRepository: UserRepository,
    messageQueueRepository: MessageQueueRepository,
    deliveredMessagesCleanupJob: DeliveredMessagesCleanupJob,
) {
    databaseManager.connect()
    deliveredMessagesCleanupJob.start()
    monitor.subscribe(ApplicationStopped) {
        deliveredMessagesCleanupJob.stop()
        databaseManager.close()
    }

    install(IgnoreTrailingSlash)
    routing {
        get("/") {
            call.respondText("altu-server")
        }

        get("/health") {
            if (databaseManager.ping()) {
                val users = userRepository.count()
                call.respondText("ok; users=$users")
            } else {
                call.respondText("database unavailable", status = HttpStatusCode.ServiceUnavailable)
            }
        }

        post("/register") {
            val data = decodeJsonBody<RegisterRequest>(call.receiveText()).getOrElse {
                return@post call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            val publicKey = parseEd25519PublicKey(data.publicKey).getOrElse {
                return@post call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            val uuid = parseUuid(data.userId, "uuid").getOrElse {
                return@post call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            if (userRepository.findById(uuid) != null) {
                return@post call.respondText(
                    "user already registered",
                    status = HttpStatusCode.Conflict
                )
            }

            val tag = requireNonBlank(data.tag, "tag").getOrElse {
                return@post call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            if (userRepository.findByTag(tag) != null) {
                return@post call.respondText(
                    "tag already registered",
                    status = HttpStatusCode.Conflict
                )
            }

            userRepository.create(tag = tag, publicKey = publicKey, userId = uuid)
            call.respondText("user registered", status = HttpStatusCode.OK)
        }

        post("/send") {
            val rawBody = call.receiveText()

            val timestampHeader = call.request.header("X-Timestamp")
                ?: return@post call.respondText(
                    "X-Timestamp is required",
                    status = HttpStatusCode.Unauthorized
                )
            val timestamp = timestampHeader.toLongOrNull()
                ?: return@post call.respondText(
                    "invalid X-Timestamp",
                    status = HttpStatusCode.Unauthorized
                )
            if (!Ed25519.isTimestampFresh(timestamp)) {
                return@post call.respondText(
                    "X-Timestamp expired or skewed",
                    status = HttpStatusCode.Unauthorized
                )
            }

            val signature = parseEd25519Signature(
                call.request.header("X-Signature").orEmpty()
            ).getOrElse {
                return@post call.respondText(
                    it.message ?: "invalid X-Signature",
                    status = HttpStatusCode.Unauthorized
                )
            }

            val data = decodeJsonBody<SendMessageRequest>(rawBody).getOrElse {
                return@post call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            val fromUserId = parseUuid(data.fromUserId, "fromUserId").getOrElse {
                return@post call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            val sender = userRepository.findById(fromUserId)
                ?: return@post call.respondText(
                    "fromUserId not found",
                    status = HttpStatusCode.BadRequest
                )

            val payload = Ed25519.signedPayload(timestamp, rawBody)
            if (!Ed25519.verify(sender.publicKey, payload, signature)) {
                return@post call.respondText(
                    "invalid signature",
                    status = HttpStatusCode.Unauthorized
                )
            }

            val toUserId = parseUuid(data.toUserId, "toUserId").getOrElse {
                return@post call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            if (userRepository.findById(toUserId) == null) {
                return@post call.respondText(
                    "toUserId not found",
                    status = HttpStatusCode.BadRequest
                )
            }

            val chatId = parseUuid(data.chatId, "chatId").getOrElse {
                return@post call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            val nonce = parseBase64(data.nonce, "nonce").getOrElse {
                return@post call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            val ciphertext = parseBase64(data.ciphertext, "ciphertext").getOrElse {
                return@post call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            val message = messageQueueRepository.enqueue(
                fromUserId = fromUserId,
                toUserId = toUserId,
                chatId = chatId,
                nonce = nonce,
                ciphertext = ciphertext
            )
            call.respondText(
                "message queued: ${message.messageId}",
                status = HttpStatusCode.OK
            )
        }

        get("/messages/{userId}") {
            val userId = parseUuid(call.parameters["userId"].orEmpty(), "userId").getOrElse {
                return@get call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            val timestampHeader = call.request.header("X-Timestamp")
                ?: return@get call.respondText(
                    "X-Timestamp is required",
                    status = HttpStatusCode.Unauthorized
                )

            val timestamp = timestampHeader.toLongOrNull()
                ?: return@get call.respondText(
                    "invalid X-Timestamp",
                    status = HttpStatusCode.Unauthorized
                )

            if (!Ed25519.isTimestampFresh(timestamp)) {
                return@get call.respondText(
                    "X-Timestamp expired or skewed",
                    status = HttpStatusCode.Unauthorized
                )
            }

            val signature = parseEd25519Signature(
                call.request.header("X-Signature").orEmpty()
            ).getOrElse {
                return@get call.respondText(
                    it.message ?: "invalid X-Signature",
                    status = HttpStatusCode.Unauthorized
                )
            }

            val user = userRepository.findById(userId)
                ?: return@get call.respondText(
                    "userId not found",
                    status = HttpStatusCode.BadRequest
                )

            val payload = Ed25519.signedPayload(timestamp, "GET /messages/$userId")
            if (!Ed25519.verify(user.publicKey, payload, signature)) {
                return@get call.respondText(
                    "invalid signature",
                    status = HttpStatusCode.Unauthorized
                )
            }

            val messages = messageQueueRepository
                .findPendingForRecipient(userId)
                .map { it.toDto() }

            call.respondText(
                text = Json.encodeToString(messages),
                contentType = ContentType.Application.Json,
                status = HttpStatusCode.OK
            )
        }

        patch("/receivedMessages") {
            val rawBody = call.receiveText()

            val timestampHeader = call.request.header("X-Timestamp")
                ?: return@patch call.respondText(
                    "X-Timestamp is required",
                    status = HttpStatusCode.Unauthorized
                )
            val timestamp = timestampHeader.toLongOrNull()
                ?: return@patch call.respondText(
                    "invalid X-Timestamp",
                    status = HttpStatusCode.Unauthorized
                )
            if (!Ed25519.isTimestampFresh(timestamp)) {
                return@patch call.respondText(
                    "X-Timestamp expired or skewed",
                    status = HttpStatusCode.Unauthorized
                )
            }

            val signature = parseEd25519Signature(
                call.request.header("X-Signature").orEmpty()
            ).getOrElse {
                return@patch call.respondText(
                    it.message ?: "invalid X-Signature",
                    status = HttpStatusCode.Unauthorized
                )
            }

            val data = decodeJsonBody<ReceivedMessagesRequest>(rawBody).getOrElse {
                return@patch call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            val userId = parseUuid(data.userId, "userId").getOrElse {
                return@patch call.respondText(
                    it.message ?: "bad request",
                    status = HttpStatusCode.BadRequest
                )
            }

            val user = userRepository.findById(userId)
                ?: return@patch call.respondText(
                    "userId not found",
                    status = HttpStatusCode.BadRequest
                )

            val payload = Ed25519.signedPayload(timestamp, rawBody)
            if (!Ed25519.verify(user.publicKey, payload, signature)) {
                return@patch call.respondText(
                    "invalid signature",
                    status = HttpStatusCode.Unauthorized
                )
            }

            val messagesUUID = data.messageIds.map { messageId ->
                parseUuid(messageId, "messageId").getOrElse { error ->
                    return@patch call.respondText(
                        error.message ?: "bad request",
                        status = HttpStatusCode.BadRequest
                    )
                }
            }
            
            val messages = messagesUUID.map { messageQueueRepository.markDelivered(userId, it) }
            if (messages.any { !it }) {
                return@patch call.respondText(
                    "failed to mark messages as delivered",
                    status = HttpStatusCode.BadRequest
                )
            }
            
            call.respondText(
                "messages marked as delivered", status = HttpStatusCode.OK
            )
        }
    }
}
