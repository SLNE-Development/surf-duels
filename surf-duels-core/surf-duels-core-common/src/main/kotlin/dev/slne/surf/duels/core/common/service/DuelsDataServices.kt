package dev.slne.surf.duels.core.common.service

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.duels.core.common.model.*
import java.util.*

private val playerDataService = requiredService<DuelsPlayerDataService>()
private val definitionService = requiredService<DuelsDefinitionService>()
private val matchDataService = requiredService<DuelsMatchDataService>()

/** Remote access to player data. Every call goes to the microservice. */
interface DuelsPlayerDataService {
    suspend fun loadProfile(uuid: UUID, name: String): PlayerProfile
    suspend fun findProfile(name: String): PlayerProfile?
    suspend fun saveKit(kit: CustomKit): CustomKit
    suspend fun deleteKit(owner: UUID, slot: Int): Boolean
    suspend fun saveLayout(layout: KitLayout)
    suspend fun updateSettings(uuid: UUID, challengesEnabled: Boolean, spectateEnabled: Boolean)
    suspend fun resetRating(uuid: UUID, modeId: String?)

    companion object : DuelsPlayerDataService by playerDataService {
        val INSTANCE get() = playerDataService
    }
}

/** Remote access to modes and arenas. */
interface DuelsDefinitionService {
    suspend fun loadDefinitions(): Pair<List<DuelMode>, List<ArenaDefinition>>
    suspend fun saveMode(mode: DuelMode)
    suspend fun deleteMode(id: String): Boolean
    suspend fun saveArena(arena: ArenaDefinition)
    suspend fun deleteArena(id: String): Boolean

    companion object : DuelsDefinitionService by definitionService {
        val INSTANCE get() = definitionService
    }
}

/** Remote access to match results, history and leaderboards. */
interface DuelsMatchDataService {
    suspend fun submitResult(result: MatchResult): MatchOutcome
    suspend fun history(uuid: UUID, limit: Int): List<MatchHistoryEntry>
    suspend fun leaderboards(keys: List<LeaderboardKey>, limit: Int): List<Leaderboard>

    companion object : DuelsMatchDataService by matchDataService {
        val INSTANCE get() = matchDataService
    }
}
