package dev.slne.surf.duels.paper.match

import dev.slne.surf.duels.paper.util.msg
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.projectiles.ProjectileSource

object MatchListener : Listener {
    private val allowedCommands = setOf("leave", "duel", "msg", "r", "tell", "w")

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onDeath(event: PlayerDeathEvent) {
        val player = event.player
        val match = MatchService.matchOf(player.uniqueId) ?: return
        event.isCancelled = true
        MatchService.onDeath(match, player, player.killer)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        val match = MatchService.matchOf(player.uniqueId)
        if (match == null) return

        if (match.state != MatchState.FIGHTING || player.uniqueId !in match.alive) {
            event.isCancelled = true
            if (event.cause == EntityDamageEvent.DamageCause.VOID) {
                match.instance?.let { player.teleport(it.spawn(match.teamOf(player.uniqueId))) }
            }
        }
    }

    /** Only fighters of the same match hurt each other; teammates and outsiders do not. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDamageByEntity(event: EntityDamageByEntityEvent) {
        val victim = event.entity as? Player ?: return
        val attacker = attackerOf(event) ?: return
        if (attacker == victim) return

        val match = MatchService.matchOf(victim.uniqueId)
        val attackerMatch = MatchService.matchOf(attacker.uniqueId)
        if (match == null || match != attackerMatch || attacker.uniqueId !in match.alive ||
            match.teamOf(attacker.uniqueId) == match.teamOf(victim.uniqueId)
        ) {
            event.isCancelled = true
        }
    }

    private fun attackerOf(event: EntityDamageByEntityEvent): Player? = when (val damager = event.damager) {
        is Player -> damager
        is org.bukkit.entity.Projectile -> damager.shooter as? Player
        else -> (damager as? org.bukkit.entity.TNTPrimed)?.source as? Player
    }

    @EventHandler(ignoreCancelled = true)
    fun onFood(event: FoodLevelChangeEvent) {
        val player = event.entity as? Player ?: return
        val match = MatchService.matchOf(player.uniqueId) ?: return
        if (!match.settings.rules.hunger || match.state != MatchState.FIGHTING) {
            event.isCancelled = true
            player.foodLevel = 20
        }
    }

    @EventHandler(ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        val player = event.player
        val match = MatchService.matchOf(player.uniqueId) ?: return
        val instance = match.instance ?: return
        if (player.world != instance.bukkitWorld) return

        if (match.state == MatchState.COUNTDOWN && event.hasChangedPosition()) {
            val from = event.from
            val to = event.to
            if (from.x != to.x || from.z != to.z || to.y > from.y) {
                event.setTo(from.clone().apply { yaw = to.yaw; pitch = to.pitch })
            }
            return
        }

        if (match.state != MatchState.FIGHTING || player.uniqueId !in match.alive) return
        val arena = instance.definition
        if (event.to.y < arena.minY) {
            MatchService.onDeath(match, player, player.killer)
            return
        }
        val bounds = arena.bounds ?: return
        if (!bounds.containsHorizontally(event.to.x, event.to.z)) {
            event.isCancelled = true
        }
    }

    @EventHandler(ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) {
        if (event.cause != PlayerTeleportEvent.TeleportCause.ENDER_PEARL &&
            event.cause != PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT
        ) return
        val match = MatchService.matchOf(event.player.uniqueId) ?: return
        val bounds = match.instance?.definition?.bounds ?: return
        if (!bounds.containsHorizontally(event.to.x, event.to.z)) {
            event.isCancelled = true
        }
    }

    @EventHandler(ignoreCancelled = true)
    fun onDrop(event: PlayerDropItemEvent) {
        val match = MatchService.matchOf(event.player.uniqueId) ?: return
        if (match.state != MatchState.FIGHTING) event.isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun onCommand(event: PlayerCommandPreprocessEvent) {
        val player = event.player
        if (!MatchService.isInMatch(player.uniqueId) || player.hasPermission("surf.duels.admin")) return
        val label = event.message.removePrefix("/").substringBefore(' ').substringAfter(':').lowercase()
        if (label !in allowedCommands) {
            event.isCancelled = true
            player.msg("match.command-blocked")
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onQuit(event: PlayerQuitEvent) {
        MatchService.forfeit(event.player.uniqueId)
    }

    @Suppress("unused")
    private fun ProjectileSource?.asPlayer() = this as? Player
}
