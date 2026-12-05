package dev.slne.surf.duels.core.common.rabbit.packet.match

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.duels.core.common.model.Leaderboard
import dev.slne.surf.duels.core.common.model.LeaderboardKey
import dev.slne.surf.duels.core.common.model.MatchHistoryEntry
import dev.slne.surf.duels.core.common.model.MatchOutcome
import dev.slne.surf.duels.core.common.model.MatchResult
import dev.slne.surf.rabbitmq.api.packet.RabbitRequestPacket
import dev.slne.surf.rabbitmq.api.packet.RabbitResponsePacket
import kotlinx.serialization.Serializable

/** Books a finished match. Idempotent per [MatchResult.matchId]. */
@Serializable
data class SubmitMatchResultRequestPacket(
    val result: MatchResult
) : RabbitRequestPacket<MatchOutcomeResponsePacket>()

@Serializable
data class MatchOutcomeResponsePacket(
    val outcome: MatchOutcome
) : RabbitResponsePacket()

@Serializable
data class MatchHistoryRequestPacket(
    val uuid: SerializableUUID,
    val limit: Int,
) : RabbitRequestPacket<MatchHistoryResponsePacket>()

@Serializable
data class MatchHistoryResponsePacket(
    val entries: List<MatchHistoryEntry>
) : RabbitResponsePacket()

@Serializable
data class LeaderboardsRequestPacket(
    val keys: List<LeaderboardKey>,
    val limit: Int,
) : RabbitRequestPacket<LeaderboardsResponsePacket>()

@Serializable
data class LeaderboardsResponsePacket(
    val leaderboards: List<Leaderboard>
) : RabbitResponsePacket()
