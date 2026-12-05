package dev.slne.surf.duels.core.common

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.rabbitmq.api.RabbitMQApi

private val instance = requiredService<DuelsInstance>()

interface DuelsInstance {
    val rabbitApi: RabbitMQApi

    companion object : DuelsInstance by instance {
        val INSTANCE get() = instance

        /** The RabbitMQ identifier shared by the plugin and the microservice. */
        const val RABBIT_IDENTIFIER = "surf-duels"
    }
}
