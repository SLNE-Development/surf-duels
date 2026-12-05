package dev.slne.surf.duels.paper.lobby

import dev.slne.surf.api.core.util.objectSetOf
import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.api.tier.Tier
import dev.slne.surf.duels.core.common.model.RatingRules
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.duelsConfig
import dev.slne.surf.duels.paper.menu.KitsHubMenu
import dev.slne.surf.duels.paper.menu.QueueMenu
import dev.slne.surf.duels.paper.menu.StatsMenu
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.util.*
import dev.slne.surf.npc.api.SurfNpcApi
import dev.slne.surf.npc.api.event.NpcInteractEvent
import dev.slne.surf.npc.api.npc.Npc
import dev.slne.surf.npc.api.npc.rotation.NpcRotationType
import dev.slne.surf.npc.api.npc.skin.NpcSkin
import dev.slne.surf.npc.api.npc.skin.NpcSkinPart
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Display
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

/**
 * The NPCs of the lobby, each on its own podium. Action NPCs open the menu a new player is looking for; info NPCs
 * explain one part of the mode in chat when clicked, so the whole mode can be learned in game.
 *
 * Name tags are text displays above the NPCs, one per language, each shown only to the players of that language.
 */
object LobbyNpcService : Listener {
    private const val PREFIX = "duels_"

    /** What an NPC does when clicked. The config key of an NPC is the [id]. */
    enum class Role(val id: String, val hand: Material?) {
        RANKED("ranked", Material.DIAMOND_SWORD),
        UNRANKED("unranked", Material.IRON_SWORD),
        KITS("kits", Material.CHEST),
        INFO("info", Material.KNOWLEDGE_BOOK),
        STATS("stats", Material.GOLDEN_HELMET),

        INFO_WELCOME("info_welcome", null),
        INFO_QUEUE("info_queue", Material.CLOCK),
        INFO_HIDDEN_ELO("info_hidden_elo", Material.ENDER_EYE),
        INFO_ELO("info_elo", Material.EXPERIENCE_BOTTLE),
        INFO_TIERS("info_tiers", Material.NETHERITE_HELMET),
        INFO_LEADERBOARDS("info_leaderboards", Material.GOLD_BLOCK),
        INFO_CHALLENGE("info_challenge", Material.WOODEN_SWORD),
        INFO_KIT_EDITOR("info_kit_editor", Material.CRAFTING_TABLE),
        INFO_KIT_SLOTS("info_kit_slots", Material.ENDER_CHEST),
        INFO_LAYOUTS("info_layouts", Material.ITEM_FRAME),
        INFO_ARENAS("info_arenas", Material.TNT),
        INFO_SPECTATE("info_spectate", Material.SPYGLASS),
        INFO_AFTER_MATCH("info_after_match", Material.TOTEM_OF_UNDYING),
        INFO_COMMANDS("info_commands", Material.COMMAND_BLOCK);

        /** The part of the translation keys, `npc.<key>.…`. */
        val key get() = id.replace('_', '-')
        val explains get() = id.startsWith("info_")

        companion object {
            fun of(id: String) = entries.firstOrNull { it.id == id }
        }
    }

    private class Spawned(val role: Role, val npc: Npc, val tags: Map<String, TextDisplay>)

    private val spawned = mutableListOf<Spawned>()
    private val tickets = ChunkTickets()

    /** Skins fetched by player name, so a respawn does not ask Mojang again. */
    private val fetchedSkins = mutableMapOf<String, NpcSkin>()

    fun spawnAll() {
        despawnAll()
        val pendingSkins = mutableListOf<Pair<Npc, String>>()
        for ((roleId, config) in duelsConfig.npcs) {
            val role = Role.of(roleId) ?: run {
                plugin.logger.warning("Unknown lobby NPC '$roleId' in the config, skipped")
                continue
            }
            val location = config.location.toLocation() ?: continue
            tickets.hold(location)
            val skinName = config.skinName.ifBlank { duelsConfig.lobby.npcSkin }.trim().lowercase()
            val skin = when {
                config.skinValue.isNotBlank() ->
                    NpcSkin("duels", config.skinValue, config.skinSignature, objectSetOf(*NpcSkinPart.entries.toTypedArray()))

                else -> fetchedSkins[skinName] ?: NpcSkin.empty()
            }

            val npc = runCatching {
                SurfNpcApi.getNpc(PREFIX + role.id)?.delete()
                SurfNpcApi.createNpc(
                    displayName = Component.empty(),
                    uniqueName = PREFIX + role.id,
                    type = EntityType.MANNEQUIN,
                    useTransparentBackground = true,
                    location = location,
                    rotationType = NpcRotationType.PER_PLAYER,
                    persistent = false,
                    skin = skin,
                )
            }.onFailure { plugin.logger.warning("Could not spawn NPC ${role.id}: ${it.message}") }.getOrNull() ?: continue

            role.hand?.let { npc.setEquipment(EquipmentSlot.HAND, ItemStack.of(it)) }
            spawned += Spawned(role, npc, spawnTags(role, location))
            if (config.skinValue.isBlank() && skinName.isNotEmpty() && skinName !in fetchedSkins) pendingSkins += npc to skinName
        }
        plugin.server.onlinePlayers.forEach { showTags(it) }
        if (pendingSkins.isNotEmpty()) applyFetchedSkins(pendingSkins)
    }

    /** Fetches the skins of [pending] by player name and puts them on the NPCs that are still spawned. */
    private fun applyFetchedSkins(pending: List<Pair<Npc, String>>) = plugin.launch {
        for (name in pending.map { it.second }.distinct()) {
            val skin = runCatching { SurfNpcApi.fetchSkin(name) }
                .onFailure { plugin.logger.warning("Could not fetch the NPC skin of '$name': ${it.message}") }
                .getOrNull() ?: continue
            fetchedSkins[name] = skin
            pending.filter { (npc, skinName) -> skinName == name && spawned.any { it.npc === npc } }
                .forEach { (npc, _) -> runCatching { npc.setSkinData(skin) } }
        }
    }

    private fun spawnTags(role: Role, location: Location): Map<String, TextDisplay> {
        val at = location.clone().add(0.0, 2.35, 0.0)
        return SurfTranslationsApi.languages.associateWith { language ->
            at.world.spawn(at, TextDisplay::class.java) { display ->
                display.text(
                    Component.join(
                        JoinConfiguration.newlines(),
                        tr(language, "npc.${role.key}.title"),
                        tr(language, "npc.${role.key}.hint"),
                        tr(language, if (role.explains) "npc.click-to-learn" else "npc.click-to-open"),
                    )
                )
                display.billboard = Display.Billboard.CENTER
                display.isPersistent = false
                display.isVisibleByDefault = false
                display.isShadowed = true
                display.viewRange = 0.5f
            }
        }
    }

    /** Shows [player] the name tags in their language. */
    fun showTags(player: Player) {
        val language = player.language()
        for (npc in spawned) {
            for ((tagLanguage, display) in npc.tags) {
                if (tagLanguage == language || (language !in npc.tags && tagLanguage == "de")) player.showEntity(plugin, display)
                else player.hideEntity(plugin, display)
            }
        }
    }

    fun despawnAll() {
        spawned.forEach { entry ->
            runCatching { entry.npc.delete() }
            entry.tags.values.forEach { it.remove() }
        }
        spawned.clear()
        tickets.releaseAll()
    }

    @EventHandler
    fun onInteract(event: NpcInteractEvent) {
        val name = event.npc.uniqueName
        if (!name.startsWith(PREFIX)) return
        val role = Role.of(name.removePrefix(PREFIX)) ?: return
        open(event.player, role)
    }

    fun open(player: Player, role: Role) {
        when (role) {
            Role.RANKED -> QueueMenu(MatchType.RANKED).open(player)
            Role.UNRANKED -> QueueMenu(MatchType.UNRANKED).open(player)
            Role.KITS -> KitsHubMenu().open(player)
            Role.INFO -> DuelsGuide.open(player)
            Role.STATS -> {
                val profile = ProfileCache[player.uniqueId]
                if (profile == null) player.msg("busy.self.loading") else StatsMenu(profile).open(player)
            }

            else -> explain(player, role)
        }
    }

    /** Sends the explanation of an info NPC. */
    fun explain(player: Player, role: Role) {
        player.playSound(player.location, Sound.ENTITY_VILLAGER_AMBIENT, 0.6f, 1.2f)
        player.msg(
            "npc.${role.key}.text",
            "tiers" to tierList(player),
            "placements" to RatingRules.PLACEMENT_MATCHES,
            "slots" to ProfileCache.slotCount(player),
            "default-slots" to duelsConfig.kits.defaultSlots,
            "challenge-seconds" to duelsConfig.challenge.expireSeconds,
            "rematch-seconds" to duelsConfig.match.rematchSeconds,
        )
    }

    private fun tierList(player: Player): Component {
        val thresholds = duelsConfig.thresholds.minimumElo
        return Component.join(JoinConfiguration.newlines(), Tier.ranked.reversed().map { tier ->
            val min = thresholds[tier]
            if (min != null) player.tr("npc.tier-entry", "tier" to tier.component(), "elo" to min)
            else player.tr("npc.tier-entry-lowest", "tier" to tier.component())
        })
    }
}
