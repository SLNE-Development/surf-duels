package dev.slne.surf.duels.paper.command

import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.duels.core.common.model.*
import dev.slne.surf.duels.core.common.service.DuelsPlayerDataService
import dev.slne.surf.duels.paper.PaperBootstrap
import dev.slne.surf.duels.paper.arena.ArenaEditService
import dev.slne.surf.duels.paper.arena.ArenaWorldService
import dev.slne.surf.duels.paper.arena.toArenaPosition
import dev.slne.surf.duels.paper.blueprint.BlueprintBuilder
import dev.slne.surf.duels.paper.blueprint.Blueprints
import dev.slne.surf.duels.paper.config.ConfigLocation
import dev.slne.surf.duels.paper.config.KitZoneConfig
import dev.slne.surf.duels.paper.config.LeaderboardDisplayConfig
import dev.slne.surf.duels.paper.config.NpcConfig
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.LeaderboardCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.kit.KitItems
import dev.slne.surf.duels.paper.lobby.LeaderboardDisplayService
import dev.slne.surf.duels.paper.lobby.LobbyNpcService
import dev.slne.surf.duels.paper.lobby.LobbyService
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.permission.PermissionRegistry
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.util.msg
import dev.slne.surf.duels.paper.util.tr
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import java.util.*
import kotlin.io.path.createDirectories
import kotlin.io.path.writeBytes

private val allModes = ArgumentSuggestions.strings<CommandSender> { _ -> DefinitionCache.modes().map { it.id }.toTypedArray() }
private val allArenas = ArgumentSuggestions.strings<CommandSender> { _ -> DefinitionCache.arenas().map { it.id }.toTypedArray() }
private val arenaBlueprints = ArgumentSuggestions.strings<CommandSender> { _ -> (Blueprints.arenas.map { it.id } + "empty").toTypedArray() }
private val lobbyBlueprints = ArgumentSuggestions.strings<CommandSender> { _ -> Blueprints.lobbies.map { it.id }.toTypedArray() }
private val ruleNames = ArgumentSuggestions.strings<CommandSender> { _ -> ModeRules.RULE_NAMES.toTypedArray() }
private val npcRoles = ArgumentSuggestions.strings<CommandSender> { _ -> LobbyNpcService.Role.entries.map { it.id }.toTypedArray() }
private val boardKeys = ArgumentSuggestions.strings<CommandSender> { _ ->
    LeaderboardKey.all(DefinitionCache.modes().map { it.id }).map { it.placeholderKey }.toTypedArray()
}

/** `/duelsadmin`: modes, arenas, the lobby and moderation. */
fun adminCommand() = commandTree("duelsadmin") {
    withAliases("da")
    withPermission(PermissionRegistry.ADMIN)

    modeCommands()
    arenaCommands()
    lobbyCommands()

    literalArgument("reload") {
        withPermission(PermissionRegistry.ADMIN_RELOAD)
        anyExecutor { sender, _ ->
            PaperBootstrap.configHolder.reload()
            plugin.launch {
                DefinitionCache.load()
                LobbyNpcService.spawnAll()
                LeaderboardDisplayService.spawnAll()
                LeaderboardCache.refresh()
                sender.msg("admin.reloaded")
            }
        }
    }
    literalArgument("rating") {
        withPermission(PermissionRegistry.ADMIN_RATING)
        literalArgument("reset") {
            stringArgument("name") {
                anyExecutor { sender, args -> resetRating(sender, args["name"] as String, null) }
                stringArgument("mode") {
                    replaceSuggestions(allModes)
                    anyExecutor { sender, args -> resetRating(sender, args["name"] as String, args["mode"] as String) }
                }
            }
        }
    }
    literalArgument("match") {
        withPermission(PermissionRegistry.ADMIN_MATCH)
        literalArgument("end") {
            entitySelectorArgumentOnePlayer("player") {
                anyExecutor { sender, args ->
                    val target = args["player"] as Player
                    val match = MatchService.matchOf(target.uniqueId)
                    if (match == null) sender.msg("spectate.not-in-match", "player" to target.name)
                    else {
                        MatchService.cancel(match, "match.abort-reason.admin")
                        sender.msg("admin.match-ended")
                    }
                }
            }
        }
    }
}

private fun resetRating(sender: CommandSender, name: String, modeId: String?) {
    plugin.launch {
        val profile = runCatching { DuelsPlayerDataService.findProfile(name) }.getOrNull()
        if (profile == null) {
            sender.msg("command.player-unknown", "player" to name)
            return@launch
        }
        runCatching { DuelsPlayerDataService.resetRating(profile.stats.uuid, modeId) }.getOrElse {
            sender.msg("admin.failed", "error" to (it.message ?: "?"))
            return@launch
        }
        sender.msg("admin.rating-reset", "player" to profile.stats.name, "mode" to (modeId ?: "*"))
    }
}

// region modes

private fun CommandTree.modeCommands() = literalArgument("mode") {
    withPermission(PermissionRegistry.ADMIN_MODE)

    literalArgument("list") {
        anyExecutor { sender, _ ->
            val modes = DefinitionCache.modes()
            if (modes.isEmpty()) sender.msg("admin.mode.list-empty")
            modes.forEach {
                sender.msg(
                    "admin.mode.list-entry", "id" to it.id, "name" to it.displayName,
                    "state" to sender.stateKey(it.playable), "rules" to it.rules.toString(),
                )
            }
        }
    }
    literalArgument("create") {
        stringArgument("id") {
            anyExecutor { sender, args ->
                val id = (args["id"] as String).lowercase()
                if (!DuelMode.ID_PATTERN.matches(id)) return@anyExecutor sender.msg("admin.invalid-id")
                if (DefinitionCache.mode(id) != null) return@anyExecutor sender.msg("admin.mode.exists", "id" to id)
                saveMode(sender, DuelMode.create(id), "admin.mode.created")
            }
        }
    }
    modeAction("setkit") { player, mode ->
        if (player !is Player) return@modeAction null
        player.msg("admin.mode.kit-hint")
        mode.copy(
            kitItems = KitItems.capture(player),
            kitEffects = KitItems.captureEffects(player),
            kitRevision = mode.kitRevision + 1,
            iconMaterial = player.inventory.itemInMainHand.type.takeUnless { it.isAir }?.name ?: mode.iconMaterial,
        )
    }
    modeAction("enable") { _, mode -> mode.copy(enabled = true) }
    modeAction("disable") { _, mode -> mode.copy(enabled = false) }
    modeAction("icon") { player, mode ->
        val type = (player as? Player)?.inventory?.itemInMainHand?.type?.takeUnless { it.isAir } ?: return@modeAction null
        mode.copy(iconMaterial = type.name)
    }
    literalArgument("ranked") {
        stringArgument("id") {
            replaceSuggestions(allModes)
            booleanArgument("value") {
                anyExecutor { sender, args ->
                    val mode = findMode(sender, args["id"] as String) ?: return@anyExecutor
                    saveMode(sender, mode.copy(rankedEnabled = args["value"] as Boolean), "admin.mode.saved")
                }
            }
        }
    }
    literalArgument("unranked") {
        stringArgument("id") {
            replaceSuggestions(allModes)
            booleanArgument("value") {
                anyExecutor { sender, args ->
                    val mode = findMode(sender, args["id"] as String) ?: return@anyExecutor
                    saveMode(sender, mode.copy(unrankedEnabled = args["value"] as Boolean), "admin.mode.saved")
                }
            }
        }
    }
    literalArgument("name") {
        stringArgument("id") {
            replaceSuggestions(allModes)
            greedyStringArgument("name") {
                anyExecutor { sender, args ->
                    val mode = findMode(sender, args["id"] as String) ?: return@anyExecutor
                    saveMode(sender, mode.copy(displayName = (args["name"] as String).take(32)), "admin.mode.saved")
                }
            }
        }
    }
    literalArgument("rule") {
        stringArgument("id") {
            replaceSuggestions(allModes)
            stringArgument("rule") {
                replaceSuggestions(ruleNames)
                greedyStringArgument("value") {
                    anyExecutor { sender, args ->
                        val mode = findMode(sender, args["id"] as String) ?: return@anyExecutor
                        val rules = mode.rules.with(args["rule"] as String, args["value"] as String)
                            ?: return@anyExecutor sender.msg("admin.mode.invalid-rule", "rules" to ModeRules.RULE_NAMES.joinToString())
                        saveMode(sender, mode.copy(rules = rules), "admin.mode.saved")
                    }
                }
            }
        }
    }
    literalArgument("delete") {
        stringArgument("id") {
            replaceSuggestions(allModes)
            anyExecutor { sender, args ->
                val id = args["id"] as String
                plugin.launch {
                    if (DefinitionCache.deleteMode(id)) sender.msg("admin.mode.deleted", "id" to id)
                    else sender.msg("admin.mode.unknown", "id" to id)
                }
            }
        }
    }
}

private fun Argument<*>.modeAction(name: String, transform: (CommandSender, DuelMode) -> DuelMode?) = literalArgument(name) {
    stringArgument("id") {
        replaceSuggestions(allModes)
        anyExecutor { sender, args ->
            val mode = findMode(sender, args["id"] as String) ?: return@anyExecutor
            val updated = transform(sender, mode) ?: return@anyExecutor sender.msg("admin.player-only")
            saveMode(sender, updated, "admin.mode.saved")
        }
    }
}

private fun findMode(sender: CommandSender, id: String): DuelMode? =
    DefinitionCache.mode(id.lowercase()) ?: run { sender.msg("admin.mode.unknown", "id" to id); null }

private fun saveMode(sender: CommandSender, mode: DuelMode, key: String) {
    plugin.launch {
        runCatching { DefinitionCache.saveMode(mode) }.getOrElse {
            sender.msg("admin.failed", "error" to (it.message ?: "?"))
            return@launch
        }
        sender.msg(key, "id" to mode.id)
        if (!mode.playable) sender.msg("admin.mode.not-playable", "id" to mode.id)
    }
}

// endregion

// region arenas

private fun CommandTree.arenaCommands() = literalArgument("arena") {
    withPermission(PermissionRegistry.ADMIN_ARENA)

    literalArgument("list") {
        anyExecutor { sender, _ ->
            val arenas = DefinitionCache.arenas()
            if (arenas.isEmpty()) sender.msg("admin.arena.list-empty")
            arenas.forEach {
                sender.msg(
                    "admin.arena.list-entry", "id" to it.id, "name" to it.displayName,
                    "state" to sender.stateKey(it.playable), "tags" to it.tags.joinToString(),
                )
            }
        }
    }
    literalArgument("create") {
        stringArgument("id") {
            stringArgument("blueprint") {
                replaceSuggestions(arenaBlueprints)
                playerExecutor { player, args -> createArena(player, (args["id"] as String).lowercase(), args["blueprint"] as String) }
            }
        }
    }
    literalArgument("edit") {
        stringArgument("id") {
            replaceSuggestions(allArenas)
            playerExecutor { player, args ->
                val arena = DefinitionCache.arena((args["id"] as String).lowercase())
                    ?: return@playerExecutor player.msg("admin.arena.unknown", "id" to args["id"])
                plugin.launch {
                    ArenaEditService.start(player, arena)
                    player.msg("admin.arena.editing", "id" to arena.id)
                }
            }
        }
    }
    literalArgument("setspawn") {
        multiLiteralArgument("which", "1", "2", "spectator") {
            playerExecutor { player, args ->
                val position = player.location.toArenaPosition()
                editArena(player) { arena ->
                    when (args["which"]) {
                        "1" -> arena.copy(spawn1 = position)
                        "2" -> arena.copy(spawn2 = position)
                        else -> arena.copy(spectatorSpawn = position)
                    }
                }
            }
        }
    }
    literalArgument("pos1") { playerExecutor { player, _ -> setCorner(player, first = true) } }
    literalArgument("pos2") { playerExecutor { player, _ -> setCorner(player, first = false) } }
    literalArgument("miny") {
        integerArgument("y") {
            playerExecutor { player, args -> editArena(player) { it.copy(minY = args["y"] as Int) } }
        }
    }
    literalArgument("tags") {
        greedyStringArgument("tags") {
            playerExecutor { player, args ->
                val tags = (args["tags"] as String).split(',', ' ').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
                editArena(player) { it.copy(tags = tags) }
            }
        }
    }
    literalArgument("name") {
        greedyStringArgument("name") {
            playerExecutor { player, args -> editArena(player) { it.copy(displayName = (args["name"] as String).take(32)) } }
        }
    }
    literalArgument("save") {
        playerExecutor { player, _ ->
            plugin.launch {
                val saved = ArenaEditService.save(player) ?: return@launch player.msg("admin.arena.not-editing")
                player.msg("admin.arena.saved", "id" to saved.id, "revision" to saved.templateRevision)
            }
        }
    }
    literalArgument("close") {
        playerExecutor { player, _ ->
            plugin.launch {
                if (ArenaEditService.close(player, save = true)) player.msg("admin.arena.closed")
                else player.msg("admin.arena.not-editing")
            }
        }
    }
    arenaToggle("enable", true)
    arenaToggle("disable", false)
    literalArgument("delete") {
        stringArgument("id") {
            replaceSuggestions(allArenas)
            anyExecutor { sender, args ->
                val arena = DefinitionCache.arena((args["id"] as String).lowercase())
                    ?: return@anyExecutor sender.msg("admin.arena.unknown", "id" to args["id"])
                plugin.launch {
                    DefinitionCache.deleteArena(arena.id)
                    runCatching { ArenaWorldService.deleteTemplate(arena) }
                    sender.msg("admin.arena.deleted", "id" to arena.id)
                }
            }
        }
    }
    literalArgument("export") {
        stringArgument("id") {
            replaceSuggestions(allArenas)
            anyExecutor { sender, args ->
                val arena = DefinitionCache.arena((args["id"] as String).lowercase())
                    ?: return@anyExecutor sender.msg("admin.arena.unknown", "id" to args["id"])
                plugin.launch {
                    val bytes = runCatching { ArenaWorldService.exportTemplate(arena) }.getOrNull()
                        ?: return@launch sender.msg("admin.failed", "error" to "no template")
                    val folder = plugin.dataPath.resolve("exports").also { it.createDirectories() }
                    val file = folder.resolve("${arena.id}.polar")
                    file.writeBytes(bytes)
                    sender.msg("admin.arena.exported", "file" to file.toString())
                }
            }
        }
    }
}

private fun Argument<*>.arenaToggle(name: String, enabled: Boolean) = literalArgument(name) {
    stringArgument("id") {
        replaceSuggestions(allArenas)
        anyExecutor { sender, args ->
            val arena = DefinitionCache.arena((args["id"] as String).lowercase())
                ?: return@anyExecutor sender.msg("admin.arena.unknown", "id" to args["id"])
            if (enabled && !arena.complete) return@anyExecutor sender.msg("admin.arena.incomplete", "id" to arena.id)
            plugin.launch {
                DefinitionCache.saveArena(arena.copy(enabled = enabled))
                sender.msg("admin.arena.updated", "id" to arena.id)
            }
        }
    }
}

private fun editArena(player: Player, transform: (ArenaDefinition) -> ArenaDefinition) {
    val session = ArenaEditService.session(player.uniqueId) ?: return player.msg("admin.arena.not-editing")
    val arena = DefinitionCache.arena(session.arenaId) ?: return player.msg("admin.arena.not-editing")
    plugin.launch {
        DefinitionCache.saveArena(transform(arena))
        player.msg("admin.arena.updated", "id" to arena.id)
    }
}

private fun setCorner(player: Player, first: Boolean) {
    val session = ArenaEditService.session(player.uniqueId) ?: return player.msg("admin.arena.not-editing")
    if (first) session.pos1 = player.location else session.pos2 = player.location
    val a = session.pos1
    val b = session.pos2
    if (a == null || b == null) {
        player.msg("admin.arena.corner-set", "corner" to if (first) 1 else 2)
        return
    }
    editArena(player) { it.copy(bounds = ArenaBounds.of(a.blockX, a.blockY, a.blockZ, b.blockX, b.blockY, b.blockZ)) }
}

/** Creates an arena with a new template world, built from a blueprint or left empty for building by hand. */
private fun createArena(player: Player, id: String, blueprintId: String) {
    if (!ArenaDefinition.ID_PATTERN.matches(id)) return player.msg("admin.invalid-id")
    if (DefinitionCache.arena(id) != null) return player.msg("admin.arena.exists", "id" to id)
    val blueprint = if (blueprintId == "empty") null else Blueprints.arena(blueprintId)
        ?: return player.msg("admin.unknown-blueprint", "id" to blueprintId)

    plugin.launch {
        val world = runCatching { ArenaWorldService.createTemplate(null) }.getOrElse {
            player.msg("admin.failed", "error" to (it.message ?: "?"))
            return@launch
        }
        var arena = ArenaDefinition(
            id = id,
            displayName = blueprint?.displayName ?: id.replaceFirstChar { it.uppercase() },
            iconMaterial = blueprint?.iconMaterial ?: Material.GRASS_BLOCK.name,
            templateWorldUuid = world.uuid,
            spawn1 = null, spawn2 = null, spectatorSpawn = null, bounds = null,
            minY = 0, tags = blueprint?.tags ?: emptySet(), enabled = false, templateRevision = 1,
        )
        if (blueprint != null) {
            player.msg("admin.arena.building", "blueprint" to blueprint.id)
            val result = blueprint.build(BlueprintBuilder(world.bukkitWorld, 0, BlueprintBuilder.BASE_Y, 0, id.hashCode().toLong()))
            arena = arena.copy(
                spawn1 = result.spawn1, spawn2 = result.spawn2, spectatorSpawn = result.spectatorSpawn,
                bounds = result.bounds, minY = result.minY, enabled = true,
            )
        }
        ArenaWorldService.saveTemplate(world)
        DefinitionCache.saveArena(arena)
        ArenaWorldService.unloadTemplate(world)
        player.msg(if (blueprint != null) "admin.arena.created-blueprint" else "admin.arena.created-empty", "id" to id)
    }
}

// endregion

// region lobby

private fun CommandTree.lobbyCommands() = literalArgument("lobby") {
    withPermission(PermissionRegistry.ADMIN_LOBBY)

    literalArgument("build") {
        stringArgument("blueprint") {
            replaceSuggestions(lobbyBlueprints)
            playerExecutor { player, args -> buildLobby(player, args["blueprint"] as String) }
        }
    }
    literalArgument("tp") {
        playerExecutor { player, _ ->
            LobbyService.ensureWorld()
            player.teleportAsync(LobbyService.spawn())
        }
    }
    literalArgument("setspawn") {
        playerExecutor { player, _ ->
            PaperBootstrap.configHolder.update { it.copy(lobby = it.lobby.copy(spawn = ConfigLocation.of(player.location))) }
            player.msg("admin.lobby.updated")
        }
    }
    literalArgument("setnpc") {
        stringArgument("role") {
            replaceSuggestions(npcRoles)
            playerExecutor { player, args ->
                val role = args["role"] as String
                if (LobbyNpcService.Role.of(role) == null) return@playerExecutor player.msg("admin.lobby.unknown-role", "role" to role)
                PaperBootstrap.configHolder.update { config ->
                    val existing = config.npcs[role] ?: NpcConfig()
                    config.copy(npcs = config.npcs + (role to existing.copy(location = ConfigLocation.of(player.location))))
                }
                LobbyNpcService.spawnAll()
                player.msg("admin.lobby.updated")
            }
        }
    }
    literalArgument("removenpc") {
        stringArgument("role") {
            replaceSuggestions(npcRoles)
            playerExecutor { player, args ->
                PaperBootstrap.configHolder.update { it.copy(npcs = it.npcs - (args["role"] as String)) }
                LobbyNpcService.spawnAll()
                player.msg("admin.lobby.updated")
            }
        }
    }
    literalArgument("addboard") {
        stringArgument("board") {
            replaceSuggestions(boardKeys)
            playerExecutor { player, args ->
                val display = LeaderboardDisplayConfig(ConfigLocation.of(player.location), (args["board"] as String).lowercase())
                PaperBootstrap.configHolder.update { it.copy(leaderboards = it.leaderboards.copy(displays = it.leaderboards.displays + display)) }
                LeaderboardDisplayService.spawnAll()
                player.msg("admin.lobby.updated")
            }
        }
    }
    literalArgument("clearboards") {
        playerExecutor { player, _ ->
            PaperBootstrap.configHolder.update { it.copy(leaderboards = it.leaderboards.copy(displays = emptyList())) }
            LeaderboardDisplayService.spawnAll()
            player.msg("admin.lobby.updated")
        }
    }
    literalArgument("kitzone") {
        multiLiteralArgument("corner", "pos1", "pos2") {
            playerExecutor { player, args ->
                val location = player.location
                PaperBootstrap.configHolder.update { config ->
                    val zone = config.kitZone
                    val updated = if (args["corner"] == "pos1") {
                        zone.copy(world = location.world.name, minX = location.blockX, minY = location.blockY, minZ = location.blockZ)
                    } else {
                        zone.copy(world = location.world.name, maxX = location.blockX, maxY = location.blockY, maxZ = location.blockZ)
                    }
                    config.copy(kitZone = updated.normalized())
                }
                player.msg("admin.lobby.updated")
            }
        }
    }
}

private fun KitZoneConfig.normalized() = copy(
    minX = minOf(minX, maxX), maxX = maxOf(minX, maxX),
    minY = minOf(minY, maxY), maxY = maxOf(minY, maxY),
    minZ = minOf(minZ, maxZ), maxZ = maxOf(minZ, maxZ),
)

/** The boards the lobby's leaderboard walls show, in order. */
private val defaultBoards = listOf("elo_global", "wins", "winstreak", "best_winstreak")

/**
 * Builds the lobby island into the void lobby world (created if missing) around 0 / 100 / 0 and points the config
 * at it: spawn, kit zone, void height, NPCs and leaderboards.
 */
private fun buildLobby(player: Player, blueprintId: String) {
    val blueprint = Blueprints.lobby(blueprintId) ?: return player.msg("admin.unknown-blueprint", "id" to blueprintId)
    val world = LobbyService.ensureWorld()
    LobbyService.prepareWorld(world)
    player.msg("admin.lobby.building", "blueprint" to blueprint.id)

    val result = blueprint.build(BlueprintBuilder(world, 0, 100, 0, blueprint.id.hashCode().toLong()))
    fun ArenaPosition.toConfig() = ConfigLocation(world.name, x, y, z, yaw, pitch)

    PaperBootstrap.configHolder.update { config ->
        config.copy(
            lobby = config.lobby.copy(spawn = result.spawn.toConfig(), voidY = result.voidY),
            kitZone = config.kitZone.copy(
                world = world.name,
                minX = result.kitZone.minX, minY = result.kitZone.minY, minZ = result.kitZone.minZ,
                maxX = result.kitZone.maxX, maxY = result.kitZone.maxY, maxZ = result.kitZone.maxZ,
            ),
            npcs = result.npcSpots.mapValues { (role, position) ->
                (config.npcs[role] ?: NpcConfig()).copy(location = position.toConfig())
            },
            leaderboards = config.leaderboards.copy(displays = result.leaderboardSpots.mapIndexed { index, position ->
                LeaderboardDisplayConfig(position.toConfig(), defaultBoards[index % defaultBoards.size])
            }),
        )
    }
    world.setSpawnLocation(Location(world, result.spawn.x, result.spawn.y, result.spawn.z))
    LobbyNpcService.spawnAll()
    LeaderboardDisplayService.spawnAll()
    player.teleportAsync(LobbyService.spawn())
    player.msg("admin.lobby.built", "npcs" to result.npcSpots.size, "boards" to result.leaderboardSpots.size)
}

// endregion

private fun CommandSender.stateKey(playable: Boolean) = tr(if (playable) "admin.state-on" else "admin.state-off")
