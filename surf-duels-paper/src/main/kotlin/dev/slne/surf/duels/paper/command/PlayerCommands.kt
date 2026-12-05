package dev.slne.surf.duels.paper.command

import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.core.common.model.PlayerProfile
import dev.slne.surf.duels.core.common.service.DuelsPlayerDataService
import dev.slne.surf.duels.paper.arena.ArenaEditService
import dev.slne.surf.duels.paper.challenge.ChallengeService
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.kit.KitItems
import dev.slne.surf.duels.paper.kit.KitZoneService
import dev.slne.surf.duels.paper.lobby.DuelsGuide
import dev.slne.surf.duels.paper.lobby.LobbyService
import dev.slne.surf.duels.paper.lobby.PlayerStates
import dev.slne.surf.duels.paper.match.MatchKit
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.match.SnapshotStore
import dev.slne.surf.duels.paper.menu.*
import dev.slne.surf.duels.paper.permission.PermissionRegistry
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.queue.QueueService
import dev.slne.surf.duels.paper.util.msg
import org.bukkit.entity.Player
import java.util.*

private val modeSuggestions = ArgumentSuggestions.strings<org.bukkit.command.CommandSender> { _ ->
    DefinitionCache.playableModes().map { it.id }.toTypedArray()
}

/** `/duel <player>`, answering challenges, previews, inventories and rematches. */
fun duelCommand() = commandTree("duel") {
    withPermission(PermissionRegistry.COMMAND_DUEL)

    entitySelectorArgumentOnePlayer("player") {
        playerExecutor { player, args ->
            val target = args["player"] as Player
            if (ChallengeService.between(target.uniqueId, player.uniqueId) != null) {
                ChallengeService.accept(player, target)
                return@playerExecutor
            }
            if (!ChallengeService.canChallenge(player, target)) return@playerExecutor
            ChallengeKitMenu(target).open(player)
        }
    }
    literalArgument("accept") {
        entitySelectorArgumentOnePlayer("player") {
            playerExecutor { player, args ->
                val target = args["player"] as Player
                ChallengeService.accept(player, target)
            }
        }
    }
    literalArgument("deny") {
        entitySelectorArgumentOnePlayer("player") {
            playerExecutor { player, args ->
                val target = args["player"] as Player
                ChallengeService.deny(player, target)
            }
        }
    }
    literalArgument("preview") {
        uuidArgument("challenge") {
            playerExecutor { player, args ->
                val challenge: UUID by args
                val open = ChallengeService.byId(challenge)
                val kit = open?.settings?.kit as? MatchKit.Custom
                if (open == null || kit == null || open.to != player.uniqueId) {
                    player.msg("challenge.preview-expired")
                    return@playerExecutor
                }
                KitPreviewMenu(kit.displayName, KitItems.deserialize(kit.kit.items)).open(player)
            }
        }
    }
    literalArgument("inventory") {
        uuidArgument("snapshot") {
            playerExecutor { player, args ->
                val snapshot: UUID by args
                val stored = SnapshotStore[snapshot]
                if (stored == null) {
                    player.msg("command.snapshot-expired")
                    return@playerExecutor
                }
                SnapshotMenu(stored).open(player)
            }
        }
    }
    literalArgument("rematch") {
        uuidArgument("match") {
            playerExecutor { player, args ->
                val match: UUID by args
                ChallengeService.rematch(player, match)
            }
        }
    }
}

/** `/queue` opens the menu, `/queue <mode> [ranked|unranked]` joins directly, `/queue leave` leaves. */
fun queueCommand() = commandTree("queue") {
    withPermission(PermissionRegistry.COMMAND_QUEUE)

    playerExecutor { player, _ -> QueueMenu(MatchType.RANKED).open(player) }
    literalArgument("leave") {
        playerExecutor { player, _ ->
            if (!QueueService.isQueued(player.uniqueId)) player.msg("queue.not-queued")
            else QueueService.leave(player.uniqueId)
        }
    }
    stringArgument("mode") {
        replaceSuggestions(modeSuggestions)
        playerExecutor { player, args -> joinQueue(player, args["mode"] as String, MatchType.UNRANKED) }
        multiLiteralArgument("type", "ranked", "unranked") {
            playerExecutor { player, args ->
                val type = if (args["type"] == "ranked") MatchType.RANKED else MatchType.UNRANKED
                joinQueue(player, args["mode"] as String, type)
            }
        }
    }
}

private fun joinQueue(player: Player, modeId: String, type: MatchType) {
    val mode = DefinitionCache.mode(modeId.lowercase())
    if (mode == null) {
        player.msg("queue.unknown-mode", "mode" to modeId)
        return
    }
    if (PlayerStates.denyIfBusy(player, allowQueued = true)) return
    QueueService.join(player, mode, type)
}

/** `/leave`: whatever the player is doing, back to the lobby. */
fun leaveCommand() = commandTree("leave") {
    withAliases("forfeit", "spawn")
    withPermission(PermissionRegistry.COMMAND_LEAVE)

    playerExecutor { player, _ ->
        when {
            MatchService.isInMatch(player.uniqueId) -> MatchService.forfeit(player.uniqueId)
            MatchService.spectatedMatch(player.uniqueId) != null -> MatchService.removeSpectator(player)
            ArenaEditService.isEditing(player.uniqueId) -> plugin.launch { ArenaEditService.close(player, save = false) }
            QueueService.isQueued(player.uniqueId) -> QueueService.leave(player.uniqueId)
            else -> LobbyService.sendToLobby(player)
        }
    }
}

/** `/kit` opens the own kits, `/kit rename <slot> <name>` renames one. */
fun kitCommand() = commandTree("kit") {
    withAliases("kits")
    withPermission(PermissionRegistry.COMMAND_KIT)

    playerExecutor { player, _ -> KitSlotsMenu.open(player) }
    literalArgument("rename") {
        integerArgument("slot", 1) {
            greedyStringArgument("name") {
                playerExecutor { player, args ->
                    val slot: Int by args
                    val name: String by args
                    KitZoneService.rename(player, slot - 1, name)
                }
            }
        }
    }
    literalArgument("layouts") {
        playerExecutor { player, _ -> LayoutModesMenu().open(player) }
    }
}

/** `/spectate <player>` watches a running match. */
fun spectateCommand() = commandTree("spectate") {
    withAliases("spec")
    withPermission(PermissionRegistry.COMMAND_SPECTATE)

    entitySelectorArgumentOnePlayer("player") {
        playerExecutor { player, args ->
            val target = args["player"] as Player
            val match = MatchService.matchOf(target.uniqueId)
            if (match == null || !match.inArena) {
                player.msg("spectate.not-in-match", "player" to target.name)
                return@playerExecutor
            }
            if (ProfileCache[target.uniqueId]?.stats?.spectateEnabled == false && !player.hasPermission(PermissionRegistry.ADMIN_MATCH)) {
                player.msg("spectate.disabled", "player" to target.name)
                return@playerExecutor
            }
            if (PlayerStates.denyIfBusy(player)) return@playerExecutor
            if (MatchService.addSpectator(match, player)) {
                player.msg("spectate.started", "player" to target.name)
            } else {
                player.msg("spectate.not-in-match", "player" to target.name)
            }
        }
    }
}

/** `/duels`: guide, stats, history and settings. */
fun duelsCommand() = commandTree("duels") {
    withPermission(PermissionRegistry.COMMAND_STATS)

    playerExecutor { player, _ -> DuelsGuide.open(player) }
    literalArgument("help") {
        playerExecutor { player, _ -> DuelsGuide.open(player) }
    }
    literalArgument("stats") {
        playerExecutor { player, _ -> withProfile(player, player.name) { StatsMenu(it).open(player) } }
        stringArgument("name") {
            playerExecutor { player, args -> withProfile(player, args["name"] as String) { StatsMenu(it).open(player) } }
        }
    }
    literalArgument("history") {
        playerExecutor { player, _ -> HistoryMenu.open(player, player.uniqueId, player.name) }
        stringArgument("name") {
            playerExecutor { player, args ->
                withProfile(player, args["name"] as String) { HistoryMenu.open(player, it.stats.uuid, it.stats.name) }
            }
        }
    }
    literalArgument("toggle") {
        playerExecutor { player, _ -> toggle(player, spectate = false) }
        literalArgument("spectate") {
            playerExecutor { player, _ -> toggle(player, spectate = true) }
        }
    }
}

private fun withProfile(viewer: Player, name: String, action: (PlayerProfile) -> Unit) {
    plugin.server.getPlayerExact(name)?.let { online ->
        ProfileCache[online.uniqueId]?.let { action(it); return }
    }
    plugin.launch {
        val profile = runCatching { DuelsPlayerDataService.findProfile(name) }.getOrNull()
        if (profile == null) viewer.msg("command.player-unknown", "player" to name) else action(profile)
    }
}

private fun toggle(player: Player, spectate: Boolean) {
    val stats = ProfileCache[player.uniqueId]?.stats ?: run {
        player.msg("busy.self.loading")
        return
    }
    val challenges = if (spectate) stats.challengesEnabled else !stats.challengesEnabled
    val spectating = if (spectate) !stats.spectateEnabled else stats.spectateEnabled
    plugin.launch {
        runCatching { DuelsPlayerDataService.updateSettings(player.uniqueId, challenges, spectating) }.getOrElse {
            player.msg("command.settings-failed")
            return@launch
        }
        ProfileCache.update(player.uniqueId) { it.copy(stats = it.stats.copy(challengesEnabled = challenges, spectateEnabled = spectating)) }
        player.msg(
            when {
                spectate && spectating -> "command.toggle.spectate-on"
                spectate -> "command.toggle.spectate-off"
                challenges -> "command.toggle.challenges-on"
                else -> "command.toggle.challenges-off"
            }
        )
    }
}
