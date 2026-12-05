package dev.slne.surf.duels.microservice.rabbit

import dev.slne.surf.duels.core.common.rabbit.packet.player.*
import dev.slne.surf.duels.microservice.database.repository.PlayerRepository
import dev.slne.surf.rabbitmq.api.handler.RabbitHandler
import kotlinx.coroutines.launch

object PlayerHandler {
    @RabbitHandler
    fun handleLoadProfile(request: LoadPlayerProfileRequestPacket) {
        request.launch {
            request.respond(PlayerProfileResponsePacket(PlayerRepository.loadProfile(request.uuid, request.name)))
        }
    }

    @RabbitHandler
    fun handleFindProfile(request: FindPlayerProfileRequestPacket) {
        request.launch {
            request.respond(OptionalPlayerProfileResponsePacket(PlayerRepository.findProfile(request.name)))
        }
    }

    @RabbitHandler
    fun handleSaveKit(request: SaveCustomKitRequestPacket) {
        request.launch {
            request.respond(SaveCustomKitResponsePacket(PlayerRepository.saveKit(request.kit)))
        }
    }

    @RabbitHandler
    fun handleDeleteKit(request: DeleteCustomKitRequestPacket) {
        request.launch {
            request.respond(BooleanResponsePacket(PlayerRepository.deleteKit(request.owner, request.slot)))
        }
    }

    @RabbitHandler
    fun handleSaveLayout(request: SaveKitLayoutRequestPacket) {
        request.launch {
            PlayerRepository.saveLayout(request.layout)
            request.respond(EmptyResponsePacket())
        }
    }

    @RabbitHandler
    fun handleUpdateSettings(request: UpdatePlayerSettingsRequestPacket) {
        request.launch {
            PlayerRepository.updateSettings(request.uuid, request.challengesEnabled, request.spectateEnabled)
            request.respond(EmptyResponsePacket())
        }
    }

    @RabbitHandler
    fun handleResetRating(request: ResetRatingRequestPacket) {
        request.launch {
            PlayerRepository.resetRating(request.uuid, request.modeId)
            request.respond(EmptyResponsePacket())
        }
    }
}
