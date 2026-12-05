package dev.slne.surf.duels.paper.kit

import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.duels.core.common.model.CustomKit
import dev.slne.surf.duels.core.common.model.DuelMode
import dev.slne.surf.duels.core.common.service.DuelsPlayerDataService
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.lobby.LobbyService
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.queue.QueueService
import dev.slne.surf.duels.paper.util.msg
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.entity.Player
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * The kit zone: a region of the lobby where players are in creative mode and build their custom kits. Nothing from
 * the zone leaves it: the inventory is cleared on every exit.
 */
object KitZoneService {
    private val inZone = ConcurrentHashMap.newKeySet<UUID>()

    fun isInZone(player: UUID) = player in inZone

    fun enter(player: Player) {
        if (!duelsConfig.kitZone.enabled || isInZone(player.uniqueId)) return
        if (MatchService.isInMatch(player.uniqueId) || MatchService.spectatedMatch(player.uniqueId) != null) return

        QueueService.leave(player.uniqueId)
        inZone.add(player.uniqueId)
        KitItems.resetState(player)
        player.gameMode = GameMode.CREATIVE
        player.msg("kit-zone.entered")
    }

    /** Leaves the zone; the creative inventory is dropped and the lobby state rebuilt. */
    fun leave(player: Player, rebuildLobby: Boolean = true) {
        if (!inZone.remove(player.uniqueId)) return
        KitItems.resetState(player)
        player.gameMode = GameMode.ADVENTURE
        if (rebuildLobby) LobbyService.prepare(player)
    }

    fun forget(player: UUID) {
        inZone.remove(player)
    }

    /** Saves the current inventory of [player] in [slot], played with the rules of [baseMode]. */
    fun save(player: Player, slot: Int, baseMode: DuelMode, name: String?) {
        if (!isInZone(player.uniqueId)) {
            player.msg("kit-zone.save-outside")
            return
        }
        val slots = ProfileCache.slotCount(player)
        if (slot !in 0 until slots) {
            player.msg("kit-zone.slot-out-of-range", "slots" to slots)
            return
        }

        val items = player.inventory.contents.map { it ?: org.bukkit.inventory.ItemStack.empty() }
        if (items.all { it.isEmpty }) {
            player.msg("kit-zone.empty-inventory")
            return
        }
        val problems = KitValidator.validate(items)
        if (problems.isNotEmpty()) {
            player.msg("kit-zone.invalid")
            problems.take(8).forEach { problem -> player.msg(problem.key, *problem.placeholders) }
            if (problems.size > 8) player.msg("kit-zone.invalid-more", "count" to problems.size - 8)
            return
        }

        val existing = ProfileCache.kit(player.uniqueId, slot)
        val kit = CustomKit(
            owner = player.uniqueId,
            slot = slot,
            name = (name ?: existing?.name ?: "Kit ${slot + 1}").take(CustomKit.MAX_NAME_LENGTH),
            iconMaterial = iconOf(items),
            baseModeId = baseMode.id,
            items = KitItems.serialize(items),
            updatedAt = System.currentTimeMillis(),
        )

        plugin.launch {
            val saved = runCatching { DuelsPlayerDataService.saveKit(kit) }.getOrElse {
                player.msg("kit-zone.save-failed")
                return@launch
            }
            ProfileCache.update(player.uniqueId) { profile ->
                profile.copy(kits = profile.kits.filter { it.slot != slot } + saved)
            }
            player.msg("kit-zone.saved", "kit" to saved.name, "slot" to slot + 1, "rules" to baseMode.displayName)
        }
    }

    fun load(player: Player, slot: Int) {
        if (!isInZone(player.uniqueId)) {
            player.msg("kit-zone.load-outside")
            return
        }
        val kit = ProfileCache.kit(player.uniqueId, slot)
        if (kit == null) {
            player.msg("kit-zone.slot-empty", "slot" to slot + 1)
            return
        }
        KitItems.give(player, KitItems.deserialize(kit.items))
        player.msg("kit-zone.loaded", "kit" to kit.name)
    }

    fun delete(player: Player, slot: Int) {
        val kit = ProfileCache.kit(player.uniqueId, slot)
        if (kit == null) {
            player.msg("kit-zone.slot-empty", "slot" to slot + 1)
            return
        }
        plugin.launch {
            runCatching { DuelsPlayerDataService.deleteKit(player.uniqueId, slot) }.getOrElse {
                player.msg("kit-zone.delete-failed")
                return@launch
            }
            ProfileCache.update(player.uniqueId) { profile -> profile.copy(kits = profile.kits.filter { it.slot != slot }) }
            player.msg("kit-zone.deleted", "kit" to kit.name)
        }
    }

    fun rename(player: Player, slot: Int, name: String) {
        val kit = ProfileCache.kit(player.uniqueId, slot)
        if (kit == null) {
            player.msg("kit-zone.slot-empty", "slot" to slot + 1)
            return
        }
        if (slot >= ProfileCache.slotCount(player)) {
            player.msg("kit-zone.slot-locked")
            return
        }
        val renamed = kit.copy(name = name.take(CustomKit.MAX_NAME_LENGTH))
        plugin.launch {
            val saved = runCatching { DuelsPlayerDataService.saveKit(renamed) }.getOrElse {
                player.msg("kit-zone.rename-failed")
                return@launch
            }
            ProfileCache.update(player.uniqueId) { profile -> profile.copy(kits = profile.kits.filter { it.slot != slot } + saved) }
            player.msg("kit-zone.renamed", "kit" to saved.name)
        }
    }

    /** The base mode of a custom kit, falling back to the first playable mode if it was deleted. */
    fun baseModeOf(kit: CustomKit): DuelMode? =
        DefinitionCache.mode(kit.baseModeId)?.takeIf { it.enabled } ?: DefinitionCache.playableModes().firstOrNull()

    private fun iconOf(items: List<org.bukkit.inventory.ItemStack>): String =
        items.take(9).firstOrNull { !it.isEmpty }?.type?.name ?: Material.IRON_SWORD.name
}
