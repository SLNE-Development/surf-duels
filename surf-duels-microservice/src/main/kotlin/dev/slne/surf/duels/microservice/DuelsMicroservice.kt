package dev.slne.surf.duels.microservice

import com.google.auto.service.AutoService
import dev.slne.surf.database.DatabaseApi
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.SchemaUtils
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.duels.core.common.DuelsInstance
import dev.slne.surf.duels.microservice.database.tables.*
import dev.slne.surf.duels.microservice.rabbit.DefinitionHandler
import dev.slne.surf.duels.microservice.rabbit.MatchHandler
import dev.slne.surf.duels.microservice.rabbit.PlayerHandler
import dev.slne.surf.microservice.api.microservice.Microservice
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import kotlin.io.path.Path

@AutoService(Microservice::class)
class DuelsMicroservice : Microservice() {
    override val dataPath = Path("config")
    private val databaseApi = DatabaseApi.create(dataPath)
    private val rabbitApi = ServerRabbitMQApi.create(DuelsInstance.RABBIT_IDENTIFIER, dataPath)

    override suspend fun onBootstrap(args: List<String>) {
        suspendTransaction {
            SchemaUtils.create(
                DuelsPlayersTable,
                DuelsRatingsTable,
                DuelsCustomKitsTable,
                DuelsKitLayoutsTable,
                DuelsModesTable,
                DuelsArenasTable,
                DuelsMatchesTable,
                DuelsMatchParticipantsTable,
            )
        }

        rabbitApi.registerRequestHandler(PlayerHandler)
        rabbitApi.registerRequestHandler(MatchHandler)
        rabbitApi.registerRequestHandler(DefinitionHandler)

        rabbitApi.freezeAndConnect()
    }

    override suspend fun onDisable() {
        rabbitApi.disconnect()
        databaseApi.shutdown()
    }
}
