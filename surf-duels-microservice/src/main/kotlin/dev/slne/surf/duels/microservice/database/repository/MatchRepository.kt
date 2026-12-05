package dev.slne.surf.duels.microservice.database.repository

import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.SortOrder
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.greaterEq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inList
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.isNotNull
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.core.common.model.*
import dev.slne.surf.duels.microservice.database.tables.DuelsMatchParticipantsTable
import dev.slne.surf.duels.microservice.database.tables.DuelsMatchesTable
import dev.slne.surf.duels.microservice.database.tables.DuelsPlayersTable
import dev.slne.surf.duels.microservice.database.tables.DuelsRatingsTable
import dev.slne.surf.duels.microservice.duelsJson
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import java.util.*

object MatchRepository {
    /**
     * Books [result] once. A repeated submission of the same match returns the outcome stored the first time.
     */
    suspend fun submit(result: MatchResult): MatchOutcome = suspendTransaction {
        DuelsMatchesTable.selectAll().where(DuelsMatchesTable.matchId eq result.matchId).firstOrNull()?.let {
            return@suspendTransaction duelsJson.decodeFromString(MatchOutcome.serializer(), it[DuelsMatchesTable.outcome])
        }

        val players = result.teams.flatten()
        players.forEach { PlayerRepository.ensurePlayer(it) }

        val ratings = players.associateWith { PlayerRepository.ratingOf(it, result.modeId) }
        val stats = players.associateWith { PlayerRepository.statsOf(it)!! }
        val otherPlacedElos = players.associateWith { uuid ->
            PlayerRepository.ratingsOf(uuid).filter { it.modeId != result.modeId && it.placed }.map { it.rankedElo }
        }

        val booking = MatchBooking.book(MatchBooking.Input(result, ratings, stats, otherPlacedElos))

        if (result.type != MatchType.CHALLENGE) {
            booking.ratings.forEach { PlayerRepository.writeRating(it) }
        }
        booking.stats.forEach { PlayerRepository.writeStats(it) }

        val outcome = MatchOutcome(
            matchId = result.matchId,
            participants = booking.participants,
            ratings = booking.ratings,
            stats = booking.stats,
        )

        DuelsMatchesTable.insert {
            it[matchId] = result.matchId
            it[type] = result.type.name
            it[modeId] = result.modeId
            it[customKitName] = result.customKitName
            it[arenaId] = result.arenaId
            it[startedAt] = result.startedAt
            it[endedAt] = result.endedAt
            it[winnerTeam] = result.winnerTeam
            it[roundWins] = result.roundWins.joinToString(",")
            it[forfeit] = result.forfeit
            it[this.outcome] = duelsJson.encodeToString(MatchOutcome.serializer(), outcome)
        }

        for (participant in booking.participants) {
            DuelsMatchParticipantsTable.insert {
                it[matchId] = result.matchId
                it[uuid] = participant.uuid
                it[team] = participant.team
                it[endedAt] = result.endedAt
                it[eloBefore] = participant.eloBefore
                it[eloAfter] = participant.eloAfter
                it[mmrBefore] = booking.mmrBefore[participant.uuid]
                it[mmrAfter] = booking.mmrAfter[participant.uuid]
            }
        }

        outcome
    }

    suspend fun history(uuid: UUID, limit: Int): List<MatchHistoryEntry> = suspendTransaction {
        val own = DuelsMatchParticipantsTable.selectAll()
            .where(DuelsMatchParticipantsTable.uuid eq uuid)
            .orderBy(DuelsMatchParticipantsTable.endedAt, SortOrder.DESC)
            .limit(limit.coerceIn(1, 100))
            .map { it[DuelsMatchParticipantsTable.matchId] to it }
            .toList()
        if (own.isEmpty()) return@suspendTransaction emptyList()

        val matchIds = own.map { it.first }
        val matches = DuelsMatchesTable.selectAll().where(DuelsMatchesTable.matchId inList matchIds)
            .map { it[DuelsMatchesTable.matchId] to it }
            .toList()
            .toMap()
        val allParticipants = DuelsMatchParticipantsTable.selectAll()
            .where(DuelsMatchParticipantsTable.matchId inList matchIds)
            .map { it }
            .toList()
        val names = namesOf(allParticipants.map { it[DuelsMatchParticipantsTable.uuid] }.distinct())

        own.mapNotNull { (matchId, row) ->
            val match = matches[matchId] ?: return@mapNotNull null
            val team = row[DuelsMatchParticipantsTable.team]
            val roundWins = match[DuelsMatchesTable.roundWins].split(',').map { it.toIntOrNull() ?: 0 }
            val opponents = allParticipants.filter {
                it[DuelsMatchParticipantsTable.matchId] == matchId && it[DuelsMatchParticipantsTable.team] != team
            }

            MatchHistoryEntry(
                matchId = matchId,
                type = MatchType.valueOf(match[DuelsMatchesTable.type]),
                modeId = match[DuelsMatchesTable.modeId],
                customKitName = match[DuelsMatchesTable.customKitName],
                arenaId = match[DuelsMatchesTable.arenaId],
                endedAt = match[DuelsMatchesTable.endedAt],
                won = match[DuelsMatchesTable.winnerTeam] == team,
                forfeit = match[DuelsMatchesTable.forfeit],
                ownRounds = roundWins.getOrElse(team) { 0 },
                opponentRounds = roundWins.filterIndexed { index, _ -> index != team }.sum(),
                opponents = opponents.map { names[it[DuelsMatchParticipantsTable.uuid]] ?: "?" },
                eloBefore = row[DuelsMatchParticipantsTable.eloBefore],
                eloAfter = row[DuelsMatchParticipantsTable.eloAfter],
            )
        }
    }

    suspend fun leaderboards(keys: List<LeaderboardKey>, limit: Int): List<Leaderboard> = suspendTransaction {
        val top = limit.coerceIn(1, 100)
        keys.map { key ->
            val entries: List<Pair<UUID, Int>> = when (key.category) {
                LeaderboardCategory.ELO_GLOBAL -> playerBoard(top, DuelsPlayersTable.globalElo) {
                    it[DuelsPlayersTable.globalElo] ?: 0
                }

                LeaderboardCategory.WINS -> playerBoard(top, DuelsPlayersTable.rankedWins) {
                    it[DuelsPlayersTable.rankedWins]
                }

                LeaderboardCategory.WINSTREAK -> playerBoard(top, DuelsPlayersTable.winstreak) {
                    it[DuelsPlayersTable.winstreak]
                }

                LeaderboardCategory.BEST_WINSTREAK -> playerBoard(top, DuelsPlayersTable.bestWinstreak) {
                    it[DuelsPlayersTable.bestWinstreak]
                }

                LeaderboardCategory.ELO_MODE -> DuelsRatingsTable.selectAll()
                    .where(
                        (DuelsRatingsTable.modeId eq (key.modeId ?: "")) and
                                (DuelsRatingsTable.rankedGames greaterEq RatingRules.PLACEMENT_MATCHES)
                    )
                    .orderBy(DuelsRatingsTable.rankedElo, SortOrder.DESC)
                    .limit(top)
                    .map { it[DuelsRatingsTable.uuid] to it[DuelsRatingsTable.rankedElo] }
                    .toList()

                LeaderboardCategory.WINS_MODE -> DuelsRatingsTable.selectAll()
                    .where(DuelsRatingsTable.modeId eq (key.modeId ?: ""))
                    .orderBy(DuelsRatingsTable.rankedWins, SortOrder.DESC)
                    .limit(top)
                    .map { it[DuelsRatingsTable.uuid] to it[DuelsRatingsTable.rankedWins] }
                    .toList()
            }

            val names = namesOf(entries.map { it.first })
            Leaderboard(key, entries.map { (uuid, value) -> LeaderboardEntry(uuid, names[uuid] ?: "?", value) })
        }
    }

    private suspend fun playerBoard(
        limit: Int,
        column: dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Column<*>,
        value: (dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow) -> Int
    ): List<Pair<UUID, Int>> {
        val query = if (column == DuelsPlayersTable.globalElo) {
            DuelsPlayersTable.selectAll().where(DuelsPlayersTable.globalElo.isNotNull())
        } else {
            DuelsPlayersTable.selectAll()
        }
        return query.orderBy(column, SortOrder.DESC)
            .limit(limit)
            .map { it[DuelsPlayersTable.uuid] to value(it) }
            .toList()
    }

    private suspend fun namesOf(uuids: List<UUID>): Map<UUID, String> {
        if (uuids.isEmpty()) return emptyMap()
        return DuelsPlayersTable.selectAll().where(DuelsPlayersTable.uuid inList uuids)
            .map { it[DuelsPlayersTable.uuid] to it[DuelsPlayersTable.name] }
            .toList()
            .toMap()
    }
}
