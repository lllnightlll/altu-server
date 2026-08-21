package com.example

import com.example.config.DatabaseSettings
import com.example.config.EnvLoader
import com.example.database.DatabaseManager
import com.example.database.repository.MessageQueueRepository
import com.example.database.repository.UserRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.application.install
import io.ktor.server.routing.IgnoreTrailingSlash
import java.util.UUID
import java.util.Base64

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

fun Application.configureApp(
    databaseManager: DatabaseManager,
    userRepository: UserRepository,
    @Suppress("UNUSED_PARAMETER") messageQueueRepository: MessageQueueRepository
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
        
        
        get("/register/{uuid}/{tag}") {
            val string_uuid = call.parameters["uuid"] ?: return@get call.respondText(
                "uuid is required",
                status = HttpStatusCode.BadRequest
            )
            
            val uuid: UUID = try {
                UUID.fromString(string_uuid)
            } catch (e: IllegalArgumentException) {
                return@get call.respondText(
                    "invalid uuid format: $string_uuid",
                    status = HttpStatusCode.BadRequest
                )
            }
            
            val tag = call.parameters["tag"] ?: return@get call.respondText(
                "tag is required",
                status = HttpStatusCode.BadRequest
            )
            
            if (userRepository.findById(uuid) != null) {
                call.respondText("user already registered", status = HttpStatusCode.BadRequest)
            }
            
          
            if (userRepository.findByTag(tag) != null) {
                call.respondText("tag already registered", status = HttpStatusCode.BadRequest)
            }
            
            val user = userRepository.create(tag, uuid)
            call.respondText("user registered", status = HttpStatusCode.OK)
        }
    }
}
