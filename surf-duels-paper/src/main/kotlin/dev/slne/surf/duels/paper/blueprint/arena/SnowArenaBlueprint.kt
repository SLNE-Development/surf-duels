package dev.slne.surf.duels.paper.blueprint.arena

import dev.slne.surf.duels.paper.blueprint.ArenaBlueprint
import dev.slne.surf.duels.paper.blueprint.ArenaBlueprintResult
import dev.slne.surf.duels.paper.blueprint.BlueprintBuilder
import org.bukkit.Material
import org.bukkit.Material.*
import org.bukkit.block.data.BlockData
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Schnee-Arena: a snowy tundra plateau floating in the void, ringed by snow-capped hills, ice spikes and spruce
 * forest. The playable floor (x/z in -30..30) is snow with slippery packed-ice patches only towards the sides (never
 * on the line between the spawns), two mirrored frozen ponds in the western corners and symmetric cover: ice spikes,
 * snowy boulders, ruined stone walls and spruces.
 *
 * Everything is built mirrored across block z = 0, so both spawns face exactly the same terrain.
 */
object SnowArenaBlueprint : ArenaBlueprint {
    override val id = "snow"
    override val displayName = "Schnee-Arena"
    override val iconMaterial = "SNOW_BLOCK"
    override val tags = setOf("sword", "build")

    /** The playable area spans x and z in -HALF..HALF. */
    private const val HALF = 30

    /** Terrain is generated up to this distance from the origin. */
    private const val EXTENT = 46

    /** The lowest floor layer; it lies below the bounds, so it cannot be broken. */
    private const val FLOOR_BOTTOM = -7
    private const val SPAWN_Z = -22
    private const val POND_X = -19
    private const val POND_Z = -18

    private val UNDERSIDE = listOf(STONE, STONE, ANDESITE, TUFF, COBBLESTONE, DIORITE)
    private val ROCK = listOf(STONE, STONE, STONE, ANDESITE, TUFF, COBBLESTONE)
    private val SUBSOIL = listOf(SNOW_BLOCK, SNOW_BLOCK, DIRT, COARSE_DIRT, STONE)
    private val CRUST = listOf(SNOW_BLOCK, SNOW_BLOCK, STONE, ANDESITE, PACKED_ICE)
    private val BOULDER = listOf(STONE, ANDESITE, COBBLESTONE, MOSSY_COBBLESTONE, TUFF)
    private val WALL_RUIN = listOf(STONE_BRICKS, STONE_BRICKS, MOSSY_STONE_BRICKS, CRACKED_STONE_BRICKS, COBBLESTONE)
    private val SPIKE = listOf(PACKED_ICE, PACKED_ICE, PACKED_ICE, BLUE_ICE)
    private val SHORE = listOf(STONE, COBBLESTONE, MOSSY_COBBLESTONE, SNOW_BLOCK)

    /** Leaf radius per layer of a spruce, from the tip downwards. */
    private val SPRUCE_LAYERS = intArrayOf(0, 1, 1, 2, 1, 2, 3, 2, 3, 3)

    override fun build(builder: BlueprintBuilder): ArenaBlueprintResult {
        val world = Mirror(builder)
        val terrain = Terrain()

        shapeIsland(world, terrain)
        decorateRim(world, terrain)
        buildPond(world)
        placeFloorLights(world)
        placeCover(world)
        dustWithSnow(world)
        world.clearAround(0, SPAWN_Z, radius = 2, height = 4)

        return ArenaBlueprintResult(
            spawn1 = builder.position(0.5, 1.0, SPAWN_Z + 0.5, 0.5, -SPAWN_Z + 0.5),
            spawn2 = builder.position(0.5, 1.0, -SPAWN_Z + 0.5, 0.5, SPAWN_Z + 0.5),
            spectatorSpawn = builder.position(26.5, 15.0, 0.5, 0.5, 0.5),
            bounds = builder.bounds(-HALF, -6, -HALF, HALF, 30, HALF),
            minY = builder.absoluteY(-10),
        )
    }

    /** Floor, snowy hill ring and the tapered rock underside of the floating island. */
    private fun shapeIsland(world: Mirror, terrain: Terrain) {
        val reachNoise = ValueNoise(world.random, 7)
        val hillNoise = ValueNoise(world.random, 5)
        val detailNoise = ValueNoise(world.random, 3)
        val iceNoise = ValueNoise(world.random, 6)

        for (x in -EXTENT..EXTENT) for (z in -EXTENT..0) {
            val d = edgeDistance(x, z)
            val reach = 9 + reachNoise[x, z] * 5
            if (d > reach) continue
            val detail = detailNoise[x, z]

            val depth = ((reach - d) * 0.4 + detail * 3).toInt().coerceIn(1, 14)
            for (y in FLOOR_BOTTOM - depth until FLOOR_BOTTOM) world.set(x, y, z, world.pick(UNDERSIDE))

            if (d <= 0) {
                world.set(x, FLOOR_BOTTOM, z, STONE)
                for (y in FLOOR_BOTTOM + 1..-3) world.set(x, y, z, world.pick(ROCK))
                for (y in -2..-1) world.set(x, y, z, world.pick(SUBSOIL))
                world.set(x, 0, z, floorSurface(world, x, iceNoise[x, z]))
                terrain[x, z] = 0
                continue
            }

            val rise = d * 1.1 + hillNoise[x, z] * 7 + detail * 2
            val fall = ((reach - d) / 3).coerceIn(0.0, 1.0)
            val top = (2 + rise * fall).roundToInt().coerceAtLeast(2)
            for (y in FLOOR_BOTTOM..top) {
                world.set(x, y, z, when {
                    y >= top - 1 -> SNOW_BLOCK
                    y >= top - 3 -> world.pick(CRUST)
                    else -> world.pick(ROCK)
                })
            }
            if (world.chance(0.35)) world.set(x, top + 1, z, world.data("minecraft:snow[layers=${1 + world.random.nextInt(3)}]"))
            terrain[x, z] = top
        }
    }

    /** Snow, with packed ice only towards the sides; the closer to the spawn line, the rarer the ice. */
    private fun floorSurface(world: Mirror, x: Int, ice: Double): Material {
        val threshold = 0.64 + max(0, 12 - abs(x)) * 0.05
        return when {
            ice > threshold -> PACKED_ICE
            world.chance(0.06) -> CALCITE
            else -> SNOW_BLOCK
        }
    }

    private fun decorateRim(world: Mirror, terrain: Terrain) {
        val random = world.random
        repeat(10) {
            val (x, z) = terrain.randomRimSpot(random, 5, 10) ?: return@repeat
            val radius = 1.8 + random.nextDouble() * 1.4
            val base = terrain.lowestAround(x, z, ceil(radius).toInt()) ?: return@repeat
            iceSpike(world, x, base - 1, z, 10 + random.nextInt(11), radius)
        }
        repeat(28) {
            val (x, z) = terrain.randomRimSpot(random, 4, 11) ?: return@repeat
            spruce(world, x, terrain[x, z]!! + 1, z, 7 + random.nextInt(6))
        }
        repeat(8) {
            val (x, z) = terrain.randomRimSpot(random, 3, 10) ?: return@repeat
            boulder(world, x, terrain[x, z]!!, z, 1.5 + random.nextDouble() * 1.5)
        }

        // Lantern posts along the lip, lighting the arena from the edge.
        for (k in -HALF..HALF step 10) lipLantern(world, terrain, k, -HALF - 1)
        for (k in -HALF..0 step 10) {
            lipLantern(world, terrain, -HALF - 1, k)
            lipLantern(world, terrain, HALF + 1, k)
        }
    }

    private fun lipLantern(world: Mirror, terrain: Terrain, x: Int, z: Int) {
        val top = terrain[x, z] ?: return
        world.set(x, top + 1, z, SPRUCE_FENCE)
        world.set(x, top + 2, z, SPRUCE_FENCE)
        world.set(x, top + 3, z, LANTERN)
    }

    /** Two mirrored frozen ponds in the western corners: ice over blue ice, rimmed by packed ice and stones. */
    private fun buildPond(world: Mirror) {
        for (dx in -7..7) for (dz in -6..6) {
            val x = POND_X + dx
            val z = POND_Z + dz
            val q = (dx / 5.5).pow(2) + (dz / 4.5).pow(2) + (world.random.nextDouble() - 0.5) * 0.25
            when {
                q <= 0.6 -> {
                    world.set(x, 0, z, if (world.chance(0.12)) BLUE_ICE else ICE)
                    world.set(x, -1, z, if (world.chance(0.5)) BLUE_ICE else PACKED_ICE)
                    world.set(x, -2, z, PACKED_ICE)
                }
                q <= 1.0 -> {
                    world.set(x, 0, z, PACKED_ICE)
                    world.set(x, -1, z, PACKED_ICE)
                }
                q <= 1.35 && world.chance(0.2) -> world.set(x, 1, z, world.pick(SHORE))
            }
        }
    }

    /** Sea lanterns set into the floor on a 9-block grid, kept away from the pond ice so it never melts. */
    private fun placeFloorLights(world: Mirror) {
        for (x in -27..27 step 9) for (z in -27..0 step 9) {
            if (hypot((x - POND_X).toDouble(), (z - POND_Z).toDouble()) < 10) continue
            world.set(x, 0, z, SEA_LANTERN)
        }
    }

    /** Symmetric cover; only the negative-z half is listed, the mirror builds the other one. */
    private fun placeCover(world: Mirror) {
        iceSpike(world, 13, 0, -13, 8, 1.7)
        iceSpike(world, -7, 0, -10, 6, 1.3)
        iceSpike(world, 21, 0, 0, 10, 2.1)

        boulder(world, 5, 0, -13, 2.0)
        boulder(world, -14, 0, 0, 2.6)

        ruinedWall(world, 3, -7, 8, -7, 3)
        ruinedWall(world, -4, -16, -4, -12, 2)

        spruce(world, 25, 1, -25, 9)
        spruce(world, -26, 1, -5, 8)
        spruce(world, 12, 1, -27, 7)

        lanternPost(world, 17, 1, -6)
        lanternPost(world, -11, 1, -21)
        lanternPost(world, 6, 1, -26)
    }

    /** A thin dusting of snow layers on the open floor. */
    private fun dustWithSnow(world: Mirror) {
        val layer = world.data("minecraft:snow[layers=1]")
        for (x in -HALF..HALF) for (z in -HALF..0) {
            if (world.get(x, 0, z) != SNOW_BLOCK || !world.get(x, 1, z).isAir) continue
            if (world.chance(0.08)) world.set(x, 1, z, layer)
        }
    }

    private fun iceSpike(world: Mirror, x: Int, baseY: Int, z: Int, height: Int, radius: Double) {
        for (i in 0..height) {
            val r = radius * (1.0 - i.toDouble() / height).pow(1.4)
            val reach = ceil(r).toInt()
            for (dx in -reach..reach) for (dz in -reach..reach) {
                if (dx * dx + dz * dz <= r * r + 0.25) world.set(x + dx, baseY + i, z + dz, world.pick(SPIKE))
            }
        }
    }

    private fun spruce(world: Mirror, x: Int, baseY: Int, z: Int, height: Int) {
        val leaves = world.data("minecraft:spruce_leaves[persistent=true]")
        val snow = world.data("minecraft:snow[layers=1]")
        val top = baseY + height
        val covered = HashSet<Int>()
        for (i in 0 until min(height - 1, SPRUCE_LAYERS.size)) {
            val r = SPRUCE_LAYERS[i]
            val y = top - i
            for (dx in -r..r) for (dz in -r..r) {
                if (dx * dx + dz * dz > r * r + r / 2.0) continue
                if (dx == 0 && dz == 0 && i > 0) continue
                world.set(x + dx, y, z + dz, leaves)
                // The first leaf in a column is its highest one: dust it with snow.
                if (covered.add(dx * 31 + dz) && world.chance(0.6)) world.set(x + dx, y + 1, z + dz, snow)
            }
        }
        for (y in baseY until top) world.set(x, y, z, SPRUCE_LOG)
    }

    /** A flattened, mostly snow-capped half ellipsoid of rock. */
    private fun boulder(world: Mirror, x: Int, baseY: Int, z: Int, radius: Double) {
        val reach = ceil(radius).toInt()
        for (dx in -reach..reach) for (dz in -reach..reach) {
            val rest = radius * radius - dx * dx - dz * dz + world.random.nextDouble() * 0.8
            if (rest < 0) continue
            val height = (sqrt(rest) * 0.75).roundToInt()
            for (dy in 0..height) {
                val capped = dy == height && world.chance(0.7)
                world.set(x + dx, baseY + dy, z + dz, if (capped) SNOW_BLOCK else world.pick(BOULDER))
            }
        }
    }

    private fun ruinedWall(world: Mirror, x1: Int, z1: Int, x2: Int, z2: Int, maxHeight: Int) {
        val snow = world.data("minecraft:snow[layers=2]")
        for (x in min(x1, x2)..max(x1, x2)) for (z in min(z1, z2)..max(z1, z2)) {
            val height = 1 + world.random.nextInt(maxHeight)
            for (y in 1..height) world.set(x, y, z, world.pick(WALL_RUIN))
            if (world.chance(0.5)) world.set(x, height + 1, z, snow)
        }
    }

    private fun lanternPost(world: Mirror, x: Int, baseY: Int, z: Int) {
        world.set(x, baseY, z, SPRUCE_FENCE)
        world.set(x, baseY + 1, z, SPRUCE_FENCE)
        world.set(x, baseY + 2, z, LANTERN)
    }

    /** Chebyshev distance outside the playable square; zero or less is inside. */
    private fun edgeDistance(x: Int, z: Int) = max(abs(x), abs(z)) - HALF

    /** Places every block at block z and block -z, so the halves of both spawns are identical. */
    private class Mirror(private val builder: BlueprintBuilder) {
        val random: Random get() = builder.random
        private val dataCache = HashMap<String, BlockData>()

        fun set(x: Int, y: Int, z: Int, material: Material) {
            builder.set(x, y, z, material)
            if (z != 0) builder.set(x, y, -z, material)
        }

        fun set(x: Int, y: Int, z: Int, data: BlockData) {
            builder.set(x, y, z, data)
            if (z != 0) builder.set(x, y, -z, data)
        }

        fun get(x: Int, y: Int, z: Int) = builder.get(x, y, z)

        fun data(spec: String): BlockData = dataCache.getOrPut(spec) { builder.data(spec) }

        fun pick(palette: List<Material>) = palette[random.nextInt(palette.size)]

        fun chance(probability: Double) = random.nextDouble() < probability

        fun clearAround(x: Int, z: Int, radius: Int, height: Int) {
            for (dx in -radius..radius) for (dz in -radius..radius) for (y in 1..height) set(x + dx, y, z + dz, AIR)
        }
    }

    /** Smooth 2D value noise in 0..1 over -EXTENT..EXTENT. */
    private class ValueNoise(random: Random, private val cell: Int) {
        private val size = 2 * EXTENT / cell + 3
        private val grid = Array(size) { DoubleArray(size) { random.nextDouble() } }

        operator fun get(x: Int, z: Int): Double {
            val fx = (x.coerceIn(-EXTENT, EXTENT) + EXTENT).toDouble() / cell
            val fz = (z.coerceIn(-EXTENT, EXTENT) + EXTENT).toDouble() / cell
            val ix = fx.toInt()
            val iz = fz.toInt()
            val tx = fade(fx - ix)
            val tz = fade(fz - iz)
            val near = lerp(grid[ix][iz], grid[ix + 1][iz], tx)
            val far = lerp(grid[ix][iz + 1], grid[ix + 1][iz + 1], tx)
            return lerp(near, far, tz)
        }

        private fun fade(t: Double) = t * t * (3 - 2 * t)
        private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t
    }

    /** Top surface height of each terrain column (mirrored, so indexed by |z|). */
    private class Terrain {
        private val tops = Array(2 * EXTENT + 1) { IntArray(EXTENT + 1) { NONE } }

        operator fun get(x: Int, z: Int): Int? {
            if (abs(x) > EXTENT || abs(z) > EXTENT) return null
            return tops[x + EXTENT][abs(z)].takeIf { it != NONE }
        }

        operator fun set(x: Int, z: Int, top: Int) {
            tops[x + EXTENT][abs(z)] = top
        }

        /** A random rim column (on the negative-z side) whose distance outside the arena is in [minD]..[maxD]. */
        fun randomRimSpot(random: Random, minD: Int, maxD: Int): Pair<Int, Int>? {
            repeat(40) {
                val x = random.nextInt(-EXTENT, EXTENT + 1)
                val z = random.nextInt(-EXTENT, 1)
                if (edgeDistance(x, z) in minD..maxD && this[x, z] != null) return x to z
            }
            return null
        }

        /** The lowest top around a column, or null if the footprint leaves the island. */
        fun lowestAround(x: Int, z: Int, radius: Int): Int? {
            var lowest = Int.MAX_VALUE
            for (dx in -radius..radius) for (dz in -radius..radius) lowest = min(lowest, this[x + dx, z + dz] ?: return null)
            return lowest
        }

        private companion object {
            const val NONE = Int.MIN_VALUE
        }
    }
}
