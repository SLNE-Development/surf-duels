package dev.slne.surf.duels.paper.placeholder

import dev.slne.surf.duels.paper.data.LeaderboardCache
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.queue.QueueService
import dev.slne.surf.duels.paper.util.component
import io.github.miniplaceholders.api.Expansion
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue
import org.bukkit.entity.Player

/**
 * MiniPlaceholders of the expansion `duels`, for TAB and scoreboards.
 *
 * Player placeholders:
 * - `<duels_tier>` global tier, `<duels_tier:sword>` tier in a mode (coloured, `-` while unplaced)
 * - `<duels_elo>` global elo, `<duels_elo:sword>` ranked elo in a mode
 * - `<duels_wins>` ranked wins, `<duels_wins:sword>` ranked wins in a mode
 * - `<duels_winstreak>`, `<duels_best_winstreak>`, `<duels_played>`
 * - `<duels_in_match>`, `<duels_in_queue>` (`true` / `false`)
 *
 * Leaderboards (place 1-10; keys `elo_global`, `elo_<mode>`, `wins`, `wins_<mode>`, `winstreak`, `best_winstreak`):
 * - `<duels_top_name:elo_global:1>`, `<duels_top_value:elo_global:1>`
 */
object DuelsPlaceholders {
    fun register() {
        Expansion.builder("duels")
            .author("Ammo")
            .audiencePlaceholder(Player::class.java, "tier") { player, queue, _ ->
                val tier = mode(queue)?.let { ProfileCache.tier(player.uniqueId, it) } ?: ProfileCache.globalTier(player.uniqueId)
                Tag.selfClosingInserting(tier.component())
            }
            .audiencePlaceholder(Player::class.java, "elo") { player, queue, _ ->
                val mode = mode(queue)
                text(if (mode != null) ProfileCache.rating(player.uniqueId, mode).rankedElo.toString()
                else ProfileCache.globalElo(player.uniqueId)?.toString() ?: "-")
            }
            .audiencePlaceholder(Player::class.java, "wins") { player, queue, _ ->
                val mode = mode(queue)
                text(if (mode != null) ProfileCache.rating(player.uniqueId, mode).rankedWins.toString()
                else (ProfileCache[player.uniqueId]?.stats?.rankedWins ?: 0).toString())
            }
            .audiencePlaceholder(Player::class.java, "winstreak") { player, _, _ ->
                text((ProfileCache[player.uniqueId]?.stats?.winstreak ?: 0).toString())
            }
            .audiencePlaceholder(Player::class.java, "best_winstreak") { player, _, _ ->
                text((ProfileCache[player.uniqueId]?.stats?.bestWinstreak ?: 0).toString())
            }
            .audiencePlaceholder(Player::class.java, "played") { player, _, _ ->
                text((ProfileCache[player.uniqueId]?.stats?.duelsPlayed ?: 0).toString())
            }
            .audiencePlaceholder(Player::class.java, "in_match") { player, _, _ ->
                text(MatchService.isInMatch(player.uniqueId).toString())
            }
            .audiencePlaceholder(Player::class.java, "in_queue") { player, _, _ ->
                text(QueueService.isQueued(player.uniqueId).toString())
            }
            .globalPlaceholder("top_name") { queue, _ ->
                val (key, place) = board(queue) ?: return@globalPlaceholder text(duelsConfig.leaderboards.emptyName)
                text(LeaderboardCache.entry(key, place)?.name ?: duelsConfig.leaderboards.emptyName)
            }
            .globalPlaceholder("top_value") { queue, _ ->
                val (key, place) = board(queue) ?: return@globalPlaceholder text(duelsConfig.leaderboards.emptyValue)
                text(LeaderboardCache.entry(key, place)?.value?.toString() ?: duelsConfig.leaderboards.emptyValue)
            }
            .build()
            .register()
    }

    private fun text(value: String) = Tag.selfClosingInserting(Component.text(value))

    private fun mode(queue: ArgumentQueue): String? = if (queue.hasNext()) queue.pop().value().lowercase() else null

    private fun board(queue: ArgumentQueue): Pair<String, Int>? {
        if (!queue.hasNext()) return null
        val key = queue.pop().value().lowercase()
        val place = if (queue.hasNext()) queue.pop().value().toIntOrNull() else 1
        if (place == null || place < 1) return null
        return key to place
    }
}
