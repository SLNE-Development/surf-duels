package dev.slne.surf.duels.microservice.rabbit

import dev.slne.surf.duels.core.common.rabbit.packet.match.*
import dev.slne.surf.duels.microservice.database.repository.MatchRepository
import dev.slne.surf.rabbitmq.api.handler.RabbitHandler
import kotlinx.coroutines.launch

object MatchHandler {
    @RabbitHandler
    fun handleSubmitResult(request: SubmitMatchResultRequestPacket) {
        request.launch {
            request.respond(MatchOutcomeResponsePacket(MatchRepository.submit(request.result)))
        }
    }

    @RabbitHandler
    fun handleHistory(request: MatchHistoryRequestPacket) {
        request.launch {
            request.respond(MatchHistoryResponsePacket(MatchRepository.history(request.uuid, request.limit)))
        }
    }

    @RabbitHandler
    fun handleLeaderboards(request: LeaderboardsRequestPacket) {
        request.launch {
            request.respond(LeaderboardsResponsePacket(MatchRepository.leaderboards(request.keys, request.limit)))
        }
    }
}
