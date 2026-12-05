package dev.slne.surf.duels.paper.data

import dev.slne.surf.duels.core.common.model.ArenaDefinition
import dev.slne.surf.duels.core.common.model.DuelMode
import dev.slne.surf.duels.core.common.model.ModeRules
import dev.slne.surf.duels.core.common.service.DuelsDefinitionService
import java.util.concurrent.ConcurrentHashMap

/** Modes and arenas, loaded on enable and kept in sync by the admin commands of this server. */
object DefinitionCache {
    private val modes = ConcurrentHashMap<String, DuelMode>()
    private val arenas = ConcurrentHashMap<String, ArenaDefinition>()

    suspend fun load() {
        val (loadedModes, loadedArenas) = DuelsDefinitionService.loadDefinitions()
        modes.clear()
        arenas.clear()
        loadedModes.forEach { modes[it.id] = it }
        loadedArenas.forEach { arenas[it.id] = it }
    }

    fun mode(id: String): DuelMode? = modes[id]
    fun arena(id: String): ArenaDefinition? = arenas[id]

    fun modes(): List<DuelMode> = modes.values.sortedBy { it.id }
    fun arenas(): List<ArenaDefinition> = arenas.values.sortedBy { it.id }

    fun playableModes() = modes().filter { it.playable }
    fun rankedModes() = playableModes().filter { it.rankedEnabled }
    fun unrankedModes() = playableModes().filter { it.unrankedEnabled }

    fun arenasFor(rules: ModeRules) = arenas().filter { it.playable && it.matches(rules) }

    suspend fun saveMode(mode: DuelMode) {
        DuelsDefinitionService.saveMode(mode)
        modes[mode.id] = mode
    }

    suspend fun deleteMode(id: String): Boolean {
        val deleted = DuelsDefinitionService.deleteMode(id)
        modes.remove(id)
        return deleted
    }

    suspend fun saveArena(arena: ArenaDefinition) {
        DuelsDefinitionService.saveArena(arena)
        arenas[arena.id] = arena
    }

    suspend fun deleteArena(id: String): Boolean {
        val deleted = DuelsDefinitionService.deleteArena(id)
        arenas.remove(id)
        return deleted
    }
}
