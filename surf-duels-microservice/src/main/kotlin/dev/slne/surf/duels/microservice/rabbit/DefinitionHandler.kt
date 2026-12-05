package dev.slne.surf.duels.microservice.rabbit

import dev.slne.surf.duels.core.common.rabbit.packet.definition.*
import dev.slne.surf.duels.core.common.rabbit.packet.player.BooleanResponsePacket
import dev.slne.surf.duels.core.common.rabbit.packet.player.EmptyResponsePacket
import dev.slne.surf.duels.microservice.database.repository.DefinitionRepository
import dev.slne.surf.rabbitmq.api.handler.RabbitHandler
import kotlinx.coroutines.launch

object DefinitionHandler {
    @RabbitHandler
    fun handleLoad(request: LoadDefinitionsRequestPacket) {
        request.launch {
            request.respond(DefinitionsResponsePacket(DefinitionRepository.loadModes(), DefinitionRepository.loadArenas()))
        }
    }

    @RabbitHandler
    fun handleSaveMode(request: SaveModeRequestPacket) {
        request.launch {
            DefinitionRepository.saveMode(request.mode)
            request.respond(EmptyResponsePacket())
        }
    }

    @RabbitHandler
    fun handleDeleteMode(request: DeleteModeRequestPacket) {
        request.launch {
            request.respond(BooleanResponsePacket(DefinitionRepository.deleteMode(request.id)))
        }
    }

    @RabbitHandler
    fun handleSaveArena(request: SaveArenaRequestPacket) {
        request.launch {
            DefinitionRepository.saveArena(request.arena)
            request.respond(EmptyResponsePacket())
        }
    }

    @RabbitHandler
    fun handleDeleteArena(request: DeleteArenaRequestPacket) {
        request.launch {
            request.respond(BooleanResponsePacket(DefinitionRepository.deleteArena(request.id)))
        }
    }
}
