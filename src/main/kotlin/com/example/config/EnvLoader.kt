package com.example.config

import java.io.File
import java.nio.file.Path

class EnvLoader(
    private val envFilePath: Path = Path.of(".env"),
) {
    private val fileValues: Map<String, String> by lazy { readEnvFile(envFilePath.toFile()) }

    fun get(name: String): String? {
        System.getenv(name)?.takeIf { it.isNotBlank() }?.let { return it }
        System.getProperty(name)?.takeIf { it.isNotBlank() }?.let { return it }
        return fileValues[name]?.takeIf { it.isNotBlank() }
    }

    fun require(name: String): String {
        return get(name)
            ?: error("Не задана обязательная переменная окружения: $name (проверьте .env или System env)")
    }

    private fun readEnvFile(file: File): Map<String, String> {
        if (!file.isFile) {
            return emptyMap()
        }

        return file.readLines()
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                val separatorIndex = line.indexOf('=')
                if (separatorIndex <= 0) {
                    null
                } else {
                    val key = line.substring(0, separatorIndex).trim()
                    val value = line.substring(separatorIndex + 1).trim().trim('"')
                    key to value
                }
            }
            .toMap()
    }
}
