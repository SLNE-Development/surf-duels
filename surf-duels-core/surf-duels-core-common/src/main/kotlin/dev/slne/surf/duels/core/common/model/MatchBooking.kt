package dev.slne.surf.duels.core.common.model

import dev.slne.surf.duels.api.match.MatchType
import java.util.*
import kotlin.math.roundToInt

/**
 * Applies a match result to ratings and stats. Pure, so the microservice only loads and stores around it.
 */
object MatchBooking {
    data class Input(
        val result: MatchResult,
        /** The rating of every participant in the result's mode. */
        val ratings: Map<UUID, PlayerRating>,
        val stats: Map<UUID, PlayerStats>,
        /** Placed ranked elo of every participant in all other modes, for the global elo. */
        val otherPlacedElos: Map<UUID, List<Int>>,
    )

    data class Output(
        val ratings: List<PlayerRating>,
        val stats: List<PlayerStats>,
        val participants: List<ParticipantOutcome>,
        val mmrBefore: Map<UUID, Int>,
        val mmrAfter: Map<UUID, Int>,
    )

    fun book(input: Input): Output {
        val result = input.result
        require(result.teams.size >= 2) { "A match needs at least two teams" }
        require(result.winnerTeam in result.teams.indices) { "Unknown winner team ${result.winnerTeam}" }

        val teamOf = buildMap { result.teams.forEachIndexed { team, players -> players.forEach { put(it, team) } } }
        val ratings = input.ratings.toMutableMap()
        val stats = input.stats.toMutableMap()
        val eloBefore = mutableMapOf<UUID, Int>()
        val eloAfter = mutableMapOf<UUID, Int>()
        val mmrBefore = mutableMapOf<UUID, Int>()
        val mmrAfter = mutableMapOf<UUID, Int>()

        fun teamAverage(team: Int, value: (PlayerRating) -> Int) =
            result.teams[team].map { value(ratings.getValue(it)) }.average().roundToInt()

        fun opponentAverage(team: Int, value: (PlayerRating) -> Int) =
            result.teams.indices.filter { it != team }.map { teamAverage(it, value) }.average().roundToInt()

        when (result.type) {
            MatchType.RANKED -> {
                val opponents = teamOf.keys.associateWith { opponentAverage(teamOf.getValue(it)) { r -> r.rankedElo } }
                for ((uuid, team) in teamOf) {
                    val rating = ratings.getValue(uuid)
                    val won = team == result.winnerTeam
                    val newElo = RatingRules.newRating(rating.rankedElo, opponents.getValue(uuid), won, rating.rankedGames)
                    val games = rating.rankedGames + 1
                    val streak = if (won) rating.winstreak + 1 else 0
                    eloBefore[uuid] = rating.rankedElo
                    eloAfter[uuid] = newElo
                    ratings[uuid] = rating.copy(
                        rankedElo = newElo,
                        rankedGames = games,
                        rankedWins = rating.rankedWins + if (won) 1 else 0,
                        rankedLosses = rating.rankedLosses + if (won) 0 else 1,
                        placed = RatingRules.placed(games),
                        winstreak = streak,
                        bestWinstreak = maxOf(rating.bestWinstreak, streak),
                    )
                }
            }

            MatchType.UNRANKED -> {
                val opponents = teamOf.keys.associateWith { opponentAverage(teamOf.getValue(it)) { r -> r.hiddenMmr } }
                for ((uuid, team) in teamOf) {
                    val rating = ratings.getValue(uuid)
                    val won = team == result.winnerTeam
                    // The hidden rating always uses the normal K factor, it has no placement phase
                    val newMmr = RatingRules.newRating(
                        rating.hiddenMmr, opponents.getValue(uuid), won, RatingRules.PLACEMENT_MATCHES
                    )
                    mmrBefore[uuid] = rating.hiddenMmr
                    mmrAfter[uuid] = newMmr
                    ratings[uuid] = rating.copy(hiddenMmr = newMmr)
                }
            }

            MatchType.CHALLENGE -> Unit
        }

        for ((uuid, team) in teamOf) {
            val before = stats.getValue(uuid)
            val won = team == result.winnerTeam
            stats[uuid] = if (result.type == MatchType.RANKED) {
                val streak = if (won) before.winstreak + 1 else 0
                val placedElos = input.otherPlacedElos[uuid].orEmpty() +
                        listOfNotNull(ratings.getValue(uuid).takeIf { it.placed }?.rankedElo)
                before.copy(
                    globalElo = RatingRules.globalElo(placedElos),
                    rankedWins = before.rankedWins + if (won) 1 else 0,
                    winstreak = streak,
                    bestWinstreak = maxOf(before.bestWinstreak, streak),
                    duelsPlayed = before.duelsPlayed + 1,
                )
            } else {
                before.copy(duelsPlayed = before.duelsPlayed + 1)
            }
        }

        val participants = teamOf.map { (uuid, team) ->
            ParticipantOutcome(uuid, team, eloBefore[uuid], eloAfter[uuid])
        }

        return Output(
            ratings = teamOf.keys.map { ratings.getValue(it) },
            stats = teamOf.keys.map { stats.getValue(it) },
            participants = participants,
            mmrBefore = mmrBefore,
            mmrAfter = mmrAfter,
        )
    }
}
