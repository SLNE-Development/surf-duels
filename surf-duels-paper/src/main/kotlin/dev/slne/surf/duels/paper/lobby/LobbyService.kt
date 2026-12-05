package dev.slne.surf.duels.paper.lobby

import dev.slne.surf.api.paper.builder.buildItem
import dev.slne.surf.api.paper.builder.meta
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.kit.KitItems
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.queue.QueueService
import dev.slne.surf.duels.paper.util.lines
import dev.slne.surf.duels.paper.util.tr
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.*
import org.bukkit.entity.Player
import org.bukkit.generator.ChunkGenerator
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

/** The lobby hotbar items; each has an id in its persistent data. */
enum class LobbyItem(val slot: Int, val material: Material) {
    RANKED(0, Material.DIAMOND_SWORD),
    UNRANKED(1, Material.IRON_SWORD),
    KITS(4, Material.CHEST),
    GUIDE(6, Material.KNOWLEDGE_BOOK),
    STATS(7, Material.BOOK),
    LEAVE_QUEUE(8, Material.RED_DYE);

    val key get() = name.lowercase().replace('_', '-')

    companion object {
        val KEY = NamespacedKey("surf-duels", "lobby_item")

        fun of(item: ItemStack?): LobbyItem? {
            val id = item?.takeUnless { it.isEmpty }?.persistentDataContainer?.get(KEY, PersistentDataType.STRING)
            return entries.firstOrNull { it.name == id }
        }
    }
}

/** Generates nothing: the lobby is a floating island in an empty void world. */
class VoidGenerator : ChunkGenerator() {
    override fun shouldGenerateNoise() = false
    override fun shouldGenerateSurface() = false
    override fun shouldGenerateCaves() = false
    override fun shouldGenerateDecorations() = false
    override fun shouldGenerateMobs() = false
    override fun shouldGenerateStructures() = false
}

/**
 * The lobby. Its inventory only holds plugin items and is never saved: it is rebuilt on join, after the kit zone
 * and after every match, so no kit or creative item survives into the lobby, not even after a crash.
 */
object LobbyService {
    fun spawn() = duelsConfig.lobby.spawn.toLocation() ?: Bukkit.getWorlds().first().spawnLocation

    fun isLobbyWorld(player: Player) = player.world.name == duelsConfig.lobby.spawn.world

    /**
     * Loads the lobby world, creating it as an empty void world on the first start. The main world of the server is
     * used as it is.
     */
    fun ensureWorld(): World {
        val name = duelsConfig.lobby.spawn.world
        Bukkit.getWorld(name)?.let { return it }
        val world = WorldCreator(name)
            .generator(VoidGenerator())
            .environment(World.Environment.NORMAL)
            .generateStructures(false)
            .createWorld() ?: error("Could not create the lobby world $name")
        prepareWorld(world)
        return world
    }

    /** Lobby game rules: always day, no weather, no mobs. */
    fun prepareWorld(world: World) {
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false)
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false)
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false)
        world.setGameRule(GameRule.SPAWN_MONSTERS, false)
        world.setGameRule(GameRule.DO_FIRE_TICK, false)
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false)
        world.time = 6000
        world.setStorm(false)
        world.isThundering = false
    }

    /** Teleports [player] to the lobby and rebuilds their lobby state. */
    fun sendToLobby(player: Player) {
        player.teleportAsync(spawn()).thenRun {
            Bukkit.getScheduler().runTask(plugin, Runnable { if (player.isOnline) prepare(player) })
        }
    }

    /** Lobby state without teleporting. */
    fun prepare(player: Player) {
        player.gameMode = GameMode.ADVENTURE
        player.allowFlight = false
        player.isFlying = false
        KitItems.resetState(player)
        giveItems(player)
    }

    fun giveItems(player: Player) {
        val inventory = player.inventory
        inventory.clear()
        for (item in LobbyItem.entries) {
            if (item == LobbyItem.LEAVE_QUEUE && !QueueService.isQueued(player.uniqueId)) continue
            inventory.setItem(item.slot, item(player, item))
        }
        inventory.heldItemSlot = 0
    }

    private fun item(player: Player, id: LobbyItem) = buildItem(id.material) {
        meta {
            displayName(player.tr("lobby.item.${id.key}-name").decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE))
            lore(player.tr("lobby.item.${id.key}-lore").lines())
            persistentDataContainer.set(LobbyItem.KEY, PersistentDataType.STRING, id.name)
            setEnchantmentGlintOverride(false)
        }
    }
}
