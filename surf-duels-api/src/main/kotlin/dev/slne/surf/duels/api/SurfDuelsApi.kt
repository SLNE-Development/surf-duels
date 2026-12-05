package dev.slne.surf.duels.api

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.duels.api.tier.Tier
import java.util.*

private val api = requiredService<SurfDuelsApi>()

/**
 * Read access to duels data of players that are online on this server. Values of offline players are not cached and
 * return the defaults.
 */
interface SurfDuelsApi {
    /** The ranked elo of [player] in [modeId], or the start elo if the player has no rating yet. */
    fun rankedElo(player: UUID, modeId: String): Int

    /** The tier of [player] in [modeId]. */
    fun tier(player: UUID, modeId: String): Tier

    /** The global elo: the average ranked elo of all placed modes, null while no mode is placed. */
    fun globalElo(player: UUID): Int?

    /** The tier of [globalElo]. */
    fun globalTier(player: UUID): Tier

    /** Whether [player] is currently in a match. */
    fun isInMatch(player: UUID): Boolean

    companion object : SurfDuelsApi by api {
        val INSTANCE get() = api
    }
}
