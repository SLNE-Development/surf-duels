package dev.slne.surf.duels.paper.match

import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.duels.core.common.model.MatchOutcome
import dev.slne.surf.duels.core.common.model.MatchResult
import dev.slne.surf.duels.core.common.service.DuelsMatchDataService
import dev.slne.surf.duels.paper.plugin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.*
import kotlin.time.Duration.Companion.seconds

/**
 * Match results that could not be booked yet. Every result is written to disk before it is sent and deleted once
 * the microservice confirmed it, so no result is lost when the microservice or this server goes down. The match id
 * keeps repeated submissions from being booked twice.
 */
object ResultOutbox {
    private val json = Json { ignoreUnknownKeys = true }
    private val directory: Path get() = plugin.dataPath.resolve("outbox")
    private var job: Job? = null

    /** Called with the outcome of every booked result, also of results that were retried later. */
    var onBooked: (MatchOutcome, retried: Boolean) -> Unit = { _, _ -> }

    fun start() {
        directory.createDirectories()
        job = plugin.launch {
            while (isActive) {
                delay(30.seconds)
                retryAll()
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    /** Stores [result] and tries to book it right away. Returns the outcome, or null if it stays queued. */
    suspend fun submit(result: MatchResult): MatchOutcome? {
        write(result)
        return send(result)
    }

    private suspend fun send(result: MatchResult): MatchOutcome? {
        val outcome = runCatching { DuelsMatchDataService.submitResult(result) }
            .onFailure { plugin.logger.warning("Match ${result.matchId} not booked yet: ${it.message}") }
            .getOrNull() ?: return null

        fileOf(result).deleteIfExists()
        return outcome
    }

    suspend fun retryAll() {
        val files = runCatching { directory.listDirectoryEntries("*.json") }.getOrDefault(emptyList())
        for (file in files) {
            val result = runCatching { json.decodeFromString(MatchResult.serializer(), file.readText()) }
                .onFailure { plugin.logger.severe("Unreadable outbox entry $file: ${it.message}") }
                .getOrNull() ?: continue
            val outcome = send(result) ?: return
            onBooked(outcome, true)
        }
    }

    private fun write(result: MatchResult) {
        directory.createDirectories()
        val target = fileOf(result)
        val temp = directory.resolve("${result.matchId}.tmp")
        temp.writeText(json.encodeToString(MatchResult.serializer(), result))
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun fileOf(result: MatchResult) = directory.resolve("${result.matchId}.json")
}
