package dev.slne.surf.duels.paper.lobby

import dev.slne.surf.duels.paper.arena.ArenaEditService
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.kit.KitZoneService
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.queue.QueueService
import dev.slne.surf.duels.paper.util.msg
import org.bukkit.entity.Player

/** Why a player cannot start something right now, as a translation key, or null if they are free in the lobby. */
object PlayerStates {
    fun busyReason(player: Player, allowQueued: Boolean = false): String? = when {
        !ProfileCache.isLoaded(player.uniqueId) -> "busy.self.loading"
        MatchService.isInMatch(player.uniqueId) -> "busy.self.match"
        MatchService.spectatedMatch(player.uniqueId) != null -> "busy.self.spectating"
        KitZoneService.isInZone(player.uniqueId) -> "busy.self.kit-editor"
        ArenaEditService.isEditing(player.uniqueId) -> "busy.self.arena-edit"
        !allowQueued && QueueService.isQueued(player.uniqueId) -> "busy.self.queue"
        else -> null
    }

    fun otherBusyReason(player: Player): String? = when {
        !ProfileCache.isLoaded(player.uniqueId) -> "busy.other.loading"
        MatchService.isInMatch(player.uniqueId) -> "busy.other.match"
        MatchService.spectatedMatch(player.uniqueId) != null -> "busy.other.spectating"
        KitZoneService.isInZone(player.uniqueId) -> "busy.other.kit-editor"
        ArenaEditService.isEditing(player.uniqueId) -> "busy.other.arena-edit"
        QueueService.isQueued(player.uniqueId) -> "busy.other.queue"
        else -> null
    }

    /** Tells [player] why they cannot act and returns true, or returns false if they are free. */
    fun denyIfBusy(player: Player, allowQueued: Boolean = false): Boolean {
        val reason = busyReason(player, allowQueued) ?: return false
        player.msg(reason)
        return true
    }

    /** Tells [viewer] why [other] cannot be challenged and returns true, or returns false if [other] is free. */
    fun denyIfOtherBusy(viewer: Player, other: Player): Boolean {
        val reason = otherBusyReason(other) ?: return false
        viewer.msg(reason, "player" to other.name)
        return true
    }
}
