package dev.slne.surf.duels.paper.menu

import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.core.common.model.MatchHistoryEntry
import dev.slne.surf.duels.core.common.model.PlayerProfile
import dev.slne.surf.duels.core.common.model.PlayerRating
import dev.slne.surf.duels.core.common.model.RatingRules
import dev.slne.surf.duels.core.common.service.DuelsMatchDataService
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.match.PlayerSnapshot
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.util.*
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.entity.Player

/** Elo, tiers and stats of a player per mode. */
class StatsMenu(private val profile: PlayerProfile) : Menu(5) {
    override fun title(viewer: Player) = viewer.tr("menu.stats.title", "player" to profile.stats.name)

    override fun render(viewer: Player) {
        val stats = profile.stats
        val thresholds = duelsConfig.thresholds
        val globalTier = thresholds.tierOf(stats.globalElo, stats.globalElo != null)

        set(4, menuItem(Material.PLAYER_HEAD, viewer.tr("menu.stats.player-name", "player" to stats.name), viewer.tr(
            "menu.stats.player-lore",
            "tier" to globalTier.component(), "elo" to (stats.globalElo?.toString() ?: "-"), "wins" to stats.rankedWins,
            "streak" to stats.winstreak, "best" to stats.bestWinstreak, "played" to stats.duelsPlayed,
        )))

        DefinitionCache.modes().filter { it.enabled }.take(14).forEachIndexed { index, mode ->
            val rating = profile.ratings.firstOrNull { it.modeId == mode.id } ?: PlayerRating.initial(stats.uuid, mode.id)
            val tier = thresholds.tierOf(rating.rankedElo, rating.placed)
            val lore = if (rating.placed) {
                viewer.tr("menu.stats.mode-lore-placed", "elo" to rating.rankedElo, "wins" to rating.rankedWins,
                    "losses" to rating.rankedLosses, "streak" to rating.winstreak, "best" to rating.bestWinstreak)
            } else {
                viewer.tr("menu.stats.mode-lore-placement", "games" to rating.rankedGames, "total" to RatingRules.PLACEMENT_MATCHES,
                    "wins" to rating.rankedWins, "losses" to rating.rankedLosses)
            }
            set(19 + index % 7 + (index / 7) * 9, menuItem(materialOf(mode.iconMaterial),
                viewer.tr("menu.stats.mode-name", "mode" to mode.displayName, "tier" to tier.component()), lore))
        }

        set(40, menuItem(Material.WRITABLE_BOOK, viewer.tr("menu.stats.history-name"), viewer.tr("menu.stats.history-lore"))) {
            HistoryMenu.open(viewer, profile.stats.uuid, profile.stats.name)
        }
        fillBorder()
    }
}

/** The last matches of a player. */
class HistoryMenu(private val name: String, private val entries: List<MatchHistoryEntry>) : Menu(4) {
    companion object {
        fun open(viewer: Player, uuid: java.util.UUID, name: String) {
            plugin.launch {
                val entries = runCatching { DuelsMatchDataService.history(uuid, duelsConfig.match.historyLimit) }.getOrElse {
                    viewer.msg("history.load-failed")
                    return@launch
                }
                HistoryMenu(name, entries).open(viewer)
            }
        }
    }

    override fun title(viewer: Player) = viewer.tr("menu.history.title", "player" to name)

    override fun render(viewer: Player) {
        val language = viewer.language()
        if (entries.isEmpty()) {
            set(13, menuItem(Material.PAPER, viewer.tr("menu.history.empty-name"), viewer.tr("menu.history.empty-lore")))
        }
        entries.take(27).forEachIndexed { index, entry ->
            val mode = DefinitionCache.mode(entry.modeId)
            val before = entry.eloBefore
            val after = entry.eloAfter
            val eloLine = if (entry.type == MatchType.RANKED && before != null && after != null) {
                viewer.tr("menu.history.entry-elo", "elo" to after, "change" to (after - before).signed())
            } else Component.empty()
            val forfeitLine = if (entry.forfeit) viewer.tr("menu.history.entry-forfeit") else Component.empty()

            set(index, menuItem(if (entry.won) Material.LIME_DYE else Material.RED_DYE,
                viewer.tr(if (entry.won) "menu.history.entry-won" else "menu.history.entry-lost", "opponents" to entry.opponents.joinToString()),
                viewer.tr(
                    "menu.history.entry-lore",
                    "kit" to (entry.customKitName ?: mode?.displayName ?: entry.modeId),
                    "type" to viewer.typeName(entry.type),
                    "own" to entry.ownRounds, "other" to entry.opponentRounds,
                    "arena" to (DefinitionCache.arena(entry.arenaId)?.displayName ?: entry.arenaId),
                    "elo" to eloLine, "forfeit" to forfeitLine,
                    "date" to entry.endedAt.formatDateTime(language),
                )))
        }
        for (slot in 27 until 36) set(slot, filler())
    }
}

/** A player's inventory at the end of a match. */
class SnapshotMenu(private val snapshot: PlayerSnapshot) : Menu(6) {
    override fun title(viewer: Player) = viewer.tr("menu.snapshot.title", "player" to snapshot.name)

    override fun render(viewer: Player) {
        val items = snapshot.items
        for (index in 9 until 36) set(index - 9, items[index])
        for (index in 0 until 9) set(27 + index, items[index])
        for (slot in 36 until 54) set(slot, filler())
        for (index in 0 until 4) set(45 + index, items[39 - index])
        set(49, items[40])

        set(51, menuItem(Material.GLISTERING_MELON_SLICE,
            viewer.tr("menu.snapshot.health-name", "health" to "%.1f / %.1f".format(snapshot.health / 2, snapshot.maxHealth / 2)),
            viewer.tr(
                "menu.snapshot.health-lore",
                "food" to snapshot.food,
                "potions" to snapshot.count(Material.SPLASH_POTION, Material.POTION),
                "pearls" to snapshot.count(Material.ENDER_PEARL),
                "apples" to snapshot.count(Material.GOLDEN_APPLE, Material.ENCHANTED_GOLDEN_APPLE),
                "totems" to snapshot.count(Material.TOTEM_OF_UNDYING),
            )))

        val effects = if (snapshot.effects.isEmpty()) viewer.tr("menu.snapshot.effects-none") else Component.join(
            net.kyori.adventure.text.JoinConfiguration.newlines(),
            snapshot.effects.map { effect ->
                viewer.tr("menu.snapshot.effect-entry", "effect" to Component.translatable(effect.type.translationKey()),
                    "level" to effect.amplifier + 1, "seconds" to effect.duration / 20)
            },
        )
        set(52, menuItem(Material.POTION, viewer.tr("menu.snapshot.effects-name"), effects))
    }
}
