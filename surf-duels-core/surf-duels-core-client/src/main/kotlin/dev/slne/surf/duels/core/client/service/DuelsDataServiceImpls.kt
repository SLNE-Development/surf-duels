package dev.slne.surf.duels.core.client.service

import com.google.auto.service.AutoService
import dev.slne.surf.duels.core.client.ClientDuelsInstance
import dev.slne.surf.duels.core.common.model.*
import dev.slne.surf.duels.core.common.rabbit.packet.definition.*
import dev.slne.surf.duels.core.common.rabbit.packet.match.LeaderboardsRequestPacket
import dev.slne.surf.duels.core.common.rabbit.packet.match.MatchHistoryRequestPacket
import dev.slne.surf.duels.core.common.rabbit.packet.match.SubmitMatchResultRequestPacket
import dev.slne.surf.duels.core.common.rabbit.packet.player.*
import dev.slne.surf.duels.core.common.service.DuelsDefinitionService
import dev.slne.surf.duels.core.common.service.DuelsMatchDataService
import dev.slne.surf.duels.core.common.service.DuelsPlayerDataService
import java.util.*

private val rabbit get() = ClientDuelsInstance.rabbitApi

@AutoService(DuelsPlayerDataService::class)
class DuelsPlayerDataServiceImpl : DuelsPlayerDataService {
    override suspend fun loadProfile(uuid: UUID, name: String) =
        rabbit.sendRequest(LoadPlayerProfileRequestPacket(uuid, name)).profile

    override suspend fun findProfile(name: String) =
        rabbit.sendRequest(FindPlayerProfileRequestPacket(name)).profile

    override suspend fun saveKit(kit: CustomKit) =
        rabbit.sendRequest(SaveCustomKitRequestPacket(kit)).kit

    override suspend fun deleteKit(owner: UUID, slot: Int) =
        rabbit.sendRequest(DeleteCustomKitRequestPacket(owner, slot)).value

    override suspend fun saveLayout(layout: KitLayout) {
        rabbit.sendRequest(SaveKitLayoutRequestPacket(layout))
    }

    override suspend fun updateSettings(uuid: UUID, challengesEnabled: Boolean, spectateEnabled: Boolean) {
        rabbit.sendRequest(UpdatePlayerSettingsRequestPacket(uuid, challengesEnabled, spectateEnabled))
    }

    override suspend fun resetRating(uuid: UUID, modeId: String?) {
        rabbit.sendRequest(ResetRatingRequestPacket(uuid, modeId))
    }
}

@AutoService(DuelsDefinitionService::class)
class DuelsDefinitionServiceImpl : DuelsDefinitionService {
    override suspend fun loadDefinitions(): Pair<List<DuelMode>, List<ArenaDefinition>> {
        val response = rabbit.sendRequest(LoadDefinitionsRequestPacket())
        return response.modes to response.arenas
    }

    override suspend fun saveMode(mode: DuelMode) {
        rabbit.sendRequest(SaveModeRequestPacket(mode))
    }

    override suspend fun deleteMode(id: String) = rabbit.sendRequest(DeleteModeRequestPacket(id)).value

    override suspend fun saveArena(arena: ArenaDefinition) {
        rabbit.sendRequest(SaveArenaRequestPacket(arena))
    }

    override suspend fun deleteArena(id: String) = rabbit.sendRequest(DeleteArenaRequestPacket(id)).value
}

@AutoService(DuelsMatchDataService::class)
class DuelsMatchDataServiceImpl : DuelsMatchDataService {
    override suspend fun submitResult(result: MatchResult) =
        rabbit.sendRequest(SubmitMatchResultRequestPacket(result)).outcome

    override suspend fun history(uuid: UUID, limit: Int) =
        rabbit.sendRequest(MatchHistoryRequestPacket(uuid, limit)).entries

    override suspend fun leaderboards(keys: List<LeaderboardKey>, limit: Int) =
        rabbit.sendRequest(LeaderboardsRequestPacket(keys, limit)).leaderboards
}
