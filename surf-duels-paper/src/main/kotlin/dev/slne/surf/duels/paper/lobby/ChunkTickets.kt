package dev.slne.surf.duels.paper.lobby

import dev.slne.surf.duels.paper.plugin
import org.bukkit.Chunk
import org.bukkit.Location

/**
 * Keeps the chunks of lobby displays loaded. The name tags and leaderboards are non-persistent text displays, and
 * Paper removes those as soon as their chunk unloads, e.g. right after a restart while nobody is in the lobby.
 */
internal class ChunkTickets {
    private val chunks = mutableSetOf<Chunk>()

    fun hold(location: Location) {
        val chunk = location.chunk
        if (chunks.add(chunk)) chunk.addPluginChunkTicket(plugin)
    }

    fun releaseAll() {
        chunks.forEach { it.removePluginChunkTicket(plugin) }
        chunks.clear()
    }
}
