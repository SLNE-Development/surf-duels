package dev.slne.surf.duels.paper.blueprint

import dev.slne.surf.duels.paper.blueprint.arena.*
import dev.slne.surf.duels.paper.blueprint.lobby.DuelsLobbyBlueprint

/**
 * All built-in blueprints. New blueprints register here.
 */
object Blueprints {
    val arenas: List<ArenaBlueprint> = listOf(
        SnowArenaBlueprint,
        DesertArenaBlueprint,
        NetherArenaBlueprint,
        ForestArenaBlueprint,
        TempleArenaBlueprint,
        ColosseumArenaBlueprint,
        CrystalArenaBlueprint,
        SkyIslandsArenaBlueprint,
        EndArenaBlueprint,
    )

    val lobbies: List<LobbyBlueprint> = listOf(
        DuelsLobbyBlueprint,
    )

    fun arena(id: String) = arenas.firstOrNull { it.id == id }
    fun lobby(id: String) = lobbies.firstOrNull { it.id == id }
}
