package dev.slne.surf.duels.paper.match

import dev.slne.surf.duels.paper.duelsConfig
import org.bukkit.Material
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/** A player's state at the end of a match, shown in the post-match inventory view. */
data class PlayerSnapshot(
    val id: UUID,
    val player: UUID,
    val name: String,
    val items: List<ItemStack>,
    val health: Double,
    val maxHealth: Double,
    val food: Int,
    val effects: List<PotionEffect>,
    val createdAt: Long,
) {
    fun count(vararg materials: Material) = items.filter { it.type in materials }.sumOf { it.amount }

    companion object {
        fun of(player: Player, health: Double = player.health) = PlayerSnapshot(
            id = UUID.randomUUID(),
            player = player.uniqueId,
            name = player.name,
            items = player.inventory.contents.map { it?.clone() ?: ItemStack.empty() },
            health = health,
            maxHealth = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0,
            food = player.foodLevel,
            effects = player.activePotionEffects.toList(),
            createdAt = System.currentTimeMillis(),
        )
    }
}

/** Snapshots kept in memory for a few minutes after a match. */
object SnapshotStore {
    private val snapshots = ConcurrentHashMap<UUID, PlayerSnapshot>()

    fun store(snapshot: PlayerSnapshot) {
        cleanup()
        snapshots[snapshot.id] = snapshot
    }

    operator fun get(id: UUID): PlayerSnapshot? {
        cleanup()
        return snapshots[id]
    }

    private fun cleanup() {
        val limit = System.currentTimeMillis() - duelsConfig.match.snapshotRetentionMinutes * 60_000L
        snapshots.values.removeIf { it.createdAt < limit }
    }
}
