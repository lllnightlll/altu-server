package com.example.config

data class DatabaseSettings(
    val host: String,
    val port: Int,
    val name: String,
    val user: String,
    val password: String,
    val maxPoolSize: Int,
) {
    /** JDBC URL для PostgreSQL-драйвера. */
    val jdbcUrl: String
        get() = "jdbc:postgresql://$host:$port/$name"

    companion object {
        private const val DRIVER_CLASS = "org.postgresql.Driver"

        fun driverClassName(): String = DRIVER_CLASS

        fun from(env: EnvLoader): DatabaseSettings {
            return DatabaseSettings(
                host = env.get("POSTGRES_HOST") ?: "localhost",
                port = env.get("POSTGRES_PORT")?.toIntOrNull() ?: 5432,
                name = env.require("POSTGRES_DB"),
                user = env.require("POSTGRES_USER"),
                password = env.require("POSTGRES_PASSWORD"),
                maxPoolSize = env.get("POSTGRES_POOL_SIZE")?.toIntOrNull() ?: 10,
            )
        }
    }
}
