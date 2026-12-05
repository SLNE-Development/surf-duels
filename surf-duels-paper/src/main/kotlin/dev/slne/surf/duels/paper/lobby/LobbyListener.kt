package dev.slne.surf.duels.paper.lobby

import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.core.common.service.DuelsPlayerDataService
import dev.slne.surf.duels.paper.arena.ArenaEditService
import dev.slne.surf.duels.paper.challenge.ChallengeService
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.kit.KitZoneService
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.menu.ChallengeKitMenu
import dev.slne.surf.duels.paper.menu.KitsHubMenu
import dev.slne.surf.duels.paper.menu.QueueMenu
import dev.slne.surf.duels.paper.menu.StatsMenu
import dev.slne.surf.duels.paper.permission.PermissionRegistry
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.queue.QueueService
import dev.slne.surf.duels.paper.util.msg
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.*
import org.bukkit.inventory.EquipmentSlot

/**
 * Join and quit handling and the protection of the lobby world. Players in the lobby cannot take damage, change
 * blocks or move the lobby items; admins in creative mode outside the kit zone can build.
 */
object LobbyListener : Listener {
    @EventHandler(priority = EventPriority.LOWEST)
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        // Rebuild the lobby state first: nothing from an earlier session survives
        LobbyService.prepare(player)
        LobbyNpcService.showTags(player)
        LeaderboardDisplayService.show(player)
        player.teleportAsync(LobbyService.spawn())

        plugin.launch {
            val profile = runCatching { DuelsPlayerDataService.loadProfile(player.uniqueId, player.name) }
                .onFailure { plugin.logger.warning("Could not load profile of ${player.name}: ${it.message}") }
                .getOrNull()
            if (!player.isOnline) return@launch
            if (profile == null) {
                player.msg("lobby.profile-failed")
                return@launch
            }
            ProfileCache.put(profile)
            // The language setting is known by now; the lobby items and name tags follow it
            LobbyService.giveItems(player)
            LobbyNpcService.showTags(player)
            LeaderboardDisplayService.show(player)
            DuelsGuide.sendWelcome(player)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) {
        val uuid = event.player.uniqueId
        QueueService.leave(uuid, silent = true)
        ChallengeService.clear(uuid)
        MatchService.spectatedMatch(uuid)?.spectators?.remove(uuid)
        ArenaEditService.forget(uuid)
        // Runs after the match listener, which needs the profile to forfeit
        plugin.server.scheduler.runTask(plugin, Runnable { if (plugin.server.getPlayer(uuid) == null) ProfileCache.remove(uuid) })
    }

    private fun inLobby(player: Player) =
        LobbyService.isLobbyWorld(player) && !MatchService.isInMatch(player.uniqueId) &&
                MatchService.spectatedMatch(player.uniqueId) == null

    private fun canBuild(player: Player) =
        player.gameMode == GameMode.CREATIVE && player.hasPermission(PermissionRegistry.ADMIN_LOBBY) &&
                !KitZoneService.isInZone(player.uniqueId)

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        if (!inLobby(player)) return
        event.isCancelled = true
        if (event.cause == EntityDamageEvent.DamageCause.VOID) LobbyService.sendToLobby(player)
    }

    @EventHandler(ignoreCancelled = true)
    fun onFood(event: FoodLevelChangeEvent) {
        val player = event.entity as? Player ?: return
        if (inLobby(player)) {
            event.isCancelled = true
            player.foodLevel = 20
        }
    }

    @EventHandler(ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        if (!event.hasChangedBlock()) return
        val player = event.player
        if (inLobby(player) && event.to.y < duelsConfig.lobby.voidY) {
            player.teleportAsync(LobbyService.spawn())
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPlace(event: BlockPlaceEvent) {
        if (inLobby(event.player) && !canBuild(event.player)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        if (inLobby(event.player) && !canBuild(event.player)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDrop(event: PlayerDropItemEvent) {
        if (inLobby(event.player) && !KitZoneService.isInZone(event.player.uniqueId)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onSwap(event: PlayerSwapHandItemsEvent) {
        if (inLobby(event.player) && !KitZoneService.isInZone(event.player.uniqueId)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onInventoryClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        if (!inLobby(player) || KitZoneService.isInZone(player.uniqueId) || canBuild(player)) return
        if (event.clickedInventory == player.inventory || event.isShiftClick) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onInteract(event: PlayerInteractEvent) {
        val player = event.player
        if (!inLobby(player) || KitZoneService.isInZone(player.uniqueId)) return
        if (event.hand != EquipmentSlot.HAND) return
        val item = LobbyItem.of(event.item)
        if (!canBuild(player)) event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY)
        if (item == null) return
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return

        event.isCancelled = true
        when (item) {
            LobbyItem.RANKED -> QueueMenu(MatchType.RANKED).open(player)
            LobbyItem.UNRANKED -> QueueMenu(MatchType.UNRANKED).open(player)
            LobbyItem.KITS -> KitsHubMenu().open(player)
            LobbyItem.GUIDE -> DuelsGuide.open(player)
            LobbyItem.STATS -> ProfileCache[player.uniqueId]?.let { StatsMenu(it).open(player) } ?: player.msg("busy.self.loading")
            LobbyItem.LEAVE_QUEUE -> QueueService.leave(player.uniqueId)
        }
    }

    /** Right click on a player in the lobby challenges them. */
    @EventHandler(priority = EventPriority.HIGH)
    fun onInteractPlayer(event: PlayerInteractEntityEvent) {
        val player = event.player
        val target = event.rightClicked as? Player ?: return
        if (event.hand != EquipmentSlot.HAND || !inLobby(player) || KitZoneService.isInZone(player.uniqueId)) return
        if (!target.isOnline || plugin.server.getPlayer(target.uniqueId) == null) return // NPCs are not real players
        event.isCancelled = true

        // Answering an open challenge of the target is quicker than sending a new one
        if (ChallengeService.between(target.uniqueId, player.uniqueId) != null) {
            ChallengeService.accept(player, target)
            return
        }
        if (!ChallengeService.canChallenge(player, target)) return
        ChallengeKitMenu(target).open(player)
    }
}
