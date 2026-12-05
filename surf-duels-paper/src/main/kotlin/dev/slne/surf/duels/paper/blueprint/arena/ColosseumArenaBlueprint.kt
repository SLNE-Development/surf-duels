package dev.slne.surf.duels.paper.blueprint.arena

import dev.slne.surf.duels.paper.blueprint.ArenaBlueprint
import dev.slne.surf.duels.paper.blueprint.ArenaBlueprintResult
import dev.slne.surf.duels.paper.blueprint.BlueprintBuilder
import org.bukkit.Material
import org.bukkit.Material.*
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Kolosseum: a round stone-brick amphitheater. The fight takes place on a raised 61x61 sand stage with an inlaid
 * emblem, froglight lamps, broken pillars and fallen drums as cover. Around the stage (outside the bounds) lie a
 * sunken sand pit with gates, the podium wall with a terracotta frieze and wool banners, tiered stands with aisles
 * and a box for spectators, and a tall outer wall with banners and lanterns.
 *
 * Everything is generated for the north half (z <= 0) and mirrored onto the south half.
 */
object ColosseumArenaBlueprint : ArenaBlueprint {
    override val id = "colosseum"
    override val displayName = "Kolosseum"
    override val iconMaterial = "CHISELED_STONE_BRICKS"
    override val tags = setOf("sword", "build")

    private const val HALF = 30
    private const val FLOOR_BOTTOM = -6
    private const val BOUNDS_TOP = 30
    private const val FOUNDATION = -8
    private const val PIT_FLOOR = -5
    private const val PODIUM_IN = 44.0
    private const val STANDS_IN = 47.0
    private const val OUTER_IN = 61.0
    private const val OUTER_OUT = 63.0
    private const val PODIUM_TOP = 4
    private const val OUTER_TOP = 24
    private const val EXTENT = 63
    private const val SPAWN_Z = 22
    private const val SPECTATOR_X = 52

    private val foundation = listOf(STONE, STONE, ANDESITE, COBBLESTONE)
    private val stoneBricks = listOf(STONE_BRICKS, STONE_BRICKS, STONE_BRICKS, CRACKED_STONE_BRICKS, MOSSY_STONE_BRICKS)
    private val pillarBlocks = listOf(STONE_BRICKS, STONE_BRICKS, CRACKED_STONE_BRICKS, POLISHED_ANDESITE)
    private val rubble = listOf(CRACKED_STONE_BRICKS, COBBLESTONE, ANDESITE, STONE_BRICK_SLAB, STONE_BRICK_SLAB)
    private val pitGround = listOf(SAND, SAND, SAND, GRAVEL, COARSE_DIRT)
    private val plus = listOf(0 to 0, 1 to 0, -1 to 0, 0 to 1, 0 to -1)

    override fun build(builder: BlueprintBuilder): ArenaBlueprintResult {
        for (x in -EXTENT..EXTENT) for (z in -EXTENT..0) {
            val radius = sqrt((x * x + z * z).toDouble())
            // 0° points east (+x), 180° west; mirrored, so only 0..180 is needed
            val angle = Math.toDegrees(atan2(abs(z).toDouble(), x.toDouble()))
            when {
                abs(x) <= HALF && abs(z) <= HALF -> stageColumn(builder, x, z)
                radius < PODIUM_IN -> pitColumn(builder, x, z)
                radius < STANDS_IN -> podiumColumn(builder, x, z, radius, angle)
                radius < OUTER_IN -> standsColumn(builder, x, z, radius, angle)
                radius < OUTER_OUT -> outerWallColumn(builder, x, z, radius, angle)
            }
        }
        buildLamps(builder)
        buildEmblem(builder)
        buildPillars(builder)
        buildFallenDrums(builder)
        buildPitStubs(builder)

        return ArenaBlueprintResult(
            spawn1 = builder.position(0.5, 1.0, -SPAWN_Z + 0.5, 0.5, SPAWN_Z + 0.5),
            spawn2 = builder.position(0.5, 1.0, SPAWN_Z + 0.5, 0.5, -SPAWN_Z + 0.5),
            spectatorSpawn = builder.position(SPECTATOR_X + 0.5, seatTop(SPECTATOR_X.toDouble()) + 1.0, 0.5, 0.5, 0.5),
            bounds = builder.bounds(-HALF, FLOOR_BOTTOM, -HALF, HALF, BOUNDS_TOP, HALF),
            minY = builder.absoluteY(-10),
        )
    }

    /** Stone below, sand on top, a stone-brick face and an andesite curb at the edge. */
    private fun stageColumn(b: BlueprintBuilder, x: Int, z: Int) {
        val edge = abs(x) == HALF || abs(z) == HALF
        if (edge) {
            for (y in FLOOR_BOTTOM..-1) b.mirror(x, y, z, stoneBricks.pick(b.random))
            b.mirror(x, 0, z, POLISHED_ANDESITE)
            return
        }
        for (y in FLOOR_BOTTOM..-2) b.mirror(x, y, z, foundation.pick(b.random))
        b.mirror(x, -1, z, STONE)
        val roll = b.random.nextDouble()
        b.mirror(x, 0, z, if (roll < 0.88) SAND else if (roll < 0.94) SANDSTONE else GRAVEL)
    }

    private fun pitColumn(b: BlueprintBuilder, x: Int, z: Int) {
        for (y in FOUNDATION until PIT_FLOOR) b.mirror(x, y, z, foundation.pick(b.random))
        b.mirror(x, PIT_FLOOR, z, pitGround.pick(b.random))
        val roll = b.random.nextDouble()
        if (roll < 0.02) b.mirror(x, PIT_FLOOR + 1, z, DEAD_BUSH)
        else if (roll < 0.03) b.mirror(x, PIT_FLOOR + 1, z, rubble.pick(b.random))
    }

    /** The podium wall: frieze, banners and gates on its inner face, a railing with lanterns on top. */
    private fun podiumColumn(b: BlueprintBuilder, x: Int, z: Int, radius: Double, angle: Double) {
        val inner = radius < PODIUM_IN + 1
        val arc = Math.toRadians(angle) * PODIUM_IN
        val gateAngle = angle < 3.5 || abs(angle - 90) < 3.5 || angle > 176.5
        val gate = gateAngle && radius < PODIUM_IN + 2
        val banner = inner && arc.mod(14.0) < 2.0
        for (y in FOUNDATION..PODIUM_TOP) {
            val gateHeight = y in PIT_FLOOR + 1..-1
            if (gate && gateHeight) continue // the gate opening stays air
            val block = when {
                y == PODIUM_TOP -> POLISHED_ANDESITE
                gateAngle && gateHeight -> BLACKSTONE // dark back of the gate
                gate && y == 0 -> CHISELED_STONE_BRICKS
                inner && y == PODIUM_TOP - 1 -> if (arc.mod(4.0) < 2.0) RED_TERRACOTTA else YELLOW_TERRACOTTA
                banner && y == -1 -> YELLOW_WOOL
                banner && y in 0..2 -> RED_WOOL
                else -> stoneBricks.pick(b.random)
            }
            b.mirror(x, y, z, block)
        }
        if (inner) {
            b.mirror(x, PODIUM_TOP + 1, z, STONE_BRICK_WALL)
            if (arc.mod(7.0) < 1.0) b.mirror(x, PODIUM_TOP + 2, z, LANTERN)
        }
    }

    /** Tiered seats rising one block per row, with radial aisles and a coloured box east and west. */
    private fun standsColumn(b: BlueprintBuilder, x: Int, z: Int, radius: Double, angle: Double) {
        val row = (radius - STANDS_IN).toInt()
        val top = seatTop(radius)
        val nearestAisle = ((angle + 15).mod(30.0)) - 15
        val aisle = abs(Math.toRadians(nearestAisle) * radius) < 1.0
        val box = (angle < 10 || angle > 170) && row <= 5
        for (y in FOUNDATION until top) b.mirror(x, y, z, foundation.pick(b.random))
        val seat = when {
            aisle -> if (row % 3 == 1) SHROOMLIGHT else SMOOTH_STONE
            box -> if (row == 0) YELLOW_WOOL else RED_WOOL
            row % 2 == 0 -> POLISHED_ANDESITE
            else -> STONE_BRICKS
        }
        b.mirror(x, top, z, seat)
    }

    /** The outer wall: arcaded outside, banners on the inside above the stands, merlons and lanterns on top. */
    private fun outerWallColumn(b: BlueprintBuilder, x: Int, z: Int, radius: Double, angle: Double) {
        val inner = radius < OUTER_IN + 1
        val arc = Math.toRadians(angle) * OUTER_IN
        val pier = arc.mod(8.0) < 2.0
        val banner = inner && arc.mod(16.0) in 7.0..9.0
        val bannerTop = OUTER_TOP - 1
        for (y in FOUNDATION..OUTER_TOP) {
            if (!inner && !pier && y > 0 && y.mod(6) in 2..4) continue // arcade openings
            val block = when {
                y == OUTER_TOP -> POLISHED_ANDESITE
                banner && y == bannerTop - 4 -> YELLOW_WOOL
                banner && y in bannerTop - 3..bannerTop -> RED_WOOL
                y.mod(6) == 0 -> CHISELED_STONE_BRICKS
                else -> stoneBricks.pick(b.random)
            }
            b.mirror(x, y, z, block)
        }
        if (!inner && arc.mod(4.0) < 2.0) b.mirror(x, OUTER_TOP + 1, z, STONE_BRICKS)
        if (inner && arc.mod(10.0) < 1.0) b.mirror(x, OUTER_TOP + 1, z, LANTERN)
    }

    /** Ochre froglights inlaid in smooth sandstone, on an 8-block grid. */
    private fun buildLamps(b: BlueprintBuilder) {
        for (x in -24..24 step 8) for (z in -24..0 step 8) {
            if (x * x + z * z < 49) continue // emblem
            for ((dx, dz) in plus) b.mirror(x + dx, 0, z + dz, if (dx == 0 && dz == 0) OCHRE_FROGLIGHT else SMOOTH_SANDSTONE)
        }
    }

    /** A round terracotta emblem with a cross in the centre of the stage. */
    private fun buildEmblem(b: BlueprintBuilder) {
        for (x in -6..6) for (z in -6..0) {
            val distance = sqrt((x * x + z * z).toDouble())
            val block = when {
                x == 0 && z == 0 -> OCHRE_FROGLIGHT
                distance > 5.5 -> continue
                distance > 4.5 -> RED_TERRACOTTA
                distance > 3.5 -> YELLOW_TERRACOTTA
                x == 0 || z == 0 -> RED_TERRACOTTA
                else -> WHITE_TERRACOTTA
            }
            b.mirror(x, 0, z, block)
        }
    }

    /** Broken pillars with lanterns on top, in pairs left and right of the centre line. */
    private fun buildPillars(b: BlueprintBuilder) {
        val bases = listOf(0 to -11, 10 to -10, 20 to -4, 14 to -19, 22 to -14)
        for ((ax, z) in bases) {
            val height = b.random.nextInt(3, 8)
            brokenPillar(b, ax, z, height)
            if (ax != 0) brokenPillar(b, -ax, z, height)
        }
    }

    private fun brokenPillar(b: BlueprintBuilder, x: Int, z: Int, height: Int) {
        for (dx in -1..1) for (dz in -1..1) {
            b.mirror(x + dx, 1, z + dz, if (dx != 0 && dz != 0) CHISELED_STONE_BRICKS else STONE_BRICKS)
        }
        val top = 1 + height
        for (y in 2..top) for ((dx, dz) in plus) {
            val arm = dx != 0 || dz != 0
            if (y == top && arm && b.random.nextBoolean()) continue
            b.mirror(x + dx, y, z + dz, pillarBlocks.pick(b.random))
        }
        b.mirror(x, top + 1, z, LANTERN)
        repeat(2) {
            val dx = b.random.nextInt(-3, 4)
            val dz = b.random.nextInt(-3, 4)
            if (abs(dx) >= 2 || abs(dz) >= 2) b.mirror(x + dx, 1, z + dz, rubble.pick(b.random))
        }
    }

    /** Low, jumpable column drums lying in front of each spawn. */
    private fun buildFallenDrums(b: BlueprintBuilder) {
        for (ax in 4..6) for (x in listOf(ax, -ax)) b.mirror(x, 1, -16, if (ax == 5) CHISELED_STONE_BRICKS else STONE_BRICKS)
        for (x in listOf(-7, 7)) b.mirror(x, 1, -16, STONE_BRICK_SLAB)
        for (x in listOf(-3, 3)) b.mirror(x, 1, -16, STONE_BRICK_SLAB)
    }

    /** Column stumps standing in the sunken pit. */
    private fun buildPitStubs(b: BlueprintBuilder) {
        for (degrees in listOf(15.0, 75.0, 105.0, 165.0)) {
            val radians = Math.toRadians(degrees)
            val x = (cos(radians) * 38).toInt()
            val z = -(sin(radians) * 38).toInt()
            val height = b.random.nextInt(2, 5)
            for (y in PIT_FLOOR + 1..PIT_FLOOR + height) for ((dx, dz) in plus) {
                b.mirror(x + dx, y, z + dz, pillarBlocks.pick(b.random))
            }
        }
    }

    /** The seat height of a stands row, one block higher per block of radius. */
    private fun seatTop(radius: Double) = PODIUM_TOP + 1 + (radius - STANDS_IN).toInt()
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
