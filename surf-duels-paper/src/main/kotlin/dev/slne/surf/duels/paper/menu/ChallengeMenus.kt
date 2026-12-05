package dev.slne.surf.duels.paper.menu

import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.paper.challenge.ChallengeService
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.kit.KitZoneService
import dev.slne.surf.duels.paper.match.MatchKit
import dev.slne.surf.duels.paper.match.MatchSettings
import dev.slne.surf.duels.paper.util.msg
import dev.slne.surf.duels.paper.util.tr
import org.bukkit.Material
import org.bukkit.entity.Player

/** Step 1 of a challenge: the kit, a mode kit or one of the challenger's own kits. */
class ChallengeKitMenu(private val target: Player) : Menu(6) {
    override fun title(viewer: Player) = viewer.tr("menu.challenge-kit.title", "player" to target.name)

    override fun render(viewer: Player) {
        set(4, menuItem(Material.PLAYER_HEAD, viewer.tr("menu.challenge-kit.target-name", "player" to target.name),
            viewer.tr("menu.challenge-kit.target-lore")))

        DefinitionCache.playableModes().take(14).forEachIndexed { index, mode ->
            val slot = 10 + index % 7 + (index / 7) * 9
            set(slot, menuItem(materialOf(mode.iconMaterial), viewer.tr("menu.challenge-kit.mode-name", "mode" to mode.displayName),
                viewer.tr("menu.challenge-kit.mode-lore"))) {
                ChallengeOptionsMenu(target, MatchKit.Mode(mode)).open(viewer)
            }
        }

        val slots = ProfileCache.slotCount(viewer)
        val kits = ProfileCache[viewer.uniqueId]?.kits.orEmpty().filter { it.slot < slots }.sortedBy { it.slot }
        if (kits.isEmpty()) {
            set(40, menuItem(Material.CHEST, viewer.tr("menu.challenge-kit.no-own-name"), viewer.tr("menu.challenge-kit.no-own-lore")))
        }
        kits.take(7).forEachIndexed { index, kit ->
            val base = KitZoneService.baseModeOf(kit)
            set(37 + index, menuItem(materialOf(kit.iconMaterial), viewer.tr("menu.challenge-kit.own-name", "kit" to kit.name),
                viewer.tr("menu.challenge-kit.own-lore", "slot" to kit.slot + 1, "rules" to (base?.displayName ?: "-")))) {
                if (base == null) {
                    viewer.msg("challenge.no-base-mode")
                    return@set
                }
                ChallengeOptionsMenu(target, MatchKit.Custom(base, kit, viewer.name)).open(viewer)
            }
        }
        fillBorder()
    }
}

/** Step 2 of a challenge: rounds and arena. */
class ChallengeOptionsMenu(private val target: Player, private val kit: MatchKit) : Menu(3) {
    private var rounds = kit.mode.rules.roundsToWin
    private var arenaIndex = -1

    override fun title(viewer: Player) = viewer.tr("menu.challenge-options.title", "player" to target.name)

    override fun render(viewer: Player) {
        val arenas = DefinitionCache.arenasFor(kit.mode.rules)
        val arena = arenas.getOrNull(arenaIndex)

        set(10, menuItem(materialOf(kit.mode.iconMaterial), viewer.tr("menu.challenge-options.kit-name", "kit" to kit.displayName),
            viewer.tr("menu.challenge-options.kit-lore", "rules" to kit.mode.displayName))) { ChallengeKitMenu(target).open(viewer) }

        set(12, menuItem(Material.CLOCK, viewer.tr("menu.challenge-options.rounds-name", "rounds" to rounds),
            viewer.tr("menu.challenge-options.rounds-lore", "rounds" to rounds), rounds)) {
            rounds = when (rounds) { 1 -> 3; 3 -> 5; else -> 1 }
            rerender(viewer)
        }

        val arenaName = arena?.let { viewer.tr("menu.challenge-options.arena-name", "arena" to it.displayName) }
            ?: viewer.tr("menu.challenge-options.arena-random")
        set(14, menuItem(arena?.let { materialOf(it.iconMaterial, Material.GRASS_BLOCK) } ?: Material.COMPASS, arenaName,
            viewer.tr("menu.challenge-options.arena-lore", "count" to arenas.size))) {
            arenaIndex = if (arenaIndex + 1 >= arenas.size) -1 else arenaIndex + 1
            rerender(viewer)
        }

        set(16, menuItem(Material.LIME_CONCRETE, viewer.tr("menu.challenge-options.send-name"),
            viewer.tr("menu.challenge-options.send-lore", "player" to target.name))) {
            viewer.closeInventory()
            if (!target.isOnline) {
                viewer.msg("challenge.target-offline", "player" to target.name)
                return@set
            }
            ChallengeService.send(viewer, target, MatchSettings(MatchType.CHALLENGE, kit, arena?.id, rounds))
        }
        fillBorder()
    }
}
