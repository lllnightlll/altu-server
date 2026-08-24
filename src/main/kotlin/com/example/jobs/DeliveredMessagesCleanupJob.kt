package com.example.jobs

import com.example.database.repository.MessageQueueRepository
import org.slf4j.LoggerFactory
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class DeliveredMessagesCleanupJob(
    private val messageQueueRepository: MessageQueueRepository,
) {
    private val logger = LoggerFactory.getLogger(DeliveredMessagesCleanupJob::class.java)
    private val started = AtomicBoolean(false)
    private var scheduler: ScheduledExecutorService? = null

    fun start() {
        if (!started.compareAndSet(false, true)) {
            return
        }

        val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "delivered-messages-cleanup").apply { isDaemon = true }
        }
        scheduler = executor
        scheduleNext(executor)
        logger.info(
            "Очистка доставленных сообщений запланирована; следующее окно через {} мс",
            millisUntilNextHour()
        )
    }

    fun stop() {
        if (!started.compareAndSet(true, false)) {
            return
        }
        scheduler?.shutdownNow()
        scheduler = null
        logger.info("Очистка доставленных сообщений остановлена")
    }

    private fun scheduleNext(executor: ScheduledExecutorService) {
        if (!started.get()) {
            return
        }
        executor.schedule(
            {
                runCleanup()
                scheduleNext(executor)
            },
            millisUntilNextHour(),
            TimeUnit.MILLISECONDS
        )
    }

    private fun runCleanup() {
        try {
            val deleted = messageQueueRepository.deleteDelivered()
            logger.info("Удалено доставленных сообщений: {}", deleted)
        } catch (error: Exception) {
            logger.error("Не удалось удалить доставленные сообщения", error)
        }
    }

    companion object {
        fun millisUntilNextHour(now: Instant = Instant.now()): Long {
            val nextHour = now.truncatedTo(ChronoUnit.HOURS).plus(1, ChronoUnit.HOURS)
            return Duration.between(now, nextHour).toMillis().coerceAtLeast(0L)
        }
    }
}
