package dev.slne.surf.duels.paper.blueprint.arena

import dev.slne.surf.duels.paper.blueprint.ArenaBlueprint
import dev.slne.surf.duels.paper.blueprint.ArenaBlueprintResult
import dev.slne.surf.duels.paper.blueprint.BlueprintBuilder
import org.bukkit.Material
import org.bukkit.Material.*
import org.bukkit.block.data.BlockData
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Wald-Arena: a mossy forest clearing of 61x61 blocks. Grass, moss and podzol lie on a thick dirt and stone floor;
 * fallen logs, mossy boulders, azalea bushes and a few birches give cover. Outside the bounds the ground rises to a
 * wooded bank with oak and birch trees and lantern posts.
 *
 * Everything is generated for the north half (z <= 0) and mirrored onto the south half, so both spawns face the
 * same terrain.
 */
object ForestArenaBlueprint : ArenaBlueprint {
    override val id = "forest"
    override val displayName = "Wald-Arena"
    override val iconMaterial = "OAK_SAPLING"
    override val tags = setOf("sword", "build")

    private const val HALF = 30
    private const val FLOOR_BOTTOM = -6
    private const val BOUNDS_TOP = 30
    private const val RIM_OUTER = 44
    private const val SPAWN_Z = 22
    private const val LEDGE_TOP = 11

    private val deepStone = listOf(STONE, STONE, STONE, ANDESITE, TUFF, COBBLESTONE)
    private val soil = listOf(DIRT, DIRT, DIRT, ROOTED_DIRT, COARSE_DIRT)
    private val rockBlocks = listOf(MOSSY_COBBLESTONE, MOSSY_COBBLESTONE, STONE, ANDESITE, COBBLESTONE, TUFF)
    private val flowers = listOf(DANDELION, POPPY, AZURE_BLUET, OXEYE_DAISY, CORNFLOWER, LILY_OF_THE_VALLEY)

    override fun build(builder: BlueprintBuilder): ArenaBlueprintResult {
        val ground = Waves(builder.random)
        val rim = Waves(builder.random)

        buildFloor(builder, ground)
        buildRim(builder, ground, rim)
        buildFloorLights(builder)
        buildCover(builder)
        buildRimTrees(builder, rim)
        buildRimLanterns(builder, rim)
        buildSpectatorLedge(builder)

        return ArenaBlueprintResult(
            spawn1 = builder.position(0.5, 1.0, -SPAWN_Z + 0.5, 0.5, SPAWN_Z + 0.5),
            spawn2 = builder.position(0.5, 1.0, SPAWN_Z + 0.5, 0.5, -SPAWN_Z + 0.5),
            spectatorSpawn = builder.position(37.5, LEDGE_TOP + 1.0, 0.5, 0.5, 0.5),
            bounds = builder.bounds(-HALF, FLOOR_BOTTOM, -HALF, HALF, BOUNDS_TOP, HALF),
            minY = builder.absoluteY(-10),
        )
    }

    /** Stone base, two dirt layers and a patchy grass/moss/podzol surface with plants. */
    private fun buildFloor(b: BlueprintBuilder, ground: Waves) {
        for (x in -HALF..HALF) for (z in -HALF..0) {
            for (y in FLOOR_BOTTOM..-3) b.mirror(x, y, z, deepStone.pick(b.random))
            for (y in -2..-1) b.mirror(x, y, z, soil.pick(b.random))
            val surface = surfaceAt(ground.at(x, z) + b.random.nextDouble(-0.12, 0.12), b.random)
            b.mirror(x, 0, z, surface)
            plantFor(surface, b.random)?.let { b.mirror(x, 1, z, it) }
        }
    }

    /** A bank that rises outside the bounds, partly rocky, covered like the floor. */
    private fun buildRim(b: BlueprintBuilder, ground: Waves, rim: Waves) {
        for (x in -RIM_OUTER..RIM_OUTER) for (z in -RIM_OUTER..0) {
            if (max(abs(x), abs(z)) <= HALF) continue
            val top = rimHeight(x, z, rim)
            val rocky = ground.at(x + 11, z - 7) > 0.8
            for (y in FLOOR_BOTTOM until top) {
                val block = if (y >= top - 2 && !rocky) soil.pick(b.random) else deepStone.pick(b.random)
                b.mirror(x, y, z, block)
            }
            val surface = if (rocky) rockBlocks.pick(b.random) else surfaceAt(ground.at(x, z), b.random)
            b.mirror(x, top, z, surface)
            val tallGrass = surface == GRASS_BLOCK && b.random.nextDouble() < 0.06
            if (tallGrass) {
                b.mirror(x, top + 1, z, b.data("minecraft:tall_grass[half=lower]"))
                b.mirror(x, top + 2, z, b.data("minecraft:tall_grass[half=upper]"))
            } else {
                plantFor(surface, b.random)?.let { b.mirror(x, top + 1, z, it) }
            }
        }
    }

    /** Shroomlights flush with the floor, hidden under moss carpet. */
    private fun buildFloorLights(b: BlueprintBuilder) {
        for (x in -28..28 step 7) for (z in -28..0 step 7) {
            b.mirror(x, 0, z, SHROOMLIGHT)
            b.mirror(x, 1, z, MOSS_CARPET)
        }
    }

    /** Fixed fallen logs and a central boulder, plus seeded rocks, bushes and birches. */
    private fun buildCover(b: BlueprintBuilder) {
        val occupied = mutableListOf(
            Spot(0, -SPAWN_Z, 4), // keep the spawn clear
            Spot(0, 0, 3),
            Spot(-12, -11, 4),
            Spot(11, -14, 4),
            Spot(-6, -6, 2),
            Spot(6, -6, 2),
        )

        boulder(b, 0, 0, 3.0)
        fallenLog(b, -15, -11, 7, alongX = true, wood = "oak")
        b.mirror(-16, 1, -11, OAK_LOG)
        b.mirror(-16, 2, -11, OAK_LOG)
        b.mirror(-16, 3, -11, MOSS_CARPET)
        fallenLog(b, 11, -17, 6, alongX = false, wood = "oak")
        fallenLog(b, -8, -6, 4, alongX = true, wood = "birch")
        fallenLog(b, 5, -6, 4, alongX = true, wood = "birch")

        repeat(3) {
            val radius = b.random.nextDouble(1.5, 2.3)
            freeSpot(b, occupied, radius.toInt() + 1, 25)?.let { (x, z) -> boulder(b, x, z, radius) }
        }
        repeat(3) {
            freeSpot(b, occupied, 2, 26)?.let { (x, z) -> bush(b, x, z) }
        }
        repeat(2) {
            freeSpot(b, occupied, 3, 24)?.let { (x, z) -> tree(b, x, 1, z, birch = true, height = b.random.nextInt(5, 7)) }
        }
    }

    /** Oak and birch trees on the bank, outside the bounds. */
    private fun buildRimTrees(b: BlueprintBuilder, rim: Waves) {
        val placed = mutableListOf<Spot>()
        var attempts = 0
        while (placed.size < 22 && attempts++ < 600) {
            val x = b.random.nextInt(-RIM_OUTER + 3, RIM_OUTER - 2)
            val z = b.random.nextInt(-RIM_OUTER + 3, -3)
            val distance = max(abs(x), abs(z))
            if (distance < HALF + 4 || distance > RIM_OUTER - 3) continue
            if (x >= HALF + 2 && z >= -7) continue // spectator ledge
            if (placed.any { it.near(x, z, 2) }) continue
            placed += Spot(x, z, 2)
            tree(b, x, rimHeight(x, z, rim) + 1, z, birch = b.random.nextDouble() < 0.4, height = b.random.nextInt(5, 8))
        }
    }

    /** Oak fence posts with lanterns along the inner edge of the bank. */
    private fun buildRimLanterns(b: BlueprintBuilder, rim: Waves) {
        val posts = (-30..30 step 10).map { it to -(HALF + 2) } + (-30..0 step 10).flatMap { listOf(HALF + 2 to it, -(HALF + 2) to it) }
        for ((x, z) in posts) {
            val base = rimHeight(x, z, rim) + 1
            b.mirror(x, base, z, OAK_FENCE)
            b.mirror(x, base + 1, z, OAK_FENCE)
            b.mirror(x, base + 2, z, LANTERN)
        }
    }

    /** A rocky outcrop on the east bank for spectators. */
    private fun buildSpectatorLedge(b: BlueprintBuilder) {
        for (x in 35..40) for (z in -3..0) {
            for (y in FLOOR_BOTTOM until LEDGE_TOP) b.mirror(x, y, z, rockBlocks.pick(b.random))
            b.mirror(x, LEDGE_TOP, z, MOSS_BLOCK)
        }
        b.mirror(35, LEDGE_TOP + 1, -3, LANTERN)
        b.mirror(40, LEDGE_TOP + 1, -3, LANTERN)
    }

    private fun rimHeight(x: Int, z: Int, rim: Waves): Int {
        val distance = max(abs(x), abs(z)) - HALF
        return (distance * 0.8 + rim.at(x, z) * 1.6 + 0.5).roundToInt().coerceIn(1, 13)
    }

    private fun surfaceAt(noise: Double, random: Random): Material = when {
        noise < -0.45 -> PODZOL
        noise < -0.05 -> GRASS_BLOCK
        noise < 0.35 -> MOSS_BLOCK
        random.nextDouble() < 0.12 -> COARSE_DIRT
        else -> GRASS_BLOCK
    }

    private fun plantFor(surface: Material, random: Random): Material? {
        val roll = random.nextDouble()
        return when (surface) {
            GRASS_BLOCK -> when {
                roll < 0.22 -> SHORT_GRASS
                roll < 0.26 -> FERN
                roll < 0.29 -> flowers.pick(random)
                else -> null
            }

            MOSS_BLOCK -> when {
                roll < 0.25 -> MOSS_CARPET
                roll < 0.30 -> SHORT_GRASS
                else -> null
            }

            PODZOL -> when {
                roll < 0.12 -> FERN
                roll < 0.30 -> LEAF_LITTER
                roll < 0.33 -> BUSH
                else -> null
            }

            else -> null
        }
    }

    /** A half-buried, slightly flattened rock with moss on top. */
    private fun boulder(b: BlueprintBuilder, cx: Int, cz: Int, radius: Double) {
        val r = radius.toInt() + 1
        for (dx in -r..r) for (dy in -1..r) for (dz in -r..r) {
            val distance = sqrt(dx * dx + dy * dy * 1.7 + dz * dz.toDouble())
            if (distance > radius) continue
            val mossy = dy >= 1 && distance > radius - 1.3 && b.random.nextDouble() < 0.45
            b.mirror(cx + dx, dy, cz + dz, if (mossy) MOSS_BLOCK else rockBlocks.pick(b.random))
        }
    }

    private fun fallenLog(b: BlueprintBuilder, x: Int, z: Int, length: Int, alongX: Boolean, wood: String) {
        val log = b.data("minecraft:${wood}_log[axis=${if (alongX) "x" else "z"}]")
        for (i in 0 until length) {
            val lx = if (alongX) x + i else x
            val lz = if (alongX) z else z + i
            b.mirror(lx, 1, lz, log)
            if (b.random.nextDouble() < 0.4) b.mirror(lx, 2, lz, MOSS_CARPET)
        }
    }

    private fun bush(b: BlueprintBuilder, x: Int, z: Int) {
        val leaves = b.data("minecraft:azalea_leaves[persistent=true]")
        val flowering = b.data("minecraft:flowering_azalea_leaves[persistent=true]")
        for (dx in -1..1) for (dz in -1..1) {
            val corner = dx != 0 && dz != 0
            if (corner && b.random.nextBoolean()) continue
            b.mirror(x + dx, 1, z + dz, if (b.random.nextDouble() < 0.3) flowering else leaves)
            if (!corner && b.random.nextDouble() < 0.5) b.mirror(x + dx, 2, z + dz, leaves)
        }
        b.mirror(x, 2, z, flowering)
    }

    private fun tree(b: BlueprintBuilder, x: Int, baseY: Int, z: Int, birch: Boolean, height: Int) {
        val log = if (birch) BIRCH_LOG else OAK_LOG
        val leaves = b.data(if (birch) "minecraft:birch_leaves[persistent=true]" else "minecraft:oak_leaves[persistent=true]")
        val top = baseY + height - 1
        for (dy in -2..1) {
            val radius = when (dy) {
                -2, -1 -> 2.6
                0 -> 1.8
                else -> 1.2
            }
            val r = radius.toInt()
            for (dx in -r..r) for (dz in -r..r) {
                val distance = sqrt((dx * dx + dz * dz).toDouble())
                if (distance > radius) continue
                if (distance > radius - 0.9 && b.random.nextDouble() < 0.25) continue
                b.mirror(x + dx, top + dy, z + dz, leaves)
            }
        }
        for (y in baseY..top) b.mirror(x, y, z, log)
    }

    private fun freeSpot(b: BlueprintBuilder, occupied: MutableList<Spot>, radius: Int, maxX: Int): Pair<Int, Int>? {
        repeat(80) {
            val x = b.random.nextInt(-maxX, maxX + 1)
            val z = b.random.nextInt(-26, -3)
            if (occupied.none { it.near(x, z, radius) }) {
                occupied += Spot(x, z, radius)
                return x to z
            }
        }
        return null
    }

    /** An occupied circle on the floor, for keeping random features apart. */
    private data class Spot(val x: Int, val z: Int, val radius: Int) {
        fun near(otherX: Int, otherZ: Int, otherRadius: Int): Boolean {
            val gap = radius + otherRadius + 2
            return (x - otherX) * (x - otherX) + (z - otherZ) * (z - otherZ) < gap * gap
        }
    }

    /** Smooth, seeded wave noise in about -1..1, symmetric in z. */
    private class Waves(random: Random) {
        private val phase = DoubleArray(4) { random.nextDouble(0.0, 2 * PI) }

        fun at(x: Int, z: Int): Double {
            val fx = x.toDouble()
            val fz = abs(z).toDouble()
            return (sin(fx * 0.17 + phase[0]) + sin(fz * 0.21 + phase[1]) +
                sin((fx + fz) * 0.09 + phase[2]) + sin((fx - fz) * 0.13 + phase[3])) / 2.5
        }
    }
}

/**
 * Places a block in the north half (z <= 0) and its mirror image in the south half. Calls for the south half are
 * ignored, so features crossing z = 0 stay symmetric.
 */
private fun BlueprintBuilder.mirror(x: Int, y: Int, z: Int, material: Material) {
    if (z > 0) return
    set(x, y, z, material)
    if (z != 0) set(x, y, -z, material)
}

private fun BlueprintBuilder.mirror(x: Int, y: Int, z: Int, data: BlockData) {
    if (z > 0) return
    set(x, y, z, data)
    if (z != 0) set(x, y, -z, data)
}

private fun <T> List<T>.pick(random: Random): T = this[random.nextInt(size)]
