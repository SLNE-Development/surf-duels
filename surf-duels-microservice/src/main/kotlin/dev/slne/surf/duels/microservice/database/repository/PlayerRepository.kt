package dev.slne.surf.duels.microservice.database.repository

import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.lowerCase
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.deleteWhere
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.update
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.upsert
import dev.slne.surf.duels.core.common.model.*
import dev.slne.surf.duels.microservice.database.tables.DuelsCustomKitsTable
import dev.slne.surf.duels.microservice.database.tables.DuelsKitLayoutsTable
import dev.slne.surf.duels.microservice.database.tables.DuelsPlayersTable
import dev.slne.surf.duels.microservice.database.tables.DuelsRatingsTable
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import java.util.*

object PlayerRepository {
    suspend fun loadProfile(uuid: UUID, name: String): PlayerProfile = suspendTransaction {
        val exists = DuelsPlayersTable.selectAll().where(DuelsPlayersTable.uuid eq uuid).firstOrNull() != null
        if (exists) {
            DuelsPlayersTable.update({ DuelsPlayersTable.uuid eq uuid }) {
                it[this.name] = name
            }
        } else {
            DuelsPlayersTable.insert {
                it[this.uuid] = uuid
                it[this.name] = name
            }
        }

        profileOf(uuid)!!
    }

    suspend fun findProfile(name: String): PlayerProfile? = suspendTransaction {
        val uuid = DuelsPlayersTable.selectAll()
            .where(DuelsPlayersTable.name.lowerCase() eq name.lowercase())
            .firstOrNull()
            ?.get(DuelsPlayersTable.uuid)
            ?: return@suspendTransaction null

        profileOf(uuid)
    }

    suspend fun saveKit(kit: CustomKit): CustomKit = suspendTransaction {
        val saved = kit.copy(updatedAt = System.currentTimeMillis())
        DuelsCustomKitsTable.upsert(DuelsCustomKitsTable.owner, DuelsCustomKitsTable.slot) {
            it[owner] = saved.owner
            it[slot] = saved.slot
            it[this.name] = saved.name
            it[iconMaterial] = saved.iconMaterial
            it[baseModeId] = saved.baseModeId
            it[items] = saved.items
            it[kitUpdatedAt] = saved.updatedAt
        }
        saved
    }

    suspend fun deleteKit(owner: UUID, slot: Int): Boolean = suspendTransaction {
        DuelsCustomKitsTable.deleteWhere {
            (DuelsCustomKitsTable.owner eq owner) and (DuelsCustomKitsTable.slot eq slot)
        } > 0
    }

    suspend fun saveLayout(layout: KitLayout) = suspendTransaction {
        require(layout.valid) { "Invalid layout" }
        DuelsKitLayoutsTable.upsert(DuelsKitLayoutsTable.uuid, DuelsKitLayoutsTable.modeId) {
            it[uuid] = layout.uuid
            it[modeId] = layout.modeId
            it[kitRevision] = layout.kitRevision
            it[slots] = layout.slots.joinToString(",")
        }
        Unit
    }

    suspend fun updateSettings(uuid: UUID, challengesEnabled: Boolean, spectateEnabled: Boolean) =
        suspendTransaction {
            DuelsPlayersTable.update({ DuelsPlayersTable.uuid eq uuid }) {
                it[this.challengesEnabled] = challengesEnabled
                it[this.spectateEnabled] = spectateEnabled
            }
            Unit
        }

    suspend fun resetRating(uuid: UUID, modeId: String?) = suspendTransaction {
        DuelsRatingsTable.deleteWhere {
            if (modeId == null) DuelsRatingsTable.uuid eq uuid
            else (DuelsRatingsTable.uuid eq uuid) and (DuelsRatingsTable.modeId eq modeId)
        }
        val remaining = ratingsOf(uuid)
        DuelsPlayersTable.update({ DuelsPlayersTable.uuid eq uuid }) {
            it[globalElo] = RatingRules.globalElo(remaining.filter { r -> r.placed }.map { r -> r.rankedElo })
            if (modeId == null) {
                it[rankedWins] = 0
                it[winstreak] = 0
                it[bestWinstreak] = 0
            } else {
                it[rankedWins] = remaining.sumOf { r -> r.rankedWins }
            }
        }
        Unit
    }

    /** Must run inside a transaction. */
    suspend fun profileOf(uuid: UUID): PlayerProfile? {
        val stats = statsOf(uuid) ?: return null
        val kits = DuelsCustomKitsTable.selectAll().where(DuelsCustomKitsTable.owner eq uuid)
            .map { it.toCustomKit() }
            .toList()
        val layouts = DuelsKitLayoutsTable.selectAll().where(DuelsKitLayoutsTable.uuid eq uuid)
            .map {
                KitLayout(
                    uuid = it[DuelsKitLayoutsTable.uuid],
                    modeId = it[DuelsKitLayoutsTable.modeId],
                    kitRevision = it[DuelsKitLayoutsTable.kitRevision],
                    slots = it[DuelsKitLayoutsTable.slots].split(',').mapNotNull { s -> s.toIntOrNull() },
                )
            }
            .toList()

        return PlayerProfile(stats, ratingsOf(uuid), kits, layouts)
    }

    /** Must run inside a transaction. */
    suspend fun statsOf(uuid: UUID): PlayerStats? =
        DuelsPlayersTable.selectAll().where(DuelsPlayersTable.uuid eq uuid).firstOrNull()?.toStats()

    /** Must run inside a transaction. */
    suspend fun ratingsOf(uuid: UUID): List<PlayerRating> =
        DuelsRatingsTable.selectAll().where(DuelsRatingsTable.uuid eq uuid).map { it.toRating() }.toList()

    /** Must run inside a transaction. */
    suspend fun ratingOf(uuid: UUID, modeId: String): PlayerRating =
        DuelsRatingsTable.selectAll()
            .where((DuelsRatingsTable.uuid eq uuid) and (DuelsRatingsTable.modeId eq modeId))
            .firstOrNull()
            ?.toRating()
            ?: PlayerRating.initial(uuid, modeId)

    /** Must run inside a transaction. */
    suspend fun writeRating(rating: PlayerRating) {
        DuelsRatingsTable.upsert(DuelsRatingsTable.uuid, DuelsRatingsTable.modeId) {
            it[uuid] = rating.uuid
            it[modeId] = rating.modeId
            it[rankedElo] = rating.rankedElo
            it[rankedGames] = rating.rankedGames
            it[rankedWins] = rating.rankedWins
            it[rankedLosses] = rating.rankedLosses
            it[hiddenMmr] = rating.hiddenMmr
            it[winstreak] = rating.winstreak
            it[bestWinstreak] = rating.bestWinstreak
        }
    }

    /** Must run inside a transaction. */
    suspend fun writeStats(stats: PlayerStats) {
        DuelsPlayersTable.update({ DuelsPlayersTable.uuid eq stats.uuid }) {
            it[globalElo] = stats.globalElo
            it[rankedWins] = stats.rankedWins
            it[winstreak] = stats.winstreak
            it[bestWinstreak] = stats.bestWinstreak
            it[duelsPlayed] = stats.duelsPlayed
        }
    }

    /** Must run inside a transaction. Creates a player row for a uuid that never joined (should not happen). */
    suspend fun ensurePlayer(uuid: UUID) {
        if (DuelsPlayersTable.selectAll().where(DuelsPlayersTable.uuid eq uuid).firstOrNull() == null) {
            DuelsPlayersTable.insert {
                it[this.uuid] = uuid
                it[name] = uuid.toString().take(16)
            }
        }
    }

    private fun ResultRow.toStats() = PlayerStats(
        uuid = this[DuelsPlayersTable.uuid],
        name = this[DuelsPlayersTable.name],
        globalElo = this[DuelsPlayersTable.globalElo],
        rankedWins = this[DuelsPlayersTable.rankedWins],
        winstreak = this[DuelsPlayersTable.winstreak],
        bestWinstreak = this[DuelsPlayersTable.bestWinstreak],
        duelsPlayed = this[DuelsPlayersTable.duelsPlayed],
        challengesEnabled = this[DuelsPlayersTable.challengesEnabled],
        spectateEnabled = this[DuelsPlayersTable.spectateEnabled],
    )

    private fun ResultRow.toRating() = PlayerRating(
        uuid = this[DuelsRatingsTable.uuid],
        modeId = this[DuelsRatingsTable.modeId],
        rankedElo = this[DuelsRatingsTable.rankedElo],
        rankedGames = this[DuelsRatingsTable.rankedGames],
        rankedWins = this[DuelsRatingsTable.rankedWins],
        rankedLosses = this[DuelsRatingsTable.rankedLosses],
        placed = RatingRules.placed(this[DuelsRatingsTable.rankedGames]),
        hiddenMmr = this[DuelsRatingsTable.hiddenMmr],
        winstreak = this[DuelsRatingsTable.winstreak],
        bestWinstreak = this[DuelsRatingsTable.bestWinstreak],
    )

    private fun ResultRow.toCustomKit() = CustomKit(
        owner = this[DuelsCustomKitsTable.owner],
        slot = this[DuelsCustomKitsTable.slot],
        name = this[DuelsCustomKitsTable.name],
        iconMaterial = this[DuelsCustomKitsTable.iconMaterial],
        baseModeId = this[DuelsCustomKitsTable.baseModeId],
        items = this[DuelsCustomKitsTable.items],
        updatedAt = this[DuelsCustomKitsTable.kitUpdatedAt],
    )
}
