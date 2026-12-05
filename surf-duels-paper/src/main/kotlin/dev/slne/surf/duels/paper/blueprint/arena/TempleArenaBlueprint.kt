package dev.slne.surf.duels.paper.blueprint.arena

import dev.slne.surf.duels.paper.blueprint.ArenaBlueprint
import dev.slne.surf.duels.paper.blueprint.ArenaBlueprintResult
import dev.slne.surf.duels.paper.blueprint.BlueprintBuilder
import org.bukkit.Material
import org.bukkit.Material.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Ozean-Tempel: a 61x61 prismarine temple courtyard. The tiled floor has sea lanterns set into it, a raised dais
 * sits in the centre, and colonnades (some columns broken), ruined walls and block-built kelp strands give cover.
 * Outside the bounds a temple wall with glass niches, four corner towers and a water moat with kelp and seagrass
 * close the courtyard off; there is no water inside the bounds.
 *
 * Everything is generated for the north half (z <= 0) and mirrored onto the south half.
 */
object TempleArenaBlueprint : ArenaBlueprint {
    override val id = "temple"
    override val displayName = "Ozean-Tempel"
    override val iconMaterial = "HEART_OF_THE_SEA"
    override val tags = setOf("sword")

    private const val HALF = 30
    private const val FLOOR_BOTTOM = -6
    private const val BOUNDS_TOP = 30
    private const val WALL_OUT = 33
    private const val WALL_TOP = 9
    private const val RIM = 41
    private const val TOWER_TOP = 14
    private const val SPAWN_Z = 22

    private val deep = listOf(PRISMARINE, PRISMARINE, PRISMARINE_BRICKS, DARK_PRISMARINE)
    private val bricks = listOf(PRISMARINE_BRICKS, PRISMARINE_BRICKS, PRISMARINE_BRICKS, PRISMARINE)
    private val rubble = listOf(PRISMARINE, DARK_PRISMARINE, PRISMARINE_BRICKS, DEAD_TUBE_CORAL_BLOCK, DEAD_BRAIN_CORAL_BLOCK)
    private val seabed = listOf(SAND, SAND, SAND, GRAVEL, PRISMARINE)
    private val plus = listOf(0 to 0, 1 to 0, -1 to 0, 0 to 1, 0 to -1)

    override fun build(builder: BlueprintBuilder): ArenaBlueprintResult {
        buildFloor(builder)
        buildWall(builder)
        buildMoat(builder)
        tower(builder, HALF + 5, -(HALF + 5))
        tower(builder, -(HALF + 5), -(HALF + 5))
        buildDais(builder)
        buildColonnades(builder)
        buildRuins(builder)
        buildKelp(builder)
        buildSpectatorBalcony(builder)

        return ArenaBlueprintResult(
            spawn1 = builder.position(0.5, 1.0, -SPAWN_Z + 0.5, 0.5, SPAWN_Z + 0.5),
            spawn2 = builder.position(0.5, 1.0, SPAWN_Z + 0.5, 0.5, -SPAWN_Z + 0.5),
            spectatorSpawn = builder.position(32.5, WALL_TOP + 1.0, 0.5, 0.5, 0.5),
            bounds = builder.bounds(-HALF, FLOOR_BOTTOM, -HALF, HALF, BOUNDS_TOP, HALF),
            minY = builder.absoluteY(-10),
        )
    }

    /** Prismarine foundation and a tiled surface: dark grid lines, sea lanterns at every crossing and tile centre. */
    private fun buildFloor(b: BlueprintBuilder) {
        for (x in -HALF..HALF) for (z in -HALF..0) {
            for (y in FLOOR_BOTTOM..-1) b.mirror(x, y, z, deep.pick(b.random))
            b.mirror(x, 0, z, floorTile(abs(x), abs(z), b.random))
        }
    }

    private fun floorTile(ax: Int, az: Int, random: Random): Material {
        val mx = ax % 10
        val mz = az % 10
        return when {
            mx == 0 && mz == 0 -> SEA_LANTERN
            mx == 5 && mz == 5 -> SEA_LANTERN
            ax == HALF || az == HALF -> DARK_PRISMARINE
            mx == 0 || mz == 0 -> if (random.nextDouble() < 0.85) DARK_PRISMARINE else PRISMARINE
            mx in 4..6 && mz in 4..6 -> PRISMARINE
            else -> if (random.nextDouble() < 0.18) PRISMARINE else PRISMARINE_BRICKS
        }
    }

    /** The temple wall right outside the bounds, with pilasters, glass niches and crenellations. */
    private fun buildWall(b: BlueprintBuilder) {
        for (x in -WALL_OUT..WALL_OUT) for (z in -WALL_OUT..0) {
            val distance = max(abs(x), abs(z))
            if (distance <= HALF) continue
            val inner = distance == HALF + 1
            val along = if (abs(x) >= abs(z)) abs(z) else abs(x)
            val pilaster = along % 8 == 0
            val niche = along % 8 in 3..5
            for (y in FLOOR_BOTTOM..WALL_TOP) {
                val block = when {
                    y == WALL_TOP || y == 4 -> DARK_PRISMARINE
                    inner && pilaster && y == 6 -> SEA_LANTERN
                    inner && pilaster && y >= 1 -> DARK_PRISMARINE
                    inner && niche && y in 6..7 -> LIGHT_BLUE_STAINED_GLASS
                    inner || distance == WALL_OUT -> bricks.pick(b.random)
                    else -> PRISMARINE
                }
                b.mirror(x, y, z, block)
            }
            if (distance == WALL_OUT && (x + z) % 2 == 0) b.mirror(x, WALL_TOP + 1, z, PRISMARINE_WALL)
        }
    }

    /** A water moat with kelp and seagrass between the wall and an outer prismarine rim. */
    private fun buildMoat(b: BlueprintBuilder) {
        for (x in -RIM..RIM) for (z in -RIM..0) {
            val distance = max(abs(x), abs(z))
            if (distance <= WALL_OUT) continue
            b.mirror(x, FLOOR_BOTTOM, z, PRISMARINE)
            if (distance == RIM) {
                for (y in FLOOR_BOTTOM + 1..0) b.mirror(x, y, z, bricks.pick(b.random))
                val along = if (abs(x) >= abs(z)) abs(z) else abs(x)
                b.mirror(x, 1, z, if (along % 6 == 0) SEA_LANTERN else DARK_PRISMARINE)
                continue
            }
            b.mirror(x, -5, z, seabed.pick(b.random))
            for (y in -4..0) b.mirror(x, y, z, WATER)
            val roll = b.random.nextDouble()
            if (roll < 0.10) {
                val top = b.random.nextInt(-3, 1)
                for (y in -4 until top) b.mirror(x, y, z, KELP_PLANT)
                b.mirror(x, top, z, KELP)
            } else if (roll < 0.35) {
                b.mirror(x, -4, z, SEAGRASS)
            }
        }
    }

    /** A square tower with a stepped roof, centred on a corner of the wall. */
    private fun tower(b: BlueprintBuilder, cx: Int, cz: Int) {
        for (dx in -4..4) for (dz in -4..4) {
            val edge = abs(dx) == 4 || abs(dz) == 4
            val corner = abs(dx) == 4 && abs(dz) == 4
            val faceCentre = edge && (dx == 0 || dz == 0)
            for (y in FLOOR_BOTTOM..TOWER_TOP) {
                val block = when {
                    corner -> DARK_PRISMARINE
                    faceCentre && (y == 7 || y == 12) -> SEA_LANTERN
                    y % 5 == 0 -> DARK_PRISMARINE
                    else -> bricks.pick(b.random)
                }
                b.mirror(cx + dx, y, cz + dz, block)
            }
        }
        for (step in 0..3) {
            val size = 4 - step
            for (dx in -size..size) for (dz in -size..size) {
                val rim = abs(dx) == size || abs(dz) == size
                b.mirror(cx + dx, TOWER_TOP + 1 + step, cz + dz, if (rim) DARK_PRISMARINE else PRISMARINE_BRICKS)
            }
        }
        b.mirror(cx, TOWER_TOP + 5, cz, SEA_LANTERN)
    }

    /** A two-step round dais in the centre with lantern posts. */
    private fun buildDais(b: BlueprintBuilder) {
        for (x in -7..7) for (z in -7..0) {
            val distance = sqrt((x * x + z * z).toDouble())
            when {
                distance <= 3.6 -> {
                    b.mirror(x, 1, z, DARK_PRISMARINE)
                    b.mirror(x, 2, z, if (x == 0 && z == 0) SEA_LANTERN else PRISMARINE_BRICKS)
                }

                distance <= 5.6 -> b.mirror(x, 1, z, DARK_PRISMARINE)
                distance <= 6.6 -> b.mirror(x, 1, z, PRISMARINE_BRICK_SLAB)
            }
        }
        for (x in listOf(-4, 4)) {
            b.mirror(x, 2, -3, PRISMARINE_WALL)
            b.mirror(x, 3, -3, PRISMARINE_WALL)
            b.mirror(x, 4, -3, SEA_LANTERN)
        }
    }

    /** Columns in pairs left and right of the centre line; some of them are broken. */
    private fun buildColonnades(b: BlueprintBuilder) {
        val bases = listOf(12 to -6, 12 to -15, 22 to -9, 22 to -21, 7 to -25)
        for ((ax, z) in bases) {
            val broken = b.random.nextDouble() < 0.35
            val height = if (broken) b.random.nextInt(2, 5) else b.random.nextInt(7, 10)
            column(b, ax, z, height, broken)
            column(b, -ax, z, height, broken)
        }
    }

    private fun column(b: BlueprintBuilder, x: Int, z: Int, height: Int, broken: Boolean) {
        for (dx in -1..1) for (dz in -1..1) b.mirror(x + dx, 1, z + dz, DARK_PRISMARINE)
        val top = 1 + height
        for (y in 2..top) for ((dx, dz) in plus) {
            val arm = dx != 0 || dz != 0
            if (broken && y == top && arm && b.random.nextBoolean()) continue
            val block = when {
                !arm -> PRISMARINE_BRICKS
                y % 3 == 0 -> DARK_PRISMARINE
                else -> PRISMARINE
            }
            b.mirror(x + dx, y, z + dz, block)
        }
        if (broken) {
            repeat(3) {
                val dx = b.random.nextInt(-3, 4)
                val dz = b.random.nextInt(-3, 4)
                if (abs(dx) >= 2 || abs(dz) >= 2) b.mirror(x + dx, 1, z + dz, rubble.pick(b.random))
            }
        } else {
            for (dx in -1..1) for (dz in -1..1) b.mirror(x + dx, top + 1, z + dz, DARK_PRISMARINE)
            b.mirror(x, top + 1, z, SEA_LANTERN)
            b.mirror(x, top + 2, z, DARK_PRISMARINE_SLAB)
        }
    }

    /** Ruined two-high walls at the flanks and a low, jumpable parapet in front of the dais. */
    private fun buildRuins(b: BlueprintBuilder) {
        for (ax in 16..20) {
            val upper = b.random.nextDouble() < 0.7
            for (x in listOf(ax, -ax)) {
                b.mirror(x, 1, -16, bricks.pick(b.random))
                if (upper) b.mirror(x, 2, -16, bricks.pick(b.random))
            }
        }
        for (x in listOf(-17, 17)) b.mirror(x, 1, -17, PRISMARINE_BRICK_SLAB)
        for (ax in 2..5) for (x in listOf(ax, -ax)) {
            b.mirror(x, 1, -12, if (ax == 5) PRISMARINE_BRICK_SLAB else PRISMARINE_BRICKS)
        }
    }

    /** Kelp-like strands made of blocks in the corners of the courtyard (no water). */
    private fun buildKelp(b: BlueprintBuilder) {
        for (side in listOf(-1, 1)) repeat(5) {
            val x = side * b.random.nextInt(24, 29)
            val z = -b.random.nextInt(24, 29)
            val height = b.random.nextInt(2, 5)
            if (abs(x) == 25 && abs(z) == 25) return@repeat // keep the floor lantern uncovered
            b.mirror(x, 1, z, if (b.random.nextBoolean()) DEAD_TUBE_CORAL_BLOCK else DRIED_KELP_BLOCK)
            for (y in 2..height) b.mirror(x, y, z, DRIED_KELP_BLOCK)
            b.mirror(x, height + 1, z, MOSS_BLOCK)
        }
    }

    /** Sea lanterns flanking the spectator spot on top of the east wall. */
    private fun buildSpectatorBalcony(b: BlueprintBuilder) {
        b.mirror(HALF + 1, WALL_TOP + 1, -3, SEA_LANTERN)
        b.mirror(HALF + 3, WALL_TOP + 1, -3, SEA_LANTERN)
        b.mirror(HALF + 3, WALL_TOP + 1, 0, PRISMARINE_WALL)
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

private fun <T> List<T>.pick(random: Random): T = this[random.nextInt(size)]
