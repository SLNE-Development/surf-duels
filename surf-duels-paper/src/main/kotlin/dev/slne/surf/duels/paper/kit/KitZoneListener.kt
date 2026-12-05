package dev.slne.surf.duels.paper.kit

import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.lobby.LobbyService
import dev.slne.surf.duels.paper.menu.KitSlotsMenu
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import org.bukkit.event.player.*

object KitZoneListener : Listener {
    @EventHandler(ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        if (!event.hasChangedBlock()) return
        update(event.player, event.to)
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    fun onTeleport(event: PlayerTeleportEvent) {
        update(event.player, event.to)
    }

    private fun update(player: Player, to: org.bukkit.Location) {
        val inside = duelsConfig.kitZone.contains(to)
        val tracked = KitZoneService.isInZone(player.uniqueId)
        if (inside && !tracked && LobbyService.isLobbyWorld(player)) KitZoneService.enter(player)
        else if (!inside && tracked) KitZoneService.leave(player, rebuildLobby = to.world.name == duelsConfig.lobby.spawn.world)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onQuit(event: PlayerQuitEvent) {
        // Clear before the player data is saved, so creative items never reach the disk
        if (KitZoneService.isInZone(event.player.uniqueId)) {
            KitItems.resetState(event.player)
            KitZoneService.forget(event.player.uniqueId)
        }
    }

    @EventHandler(ignoreCancelled = true)
    fun onSwapHands(event: PlayerSwapHandItemsEvent) {
        val player = event.player
        if (!KitZoneService.isInZone(player.uniqueId) || !player.isSneaking) return
        event.isCancelled = true
        KitSlotsMenu.open(player)
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onDrop(event: PlayerDropItemEvent) {
        if (KitZoneService.isInZone(event.player.uniqueId)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onPickup(event: EntityPickupItemEvent) {
        val player = event.entity as? Player ?: return
        if (KitZoneService.isInZone(player.uniqueId)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onInteract(event: PlayerInteractEvent) {
        if (!KitZoneService.isInZone(event.player.uniqueId)) return
        event.setUseInteractedBlock(Event.Result.DENY)
        event.setUseItemInHand(Event.Result.DENY)
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onInteractEntity(event: PlayerInteractEntityEvent) {
        if (KitZoneService.isInZone(event.player.uniqueId)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onPlace(event: BlockPlaceEvent) {
        if (KitZoneService.isInZone(event.player.uniqueId)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onBreak(event: BlockBreakEvent) {
        if (KitZoneService.isInZone(event.player.uniqueId)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onLaunch(event: ProjectileLaunchEvent) {
        val shooter = event.entity.shooter as? Player ?: return
        if (KitZoneService.isInZone(shooter.uniqueId)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onConsume(event: PlayerItemConsumeEvent) {
        if (KitZoneService.isInZone(event.player.uniqueId)) event.isCancelled = true
    }
}
