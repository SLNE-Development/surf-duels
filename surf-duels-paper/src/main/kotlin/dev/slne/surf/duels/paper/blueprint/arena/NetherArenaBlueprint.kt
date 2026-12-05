package dev.slne.surf.duels.paper.blueprint.arena

import dev.slne.surf.duels.paper.blueprint.ArenaBlueprint
import dev.slne.surf.duels.paper.blueprint.ArenaBlueprintResult
import dev.slne.surf.duels.paper.blueprint.BlueprintBuilder
import org.bukkit.Material
import org.bukkit.Material.*
import org.bukkit.block.data.BlockData
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Nether-Arena: a netherrack and blackstone island floating in the void, with a crimson forest on the west side and a
 * warped forest on the east side. The centre is a large, perfectly flat polished blackstone plaza (good for crystal
 * PvP); the rest of the floor is level too, with basalt column clusters, blackstone ruins and two small huge fungi
 * per half as cover. Lava only appears as a sealed moat in the rim, outside the bounds, next to basalt spires, huge
 * fungi and a ruined portal.
 *
 * Everything is built mirrored across block z = 0, so both spawns face exactly the same terrain.
 */
object NetherArenaBlueprint : ArenaBlueprint {
    override val id = "nether"
    override val displayName = "Nether-Arena"
    override val iconMaterial = "CRYING_OBSIDIAN"
    override val tags = setOf("crystal", "build", "sword")

    /** The playable area spans x and z in -HALF..HALF. */
    private const val HALF = 30

    /** Terrain is generated up to this distance from the origin. */
    private const val EXTENT = 46

    /** The lowest floor layer; it lies below the bounds, so it cannot be broken. */
    private const val FLOOR_BOTTOM = -7
    private const val SPAWN_Z = -22
    private const val PLAZA_RADIUS = 13.5

    /** The lava moat lies this far outside the playable square, walled in on every side. */
    private val MOAT = 3..4

    private val UNDERSIDE = listOf(NETHERRACK, NETHERRACK, BLACKSTONE, BASALT, MAGMA_BLOCK, NETHER_QUARTZ_ORE)
    private val DEEP = listOf(NETHERRACK, NETHERRACK, BLACKSTONE, BASALT, SOUL_SOIL)
    private val SUBFLOOR = listOf(BLACKSTONE, BLACKSTONE, NETHERRACK)
    private val ROCK = listOf(NETHERRACK, NETHERRACK, BLACKSTONE, BLACKSTONE, BASALT)
    private val SPIRE = listOf(BASALT, BASALT, BASALT, POLISHED_BASALT, BLACKSTONE)
    private val RUIN = listOf(
        POLISHED_BLACKSTONE_BRICKS, POLISHED_BLACKSTONE_BRICKS, CRACKED_POLISHED_BLACKSTONE_BRICKS,
        BLACKSTONE, GILDED_BLACKSTONE,
    )
    private val CRIMSON_PLANTS = listOf(CRIMSON_ROOTS, CRIMSON_ROOTS, CRIMSON_FUNGUS)
    private val WARPED_PLANTS = listOf(WARPED_ROOTS, WARPED_ROOTS, WARPED_FUNGUS)

    /** Shroomlights set into the floor outside the plaza (negative-z half). */
    private val LIGHT_SPOTS = listOf(-24, -12, 12, 24).flatMap { x -> listOf(-24, -12, 0).map { z -> x to z } }
        .filter { (x, z) -> hypot(x.toDouble(), z.toDouble()) > PLAZA_RADIUS + 1 } + (0 to -27)

    override fun build(builder: BlueprintBuilder): ArenaBlueprintResult {
        val world = Mirror(builder)
        val terrain = Terrain()

        shapeIsland(world, terrain)
        buildRuinedPortal(world, terrain)
        decorateRim(world, terrain)
        placeFloorLights(world)
        placeCover(world)
        growPlants(world)
        world.clearAround(0, SPAWN_Z, radius = 2, height = 4)

        return ArenaBlueprintResult(
            spawn1 = builder.position(0.5, 1.0, SPAWN_Z + 0.5, 0.5, -SPAWN_Z + 0.5),
            spawn2 = builder.position(0.5, 1.0, -SPAWN_Z + 0.5, 0.5, SPAWN_Z + 0.5),
            spectatorSpawn = builder.position(26.5, 15.0, 0.5, 0.5, 0.5),
            bounds = builder.bounds(-HALF, -6, -HALF, HALF, 30, HALF),
            minY = builder.absoluteY(-10),
        )
    }

    /** Flat floor, rocky rim with the sealed lava moat, and the tapered underside of the floating island. */
    private fun shapeIsland(world: Mirror, terrain: Terrain) {
        val reachNoise = ValueNoise(world.random, 7)
        val hillNoise = ValueNoise(world.random, 5)
        val detailNoise = ValueNoise(world.random, 3)
        val patchNoise = ValueNoise(world.random, 5)
        val soulNoise = ValueNoise(world.random, 7)

        for (x in -EXTENT..EXTENT) for (z in -EXTENT..0) {
            val d = edgeDistance(x, z)
            // At least 9 blocks of rim, so the moat always has solid ground on its outer side.
            val reach = 9 + reachNoise[x, z] * 5
            if (d > reach) continue
            val detail = detailNoise[x, z]

            val depth = ((reach - d) * 0.4 + detail * 3).toInt().coerceIn(1, 14)
            for (y in FLOOR_BOTTOM - depth until FLOOR_BOTTOM) world.set(x, y, z, world.pick(UNDERSIDE))

            when {
                d <= 0 -> {
                    world.set(x, FLOOR_BOTTOM, z, BLACKSTONE)
                    for (y in FLOOR_BOTTOM + 1..-2) world.set(x, y, z, world.pick(DEEP))
                    world.set(x, -1, z, world.pick(SUBFLOOR))
                    world.set(x, 0, z, floorSurface(world, x, z, patchNoise[x, z], soulNoise[x, z]))
                    terrain[x, z] = 0
                }

                d in MOAT -> {
                    for (y in FLOOR_BOTTOM..-2) world.set(x, y, z, world.pick(ROCK))
                    world.set(x, -1, z, if (world.chance(0.5)) MAGMA_BLOCK else BLACKSTONE)
                    world.set(x, 0, z, LAVA)
                }

                else -> {
                    val rise = d * 1.1 + hillNoise[x, z] * 7 + detail * 2
                    val fall = ((reach - d) / 3).coerceIn(0.0, 1.0)
                    // Never lower than 2, so the moat (lava at y = 0) stays sealed on both sides.
                    val top = (2 + rise * fall).roundToInt().coerceAtLeast(2)
                    val patch = patchNoise[x, z]
                    for (y in FLOOR_BOTTOM..top) {
                        world.set(x, y, z, when {
                            y == top -> rimSurface(world, x, patch)
                            y >= top - 3 -> if (world.chance(0.7)) NETHERRACK else BLACKSTONE
                            else -> world.pick(ROCK)
                        })
                    }
                    val surface = world.get(x, top, z)
                    if (surface == CRIMSON_NYLIUM && world.chance(0.15)) world.set(x, top + 1, z, world.pick(CRIMSON_PLANTS))
                    if (surface == WARPED_NYLIUM && world.chance(0.15)) world.set(x, top + 1, z, world.pick(WARPED_PLANTS))
                    terrain[x, z] = top
                }
            }
        }
    }

    /** The flat playable floor: plaza in the middle, a path to each spawn, nylium and soul soil patches elsewhere. */
    private fun floorSurface(world: Mirror, x: Int, z: Int, patch: Double, soul: Double): Material {
        val r = hypot(x.toDouble(), z.toDouble())
        return when {
            r <= PLAZA_RADIUS -> plazaTile(world, x, z, r)
            abs(x) <= 1 && z < 0 -> if (world.chance(0.2)) POLISHED_BLACKSTONE_BRICKS else POLISHED_BLACKSTONE
            soul > 0.72 -> SOUL_SOIL
            patch > 0.55 -> if (x < 0) CRIMSON_NYLIUM else WARPED_NYLIUM
            patch < 0.25 -> BLACKSTONE
            world.chance(0.03) -> NETHER_GOLD_ORE
            else -> NETHERRACK
        }
    }

    private fun plazaTile(world: Mirror, x: Int, z: Int, r: Double): Material = when {
        r < 0.5 -> CRYING_OBSIDIAN
        r < 1.5 -> OBSIDIAN
        r > PLAZA_RADIUS - 1 -> POLISHED_BLACKSTONE
        r in 6.5..7.5 -> if (((x + z) and 1) == 0) GILDED_BLACKSTONE else CHISELED_POLISHED_BLACKSTONE
        world.chance(0.15) -> CRACKED_POLISHED_BLACKSTONE_BRICKS
        else -> POLISHED_BLACKSTONE_BRICKS
    }

    private fun rimSurface(world: Mirror, x: Int, patch: Double): Material = when {
        world.chance(0.06) -> MAGMA_BLOCK
        patch > 0.42 -> if (x < 0) CRIMSON_NYLIUM else WARPED_NYLIUM
        patch < 0.22 -> BLACKSTONE
        else -> NETHERRACK
    }

    private fun inPortalZone(x: Int, z: Int) = x <= -33 && abs(z) <= 7

    /** A ruined nether portal on a blackstone platform in the western rim, facing the arena. */
    private fun buildRuinedPortal(world: Mirror, terrain: Terrain) {
        for (x in -39..-35) for (z in -4..0) {
            for (y in FLOOR_BOTTOM..3) world.set(x, y, z, if (y == 3) world.pick(RUIN) else world.pick(ROCK))
            for (y in 4..24) world.set(x, y, z, AIR)
            terrain[x, z] = 3
        }

        val frameX = -37
        for (z in -2..0) for (y in 4..10) {
            val frame = abs(z) == 2 || y == 4 || y == 10
            if (!frame) continue
            world.set(frameX, y, z, when {
                y > 7 && world.chance(0.2) -> AIR
                world.chance(0.25) -> CRYING_OBSIDIAN
                else -> OBSIDIAN
            })
        }
        world.set(-36, 4, -3, GOLD_BLOCK)
        world.set(-38, 4, -1, CRYING_OBSIDIAN)
        world.set(-35, 4, -4, POLISHED_BLACKSTONE_WALL)
        world.set(-35, 5, -4, SOUL_LANTERN)
    }

    private fun decorateRim(world: Mirror, terrain: Terrain) {
        val random = world.random
        repeat(10) {
            val (x, z) = terrain.randomRimSpot(random, 6, 11) ?: return@repeat
            if (inPortalZone(x, z)) return@repeat
            basaltSpire(world, x, terrain[x, z]!! - 1, z, 8 + random.nextInt(13), 1.2 + random.nextDouble() * 1.4)
        }
        repeat(16) {
            val (x, z) = terrain.randomRimSpot(random, 6, 11) ?: return@repeat
            if (inPortalZone(x, z)) return@repeat
            hugeFungus(world, x, terrain[x, z]!! + 1, z, 7 + random.nextInt(6), x < 0, capRadius = 3)
        }

        // Lantern posts along the lip, in front of the moat.
        for (k in -HALF..HALF step 10) lipLantern(world, terrain, k, -HALF - 1)
        for (k in -HALF..0 step 10) {
            lipLantern(world, terrain, -HALF - 1, k)
            lipLantern(world, terrain, HALF + 1, k)
        }
    }

    private fun lipLantern(world: Mirror, terrain: Terrain, x: Int, z: Int) {
        val top = terrain[x, z] ?: return
        world.set(x, top + 1, z, POLISHED_BLACKSTONE_WALL)
        world.set(x, top + 2, z, POLISHED_BLACKSTONE_WALL)
        world.set(x, top + 3, z, LANTERN)
    }

    /** Glowstone in the plaza, shroomlights in the rest of the floor: all flush, so the floor stays flat. */
    private fun placeFloorLights(world: Mirror) {
        for ((x, z) in listOf(10 to 0, -10 to 0, 0 to -10, 7 to -7, -7 to -7)) world.set(x, 0, z, GLOWSTONE)
        for ((x, z) in LIGHT_SPOTS) world.set(x, 0, z, SHROOMLIGHT)
    }

    /** Symmetric cover outside the plaza; only the negative-z half is listed, the mirror builds the other one. */
    private fun placeCover(world: Mirror) {
        basaltCluster(world, -18, -15, 6)
        basaltCluster(world, 17, -17, 6)

        hugeFungus(world, -23, 1, -4, 6, crimson = true, capRadius = 2)
        hugeFungus(world, 23, 1, -5, 6, crimson = false, capRadius = 2)

        ruinWall(world, 9, -20, 14, -20, 3)
        ruinWall(world, -14, -25, -14, -20, 3)

        soulLanternPost(world, 6, -26)
        soulLanternPost(world, -6, -26)
        soulLanternPost(world, 15, -6)
        soulLanternPost(world, -15, -6)
    }

    /** Roots and fungi on the nylium, kept off the plaza and the paths. */
    private fun growPlants(world: Mirror) {
        for (x in -HALF..HALF) for (z in -HALF..0) {
            if (!world.get(x, 1, z).isAir || !world.chance(0.08)) continue
            when (world.get(x, 0, z)) {
                CRIMSON_NYLIUM -> world.set(x, 1, z, world.pick(CRIMSON_PLANTS))
                WARPED_NYLIUM -> world.set(x, 1, z, world.pick(WARPED_PLANTS))
                else -> Unit
            }
        }
    }

    private fun basaltSpire(world: Mirror, x: Int, baseY: Int, z: Int, height: Int, radius: Double) {
        for (i in 0..height) {
            val r = radius * (1.0 - i.toDouble() / height).pow(0.8)
            val reach = r.toInt() + 1
            for (dx in -reach..reach) for (dz in -reach..reach) {
                if (dx * dx + dz * dz <= r * r + 0.25) world.set(x + dx, baseY + i, z + dz, world.pick(SPIRE))
            }
        }
        world.set(x, baseY + height + 1, z, if (world.chance(0.5)) GLOWSTONE else MAGMA_BLOCK)
    }

    /** A crimson or warped huge fungus: a stem under a hollow dome of wart blocks dotted with shroomlights. */
    private fun hugeFungus(world: Mirror, x: Int, baseY: Int, z: Int, height: Int, crimson: Boolean, capRadius: Int) {
        val stem = if (crimson) CRIMSON_STEM else WARPED_STEM
        val wart = if (crimson) NETHER_WART_BLOCK else WARPED_WART_BLOCK
        val top = baseY + height
        for (layer in 0..capRadius) {
            val y = top - layer
            val r = min(capRadius, layer + 1)
            for (dx in -r..r) for (dz in -r..r) {
                val distance = dx * dx + dz * dz
                if (distance > r * r + r) continue
                val inner = r - 1
                if (layer > 0 && distance <= inner * inner + inner) continue
                world.set(x + dx, y, z + dz, if (world.chance(0.1)) SHROOMLIGHT else wart)
                if (crimson && layer == capRadius && world.chance(0.35)) weepingVines(world, x + dx, y - 1, z + dz, 1 + world.random.nextInt(3))
            }
        }
        for (y in baseY until top) world.set(x, y, z, stem)
    }

    /** Vines hanging down from [topY]: plant segments with the tip at the bottom. */
    private fun weepingVines(world: Mirror, x: Int, topY: Int, z: Int, length: Int) {
        for (i in 0 until length) {
            world.set(x, topY - i, z, if (i == length - 1) WEEPING_VINES else WEEPING_VINES_PLANT)
        }
    }

    private fun basaltCluster(world: Mirror, cx: Int, cz: Int, count: Int) {
        repeat(count) {
            val x = cx + world.random.nextInt(-2, 3)
            val z = cz + world.random.nextInt(-2, 3)
            val height = 2 + world.random.nextInt(4)
            for (y in 1 until height) world.set(x, y, z, BASALT)
            world.set(x, height, z, POLISHED_BASALT)
        }
    }

    /** An eroded bastion-style wall: heights wander between 1 and [maxHeight]. */
    private fun ruinWall(world: Mirror, x1: Int, z1: Int, x2: Int, z2: Int, maxHeight: Int) {
        var height = maxHeight
        for (x in min(x1, x2)..max(x1, x2)) for (z in min(z1, z2)..max(z1, z2)) {
            height = (height + world.random.nextInt(-1, 2)).coerceIn(1, maxHeight)
            for (y in 1..height) world.set(x, y, z, world.pick(RUIN))
        }
    }

    private fun soulLanternPost(world: Mirror, x: Int, z: Int) {
        world.set(x, 1, z, POLISHED_BLACKSTONE_WALL)
        world.set(x, 2, z, POLISHED_BLACKSTONE_WALL)
        world.set(x, 3, z, SOUL_LANTERN)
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

    /** Top surface height of each solid terrain column (mirrored, so indexed by |z|); the moat has none. */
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

        private companion object {
            const val NONE = Int.MIN_VALUE
        }
    }
}
