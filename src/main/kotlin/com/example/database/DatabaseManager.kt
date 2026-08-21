package com.example.database

import com.example.config.DatabaseSettings
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.slf4j.LoggerFactory

class DatabaseManager(
    private val settings: DatabaseSettings
) {
    private val logger = LoggerFactory.getLogger(DatabaseManager::class.java)
    private var dataSource: HikariDataSource? = null
    private var database: Database? = null

    fun connect(): Database {
        dataSource?.let {
            return checkNotNull(database) { "Пул открыт, но Database не инициализирован" }
        }

        val hikariConfig = HikariConfig().apply {
            jdbcUrl = settings.jdbcUrl
            driverClassName = DatabaseSettings.driverClassName()
            username = settings.user
            password = settings.password
            maximumPoolSize = settings.maxPoolSize
            poolName = "altu-postgres"
            isAutoCommit = false
            connectionTestQuery = "SELECT 1"
        }

        val source = HikariDataSource(hikariConfig)
        dataSource = source
        database = Database.connect(datasource = source)

        logger.info(
            "Подключение к PostgreSQL установлено: jdbcUrl={}, poolSize={}",
            settings.jdbcUrl,
            settings.maxPoolSize
        )

        return checkNotNull(database)
    }

    fun ping(): Boolean {
        return try {
            transaction(db = requireDatabase()) {
                exec("SELECT 1") { }
            }
            true
        } catch (error: Exception) {
            logger.error("Проверка БД не удалась", error)
            false
        }
    }

    fun close() {
        dataSource?.close()
        dataSource = null
        database = null
        logger.info("Пул PostgreSQL закрыт")
    }

    private fun requireDatabase(): Database {
        return database ?: error("DatabaseManager.connect() ещё не вызывался")
    }
}
