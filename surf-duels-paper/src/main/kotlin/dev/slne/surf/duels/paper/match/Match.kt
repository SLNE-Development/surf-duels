package dev.slne.surf.duels.paper.match

import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.core.common.model.ArenaDefinition
import dev.slne.surf.duels.core.common.model.CustomKit
import dev.slne.surf.duels.core.common.model.DuelMode
import dev.slne.surf.duels.core.common.model.ModeRules
import dev.slne.surf.duels.paper.arena.ArenaInstance
import kotlinx.coroutines.Job
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.*

/** What is played: a mode kit, or a custom kit played with the rules of its base mode. */
sealed interface MatchKit {
    val mode: DuelMode
    val displayName: String

    data class Mode(override val mode: DuelMode) : MatchKit {
        override val displayName get() = mode.displayName
    }

    data class Custom(override val mode: DuelMode, val kit: CustomKit, val ownerName: String) : MatchKit {
        override val displayName get() = "${kit.name} ($ownerName)"
    }
}

/** The settings a match is started with; also used for rematches. */
data class MatchSettings(
    val type: MatchType,
    val kit: MatchKit,
    /** Null picks a random fitting arena for every round. */
    val arenaId: String?,
    val roundsToWin: Int,
) {
    val rules: ModeRules get() = kit.mode.rules
}

enum class MatchState {
    /** Loading the arena or teleporting. */
    PREPARING,

    /** Players are in the arena and frozen. */
    COUNTDOWN,
    FIGHTING,

    /** A round is decided, the next one is being prepared. */
    ROUND_END,
    ENDED,
}

class MatchTeam(val index: Int, val players: List<UUID>)

class Match(
    val id: UUID,
    val settings: MatchSettings,
    val teams: List<MatchTeam>,
) {
    val startedAt = System.currentTimeMillis()
    var state = MatchState.PREPARING
    var round = 0
    val roundWins = IntArray(teams.size)

    /** The arena of the current round. */
    var instance: ArenaInstance? = null
    var arena: ArenaDefinition? = null

    /** Players still alive in the current round. */
    val alive = mutableSetOf<UUID>()

    /** Blocks placed in the current round (block keys), for `breakOnlyPlaced`. */
    val placedBlocks = mutableSetOf<Long>()
    val spectators = mutableSetOf<UUID>()
    var roundStartedAt = 0L
    var job: Job? = null

    /** Snapshots taken at the end of the last round, by player. */
    val snapshots = mutableMapOf<UUID, PlayerSnapshot>()

    val players get() = teams.flatMap { it.players }

    fun teamOf(player: UUID) = teams.first { player in it.players }.index

    fun opponentsOf(player: UUID): List<UUID> {
        val team = teamOf(player)
        return teams.filter { it.index != team }.flatMap { it.players }
    }

    fun onlinePlayers(): List<Player> = players.mapNotNull { Bukkit.getPlayer(it) }

    fun onlineSpectators(): List<Player> = spectators.mapNotNull { Bukkit.getPlayer(it) }

    fun audience() = onlinePlayers() + onlineSpectators()

    fun name(uuid: UUID) = Bukkit.getOfflinePlayer(uuid).name ?: uuid.toString().take(8)

    val inArena get() = state == MatchState.COUNTDOWN || state == MatchState.FIGHTING || state == MatchState.ROUND_END
}
