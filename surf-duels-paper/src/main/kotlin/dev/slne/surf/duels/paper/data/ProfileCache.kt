package dev.slne.surf.duels.paper.data

import dev.slne.surf.duels.api.tier.Tier
import dev.slne.surf.duels.core.common.model.*
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.permission.PermissionRegistry
import org.bukkit.entity.Player
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Profiles of online players. Loaded on join, replaced by fresh values after every remote change, dropped on quit.
 * Everything here runs on the main thread except reads from placeholders.
 */
object ProfileCache {
    private val profiles = ConcurrentHashMap<UUID, PlayerProfile>()

    operator fun get(uuid: UUID): PlayerProfile? = profiles[uuid]

    fun put(profile: PlayerProfile) {
        profiles[profile.stats.uuid] = profile
    }

    fun remove(uuid: UUID) {
        profiles.remove(uuid)
    }

    fun isLoaded(uuid: UUID) = profiles.containsKey(uuid)

    fun update(uuid: UUID, transform: (PlayerProfile) -> PlayerProfile) {
        profiles.computeIfPresent(uuid) { _, profile -> transform(profile) }
    }

    fun rating(uuid: UUID, modeId: String): PlayerRating =
        profiles[uuid]?.ratings?.firstOrNull { it.modeId == modeId } ?: PlayerRating.initial(uuid, modeId)

    fun tier(uuid: UUID, modeId: String): Tier {
        val rating = rating(uuid, modeId)
        return duelsConfig.thresholds.tierOf(rating.rankedElo, rating.placed)
    }

    fun globalElo(uuid: UUID): Int? = profiles[uuid]?.stats?.globalElo

    fun globalTier(uuid: UUID): Tier {
        val elo = globalElo(uuid)
        return duelsConfig.thresholds.tierOf(elo, elo != null)
    }

    fun kit(uuid: UUID, slot: Int): CustomKit? = profiles[uuid]?.kits?.firstOrNull { it.slot == slot }

    fun layout(uuid: UUID, mode: DuelMode): KitLayout? = profiles[uuid]?.layouts
        ?.firstOrNull { it.modeId == mode.id && it.kitRevision == mode.kitRevision && it.valid }

    /** Applies the fresh ratings and stats of a booked match. */
    fun apply(outcome: MatchOutcome) {
        outcome.stats.forEach { stats ->
            update(stats.uuid) { it.copy(stats = stats) }
        }
        outcome.ratings.forEach { rating ->
            update(rating.uuid) { profile ->
                profile.copy(ratings = profile.ratings.filter { it.modeId != rating.modeId } + rating)
            }
        }
    }

    /** The kit slot count of [player]: the highest `surf.duels.kits.slots.<n>` permission, else the default. */
    fun slotCount(player: Player): Int {
        val config = duelsConfig.kits
        for (slots in config.maxSlots downTo 1) {
            if (player.hasPermission(PermissionRegistry.KIT_SLOTS_PREFIX + slots)) return maxOf(slots, config.defaultSlots)
        }
        return config.defaultSlots
    }
}
