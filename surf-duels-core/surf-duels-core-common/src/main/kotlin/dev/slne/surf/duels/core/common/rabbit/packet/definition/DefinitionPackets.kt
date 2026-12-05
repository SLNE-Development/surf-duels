package dev.slne.surf.duels.core.common.rabbit.packet.definition

import dev.slne.surf.duels.core.common.model.ArenaDefinition
import dev.slne.surf.duels.core.common.model.DuelMode
import dev.slne.surf.duels.core.common.rabbit.packet.player.BooleanResponsePacket
import dev.slne.surf.duels.core.common.rabbit.packet.player.EmptyResponsePacket
import dev.slne.surf.rabbitmq.api.packet.RabbitRequestPacket
import dev.slne.surf.rabbitmq.api.packet.RabbitResponsePacket
import kotlinx.serialization.Serializable

@Serializable
class LoadDefinitionsRequestPacket : RabbitRequestPacket<DefinitionsResponsePacket>()

@Serializable
data class DefinitionsResponsePacket(
    val modes: List<DuelMode>,
    val arenas: List<ArenaDefinition>,
) : RabbitResponsePacket()

@Serializable
data class SaveModeRequestPacket(
    val mode: DuelMode
) : RabbitRequestPacket<EmptyResponsePacket>()

@Serializable
data class DeleteModeRequestPacket(
    val id: String
) : RabbitRequestPacket<BooleanResponsePacket>()

@Serializable
data class SaveArenaRequestPacket(
    val arena: ArenaDefinition
) : RabbitRequestPacket<EmptyResponsePacket>()

@Serializable
data class DeleteArenaRequestPacket(
    val id: String
) : RabbitRequestPacket<BooleanResponsePacket>()
