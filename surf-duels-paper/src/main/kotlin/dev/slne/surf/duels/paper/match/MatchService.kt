package dev.slne.surf.duels.paper.match

import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.core.common.model.ArenaDefinition
import dev.slne.surf.duels.core.common.model.MatchOutcome
import dev.slne.surf.duels.core.common.model.MatchResult
import dev.slne.surf.duels.paper.arena.ArenaInstance
import dev.slne.surf.duels.paper.arena.ArenaWorldService
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.kit.KitItems
import dev.slne.surf.duels.paper.lobby.LobbyService
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.queue.QueueService
import dev.slne.surf.duels.paper.util.button
import dev.slne.surf.duels.paper.util.msg
import dev.slne.surf.duels.paper.util.signed
import dev.slne.surf.duels.paper.util.tr
import dev.slne.surf.duels.paper.util.typeName
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.title.Title
import org.bukkit.GameMode
import org.bukkit.Sound
import org.bukkit.World
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import java.time.Duration
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Runs matches: arena copies per round, kits, countdown, rounds, results. Everything runs on the main thread.
 */
object MatchService {
    private val matches = ConcurrentHashMap<UUID, Match>()
    private val byPlayer = ConcurrentHashMap<UUID, Match>()

    /** The last opponent per player, to avoid the same ranked pairing twice in a row. */
    private val lastOpponent = ConcurrentHashMap<UUID, UUID>()

    /** Rematch offers by match id. */
    private val rematches = ConcurrentHashMap<UUID, RematchOffer>()

    data class RematchOffer(val settings: MatchSettings, val players: List<UUID>, val expiresAt: Long)

    fun matchOf(player: UUID): Match? = byPlayer[player]
    fun isInMatch(player: UUID) = byPlayer.containsKey(player)
    fun matches(): Collection<Match> = matches.values
    fun activeCount() = matches.size
    fun lastOpponent(player: UUID) = lastOpponent[player]

    fun matchByWorld(world: World): Match? = matches.values.firstOrNull { it.instance?.bukkitWorld == world }

    fun activeWorldNames(): Set<String> = matches.values.mapNotNull { it.instance?.world?.name }.toSet()

    fun rematch(matchId: UUID): RematchOffer? = rematches[matchId]?.takeIf { it.expiresAt > System.currentTimeMillis() }

    /**
     * Starts a 1v1 match. Returns false if a player is busy or no arena fits; the caller tells the players.
     */
    fun start(settings: MatchSettings, first: Player, second: Player): Boolean {
        if (isInMatch(first.uniqueId) || isInMatch(second.uniqueId)) return false
        if (pickArena(settings) == null) return false

        val match = Match(
            id = UUID.randomUUID(),
            settings = settings,
            teams = listOf(MatchTeam(0, listOf(first.uniqueId)), MatchTeam(1, listOf(second.uniqueId))),
        )
        matches[match.id] = match
        match.players.forEach {
            byPlayer[it] = match
            QueueService.leave(it, silent = true)
        }
        if (settings.type == MatchType.RANKED) {
            lastOpponent[first.uniqueId] = second.uniqueId
            lastOpponent[second.uniqueId] = first.uniqueId
        }

        match.onlinePlayers().forEach { player ->
            val opponent = match.opponentsOf(player.uniqueId).joinToString { match.name(it) }
            player.msg(
                "match.found", "kit" to settings.kit.displayName, "opponent" to opponent,
                "type" to player.typeName(settings.type), "rounds" to settings.roundsToWin,
            )
        }

        match.job = plugin.launch { runRound(match) }
        return true
    }

    private fun pickArena(settings: MatchSettings): ArenaDefinition? {
        settings.arenaId?.let { id -> return DefinitionCache.arena(id)?.takeIf { it.playable } }
        return DefinitionCache.arenasFor(settings.rules).randomOrNull()
    }

    private suspend fun runRound(match: Match) {
        match.state = MatchState.PREPARING
        match.round++
        val arena = pickArena(match.settings)
        if (arena == null) {
            abort(match, "match.abort-reason.no-arena")
            return
        }

        val instance = runCatching { ArenaWorldService.createInstance(arena, match.settings.rules) }
            .onFailure { plugin.logger.severe("Could not load arena ${arena.id}: ${it.stackTraceToString()}") }
            .getOrNull()
        if (instance == null) {
            abort(match, "match.abort-reason.arena-failed")
            return
        }
        if (match.state == MatchState.ENDED) {
            ArenaWorldService.release(instance)
            return
        }

        val previous = match.instance
        match.arena = arena
        match.instance = instance
        match.placedBlocks.clear()
        match.alive.clear()
        match.alive.addAll(match.players)

        for (player in match.onlinePlayers()) {
            player.teleportAsync(instance.spawn(match.teamOf(player.uniqueId))).await()
            player.gameMode = GameMode.SURVIVAL
            giveKit(match, player)
        }
        for (spectator in match.onlineSpectators()) {
            spectator.teleportAsync(instance.spectatorSpawn()).await()
            spectator.gameMode = GameMode.SPECTATOR
        }
        previous?.let { ArenaWorldService.release(it) }

        if (match.state == MatchState.ENDED) return
        match.state = MatchState.COUNTDOWN
        for (second in duelsConfig.match.countdownSeconds downTo 1) {
            match.audience().forEach {
                it.showTitle(
                    Title.title(
                        Component.text(second, NamedTextColor.GOLD),
                        it.tr("match.countdown-subtitle", "round" to match.round, "arena" to arena.displayName),
                        Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(100))
                    )
                )
                it.playSound(it.location, Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f)
            }
            delay(1.seconds)
            if (match.state != MatchState.COUNTDOWN) return
        }

        match.state = MatchState.FIGHTING
        match.roundStartedAt = System.currentTimeMillis()
        match.audience().forEach {
            it.showTitle(Title.title(it.tr("match.fight-title"), Component.empty()))
            it.playSound(it.location, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f)
        }

        val round = match.round
        delay(match.settings.rules.roundTimeSeconds.seconds)
        if (match.state == MatchState.FIGHTING && match.round == round) {
            onTimeLimit(match)
        }
    }

    private fun giveKit(match: Match, player: Player) {
        when (val kit = match.settings.kit) {
            is MatchKit.Mode -> KitItems.giveMode(player, kit.mode, ProfileCache.layout(player.uniqueId, kit.mode))
            is MatchKit.Custom -> KitItems.give(player, KitItems.deserialize(kit.kit.items))
        }
    }

    /** The time ran out: the team with more health left wins the round, a tie replays it. */
    private fun onTimeLimit(match: Match) {
        val healthByTeam = match.teams.map { team ->
            team.players.filter { it in match.alive }.sumOf { uuid ->
                match.onlinePlayers().firstOrNull { it.uniqueId == uuid }?.health ?: 0.0
            }
        }
        val best = healthByTeam.max()
        val leaders = healthByTeam.indices.filter { healthByTeam[it] == best }
        match.audience().forEach { it.msg("match.time-up") }
        if (leaders.size == 1) {
            endRound(match, leaders.single())
        } else {
            match.audience().forEach { it.msg("match.tie") }
            match.state = MatchState.ROUND_END
            match.round--
            match.job = plugin.launch {
                delay(duelsConfig.match.endDelaySeconds.seconds)
                runRound(match)
            }
        }
    }

    /**
     * [player] died in [match]. Called from the cancelled death event, so the player is still alive in Bukkit's
     * eyes and becomes a spectator of the round.
     */
    fun onDeath(match: Match, player: Player, killer: Player?) {
        if (match.state != MatchState.FIGHTING || player.uniqueId !in match.alive) return
        match.alive.remove(player.uniqueId)
        match.snapshots[player.uniqueId] = PlayerSnapshot.of(player, health = 0.0)

        player.gameMode = GameMode.SPECTATOR
        player.health = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        player.fireTicks = 0
        player.activePotionEffects.forEach { player.removePotionEffect(it.type) }

        match.audience().forEach {
            if (killer != null && killer != player) {
                it.msg("match.killed", "player" to player.name, "killer" to killer.name, "health" to "%.1f".format(killer.health / 2))
            } else {
                it.msg("match.died", "player" to player.name)
            }
        }

        val teamsAlive = match.teams.filter { team -> team.players.any { it in match.alive } }
        if (teamsAlive.size <= 1) {
            endRound(match, teamsAlive.singleOrNull()?.index ?: match.opponentsOf(player.uniqueId).let { match.teamOf(it.first()) })
        }
    }

    private fun endRound(match: Match, winnerTeam: Int) {
        if (match.state != MatchState.FIGHTING) return
        match.state = MatchState.ROUND_END
        match.job?.cancel()
        match.roundWins[winnerTeam]++

        match.onlinePlayers().filter { it.uniqueId in match.alive }.forEach {
            match.snapshots[it.uniqueId] = PlayerSnapshot.of(it)
        }

        val winnerNames = match.teams[winnerTeam].players.joinToString { match.name(it) }
        val score = match.roundWins.joinToString(" : ")
        match.audience().forEach {
            it.showTitle(
                Title.title(
                    Component.text(winnerNames, NamedTextColor.GOLD),
                    it.tr("match.round-won-subtitle", "round" to match.round, "score" to score)
                )
            )
        }

        if (match.roundWins[winnerTeam] >= match.settings.roundsToWin) {
            finish(match, winnerTeam, forfeit = false)
        } else {
            match.job = plugin.launch {
                delay(duelsConfig.match.endDelaySeconds.seconds)
                if (match.state == MatchState.ROUND_END) runRound(match)
            }
        }
    }

    /** [player] left the match (disconnect, /leave): their team loses. */
    fun forfeit(player: UUID) {
        val match = byPlayer[player] ?: return
        if (match.state == MatchState.ENDED) return
        val winner = match.opponentsOf(player).firstOrNull()?.let { match.teamOf(it) } ?: return
        match.audience().filter { it.uniqueId != player }.forEach {
            it.msg("match.left", "player" to match.name(player))
        }
        match.alive.remove(player)
        finish(match, winner, forfeit = true)
    }

    /** Ends [match] without a result, e.g. by an admin. Nothing is booked. [reasonKey] is a translation key. */
    fun cancel(match: Match, reasonKey: String) {
        abort(match, reasonKey)
    }

    private fun abort(match: Match, reasonKey: String) {
        if (match.state == MatchState.ENDED) return
        match.state = MatchState.ENDED
        match.job?.cancel()
        match.audience().forEach { it.msg("match.aborted", "reason" to it.tr(reasonKey)) }
        cleanup(match)
    }

    private fun finish(match: Match, winnerTeam: Int, forfeit: Boolean) {
        if (match.state == MatchState.ENDED) return
        match.state = MatchState.ENDED
        match.job?.cancel()

        // Snapshot whoever is still standing
        match.onlinePlayers().filter { it.uniqueId in match.alive && it.uniqueId !in match.snapshots }.forEach {
            match.snapshots[it.uniqueId] = PlayerSnapshot.of(it)
        }
        match.snapshots.values.forEach { SnapshotStore.store(it) }

        val result = MatchResult(
            matchId = match.id,
            type = match.settings.type,
            modeId = match.settings.kit.mode.id,
            customKitName = (match.settings.kit as? MatchKit.Custom)?.kit?.name,
            arenaId = match.arena?.id ?: "-",
            startedAt = match.startedAt,
            endedAt = System.currentTimeMillis(),
            teams = match.teams.map { it.players },
            winnerTeam = winnerTeam,
            roundWins = match.roundWins.toList(),
            forfeit = forfeit,
        )

        rematches[match.id] = RematchOffer(
            match.settings.copy(type = MatchType.CHALLENGE),
            match.players,
            System.currentTimeMillis() + duelsConfig.match.rematchSeconds * 1000L
        )

        plugin.launch {
            val outcome = ResultOutbox.submit(result)
            announceResult(match, winnerTeam, forfeit, outcome)
            delay(duelsConfig.match.endDelaySeconds.seconds)
            cleanup(match)
        }
    }

    private fun announceResult(match: Match, winnerTeam: Int, forfeit: Boolean, outcome: MatchOutcome?) {
        outcome?.let { ProfileCache.apply(it) }
        val rated = match.settings.type == MatchType.RANKED
        val winnerNames = match.teams[winnerTeam].players.joinToString { match.name(it) }

        for (viewer in match.audience()) {
            viewer.msg(
                if (forfeit) "match.won-forfeit" else "match.won",
                "winner" to winnerNames, "score" to match.roundWins.joinToString(" : "),
            )

            for (uuid in match.players) {
                val snapshot = match.snapshots[uuid]
                val participant = outcome?.participants?.firstOrNull { it.uuid == uuid }
                val health = if (snapshot != null && snapshot.health > 0) {
                    viewer.tr("match.result.health", "health" to "%.1f".format(snapshot.health / 2))
                } else Component.empty()
                val elo = if (!rated) Component.empty() else {
                    val before = participant?.eloBefore
                    val after = participant?.eloAfter
                    when {
                        before == null || after == null -> viewer.tr("match.result.elo-pending")
                        after >= before -> viewer.tr("match.result.elo-gain", "elo" to after, "change" to (after - before).signed())
                        else -> viewer.tr("match.result.elo-loss", "elo" to after, "change" to (after - before).signed())
                    }
                }
                val inventory = if (snapshot != null) {
                    viewer.button("match.result.inventory-button", "/duel inventory ${snapshot.id}", "match.result.inventory-hover")
                } else Component.empty()
                viewer.msg("match.result.line", "player" to match.name(uuid), "health" to health, "elo" to elo, "inventory" to inventory)
            }

            if (viewer.uniqueId in match.players) {
                viewer.msg(
                    "match.result.rematch-line",
                    "rematch" to viewer.button("match.result.rematch-button", "/duel rematch ${match.id}", "match.result.rematch-hover"),
                )
            }
        }
    }

    /** Called when a queued result was booked later. */
    fun onLateBooking(outcome: MatchOutcome) {
        ProfileCache.apply(outcome)
        for (participant in outcome.participants) {
            val player = plugin.server.getPlayer(participant.uuid) ?: continue
            val before = participant.eloBefore ?: continue
            val after = participant.eloAfter ?: continue
            player.msg("match.late-booking", "elo" to after, "change" to (after - before).signed())
        }
    }

    private fun cleanup(match: Match) {
        matches.remove(match.id)
        match.players.forEach { byPlayer.remove(it, match) }
        val instance = match.instance
        match.instance = null

        for (player in match.onlinePlayers() + match.onlineSpectators()) {
            LobbyService.sendToLobby(player)
        }
        match.spectators.clear()

        if (instance != null) {
            plugin.launch {
                // Give the teleports a moment, a world with players cannot be unloaded
                delay(500.milliseconds)
                ArenaWorldService.release(instance)
            }
        }
    }

    // region spectators

    fun addSpectator(match: Match, spectator: Player): Boolean {
        val instance = match.instance ?: return false
        if (!match.inArena) return false
        match.spectators.add(spectator.uniqueId)
        KitItems.resetState(spectator)
        spectator.teleportAsync(instance.spectatorSpawn()).thenRun {
            plugin.server.scheduler.runTask(plugin, Runnable { spectator.gameMode = GameMode.SPECTATOR })
        }
        return true
    }

    fun removeSpectator(spectator: Player) {
        val match = spectatedMatch(spectator.uniqueId) ?: return
        match.spectators.remove(spectator.uniqueId)
        LobbyService.sendToLobby(spectator)
    }

    fun spectatedMatch(spectator: UUID): Match? = matches.values.firstOrNull { spectator in it.spectators }

    // endregion

    /** Server stop: matches end without a result, players go back to the lobby. */
    fun shutdown() {
        matches.values.toList().forEach { abort(it, "match.abort-reason.restart") }
    }

    fun instanceOf(match: Match): ArenaInstance? = match.instance
}
