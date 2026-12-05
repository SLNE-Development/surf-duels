package dev.slne.surf.duels.paper

import com.google.auto.service.AutoService
import dev.slne.surf.duels.api.SurfDuelsApi
import dev.slne.surf.duels.api.tier.Tier
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.match.MatchService
import java.util.*

@AutoService(SurfDuelsApi::class)
class PaperSurfDuelsApi : SurfDuelsApi {
    override fun rankedElo(player: UUID, modeId: String) = ProfileCache.rating(player, modeId).rankedElo
    override fun tier(player: UUID, modeId: String): Tier = ProfileCache.tier(player, modeId)
    override fun globalElo(player: UUID) = ProfileCache.globalElo(player)
    override fun globalTier(player: UUID): Tier = ProfileCache.globalTier(player)
    override fun isInMatch(player: UUID) = MatchService.isInMatch(player)
}
