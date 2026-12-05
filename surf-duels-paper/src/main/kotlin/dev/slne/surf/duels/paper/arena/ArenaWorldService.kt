package dev.slne.surf.duels.paper.arena

import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.duels.core.common.model.ArenaDefinition
import dev.slne.surf.duels.core.common.model.ArenaPosition
import dev.slne.surf.duels.core.common.model.ModeRules
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.polarpaper.api.SurfPolarPaperApi
import dev.slne.surf.polarpaper.api.world.StoredWorld
import dev.slne.surf.polarpaper.api.world.SurfWorld
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.bukkit.Difficulty
import org.bukkit.GameRule
import org.bukkit.Location
import org.bukkit.World
import java.util.*
import kotlin.time.Duration.Companion.minutes

/**
 * Arena worlds through surf-polar-paper. Templates are stored worlds of the game mode [GAME_MODE]; every round
 * plays in a temporary in-memory copy, which is discarded afterwards.
 */
object ArenaWorldService {
    const val GAME_MODE = "duels-arena"

    lateinit var api: SurfPolarPaperApi
        private set

    private data class CachedTemplate(val revision: Int, val world: StoredWorld)

    private val templates = mutableMapOf<String, CachedTemplate>()
    private val templateMutex = Mutex()
    private var watchdog: Job? = null

    fun init() {
        api = SurfPolarPaperApi.create(plugin) {
            gameMode(GAME_MODE) {
                version = 0
            }
            handlers {
                entities()
            }
        }
        startWatchdog()
    }

    suspend fun shutdown() {
        watchdog?.cancel()
        if (::api.isInitialized) {
            api.close()
        }
    }

    /** Loads a fresh copy of [arena] and prepares it for a round with [rules]. */
    suspend fun createInstance(arena: ArenaDefinition, rules: ModeRules): ArenaInstance {
        val template = template(arena)
        val world = api.createTemporaryWorld(GAME_MODE, template.polarBytes, template.worldVersion)
        configureMatchWorld(world.bukkitWorld, rules)
        return ArenaInstance(arena, world)
    }

    suspend fun release(instance: ArenaInstance) {
        runCatching { api.unloadWorld(instance.world, saveChanges = false) }
            .onFailure { plugin.logger.warning("Could not unload arena copy ${instance.world.name}: ${it.message}") }
    }

    private suspend fun template(arena: ArenaDefinition): StoredWorld = templateMutex.withLock {
        templates[arena.id]?.takeIf { it.revision == arena.templateRevision }?.let { return it.world }
        val stored = api.readWorld(arena.templateWorldUuid, GAME_MODE)
        templates[arena.id] = CachedTemplate(arena.templateRevision, stored)
        stored
    }

    fun invalidateTemplate(arenaId: String) {
        templates.remove(arenaId)
    }

    // region templates (admin)

    /** Creates a new empty stored template world, or one from [polarBytes]. */
    suspend fun createTemplate(polarBytes: ByteArray?): SurfWorld =
        api.createWorld(UUID.randomUUID(), GAME_MODE, polarBytes).also { configureEditWorld(it.bukkitWorld) }

    /** Loads the template of [arena] for editing, or returns it if already loaded. */
    suspend fun loadTemplate(arena: ArenaDefinition): SurfWorld =
        api.findWorld(arena.templateWorldUuid, GAME_MODE)
            ?: api.loadWorld(arena.templateWorldUuid, GAME_MODE).also { configureEditWorld(it.bukkitWorld) }

    fun findLoadedTemplate(arena: ArenaDefinition): SurfWorld? = api.findWorld(arena.templateWorldUuid, GAME_MODE)

    suspend fun saveTemplate(world: SurfWorld) = api.saveWorld(world)

    suspend fun unloadTemplate(world: SurfWorld) = api.unloadWorld(world, saveChanges = true)

    /** The stored Polar bytes of the template of [arena], for exports. */
    suspend fun exportTemplate(arena: ArenaDefinition): ByteArray? = api.readWorldBytes(arena.templateWorldUuid, GAME_MODE)

    suspend fun deleteTemplate(arena: ArenaDefinition) {
        val loaded = api.findWorld(arena.templateWorldUuid, GAME_MODE) ?: runCatching {
            api.loadWorld(arena.templateWorldUuid, GAME_MODE)
        }.getOrNull() ?: return
        api.deleteWorld(loaded)
        invalidateTemplate(arena.id)
    }

    // endregion

    private fun configureMatchWorld(world: World, rules: ModeRules) {
        world.difficulty = Difficulty.NORMAL
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false)
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false)
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false)
        world.setGameRule(GameRule.SPAWN_MONSTERS, false)
        world.setGameRule(GameRule.DO_PATROL_SPAWNING, false)
        world.setGameRule(GameRule.DO_TRADER_SPAWNING, false)
        world.setGameRule(GameRule.DO_WARDEN_SPAWNING, false)
        world.setGameRule(GameRule.DO_INSOMNIA, false)
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false)
        world.setGameRule(GameRule.DO_IMMEDIATE_RESPAWN, true)
        world.setGameRule(GameRule.KEEP_INVENTORY, true)
        world.setGameRule(GameRule.NATURAL_REGENERATION, rules.naturalRegeneration)
        world.time = 6000
        world.setStorm(false)
        world.isThundering = false
        world.isAutoSave = false
    }

    private fun configureEditWorld(world: World) {
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false)
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false)
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false)
        world.setGameRule(GameRule.SPAWN_MONSTERS, false)
        world.setGameRule(GameRule.DO_FIRE_TICK, false)
        world.time = 6000
    }

    /** Unloads arena copies that no running match uses anymore, as a safety net against leaks. */
    private fun startWatchdog() {
        watchdog = plugin.launch {
            while (isActive) {
                delay(1.minutes)
                val used = MatchService.activeWorldNames()
                api.loadedWorlds.toList()
                    .filter { it.temporary && it.name !in used && it.bukkitWorld.players.isEmpty() }
                    .forEach {
                        plugin.logger.warning("Unloading orphaned arena copy ${it.name}")
                        runCatching { api.unloadWorld(it, saveChanges = false) }
                    }
            }
        }
    }
}

/** A loaded arena copy for one round. */
class ArenaInstance(val definition: ArenaDefinition, val world: SurfWorld) {
    val bukkitWorld get() = world.bukkitWorld

    fun location(position: ArenaPosition): Location =
        Location(bukkitWorld, position.x, position.y, position.z, position.yaw, position.pitch)

    fun spawn(team: Int): Location = location(
        if (team == 0) definition.spawn1!! else definition.spawn2!!
    )

    fun spectatorSpawn(): Location = definition.spectatorSpawn?.let { location(it) } ?: spawn(0).clone().add(0.0, 5.0, 0.0)
}

fun Location.toArenaPosition() = ArenaPosition(x, y, z, yaw, pitch)
