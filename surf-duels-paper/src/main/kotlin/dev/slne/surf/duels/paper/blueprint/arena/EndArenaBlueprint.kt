package dev.slne.surf.duels.paper.blueprint.arena

import dev.slne.surf.duels.paper.blueprint.ArenaBlueprint
import dev.slne.surf.duels.paper.blueprint.ArenaBlueprintResult
import dev.slne.surf.duels.paper.blueprint.BlueprintBuilder
import org.bukkit.Material
import org.bukkit.block.data.BlockData
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * End-Arena: a floating end stone island in the void, styled after the End.
 *
 * A round platform (tapering underside, at least five blocks thick) carries an end stone brick ring and path,
 * a purpur dais with a glowing centre, four obsidian spikes, six purpur columns topped with end rods and
 * chorus trees. A few small end islands float outside the bounds. Falling off is death.
 *
 * Layout: playable x -32..32, z -33..32 (65 x 66 bounds, platform radius ~31), mirrored across z = 0
 * (block z <-> -1 - z).
 */
object EndArenaBlueprint : ArenaBlueprint {
    override val id = "end"
    override val displayName = "End-Arena"
    override val iconMaterial = "END_STONE"
    override val tags = setOf("crystal", "build")

    private const val HALF_X = 32
    private const val HALF_Z = 33
    private const val RADIUS = 30.5
    private const val SPAWN_Z = -23

    private class Spike(val x: Int, val z: Int, val radius: Double, val height: Int)

    private val spikes = listOf(Spike(-16, -11, 2.2, 14), Spike(16, -11, 2.2, 17))

    private val purpurColumns = listOf(-26 to -9, 26 to -9, -20 to -20, 20 to -20, -9 to -27, 9 to -27)

    /** Chorus trees on the platform (base on y = 1). */
    private val chorusTrees = listOf(-23 to -4, 23 to -4, -13 to -20, 13 to -20, -25 to -15, 25 to -15)

    private class MiniIsland(val x: Int, val z: Int, val radius: Double, val top: Int, val depth: Int)

    /** Decoration in the void, outside the bounds. */
    private val miniIslands = listOf(MiniIsland(-42, -15, 4.5, -3, 6), MiniIsland(41, -22, 3.5, 4, 5))

    private val underside = listOf(
        Material.END_STONE, Material.END_STONE, Material.END_STONE, Material.END_STONE, Material.END_STONE,
        Material.END_STONE_BRICKS,
    )
    private val obsidian = listOf(
        Material.OBSIDIAN, Material.OBSIDIAN, Material.OBSIDIAN, Material.OBSIDIAN, Material.OBSIDIAN,
        Material.OBSIDIAN, Material.OBSIDIAN, Material.CRYING_OBSIDIAN,
    )

    override fun build(builder: BlueprintBuilder): ArenaBlueprintResult {
        val endRod = builder.data("minecraft:end_rod[facing=up]")
        val purpurPillar = builder.data("minecraft:purpur_pillar[axis=y]")

        buildPlatform(builder)
        buildPattern(builder, purpurPillar)
        buildRingLights(builder)
        buildSpikes(builder, endRod)
        buildPurpurColumns(builder, purpurPillar, endRod)
        buildMiniIslands(builder)
        buildChorus(builder)

        return ArenaBlueprintResult(
            spawn1 = builder.position(0.5, 1.0, SPAWN_Z + 0.5, 0.5, -SPAWN_Z - 0.5),
            spawn2 = builder.position(0.5, 1.0, -SPAWN_Z - 0.5, 0.5, SPAWN_Z + 0.5),
            spectatorSpawn = builder.position(-38.5, 20.0, 0.0, 0.5, 0.0),
            bounds = builder.bounds(-HALF_X, -8, -HALF_Z, HALF_X, 30, HALF_Z - 1),
            minY = builder.absoluteY(-12),
        )
    }

    /** Distance of the column from the centre; x symmetric around block 0, z measured at the column centre. */
    private fun distance(x: Int, z: Int) = hypot(x.toDouble(), z + 0.5)

    private fun buildPlatform(b: BlueprintBuilder) {
        for (x in -HALF_X - 1..HALF_X + 1) for (z in -HALF_Z - 1..-1) {
            val jitter = b.random.nextDouble(-1.0, 1.0)
            val d = distance(x, z)
            if (d > RADIUS + jitter) continue
            val t = (d / RADIUS).coerceAtMost(1.0)
            val thickness = 5 + (11 * (1 - t * t)).roundToInt() + b.random.nextInt(2)
            for (y in -thickness + 1..0) b.mirrored(x, y, z, if (y == 0) Material.END_STONE else b.pick(underside))
        }
    }

    /** Spawn pads, the central dais, the brick ring and the path between them. */
    private fun buildPattern(b: BlueprintBuilder, purpurPillar: BlockData) {
        for (x in -HALF_X..HALF_X) for (z in -HALF_Z..-1) {
            if (b.get(x, 0, z) != Material.END_STONE) continue
            val d = distance(x, z)
            val spawnDistance = hypot(x.toDouble(), (z - SPAWN_Z).toDouble())
            when {
                spawnDistance <= 0.5 -> b.mirrored(x, 0, z, purpurPillar)
                spawnDistance <= 1.6 -> b.mirrored(x, 0, z, Material.PURPUR_BLOCK)
                spawnDistance <= 2.7 -> b.mirrored(x, 0, z, Material.END_STONE_BRICKS)
                d <= 1.6 -> {
                    b.mirrored(x, 0, z, Material.PURPLE_STAINED_GLASS)
                    b.mirrored(x, -1, z, Material.SEA_LANTERN)
                }

                d <= 4.5 -> b.mirrored(x, 0, z, Material.PURPUR_BLOCK)
                d <= 5.5 -> b.mirrored(x, 0, z, Material.END_STONE_BRICKS)
                d in 12.0..13.6 -> b.mirrored(x, 0, z, Material.END_STONE_BRICKS)
                x in -1..1 && z + 0.5 > -21 -> b.mirrored(x, 0, z, Material.END_STONE_BRICKS)
            }
        }
    }

    /** Sea lanterns set into the brick ring. */
    private fun buildRingLights(b: BlueprintBuilder) {
        for (i in 0 until 6) {
            val angle = Math.toRadians(15.0 + 30.0 * i)
            val x = (12.8 * cos(angle)).roundToInt()
            val z = (-12.8 * sin(angle) - 0.5).roundToInt()
            b.mirrored(x, 0, z, Material.SEA_LANTERN)
        }
    }

    /** End-style obsidian spikes with a glowing cap. */
    private fun buildSpikes(b: BlueprintBuilder, endRod: BlockData) {
        for (spike in spikes) {
            val r = spike.radius.toInt() + 2
            for (dx in -r..r) for (dz in -r..r) {
                val d = sqrt((dx * dx + dz * dz).toDouble())
                when {
                    d <= spike.radius -> for (y in 1..spike.height) b.mirrored(spike.x + dx, y, spike.z + dz, b.pick(obsidian))
                    d <= spike.radius + 1.3 -> b.mirrored(spike.x + dx, 0, spike.z + dz, Material.END_STONE_BRICKS)
                }
            }
            b.mirrored(spike.x, spike.height + 1, spike.z, Material.PEARLESCENT_FROGLIGHT)
            b.mirrored(spike.x, spike.height + 2, spike.z, endRod)
        }
    }

    private fun buildPurpurColumns(b: BlueprintBuilder, purpurPillar: BlockData, endRod: BlockData) {
        val height = 7
        for ((x, z) in purpurColumns) {
            for (dx in -1..1) for (dz in -1..1) b.mirrored(x + dx, 0, z + dz, Material.END_STONE_BRICKS)
            b.mirrored(x, 1, z, Material.PURPUR_BLOCK)
            for (y in 2 until height) b.mirrored(x, y, z, purpurPillar)
            b.mirrored(x, height, z, Material.PURPUR_BLOCK)
            b.mirrored(x, height + 1, z, endRod)
            // Purple light sockets halfway up.
            b.mirrored(x, height / 2 + 1, z, Material.PEARLESCENT_FROGLIGHT)
        }
    }

    private fun buildMiniIslands(b: BlueprintBuilder) {
        for (island in miniIslands) {
            val r = island.radius.toInt() + 1
            for (dx in -r..r) for (dz in -r..r) {
                val d = sqrt((dx * dx + dz * dz).toDouble())
                if (d > island.radius + b.random.nextDouble(-0.5, 0.5)) continue
                val t = d / island.radius
                val thickness = 1 + ((island.depth - 1) * (1 - t * t)).coerceAtLeast(0.0).roundToInt()
                for (y in island.top - thickness + 1..island.top) b.mirrored(island.x + dx, y, island.z + dz, Material.END_STONE)
            }
        }
    }

    /** Chorus trees made of chorus plant blocks with matching connections, ending in dead chorus flowers. */
    private fun buildChorus(b: BlueprintBuilder) {
        val plants = HashSet<Triple<Int, Int, Int>>()
        val flowers = LinkedHashSet<Triple<Int, Int, Int>>()
        val bases = chorusTrees.map { (x, z) -> Triple(x, 1, z) } + miniIslands.map { Triple(it.x, it.top + 1, it.z) }

        for ((x, y, z) in bases) {
            b.mirrored(x, y - 1, z, Material.END_STONE)
            val half = HashSet<Triple<Int, Int, Int>>()
            val halfFlowers = HashSet<Triple<Int, Int, Int>>()
            growChorus(b, x, y, z, half, halfFlowers)
            for ((px, py, pz) in half) plants += listOf(Triple(px, py, pz), Triple(px, py, -1 - pz))
            for ((px, py, pz) in halfFlowers) flowers += listOf(Triple(px, py, pz), Triple(px, py, -1 - pz))
        }
        plants.removeAll(flowers)

        fun occupied(x: Int, y: Int, z: Int) = Triple(x, y, z).let { it in plants || it in flowers }

        for ((x, y, z) in plants.sortedWith(compareBy({ it.first }, { it.second }, { it.third }))) {
            val down = occupied(x, y - 1, z) || b.get(x, y - 1, z) == Material.END_STONE
            val spec = "minecraft:chorus_plant[north=${occupied(x, y, z - 1)},east=${occupied(x + 1, y, z)}," +
                "south=${occupied(x, y, z + 1)},west=${occupied(x - 1, y, z)},up=${occupied(x, y + 1, z)},down=$down]"
            b.set(x, y, z, b.data(spec))
        }
        val flower = b.data("minecraft:chorus_flower[age=5]")
        for ((x, y, z) in flowers) b.set(x, y, z, flower)
    }

    private fun growChorus(
        b: BlueprintBuilder,
        x0: Int,
        baseY: Int,
        z0: Int,
        plants: MutableSet<Triple<Int, Int, Int>>,
        flowers: MutableSet<Triple<Int, Int, Int>>,
    ) {
        val stem = 3 + b.random.nextInt(3)
        for (y in baseY until baseY + stem) plants += Triple(x0, y, z0)
        val nodeY = baseY + stem - 1

        val directions = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).shuffled(b.random)
        for ((dx, dz) in directions.take(2 + b.random.nextInt(2))) {
            val length = 1 + b.random.nextInt(2)
            for (i in 1..length) plants += Triple(x0 + dx * i, nodeY, z0 + dz * i)
            val bx = x0 + dx * length
            val bz = z0 + dz * length
            val rise = 1 + b.random.nextInt(3)
            for (j in 1..rise) plants += Triple(bx, nodeY + j, bz)
            flowers += Triple(bx, nodeY + rise + 1, bz)
        }
        val crown = 1 + b.random.nextInt(2)
        for (j in 1..crown) plants += Triple(x0, nodeY + j, z0)
        flowers += Triple(x0, nodeY + crown + 1, z0)
    }

    private fun BlueprintBuilder.mirrored(x: Int, y: Int, z: Int, material: Material) {
        set(x, y, z, material)
        set(x, y, -1 - z, material)
    }

    private fun BlueprintBuilder.mirrored(x: Int, y: Int, z: Int, data: BlockData) {
        set(x, y, z, data)
        set(x, y, -1 - z, data)
    }

    private fun BlueprintBuilder.pick(palette: List<Material>) = palette[random.nextInt(palette.size)]
}
