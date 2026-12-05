package dev.slne.surf.duels.microservice

import com.google.auto.service.AutoService
import dev.slne.surf.database.DatabaseApi
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Schema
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
            // surf-database selects SURF_DATABASE_SCHEMA as search_path but does not create it; without the schema
            // PostgreSQL has nowhere to create the tables in ("no schema has been selected to create in").
            SchemaUtils.createSchema(Schema(databaseSchema()))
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

    private fun databaseSchema(): String =
        System.getenv("SURF_DATABASE_SCHEMA")?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_SCHEMA

    private companion object {
        const val DEFAULT_SCHEMA = "surf-duels"
    }
}
