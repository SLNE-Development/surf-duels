package dev.slne.surf.duels.paper.config

import dev.slne.surf.api.core.config.manager.SpongeConfigManager
import dev.slne.surf.api.core.config.surfConfigApi
import dev.slne.surf.duels.api.tier.Tier
import dev.slne.surf.duels.core.common.tier.TierThresholds
import org.bukkit.Bukkit
import org.bukkit.Location
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import java.nio.file.Path

@ConfigSerializable
data class DuelsConfig(
    val lobby: LobbyConfig = LobbyConfig(),
    val kitZone: KitZoneConfig = KitZoneConfig(),
    val kits: KitConfig = KitConfig(),
    val matchmaking: MatchmakingConfig = MatchmakingConfig(),
    val match: MatchConfig = MatchConfig(),
    val challenge: ChallengeConfig = ChallengeConfig(),
    /** Minimum elo per tier. LT3 is everything below LT2. */
    val tierThresholds: Map<Tier, Int> = TierThresholds.DEFAULT.minimumElo,
    val leaderboards: LeaderboardConfig = LeaderboardConfig(),
    /** Lobby NPCs by role (`ranked`, `unranked`, `kits`, `info`, `stats`). */
    val npcs: Map<String, NpcConfig> = emptyMap(),
) {
    val thresholds by lazy { TierThresholds(tierThresholds) }
}

@ConfigSerializable
data class ConfigLocation(
    val world: String = "world",
    val x: Double = 0.5,
    val y: Double = 100.0,
    val z: Double = 0.5,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
) {
    fun toLocation(): Location? = Bukkit.getWorld(world)?.let { Location(it, x, y, z, yaw, pitch) }

    companion object {
        fun of(location: Location) = ConfigLocation(
            location.world.name, location.x, location.y, location.z, location.yaw, location.pitch
        )
    }
}

/** The void world the lobby island is built in; created by the plugin if missing. */
const val DEFAULT_LOBBY_WORLD = "duels_lobby"

@ConfigSerializable
data class LobbyConfig(
    /** Players spawn here. Its world is the lobby world; a missing world is created as an empty void world. */
    val spawn: ConfigLocation = ConfigLocation(world = DEFAULT_LOBBY_WORLD, y = 101.0),
    /** Players below this height in the lobby are sent back to the spawn. */
    val voidY: Int = 0,
    /** The player whose skin the lobby NPCs wear, unless an NPC has its own skin. Empty shows the default skin. */
    val npcSkin: String = "Technoblade",
)

@ConfigSerializable
data class KitZoneConfig(
    val enabled: Boolean = true,
    val world: String = DEFAULT_LOBBY_WORLD,
    val minX: Int = 10,
    val minY: Int = 90,
    val minZ: Int = 10,
    val maxX: Int = 20,
    val maxY: Int = 110,
    val maxZ: Int = 20,
) {
    fun contains(location: Location) = location.world.name == world &&
            location.blockX in minX..maxX && location.blockY in minY..maxY && location.blockZ in minZ..maxZ
}

@ConfigSerializable
data class KitConfig(
    /** Kit slots without a `surf.duels.kits.slots.<n>` permission. */
    val defaultSlots: Int = 3,
    /** Highest slot count checked for the permission. */
    val maxSlots: Int = 54,
    /** Item types that may never be in a custom kit (Bukkit material names). */
    val blacklist: List<String> = listOf(
        "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK", "COMMAND_BLOCK_MINECART",
        "STRUCTURE_BLOCK", "STRUCTURE_VOID", "JIGSAW", "BARRIER", "LIGHT", "DEBUG_STICK", "KNOWLEDGE_BOOK",
        "BEDROCK", "END_PORTAL_FRAME", "SPAWNER", "TRIAL_SPAWNER", "VAULT", "PETRIFIED_OAK_SLAB",
        "REINFORCED_DEEPSLATE", "TEST_BLOCK", "TEST_INSTANCE_BLOCK",
    ),
    /** Item types whose name ends with one of these are blocked as well. */
    val blacklistSuffixes: List<String> = listOf("_SPAWN_EGG"),
)

@ConfigSerializable
data class MatchmakingConfig(
    val initialRange: Int = 50,
    val rangeGrowth: Int = 25,
    val rangeGrowthSeconds: Int = 5,
    val maxRankedRange: Int = 400,
    /** After this many seconds unranked matches anyone. */
    val unrankedUnlimitedAfterSeconds: Int = 60,
    val maxConcurrentMatches: Int = 40,
)

@ConfigSerializable
data class MatchConfig(
    val countdownSeconds: Int = 3,
    val endDelaySeconds: Int = 4,
    val snapshotRetentionMinutes: Int = 5,
    val rematchSeconds: Int = 30,
    val historyLimit: Int = 20,
)

@ConfigSerializable
data class ChallengeConfig(
    val expireSeconds: Int = 60,
)

@ConfigSerializable
data class LeaderboardConfig(
    val refreshSeconds: Int = 60,
    val size: Int = 10,
    /** Shown for empty leaderboard places. */
    val emptyName: String = "-",
    val emptyValue: String = "-",
    /** Leaderboard holograms in the lobby. */
    val displays: List<LeaderboardDisplayConfig> = emptyList(),
)

@ConfigSerializable
data class LeaderboardDisplayConfig(
    val location: ConfigLocation = ConfigLocation(),
    /** A leaderboard key as in the placeholders: `elo_global`, `elo_<mode>`, `wins`, `wins_<mode>`, `winstreak`, `best_winstreak`. */
    val board: String = "elo_global",
)

@ConfigSerializable
data class NpcConfig(
    val location: ConfigLocation = ConfigLocation(),
    /** Optional player whose skin this NPC wears; empty uses `lobby.npc-skin`. */
    val skinName: String = "",
    /** Optional Mojang skin texture value and signature; wins over [skinName] when set. */
    val skinValue: String = "",
    val skinSignature: String = "",
)

class DuelsConfigHolder(dataPath: Path) {
    private val configManager: SpongeConfigManager<DuelsConfig>

    init {
        surfConfigApi.createSpongeYmlConfig(DuelsConfig::class.java, dataPath, "config.yml")
        configManager = surfConfigApi.getSpongeConfigManagerForConfig(DuelsConfig::class.java)
        reload()
    }

    fun reload() {
        configManager.reloadFromFile()
    }

    val config get() = configManager.config

    /** Replaces the config and writes it to disk. */
    fun update(transform: (DuelsConfig) -> DuelsConfig) {
        configManager.config = transform(configManager.config)
        configManager.save()
    }
}
