package dev.slne.surf.duels.paper.blueprint

import dev.slne.surf.duels.core.common.model.ArenaBounds
import dev.slne.surf.duels.core.common.model.ArenaPosition
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.data.BlockData
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A procedurally built arena. `/duels arena create <id> <blueprint>` builds it into a fresh, empty template world
 * around the origin (0, [BlueprintBuilder.BASE_Y], 0) and takes spawns, bounds and tags from the result.
 *
 * Implementations only place blocks through [BlueprintBuilder]; they must stay inside the bounds they return
 * (decoration outside the playable bounds is fine, it just cannot be changed in matches).
 */
interface ArenaBlueprint {
    /** Lowercase id, used in the command. */
    val id: String
    val displayName: String

    /** Bukkit material name for menus. */
    val iconMaterial: String

    /** Arena tags, e.g. `sword`, `build`, `crystal`; modes pick arenas by these. */
    val tags: Set<String>

    fun build(builder: BlueprintBuilder): ArenaBlueprintResult
}

data class ArenaBlueprintResult(
    val spawn1: ArenaPosition,
    val spawn2: ArenaPosition,
    val spectatorSpawn: ArenaPosition,
    /** The playable region: blocks may change only inside it. */
    val bounds: ArenaBounds,
    /** Players below this height die. */
    val minY: Int,
)

/**
 * The duels lobby, built around the origin given by the admin (`/duels lobby build <blueprint>`). The result
 * updates the config: spawn, kit zone and void height.
 */
interface LobbyBlueprint {
    val id: String
    val displayName: String

    fun build(builder: BlueprintBuilder): LobbyBlueprintResult
}

data class LobbyBlueprintResult(
    /** Absolute, from [BlueprintBuilder.position]. */
    val spawn: ArenaPosition,
    /** The kit zone region, absolute, from [BlueprintBuilder.bounds]. */
    val kitZone: ArenaBounds,
    /** Players below this height (relative) go back to the spawn; absolute, use [BlueprintBuilder.absoluteY]. */
    val voidY: Int,
    /** Suggested spots for leaderboard holograms (absolute), shown to the admin after building. */
    val leaderboardSpots: List<ArenaPosition> = emptyList(),
    /**
     * Where the lobby NPCs stand (absolute, facing the players), by role: `ranked`, `unranked`, `kits`, `info`,
     * `stats`. Missing roles get no NPC.
     */
    val npcSpots: Map<String, ArenaPosition> = emptyMap(),
)

/**
 * Places blocks relative to an origin. All coordinates are relative to it, so a blueprint is built the same way
 * wherever it is placed. Large fills are fine: blueprints run once, when an admin creates an arena.
 */
class BlueprintBuilder(val world: World, val originX: Int, val originY: Int, val originZ: Int, seed: Long = 0) {
    val random = Random(seed)

    fun set(x: Int, y: Int, z: Int, material: Material) {
        world.getBlockAt(originX + x, originY + y, originZ + z).setType(material, false)
    }

    fun set(x: Int, y: Int, z: Int, data: BlockData) {
        world.getBlockAt(originX + x, originY + y, originZ + z).setBlockData(data, false)
    }

    /** Parses block data like `minecraft:oak_stairs[facing=north]`. */
    fun data(spec: String): BlockData = org.bukkit.Bukkit.createBlockData(spec)

    fun get(x: Int, y: Int, z: Int): Material = world.getBlockAt(originX + x, originY + y, originZ + z).type

    /** Fills the box between both corners (inclusive). */
    fun fill(x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int, material: Material) {
        for (x in minOf(x1, x2)..maxOf(x1, x2)) for (y in minOf(y1, y2)..maxOf(y1, y2)) for (z in minOf(z1, z2)..maxOf(z1, z2)) {
            set(x, y, z, material)
        }
    }

    /** Fills the box, picking each block from [palette]. */
    fun fillMixed(x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int, palette: List<Material>) {
        for (x in minOf(x1, x2)..maxOf(x1, x2)) for (y in minOf(y1, y2)..maxOf(y1, y2)) for (z in minOf(z1, z2)..maxOf(z1, z2)) {
            set(x, y, z, palette[random.nextInt(palette.size)])
        }
    }

    /** The walls of the box, without floor and ceiling. */
    fun walls(x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int, material: Material) {
        fill(x1, y1, z1, x2, y2, z1, material)
        fill(x1, y1, z2, x2, y2, z2, material)
        fill(x1, y1, z1, x1, y2, z2, material)
        fill(x2, y1, z1, x2, y2, z2, material)
    }

    /** A filled horizontal disc. */
    fun disc(cx: Int, y: Int, cz: Int, radius: Double, material: Material) {
        val r = radius.toInt() + 1
        for (x in -r..r) for (z in -r..r) if (x * x + z * z <= radius * radius) set(cx + x, y, cz + z, material)
    }

    /** A vertical cylinder, filled or only its wall. */
    fun cylinder(cx: Int, y1: Int, cz: Int, radius: Double, height: Int, material: Material, hollow: Boolean = false) {
        val r = radius.toInt() + 1
        for (x in -r..r) for (z in -r..r) {
            val distance = sqrt((x * x + z * z).toDouble())
            if (distance > radius) continue
            if (hollow && distance < radius - 1) continue
            for (y in y1 until y1 + height) set(cx + x, y, cz + z, material)
        }
    }

    /** A sphere, filled or only its shell. */
    fun sphere(cx: Int, cy: Int, cz: Int, radius: Double, material: Material, hollow: Boolean = false) {
        val r = radius.toInt() + 1
        for (x in -r..r) for (y in -r..r) for (z in -r..r) {
            val distance = sqrt((x * x + y * y + z * z).toDouble())
            if (distance > radius) continue
            if (hollow && distance < radius - 1) continue
            set(cx + x, cy + y, cz + z, material)
        }
    }

    /** A position relative to the origin, looking at [lookAtX]/[lookAtZ]. */
    fun position(x: Double, y: Double, z: Double, lookAtX: Double = 0.0, lookAtZ: Double = 0.0): ArenaPosition {
        val yaw = Math.toDegrees(kotlin.math.atan2(-(lookAtX - x), lookAtZ - z)).toFloat()
        return ArenaPosition(originX + x, originY + y, originZ + z, yaw, 0f)
    }

    /** Bounds relative to the origin, in absolute coordinates. */
    fun bounds(x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int) =
        ArenaBounds.of(originX + x1, originY + y1, originZ + z1, originX + x2, originY + y2, originZ + z2)

    fun absoluteY(y: Int) = originY + y

    fun location(position: ArenaPosition) = Location(world, position.x, position.y, position.z, position.yaw, position.pitch)

    companion object {
        /** Arena templates are built around (0, BASE_Y, 0). */
        const val BASE_Y = 64
    }
}
