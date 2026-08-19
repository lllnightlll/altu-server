package com.example

import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.routing.*
import io.ktor.server.response.*

private val serverPort: Int = System.getenv("PORT")?.toIntOrNull() ?: 8081

fun main() {
    embeddedServer(Netty, port = serverPort, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
} 
fun Application.module() {
    routing {
        get("/") {
            call.respondText("Hello fucking world")
        }
    }
}