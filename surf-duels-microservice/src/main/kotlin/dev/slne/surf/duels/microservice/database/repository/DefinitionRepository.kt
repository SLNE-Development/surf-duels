package dev.slne.surf.duels.microservice.database.repository

import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.deleteWhere
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.upsert
import dev.slne.surf.duels.core.common.model.ArenaDefinition
import dev.slne.surf.duels.core.common.model.DuelMode
import dev.slne.surf.duels.core.common.model.KitEffect
import dev.slne.surf.duels.core.common.model.ModeRules
import dev.slne.surf.duels.microservice.database.tables.DuelsArenasTable
import dev.slne.surf.duels.microservice.database.tables.DuelsModesTable
import dev.slne.surf.duels.microservice.duelsJson
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.builtins.ListSerializer

object DefinitionRepository {
    private val effectsSerializer = ListSerializer(KitEffect.serializer())

    suspend fun loadModes(): List<DuelMode> = suspendTransaction {
        DuelsModesTable.selectAll().map {
            DuelMode(
                id = it[DuelsModesTable.modeId],
                displayName = it[DuelsModesTable.displayName],
                iconMaterial = it[DuelsModesTable.iconMaterial],
                kitItems = it[DuelsModesTable.kitItems],
                kitEffects = duelsJson.decodeFromString(effectsSerializer, it[DuelsModesTable.kitEffects]),
                kitRevision = it[DuelsModesTable.kitRevision],
                rules = duelsJson.decodeFromString(ModeRules.serializer(), it[DuelsModesTable.rules]),
                rankedEnabled = it[DuelsModesTable.rankedEnabled],
                unrankedEnabled = it[DuelsModesTable.unrankedEnabled],
                enabled = it[DuelsModesTable.enabled],
            )
        }.toList()
    }

    suspend fun loadArenas(): List<ArenaDefinition> = suspendTransaction {
        DuelsArenasTable.selectAll().map {
            duelsJson.decodeFromString(ArenaDefinition.serializer(), it[DuelsArenasTable.definition])
        }.toList()
    }

    suspend fun saveMode(mode: DuelMode) = suspendTransaction {
        DuelsModesTable.upsert(DuelsModesTable.modeId) {
            it[modeId] = mode.id
            it[displayName] = mode.displayName
            it[iconMaterial] = mode.iconMaterial
            it[kitItems] = mode.kitItems
            it[kitEffects] = duelsJson.encodeToString(effectsSerializer, mode.kitEffects)
            it[kitRevision] = mode.kitRevision
            it[rules] = duelsJson.encodeToString(ModeRules.serializer(), mode.rules)
            it[rankedEnabled] = mode.rankedEnabled
            it[unrankedEnabled] = mode.unrankedEnabled
            it[enabled] = mode.enabled
        }
        Unit
    }

    suspend fun deleteMode(id: String): Boolean = suspendTransaction {
        DuelsModesTable.deleteWhere { DuelsModesTable.modeId eq id } > 0
    }

    suspend fun saveArena(arena: ArenaDefinition) = suspendTransaction {
        DuelsArenasTable.upsert(DuelsArenasTable.arenaId) {
            it[arenaId] = arena.id
            it[definition] = duelsJson.encodeToString(ArenaDefinition.serializer(), arena)
        }
        Unit
    }

    suspend fun deleteArena(id: String): Boolean = suspendTransaction {
        DuelsArenasTable.deleteWhere { DuelsArenasTable.arenaId eq id } > 0
    }
}
