package dev.slne.surf.duels.paper.arena

import dev.slne.surf.duels.core.common.model.ArenaDefinition
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.lobby.LobbyService
import dev.slne.surf.duels.paper.queue.QueueService
import dev.slne.surf.polarpaper.api.world.SurfWorld
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.entity.Player
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Admins editing an arena template. The template world is loaded from Polar, the admin builds in it in creative mode
 * and saves it back; every save raises the arena's template revision so new matches use the new version.
 */
object ArenaEditService {
    class Session(val arenaId: String, val world: SurfWorld, var pos1: Location? = null, var pos2: Location? = null)

    private val sessions = ConcurrentHashMap<UUID, Session>()

    fun isEditing(player: UUID) = sessions.containsKey(player)
    fun session(player: UUID): Session? = sessions[player]
    fun forget(player: UUID) {
        sessions.remove(player)
    }

    /** Loads (or reuses) the template of [arena] and puts [player] into it. */
    suspend fun start(player: Player, arena: ArenaDefinition): Session {
        sessions[player.uniqueId]?.let { return it }
        QueueService.leave(player.uniqueId, silent = true)
        val world = ArenaWorldService.findLoadedTemplate(arena) ?: ArenaWorldService.loadTemplate(arena)
        val session = Session(arena.id, world)
        sessions[player.uniqueId] = session

        val target = arena.spawn1?.let { Location(world.bukkitWorld, it.x, it.y, it.z, it.yaw, it.pitch) }
            ?: world.bukkitWorld.spawnLocation
        player.teleportAsync(target)
        player.gameMode = GameMode.CREATIVE
        return session
    }

    /** Saves the template world and raises the revision of the arena. */
    suspend fun save(player: Player): ArenaDefinition? {
        val session = sessions[player.uniqueId] ?: return null
        ArenaWorldService.saveTemplate(session.world)
        val arena = DefinitionCache.arena(session.arenaId) ?: return null
        val updated = arena.copy(templateRevision = arena.templateRevision + 1)
        DefinitionCache.saveArena(updated)
        ArenaWorldService.invalidateTemplate(arena.id)
        return updated
    }

    /** Leaves the editor; the template is unloaded once nobody else edits it. */
    suspend fun close(player: Player, save: Boolean): Boolean {
        val session = sessions[player.uniqueId] ?: return false
        if (save) save(player)
        sessions.remove(player.uniqueId)
        LobbyService.sendToLobby(player)
        if (sessions.values.none { it.world == session.world }) {
            ArenaWorldService.unloadTemplate(session.world)
        }
        return true
    }
}
