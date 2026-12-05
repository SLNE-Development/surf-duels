package dev.slne.surf.duels.core.common.rabbit.packet.player

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import dev.slne.surf.duels.core.common.model.CustomKit
import dev.slne.surf.duels.core.common.model.KitLayout
import dev.slne.surf.duels.core.common.model.PlayerProfile
import dev.slne.surf.rabbitmq.api.packet.RabbitRequestPacket
import dev.slne.surf.rabbitmq.api.packet.RabbitResponsePacket
import kotlinx.serialization.Serializable

/** Loads the profile of a joining player and stores their current [name]. Creates the player if needed. */
@Serializable
data class LoadPlayerProfileRequestPacket(
    val uuid: SerializableUUID,
    val name: String,
) : RabbitRequestPacket<PlayerProfileResponsePacket>()

@Serializable
data class PlayerProfileResponsePacket(
    val profile: PlayerProfile
) : RabbitResponsePacket()

/** Loads the profile of a possibly offline player by name, without creating anything. */
@Serializable
data class FindPlayerProfileRequestPacket(
    val name: String,
) : RabbitRequestPacket<OptionalPlayerProfileResponsePacket>()

@Serializable
data class OptionalPlayerProfileResponsePacket(
    val profile: PlayerProfile?
) : RabbitResponsePacket()

@Serializable
data class SaveCustomKitRequestPacket(
    val kit: CustomKit
) : RabbitRequestPacket<SaveCustomKitResponsePacket>()

@Serializable
data class SaveCustomKitResponsePacket(
    val kit: CustomKit
) : RabbitResponsePacket()

@Serializable
data class DeleteCustomKitRequestPacket(
    val owner: SerializableUUID,
    val slot: Int,
) : RabbitRequestPacket<BooleanResponsePacket>()

@Serializable
data class SaveKitLayoutRequestPacket(
    val layout: KitLayout
) : RabbitRequestPacket<EmptyResponsePacket>()

@Serializable
data class UpdatePlayerSettingsRequestPacket(
    val uuid: SerializableUUID,
    val challengesEnabled: Boolean,
    val spectateEnabled: Boolean,
) : RabbitRequestPacket<EmptyResponsePacket>()

/** Resets the ratings of a player, of one mode or of all modes if [modeId] is null. */
@Serializable
data class ResetRatingRequestPacket(
    val uuid: SerializableUUID,
    val modeId: String?,
) : RabbitRequestPacket<EmptyResponsePacket>()

@Serializable
class EmptyResponsePacket : RabbitResponsePacket()

@Serializable
data class BooleanResponsePacket(
    val value: Boolean
) : RabbitResponsePacket()
