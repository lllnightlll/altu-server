package com.example

import com.example.config.DatabaseSettings
import com.example.config.EnvLoader
import com.example.database.DatabaseManager
import com.example.database.model.RegisterRequest
import com.example.database.model.SendMessageRequest
import com.example.database.repository.MessageQueueRepository
import com.example.database.repository.UserRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.IgnoreTrailingSlash
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import java.util.Base64
import java.util.UUID
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

fun main() {
    val env = EnvLoader()
    val serverPort = env.get("PORT")?.toIntOrNull() ?: 8081
    val databaseSettings = DatabaseSettings.from(env)
    val databaseManager = DatabaseManager(databaseSettings)

    val userRepository = UserRepository()
    val messageQueueRepository = MessageQueueRepository()

    embeddedServer(
        factory = Netty,
        port = serverPort,
        host = "0.0.0.0",
        module = {
            configureApp(
                databaseManager = databaseManager,
                userRepository = userRepository,
                messageQueueRepository = messageQueueRepository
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

fun Application.configureApp(
    databaseManager: DatabaseManager,
    userRepository: UserRepository,
    messageQueueRepository: MessageQueueRepository
) {
    databaseManager.connect()
    monitor.subscribe(ApplicationStopped) {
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

            userRepository.create(tag, uuid)
            call.respondText("user registered", status = HttpStatusCode.OK)
        }

        post("/send") {
            val data = decodeJsonBody<SendMessageRequest>(call.receiveText()).getOrElse {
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
            
            if (userRepository.findById(fromUserId) == null) {
                return@post call.respondText(
                    "fromUserId not found",
                    status = HttpStatusCode.BadRequest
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
    }
}
