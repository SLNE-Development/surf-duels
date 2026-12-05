package dev.slne.surf.duels.core.common.model

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.duels.api.match.MatchType
import kotlinx.serialization.Serializable

/**
 * The result Paper submits when a match ends. [matchId] makes the submission idempotent: the microservice books a
 * match once, a repeated submission returns the stored outcome.
 */
@Serializable
data class MatchResult(
    val matchId: SerializableUUID,
    val type: MatchType,
    /** The mode played, or the base mode of the custom kit. */
    val modeId: String,
    /** Name of the custom kit, null for a mode kit. */
    val customKitName: String?,
    val arenaId: String,
    val startedAt: Long,
    val endedAt: Long,
    /** Players of each team; index = team index. */
    val teams: List<List<SerializableUUID>>,
    val winnerTeam: Int,
    /** Rounds won per team. */
    val roundWins: List<Int>,
    /** The losing team gave up (disconnect, /leave). */
    val forfeit: Boolean,
)

@Serializable
data class MatchOutcome(
    val matchId: SerializableUUID,
    val participants: List<ParticipantOutcome>,
    /** Fresh values of every participant, to replace the cached ones. */
    val ratings: List<PlayerRating>,
    val stats: List<PlayerStats>,
)

@Serializable
data class ParticipantOutcome(
    val uuid: SerializableUUID,
    val team: Int,
    val eloBefore: Int?,
    val eloAfter: Int?,
)

@Serializable
data class MatchHistoryEntry(
    val matchId: SerializableUUID,
    val type: MatchType,
    val modeId: String,
    val customKitName: String?,
    val arenaId: String,
    val endedAt: Long,
    val won: Boolean,
    val forfeit: Boolean,
    val ownRounds: Int,
    val opponentRounds: Int,
    val opponents: List<String>,
    val eloBefore: Int?,
    val eloAfter: Int?,
)
