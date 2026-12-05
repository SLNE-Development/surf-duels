package dev.slne.surf.duels.paper.data

import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.duels.core.common.model.Leaderboard
import dev.slne.surf.duels.core.common.model.LeaderboardEntry
import dev.slne.surf.duels.core.common.model.LeaderboardKey
import dev.slne.surf.duels.core.common.service.DuelsMatchDataService
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.plugin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds

/** Leaderboards by placeholder key, refreshed periodically from the microservice. */
object LeaderboardCache {
    private val boards = ConcurrentHashMap<String, Leaderboard>()
    private var job: Job? = null

    fun entry(placeholderKey: String, place: Int): LeaderboardEntry? =
        boards[placeholderKey]?.entries?.getOrNull(place - 1)

    fun board(placeholderKey: String): Leaderboard? = boards[placeholderKey]

    fun start() {
        job?.cancel()
        job = plugin.launch {
            while (isActive) {
                refresh()
                delay(duelsConfig.leaderboards.refreshSeconds.coerceAtLeast(5).seconds)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    suspend fun refresh() {
        val keys = LeaderboardKey.all(DefinitionCache.modes().map { it.id })
        val loaded = runCatching {
            DuelsMatchDataService.leaderboards(keys, duelsConfig.leaderboards.size)
        }.onFailure {
            plugin.logger.warning("Could not refresh leaderboards: ${it.message}")
        }.getOrNull() ?: return

        boards.clear()
        loaded.forEach { boards[it.key.placeholderKey] = it }
        dev.slne.surf.duels.paper.lobby.LeaderboardDisplayService.update()
    }
}
