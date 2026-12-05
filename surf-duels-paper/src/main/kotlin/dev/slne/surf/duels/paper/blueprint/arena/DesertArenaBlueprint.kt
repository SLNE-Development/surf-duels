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
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Wüsten-Arena: a sand plateau floating in the void, ringed by dunes and layered sandstone/terracotta cliffs with
 * cacti, broken pillars and a ruined temple facade on the western rim. In the middle lies the courtyard of a broken
 * temple (terracotta mosaic, a ring of shattered pillars, a lintel gate on each side); around it low dunes, fallen
 * pillars, L-shaped ruins and a broken obelisk give symmetric cover. Cacti only grow on the rim, outside the bounds.
 *
 * Everything is built mirrored across block z = 0, so both spawns face exactly the same terrain.
 */
object DesertArenaBlueprint : ArenaBlueprint {
    override val id = "desert"
    override val displayName = "Wüsten-Arena"
    override val iconMaterial = "SANDSTONE"
    override val tags = setOf("sword", "build")

    /** The playable area spans x and z in -HALF..HALF. */
    private const val HALF = 30

    /** Terrain is generated up to this distance from the origin. */
    private const val EXTENT = 46

    /** The lowest floor layer; it lies below the bounds, so it cannot be broken. */
    private const val FLOOR_BOTTOM = -7
    private const val SPAWN_Z = -22
    private const val COURTYARD_RADIUS = 12.4

    private val UNDERSIDE = listOf(SANDSTONE, SANDSTONE, SMOOTH_SANDSTONE, TERRACOTTA, ORANGE_TERRACOTTA)
    private val DEEP = listOf(SANDSTONE, SANDSTONE, SANDSTONE, SMOOTH_SANDSTONE, TERRACOTTA)
    private val CLIFF = listOf(SANDSTONE, SANDSTONE, SMOOTH_SANDSTONE)
    private val STRATA = listOf(
        SANDSTONE, SANDSTONE, TERRACOTTA, ORANGE_TERRACOTTA, SANDSTONE,
        SMOOTH_SANDSTONE, YELLOW_TERRACOTTA, SANDSTONE, WHITE_TERRACOTTA, ORANGE_TERRACOTTA,
    )
    private val RUIN = listOf(SANDSTONE, SANDSTONE, CUT_SANDSTONE, SMOOTH_SANDSTONE, CUT_SANDSTONE, CHISELED_SANDSTONE)
    private val SHRUBS = listOf(DEAD_BUSH, SHORT_DRY_GRASS, SHORT_DRY_GRASS, TALL_DRY_GRASS)

    /** Floor light tiles (negative-z half; the courtyard has its own lights). */
    private val LIGHT_SPOTS = listOf(-24, -12, 12, 24).flatMap { x -> listOf(-24, -12, 0).map { z -> x to z } } + (0 to -27)

    override fun build(builder: BlueprintBuilder): ArenaBlueprintResult {
        val world = Mirror(builder)
        val terrain = Terrain()

        shapeIsland(world, terrain)
        buildRimTemple(world, terrain)
        decorateRim(world, terrain)
        paveCourtyard(world)
        placeFloorLights(world)
        raiseDunes(world)
        placeRuins(world)
        world.clearAround(0, SPAWN_Z, radius = 2, height = 4)

        return ArenaBlueprintResult(
            spawn1 = builder.position(0.5, 1.0, SPAWN_Z + 0.5, 0.5, -SPAWN_Z + 0.5),
            spawn2 = builder.position(0.5, 1.0, -SPAWN_Z + 0.5, 0.5, SPAWN_Z + 0.5),
            spectatorSpawn = builder.position(26.5, 15.0, 0.5, 0.5, 0.5),
            bounds = builder.bounds(-HALF, -6, -HALF, HALF, 30, HALF),
            minY = builder.absoluteY(-10),
        )
    }

    /** Sand floor, dune/cliff ring with sandstone strata and the tapered underside of the floating island. */
    private fun shapeIsland(world: Mirror, terrain: Terrain) {
        val reachNoise = ValueNoise(world.random, 7)
        val hillNoise = ValueNoise(world.random, 6)
        val detailNoise = ValueNoise(world.random, 3)
        val redNoise = ValueNoise(world.random, 5)
        val strataNoise = ValueNoise(world.random, 9)

        for (x in -EXTENT..EXTENT) for (z in -EXTENT..0) {
            val d = edgeDistance(x, z)
            val reach = 9 + reachNoise[x, z] * 5
            if (d > reach) continue
            val detail = detailNoise[x, z]

            val depth = ((reach - d) * 0.4 + detail * 3).toInt().coerceIn(1, 14)
            for (y in FLOOR_BOTTOM - depth until FLOOR_BOTTOM) world.set(x, y, z, world.pick(UNDERSIDE))

            if (d <= 0) {
                world.set(x, FLOOR_BOTTOM, z, SANDSTONE)
                for (y in FLOOR_BOTTOM + 1..-2) world.set(x, y, z, world.pick(DEEP))
                world.set(x, -1, z, SANDSTONE)
                world.set(x, 0, z, when {
                    world.chance(0.04) -> RED_SAND
                    world.chance(0.03) -> SANDSTONE
                    else -> SAND
                })
                terrain[x, z] = 0
                continue
            }

            val rise = d * 0.95 + hillNoise[x, z] * 8 + detail * 2
            val fall = ((reach - d) / 3).coerceIn(0.0, 1.0)
            val top = (2 + rise * fall).roundToInt().coerceAtLeast(2)
            val sand = if (redNoise[x, z] > 0.66) RED_SAND else SAND
            val shift = (strataNoise[x, z] * 3).toInt()
            for (y in FLOOR_BOTTOM..top) {
                world.set(x, y, z, when {
                    y >= top - 1 -> sand
                    y >= top - 4 -> world.pick(CLIFF)
                    else -> STRATA[Math.floorMod(y + shift, STRATA.size)]
                })
            }
            if (world.chance(0.06)) world.set(x, top + 1, z, world.pick(SHRUBS))
            terrain[x, z] = top
        }
    }

    private fun inTempleZone(x: Int, z: Int) = x <= -31 && abs(z) <= 12

    /** A broken temple facade on the western rim: two eroded towers and a gate wall, facing the arena. */
    private fun buildRimTemple(world: Mirror, terrain: Terrain) {
        for (x in -39..-32) for (z in -10..0) {
            for (y in FLOOR_BOTTOM..2) world.set(x, y, z, if (y == 2) SMOOTH_SANDSTONE else SANDSTONE)
            for (y in 3..26) world.set(x, y, z, AIR)
            terrain[x, z] = 2
        }

        // Towers (z = -9..-5, mirrored to 5..9), their tops broken off unevenly.
        for (x in -39..-35) for (z in -9..-5) {
            val top = if (world.chance(0.5)) 16 - world.random.nextInt(5) else 16
            val corner = (x == -39 || x == -35) && (z == -9 || z == -5)
            for (y in 3..top) {
                world.set(x, y, z, when {
                    y == 9 || y == 13 -> ORANGE_TERRACOTTA
                    corner -> CUT_SANDSTONE
                    x == -35 && z == -7 && y in 10..11 -> CHISELED_SANDSTONE
                    else -> if (world.chance(0.2)) SMOOTH_SANDSTONE else SANDSTONE
                })
            }
            if (x == -35 && z == -7) for (y in 5..6) world.set(x, y, z, AIR)
        }

        // Gate wall with an arched opening.
        for (x in -37..-36) for (z in -4..0) {
            val top = 11 - (if (world.chance(0.4)) world.random.nextInt(3) else 0)
            for (y in 3..top) {
                val opening = abs(z) <= 1 && y <= 6
                world.set(x, y, z, when {
                    opening -> AIR
                    y == 7 && abs(z) <= 1 -> CHISELED_SANDSTONE
                    y == 9 -> ORANGE_TERRACOTTA
                    else -> CUT_SANDSTONE
                })
            }
        }
        world.set(-36, 6, 0, world.data("minecraft:lantern[hanging=true]"))

        // Rubble and lights on the forecourt.
        repeat(6) {
            val x = world.random.nextInt(-34, -31)
            val z = world.random.nextInt(-10, 0)
            if (world.get(x, 3, z).isAir) world.set(x, 3, z, world.pick(RUIN))
        }
        world.set(-33, 3, -3, SANDSTONE_WALL)
        world.set(-33, 4, -3, LANTERN)
    }

    private fun decorateRim(world: Mirror, terrain: Terrain) {
        val random = world.random
        repeat(9) {
            val (x, z) = terrain.randomRimSpot(random, 3, 10) ?: return@repeat
            if (inTempleZone(x, z)) return@repeat
            val height = 3 + random.nextInt(7)
            pillar(world, x, terrain[x, z]!!, z, height, intact = height >= 8, lantern = false)
            rubble(world, x, terrain[x, z]!! + 1, z, 2)
        }

        // Cacti need sand below and nothing solid beside them.
        val cacti = HashSet<Pair<Int, Int>>()
        repeat(60) {
            val (x, z) = terrain.randomRimSpot(random, 2, 11) ?: return@repeat
            if (inTempleZone(x, z)) return@repeat
            val top = terrain[x, z]!!
            if (world.get(x, top, z) != SAND && world.get(x, top, z) != RED_SAND) return@repeat
            val height = 1 + random.nextInt(3)
            val neighbours = listOf(x + 1 to z, x - 1 to z, x to z + 1, x to z - 1)
            if (neighbours.any { it in cacti || (it.first to -it.second) in cacti }) return@repeat
            val free = (top + 1..top + height).all { y ->
                !world.get(x, y, z).isSolid && neighbours.all { (nx, nz) -> terrain[nx, nz] != null && !world.get(nx, y, nz).isSolid }
            }
            if (!free) return@repeat
            for (y in top + 1..top + height) world.set(x, y, z, CACTUS)
            cacti += x to z
        }

        // Lantern posts along the lip.
        for (k in -HALF..HALF step 10) lipLantern(world, terrain, k, -HALF - 1)
        for (k in -HALF..0 step 10) {
            lipLantern(world, terrain, -HALF - 1, k)
            lipLantern(world, terrain, HALF + 1, k)
        }
    }

    private fun lipLantern(world: Mirror, terrain: Terrain, x: Int, z: Int) {
        val top = terrain[x, z] ?: return
        world.set(x, top + 1, z, SANDSTONE_WALL)
        world.set(x, top + 2, z, SANDSTONE_WALL)
        world.set(x, top + 3, z, LANTERN)
    }

    /** The temple courtyard: terracotta mosaic in the middle, a cut sandstone ring and a sand-blown edge. */
    private fun paveCourtyard(world: Mirror) {
        for (x in -13..13) for (z in -13..0) {
            val r = hypot(x.toDouble(), z.toDouble())
            if (r > COURTYARD_RADIUS) continue
            world.set(x, 0, z, when {
                r < 1.0 -> BLUE_TERRACOTTA
                r < 2.3 -> ORANGE_TERRACOTTA
                r < 3.3 -> CHISELED_SANDSTONE
                r in 6.5..7.5 -> if (abs(x) == abs(z) || x == 0 || z == 0) ORANGE_TERRACOTTA else CUT_SANDSTONE
                r > 10.5 -> if (world.chance(0.45)) SAND else SMOOTH_SANDSTONE
                world.chance(0.06) -> SAND
                world.chance(0.12) -> SANDSTONE
                else -> SMOOTH_SANDSTONE
            })
        }
        for ((x, z) in listOf(5 to 0, -5 to 0, 0 to -5, 4 to -4, -4 to -4)) world.set(x, 0, z, OCHRE_FROGLIGHT)

        // A worn path from the spawn to the courtyard.
        for (x in -1..1) for (z in -27..-13) {
            world.set(x, 0, z, when {
                world.chance(0.1) -> SAND
                world.chance(0.2) -> SMOOTH_SANDSTONE
                else -> CUT_SANDSTONE
            })
        }
    }

    /** Froglights in cut sandstone frames, set into the sand. */
    private fun placeFloorLights(world: Mirror) {
        for ((x, z) in LIGHT_SPOTS) {
            for (dx in -1..1) for (dz in -1..1) world.set(x + dx, 0, z + dz, CUT_SANDSTONE)
            world.set(x, 0, z, OCHRE_FROGLIGHT)
        }
    }

    /** Low sand dunes, growing towards the edges, kept off the courtyard, path, spawns and lights. */
    private fun raiseDunes(world: Mirror) {
        val noise = ValueNoise(world.random, 6)
        for (x in -HALF..HALF) for (z in -HALF..0) {
            if (hypot(x.toDouble(), z.toDouble()) < COURTYARD_RADIUS + 1.5) continue
            if (abs(x) <= 2 && z <= -11) continue
            if (hypot(x.toDouble(), (z - SPAWN_Z).toDouble()) < 5) continue
            if (LIGHT_SPOTS.any { (lx, lz) -> abs(lx - x) <= 1 && abs(lz - z) <= 1 }) continue
            val edgeBias = ((max(abs(x), abs(z)) - 22) / 8.0).coerceAtLeast(0.0) * 0.15
            val n = noise[x, z] + edgeBias
            if (n <= 0.64) continue
            world.set(x, 1, z, SAND)
            val top = if (n > 0.76) 2 else 1
            if (top == 2) world.set(x, 2, z, SAND)
            if (world.chance(0.03)) world.set(x, top + 1, z, world.pick(SHRUBS))
        }
    }

    /** Symmetric cover; only the negative-z half is listed, the mirror builds the other one. */
    private fun placeRuins(world: Mirror) {
        // Broken temple ring around the courtyard; the two gate pillars carry a cracked lintel.
        for ((x, z) in listOf(8 to -3, 3 to -8, -3 to -8, -8 to -3)) {
            val gate = abs(x) == 3
            val height = if (gate) 6 else 2 + world.random.nextInt(4)
            pillar(world, x, 1, z, height, intact = gate, lantern = !gate)
            if (!gate) rubble(world, x, 1, z, 3)
        }
        for (x in -3..3) if (x != 1) world.set(x, 7, -8, if (x == 0) CHISELED_SANDSTONE else CUT_SANDSTONE)
        world.set(0, 6, -8, world.data("minecraft:lantern[hanging=true]"))

        // Fallen pillar drums as low cover.
        for (x in -16..-13) world.set(x, 1, -7, if (x == -16) CHISELED_SANDSTONE else CUT_SANDSTONE)
        for (z in -18..-15) world.set(13, 1, z, if (z == -18) CHISELED_SANDSTONE else CUT_SANDSTONE)

        // L-shaped ruins near the corners.
        ruinWall(world, -21, -16, -15, -16, 4)
        ruinWall(world, -21, -15, -21, -11, 4)
        ruinWall(world, 19, -26, 19, -19, 4)
        ruinWall(world, 20, -19, 24, -19, 3)
        for ((x, z) in listOf(-21 to -16, 19 to -19)) {
            for (y in 1..4) world.set(x, y, z, CUT_SANDSTONE)
            world.set(x, 5, z, LANTERN)
        }

        // A broken obelisk on the west side and a buried rubble mound on the east side of the centre line.
        for (x in -22..-20) for (z in -1..1) world.set(x, 1, z, if (abs(x + 21) + abs(z) == 0) CHISELED_SANDSTONE else CUT_SANDSTONE)
        for (y in 2..8) world.set(-21, y, 0, if (y == 5) ORANGE_TERRACOTTA else CUT_SANDSTONE)
        world.set(-21, 9, 0, LANTERN)
        sandMound(world, 19, 0, 2.5)
    }

    private fun pillar(world: Mirror, x: Int, baseY: Int, z: Int, height: Int, intact: Boolean, lantern: Boolean) {
        for (i in 0 until height) {
            world.set(x, baseY + i, z, when {
                i == 0 -> CHISELED_SANDSTONE
                i == height - 1 -> if (intact) CHISELED_SANDSTONE else world.pick(RUIN)
                i % 4 == 3 -> ORANGE_TERRACOTTA
                else -> CUT_SANDSTONE
            })
        }
        if (lantern) world.set(x, baseY + height, z, LANTERN)
    }

    /** A few loose blocks lying around a spot. */
    private fun rubble(world: Mirror, x: Int, y: Int, z: Int, count: Int) {
        repeat(count) {
            val rx = x + world.random.nextInt(-2, 3)
            val rz = z + world.random.nextInt(-2, 3)
            if ((rx != x || rz != z) && world.get(rx, y, rz).isAir) world.set(rx, y, rz, world.pick(RUIN))
        }
    }

    /** An eroded wall: heights wander between 1 and [maxHeight], with the odd window. */
    private fun ruinWall(world: Mirror, x1: Int, z1: Int, x2: Int, z2: Int, maxHeight: Int) {
        var height = maxHeight
        for (x in min(x1, x2)..max(x1, x2)) for (z in min(z1, z2)..max(z1, z2)) {
            height = (height + world.random.nextInt(-1, 2)).coerceIn(1, maxHeight)
            for (y in 1..height) world.set(x, y, z, world.pick(RUIN))
            if (height >= 3 && world.chance(0.25)) world.set(x, 2, z, AIR)
        }
    }

    private fun sandMound(world: Mirror, x: Int, z: Int, radius: Double) {
        for (dx in -3..3) for (dz in -3..3) {
            val distance = hypot(dx.toDouble(), dz.toDouble())
            if (distance > radius) continue
            val height = if (distance < radius / 2) 2 else 1
            for (y in 1..height) world.set(x + dx, y, z + dz, SAND)
            if (world.chance(0.25)) world.set(x + dx, height + 1, z + dz, world.pick(RUIN))
        }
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

        private companion object {
            const val NONE = Int.MIN_VALUE
        }
    }
}
