package dev.slne.surf.duels.core.client

import dev.slne.surf.duels.core.common.DuelsInstance
import dev.slne.surf.rabbitmq.api.ClientRabbitMQApi
import java.nio.file.Path

/**
 * The client side instance. The platform plugin implements it and calls [ClientDuelsLoader] in its lifecycle.
 */
interface ClientDuelsInstance : DuelsInstance {
    val clientLoader: ClientDuelsLoader

    override val rabbitApi: ClientRabbitMQApi get() = clientLoader.rabbitApi

    companion object : ClientDuelsInstance by DuelsInstance.INSTANCE as ClientDuelsInstance {
        val INSTANCE get() = DuelsInstance.INSTANCE as ClientDuelsInstance
    }
}

class ClientDuelsLoader(dataPath: Path) {
    val rabbitApi = ClientRabbitMQApi.create(DuelsInstance.RABBIT_IDENTIFIER, dataPath)

    suspend fun onLoad() {
        rabbitApi.freezeAndConnect()
    }

    suspend fun onDisable() {
        rabbitApi.disconnect()
    }
}
