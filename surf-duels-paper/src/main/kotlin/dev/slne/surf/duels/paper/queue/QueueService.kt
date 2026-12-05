package dev.slne.surf.duels.paper.queue

import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.core.common.model.DuelMode
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.lobby.LobbyService
import dev.slne.surf.duels.paper.match.MatchKit
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.match.MatchSettings
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.util.msg
import dev.slne.surf.duels.paper.util.tr
import dev.slne.surf.duels.paper.util.typeName
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds

/**
 * Ranked and unranked queues, one per mode. Ranked matches by the visible elo, unranked by the hidden rating; the
 * accepted elo difference grows with the waiting time.
 */
object QueueService {
    data class Entry(val player: UUID, val modeId: String, val type: MatchType, val joinedAt: Long)

    /** After this long the last ranked opponent is accepted again. */
    private const val REMATCH_AVOIDANCE_MILLIS = 30_000L

    private val entries = ConcurrentHashMap<UUID, Entry>()
    private var job: Job? = null

    fun isQueued(player: UUID) = entries.containsKey(player)
    fun entryOf(player: UUID): Entry? = entries[player]
    fun queuedCount(modeId: String, type: MatchType) = entries.values.count { it.modeId == modeId && it.type == type }

    fun join(player: Player, mode: DuelMode, type: MatchType): Boolean {
        require(type.queued)
        val enabled = if (type == MatchType.RANKED) mode.rankedEnabled else mode.unrankedEnabled
        if (!mode.playable || !enabled) {
            player.msg("queue.mode-unavailable", "type" to player.typeName(type))
            return false
        }
        if (DefinitionCache.arenasFor(mode.rules).isEmpty()) {
            player.msg("queue.no-arena")
            return false
        }

        entries[player.uniqueId] = Entry(player.uniqueId, mode.id, type, System.currentTimeMillis())
        player.msg("queue.joined", "type" to player.typeName(type), "mode" to mode.displayName)
        if (LobbyService.isLobbyWorld(player)) LobbyService.giveItems(player)
        return true
    }

    fun leave(player: UUID, silent: Boolean = false) {
        entries.remove(player) ?: return
        val online = Bukkit.getPlayer(player) ?: return
        if (!silent) online.msg("queue.left")
        if (LobbyService.isLobbyWorld(online) && !MatchService.isInMatch(player)) LobbyService.giveItems(online)
    }

    fun start() {
        job = plugin.launch {
            while (isActive) {
                delay(1.seconds)
                runCatching { tick() }.onFailure { plugin.logger.severe("Queue tick failed: ${it.stackTraceToString()}") }
            }
        }
    }

    fun stop() {
        job?.cancel()
        entries.clear()
    }

    private fun rating(entry: Entry): Int {
        val rating = ProfileCache.rating(entry.player, entry.modeId)
        return if (entry.type == MatchType.RANKED) rating.rankedElo else rating.hiddenMmr
    }

    private fun range(entry: Entry, now: Long): Int {
        val config = duelsConfig.matchmaking
        val waited = ((now - entry.joinedAt) / 1000).toInt()
        if (entry.type == MatchType.UNRANKED && waited >= config.unrankedUnlimitedAfterSeconds) return Int.MAX_VALUE
        val grown = config.initialRange + (waited / config.rangeGrowthSeconds.coerceAtLeast(1)) * config.rangeGrowth
        return if (entry.type == MatchType.RANKED) grown.coerceAtMost(config.maxRankedRange) else grown
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        entries.values.removeIf { Bukkit.getPlayer(it.player) == null }

        val groups = entries.values.groupBy { it.modeId to it.type }
        for ((key, group) in groups) {
            val (modeId, type) = key
            val mode = DefinitionCache.mode(modeId)
            if (mode == null || !mode.playable) {
                group.forEach { leave(it.player) }
                continue
            }

            val waiting = group.sortedBy { it.joinedAt }.toMutableList()
            while (waiting.size >= 2) {
                if (MatchService.activeCount() >= duelsConfig.matchmaking.maxConcurrentMatches) break
                val first = waiting.removeFirst()
                val firstRating = rating(first)
                val candidates = waiting.filter { other ->
                    val difference = abs(rating(other) - firstRating)
                    difference <= range(first, now) && difference <= range(other, now)
                }
                // Avoid the same ranked pairing twice in a row while someone else fits
                val partner = candidates.firstOrNull {
                    type != MatchType.RANKED || MatchService.lastOpponent(first.player) != it.player
                } ?: candidates.firstOrNull()?.takeIf { now - first.joinedAt > REMATCH_AVOIDANCE_MILLIS }
                ?: continue

                waiting.remove(partner)
                startMatch(mode, type, first, partner)
            }
        }

        for (entry in entries.values) {
            val player = Bukkit.getPlayer(entry.player) ?: continue
            val waited = (now - entry.joinedAt) / 1000
            val mode = DefinitionCache.mode(entry.modeId)?.displayName ?: entry.modeId
            player.sendActionBar(
                player.tr("queue.action-bar", "type" to player.typeName(entry.type), "mode" to mode, "seconds" to waited)
            )
        }
    }

    private fun startMatch(mode: DuelMode, type: MatchType, first: Entry, second: Entry) {
        val firstPlayer = Bukkit.getPlayer(first.player) ?: return
        val secondPlayer = Bukkit.getPlayer(second.player) ?: return
        entries.remove(first.player)
        entries.remove(second.player)

        val settings = MatchSettings(type, MatchKit.Mode(mode), null, mode.rules.roundsToWin)
        if (!MatchService.start(settings, firstPlayer, secondPlayer)) {
            // Back to the front of the queue
            entries[first.player] = first
            entries[second.player] = second
        }
    }
}
