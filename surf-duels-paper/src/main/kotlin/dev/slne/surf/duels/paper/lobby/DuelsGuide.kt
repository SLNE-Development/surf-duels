package dev.slne.surf.duels.paper.lobby

import dev.slne.surf.duels.api.tier.Tier
import dev.slne.surf.duels.core.common.model.RatingRules
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.util.button
import dev.slne.surf.duels.paper.util.component
import dev.slne.surf.duels.paper.util.msg
import dev.slne.surf.duels.paper.util.tr
import net.kyori.adventure.inventory.Book
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import org.bukkit.entity.Player

/**
 * The in-game guide: a book that explains everything a new player needs, and the welcome message pointing to it.
 */
object DuelsGuide {
    private const val PAGES = 8

    fun open(player: Player) {
        player.openBook(book(player))
    }

    fun sendWelcome(player: Player) {
        val firstTime = (ProfileCache[player.uniqueId]?.stats?.duelsPlayed ?: 0) == 0
        player.msg(
            if (firstTime) "guide.welcome-new" else "guide.welcome-back",
            "guide" to player.button("guide.button", "/duels help", "guide.button-hover"),
        )
    }

    private fun book(player: Player): Book {
        val thresholds = duelsConfig.thresholds.minimumElo
        val tiers = Component.join(JoinConfiguration.newlines(), Tier.ranked.reversed().map { tier ->
            val min = thresholds[tier]
            if (min != null) player.tr("guide.tier-entry", "tier" to tier.component(), "elo" to min)
            else player.tr("guide.tier-entry-lowest", "tier" to tier.component())
        })
        val pages = (1..PAGES).map { page ->
            player.tr(
                "guide.page-$page",
                "tiers" to tiers,
                "placements" to RatingRules.PLACEMENT_MATCHES,
                "slots" to ProfileCache.slotCount(player),
            )
        }
        return Book.book(player.tr("guide.title"), Component.text("Duels"), pages)
    }
}
