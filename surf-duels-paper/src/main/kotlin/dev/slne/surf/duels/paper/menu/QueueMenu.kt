package dev.slne.surf.duels.paper.menu

import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.lobby.PlayerStates
import dev.slne.surf.duels.paper.queue.QueueService
import dev.slne.surf.duels.paper.util.component
import dev.slne.surf.duels.paper.util.tr
import dev.slne.surf.duels.paper.util.typeName
import org.bukkit.Material
import org.bukkit.entity.Player

/** Picks a mode to queue for. */
class QueueMenu(private val type: MatchType) : Menu(4) {
    override fun title(viewer: Player) = viewer.tr("menu.queue.title", "type" to viewer.typeName(type))

    override fun render(viewer: Player) {
        val modes = if (type == MatchType.RANKED) DefinitionCache.rankedModes() else DefinitionCache.unrankedModes()
        val queued = QueueService.entryOf(viewer.uniqueId)

        set(4, menuItem(Material.BOOK, viewer.tr("menu.queue.help-name"), viewer.tr("menu.queue.help-lore-${type.name.lowercase()}")))

        modes.take(14).forEachIndexed { index, mode ->
            val slot = 10 + index % 7 + (index / 7) * 9
            val rating = ProfileCache.rating(viewer.uniqueId, mode.id)
            val tier = ProfileCache.tier(viewer.uniqueId, mode.id)
            val waiting = QueueService.queuedCount(mode.id, type)
            val active = queued?.modeId == mode.id && queued.type == type

            val name = viewer.tr(if (active) "menu.queue.mode-name-active" else "menu.queue.mode-name", "mode" to mode.displayName)
            val lore = if (type == MatchType.RANKED) {
                viewer.tr(
                    if (active) "menu.queue.mode-lore-ranked-active" else "menu.queue.mode-lore-ranked",
                    "tier" to tier.component(), "elo" to rating.rankedElo, "wins" to rating.rankedWins,
                    "losses" to rating.rankedLosses, "waiting" to waiting,
                )
            } else {
                viewer.tr(if (active) "menu.queue.mode-lore-unranked-active" else "menu.queue.mode-lore-unranked", "waiting" to waiting)
            }

            set(slot, menuItem(materialOf(mode.iconMaterial), name, lore)) {
                viewer.closeInventory()
                if (active) {
                    QueueService.leave(viewer.uniqueId)
                    return@set
                }
                if (PlayerStates.denyIfBusy(viewer, allowQueued = true)) return@set
                QueueService.join(viewer, mode, type)
            }
        }

        if (modes.isEmpty()) {
            set(13, menuItem(Material.BARRIER, viewer.tr("menu.queue.empty")))
        }
        fillBorder()
    }
}
