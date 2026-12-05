package dev.slne.surf.duels.paper.challenge

import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.lobby.PlayerStates
import dev.slne.surf.duels.paper.match.MatchKit
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.match.MatchSettings
import dev.slne.surf.duels.paper.util.button
import dev.slne.surf.duels.paper.util.msg
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/** Challenges between two players. Never rated. */
object ChallengeService {
    data class Challenge(
        val id: UUID,
        val from: UUID,
        val to: UUID,
        val settings: MatchSettings,
        val expiresAt: Long,
    ) {
        val expired get() = System.currentTimeMillis() > expiresAt
    }

    private val challenges = ConcurrentHashMap<UUID, Challenge>()

    fun byId(id: UUID): Challenge? = challenges[id]?.takeUnless { it.expired }

    /** The open challenge from [from] to [to]. */
    fun between(from: UUID, to: UUID): Challenge? = challenges.values.firstOrNull { it.from == from && it.to == to && !it.expired }

    /** Checks whether [from] may challenge [to]; tells [from] why not. */
    fun canChallenge(from: Player, to: Player): Boolean {
        if (from == to) {
            from.msg("challenge.self")
            return false
        }
        if (PlayerStates.denyIfBusy(from)) return false
        if (PlayerStates.denyIfOtherBusy(from, to)) return false
        if (ProfileCache[to.uniqueId]?.stats?.challengesEnabled == false) {
            from.msg("challenge.disabled", "player" to to.name)
            return false
        }
        return true
    }

    fun send(from: Player, to: Player, settings: MatchSettings) {
        if (!canChallenge(from, to)) return
        cleanup()
        challenges.values.removeIf { it.from == from.uniqueId && it.to == to.uniqueId }

        val challenge = Challenge(
            id = UUID.randomUUID(),
            from = from.uniqueId,
            to = to.uniqueId,
            settings = settings.copy(type = MatchType.CHALLENGE),
            expiresAt = System.currentTimeMillis() + duelsConfig.challenge.expireSeconds * 1000L,
        )
        challenges[challenge.id] = challenge

        from.msg("challenge.sent", "player" to to.name, "kit" to settings.kit.displayName, "seconds" to duelsConfig.challenge.expireSeconds)

        val arena = settings.arenaId?.let { DefinitionCache.arena(it)?.displayName ?: it }
        to.msg(
            if (arena != null) "challenge.received-arena" else "challenge.received",
            "player" to from.name, "kit" to settings.kit.displayName, "rounds" to settings.roundsToWin, "arena" to arena,
        )
        val preview = if (settings.kit is MatchKit.Custom) {
            to.button("challenge.preview-button", "/duel preview ${challenge.id}", "challenge.preview-hover")
        } else Component.empty()
        to.msg(
            "challenge.buttons",
            "accept" to to.button("challenge.accept-button", "/duel accept ${from.name}", "challenge.accept-hover"),
            "deny" to to.button("challenge.deny-button", "/duel deny ${from.name}", "challenge.deny-hover"),
            "preview" to preview,
        )
    }

    fun accept(to: Player, from: Player) {
        val challenge = between(from.uniqueId, to.uniqueId)
        if (challenge == null) {
            to.msg("challenge.none", "player" to from.name)
            return
        }
        if (PlayerStates.denyIfBusy(to, allowQueued = true)) return
        if (PlayerStates.busyReason(from, allowQueued = true) != null) {
            to.msg("challenge.other-busy", "player" to from.name)
            return
        }

        challenges.remove(challenge.id)
        // A custom kit may have changed or been deleted since the challenge was sent
        val settings = refresh(challenge.settings) ?: run {
            to.msg("challenge.kit-gone-target")
            from.msg("challenge.kit-gone-sender")
            return
        }
        if (!MatchService.start(settings, from, to)) {
            to.msg("challenge.no-arena")
            from.msg("challenge.no-arena")
        }
    }

    fun deny(to: Player, from: Player) {
        val challenge = between(from.uniqueId, to.uniqueId)
        if (challenge == null) {
            to.msg("challenge.none", "player" to from.name)
            return
        }
        challenges.remove(challenge.id)
        to.msg("challenge.denied-target", "player" to from.name)
        from.msg("challenge.denied-sender", "player" to to.name)
    }

    /** Sends the rematch of [matchId] from [player] to their opponent. */
    fun rematch(player: Player, matchId: UUID) {
        val offer = MatchService.rematch(matchId)
        if (offer == null || player.uniqueId !in offer.players) {
            player.msg("rematch.expired")
            return
        }
        val opponent = offer.players.firstOrNull { it != player.uniqueId }?.let { Bukkit.getPlayer(it) }
        if (opponent == null) {
            player.msg("rematch.opponent-offline")
            return
        }
        // Accepting a pending rematch from the opponent starts it right away
        if (between(opponent.uniqueId, player.uniqueId) != null) {
            accept(player, opponent)
            return
        }
        send(player, opponent, offer.settings)
    }

    fun clear(player: UUID) {
        challenges.values.removeIf { it.from == player || it.to == player }
    }

    private fun refresh(settings: MatchSettings): MatchSettings? {
        val kit = settings.kit
        if (kit !is MatchKit.Custom) return settings
        val current = ProfileCache.kit(kit.kit.owner, kit.kit.slot) ?: return null
        if (current.updatedAt != kit.kit.updatedAt) return null
        return settings
    }

    private fun cleanup() {
        challenges.values.removeIf { it.expired }
    }
}
