package dev.slne.surf.duels.paper.lobby

import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import dev.slne.surf.duels.core.common.model.LeaderboardCategory
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.LeaderboardCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.util.language
import dev.slne.surf.duels.paper.util.tr
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay

/**
 * Top-10 holograms in the lobby, one text display per board and language; each player sees the one of their
 * language. Updated whenever the leaderboards are refreshed.
 */
object LeaderboardDisplayService {
    private class Board(val key: String, val displays: Map<String, TextDisplay>)

    private val boards = mutableListOf<Board>()
    private val tickets = ChunkTickets()

    fun spawnAll() {
        despawnAll()
        for (config in duelsConfig.leaderboards.displays) {
            val location = config.location.toLocation() ?: continue
            tickets.hold(location)
            val displays = SurfTranslationsApi.languages.associateWith {
                location.world.spawn(location, TextDisplay::class.java) { display ->
                    display.billboard = Display.Billboard.FIXED
                    display.setRotation(location.yaw, 0f)
                    display.isPersistent = false
                    display.isVisibleByDefault = false
                    display.lineWidth = 400
                    display.backgroundColor = org.bukkit.Color.fromARGB(96, 0, 0, 0)
                }
            }
            boards += Board(config.board.lowercase(), displays)
        }
        update()
        plugin.server.onlinePlayers.forEach { show(it) }
    }

    fun despawnAll() {
        boards.forEach { board -> board.displays.values.forEach { it.remove() } }
        boards.clear()
        tickets.releaseAll()
    }

    fun show(player: Player) {
        val language = player.language()
        for (board in boards) {
            for ((boardLanguage, display) in board.displays) {
                if (boardLanguage == language || (language !in board.displays && boardLanguage == "de")) player.showEntity(plugin, display)
                else player.hideEntity(plugin, display)
            }
        }
    }

    fun update() {
        for (board in boards) {
            for ((language, display) in board.displays) display.text(render(language, board.key))
        }
    }

    private fun render(language: String, key: String): Component {
        val size = duelsConfig.leaderboards.size
        val entries = LeaderboardCache.board(key)?.entries.orEmpty()
        val lines = mutableListOf(title(language, key))
        for (place in 1..size) {
            val entry = entries.getOrNull(place - 1)
            lines += tr(
                language, "leaderboard.entry",
                "place" to place,
                "player" to (entry?.name ?: duelsConfig.leaderboards.emptyName),
                "value" to (entry?.value?.toString() ?: duelsConfig.leaderboards.emptyValue),
            )
        }
        lines += tr(language, "leaderboard.footer")
        return Component.join(JoinConfiguration.newlines(), lines)
    }

    private fun title(language: String, key: String): Component {
        val category = LeaderboardCategory.entries.filter { !it.perMode }.firstOrNull { it.key == key }
        if (category != null) return tr(language, "leaderboard.title.${category.name.lowercase().replace('_', '-')}")
        val perMode = LeaderboardCategory.entries.filter { it.perMode }.firstOrNull { key.startsWith(it.key + "_") }
            ?: return tr(language, "leaderboard.title.unknown", "board" to key)
        val modeId = key.removePrefix(perMode.key + "_")
        val mode = DefinitionCache.mode(modeId)?.displayName ?: modeId
        return tr(language, "leaderboard.title.${perMode.name.lowercase().replace('_', '-')}", "mode" to mode)
    }
}
