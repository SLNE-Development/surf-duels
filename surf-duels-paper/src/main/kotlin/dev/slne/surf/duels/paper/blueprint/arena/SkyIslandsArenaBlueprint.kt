package dev.slne.surf.duels.paper.blueprint.arena

import dev.slne.surf.duels.paper.blueprint.ArenaBlueprint
import dev.slne.surf.duels.paper.blueprint.ArenaBlueprintResult
import dev.slne.surf.duels.paper.blueprint.BlueprintBuilder
import org.bukkit.Material
import org.bukkit.block.data.BlockData
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Himmelsinseln: floating islands over the void for build and bridge fights.
 *
 * Each player starts on a grassy spawn island with two small trees; between them float a large middle island with a
 * low hill, two stepping islands per side and two raised flank islands on the z = 0 line. The undersides taper
 * from grass and dirt through ore-speckled stone down to deepslate, with glowstone hanging below. Falling into the
 * void is death.
 *
 * Layout: playable x -28..28, z -31..30 (57 x 62), mirrored across z = 0 (block z <-> -1 - z).
 */
object SkyIslandsArenaBlueprint : ArenaBlueprint {
    override val id = "skyislands"
    override val displayName = "Himmelsinseln"
    override val iconMaterial = "GRASS_BLOCK"
    override val tags = setOf("build", "bridge")

    private const val HALF_X = 28
    private const val HALF_Z = 31
    private const val SPAWN_Z = -23

    /** An island of the negative-z half; [x] is a block x, [z] a column-center z (block z + 0.5). */
    private class Island(
        val x: Double,
        val z: Double,
        val radius: Double,
        val top: Int,
        val depth: Int,
        val hill: Int = 0,
        val light: Material? = null,
    )

    private val islands = listOf(
        Island(0.0, -23.0, 7.0, 0, 11), // spawn island
        Island(0.0, 0.0, 8.5, 0, 14, hill = 2), // middle island, spans z = 0
        Island(-12.0, -12.5, 3.0, 0, 5, light = Material.PEARLESCENT_FROGLIGHT), // stepping islands
        Island(12.0, -12.5, 3.0, 0, 5, light = Material.PEARLESCENT_FROGLIGHT),
        Island(-21.0, 0.0, 4.0, 2, 7, light = Material.VERDANT_FROGLIGHT), // raised flank islands, span z = 0
        Island(21.0, 0.0, 4.0, 2, 7, light = Material.VERDANT_FROGLIGHT),
    )

    private class Tree(val x: Int, val z: Int, val log: Material, val leaves: String, val height: Int)

    private val trees = listOf(
        Tree(-4, -27, Material.OAK_LOG, "minecraft:oak_leaves[persistent=true]", 4),
        Tree(5, -26, Material.BIRCH_LOG, "minecraft:birch_leaves[persistent=true]", 5),
        Tree(-5, -4, Material.OAK_LOG, "minecraft:azalea_leaves[persistent=true]", 4),
        Tree(5, -5, Material.OAK_LOG, "minecraft:flowering_azalea_leaves[persistent=true]", 4),
    )

    /** Lamp posts in front of the spawn. */
    private val lampPosts = listOf(-3 to -19, 3 to -19)

    private val soil = listOf(Material.DIRT, Material.DIRT, Material.DIRT, Material.COARSE_DIRT, Material.ROOTED_DIRT)
    private val stone = listOf(
        Material.STONE, Material.STONE, Material.STONE, Material.STONE, Material.ANDESITE, Material.ANDESITE,
        Material.GRANITE, Material.COBBLESTONE, Material.TUFF,
    )
    private val deep = listOf(
        Material.DEEPSLATE, Material.DEEPSLATE, Material.DEEPSLATE, Material.COBBLED_DEEPSLATE, Material.TUFF,
    )
    private val ores = listOf(
        Material.COAL_ORE, Material.COAL_ORE, Material.COAL_ORE, Material.IRON_ORE, Material.IRON_ORE,
        Material.COPPER_ORE, Material.COPPER_ORE, Material.LAPIS_ORE, Material.GOLD_ORE,
    )
    private val deepOres = listOf(
        Material.DEEPSLATE_COAL_ORE, Material.DEEPSLATE_IRON_ORE, Material.DEEPSLATE_COPPER_ORE,
        Material.DEEPSLATE_LAPIS_ORE, Material.DEEPSLATE_GOLD_ORE,
    )
    private val plants = listOf(
        Material.SHORT_GRASS, Material.SHORT_GRASS, Material.SHORT_GRASS, Material.FERN, Material.POPPY,
        Material.DANDELION, Material.CORNFLOWER, Material.OXEYE_DAISY, Material.AZURE_BLUET,
    )

    override fun build(builder: BlueprintBuilder): ArenaBlueprintResult {
        val tops = LinkedHashMap<Pair<Int, Int>, Int>()
        val bottoms = LinkedHashMap<Pair<Int, Int>, Int>()
        buildIslands(builder, tops, bottoms)
        buildDecoration(builder, tops)
        buildTrees(builder, tops)
        buildLights(builder, tops, bottoms)

        return ArenaBlueprintResult(
            spawn1 = builder.position(0.5, 1.0, SPAWN_Z + 0.5, 0.5, -SPAWN_Z - 0.5),
            spawn2 = builder.position(0.5, 1.0, -SPAWN_Z - 0.5, 0.5, SPAWN_Z + 0.5),
            spectatorSpawn = builder.position(-34.5, 18.0, 0.0, 0.5, 0.0),
            bounds = builder.bounds(-HALF_X, -8, -HALF_Z, HALF_X, 30, HALF_Z - 1),
            minY = builder.absoluteY(-12),
        )
    }

    private fun buildIslands(b: BlueprintBuilder, tops: MutableMap<Pair<Int, Int>, Int>, bottoms: MutableMap<Pair<Int, Int>, Int>) {
        for (x in -HALF_X..HALF_X) for (z in -HALF_Z..-1) {
            val jitter = b.random.nextDouble(-0.6, 0.6)
            val pz = z + 0.5
            val island = islands.firstOrNull { hypot(x - it.x, pz - it.z) <= it.radius + jitter } ?: continue
            val t = (hypot(x - island.x, pz - island.z) / island.radius).coerceAtMost(1.0)

            val hill = if (t < 0.5) (island.hill * (1 - t / 0.5)).roundToInt() else 0
            val top = island.top + hill
            val thickness = (2 + (island.depth - 2) * sqrt(1 - t * t)).roundToInt() + b.random.nextInt(2)
            val bottom = island.top - thickness + 1
            val deepFrom = bottom + thickness / 3

            for (y in bottom..top) {
                val material = when {
                    y == top -> if (b.random.nextDouble() < 0.08) Material.MOSS_BLOCK else Material.GRASS_BLOCK
                    top - y <= 2 -> b.pick(soil)
                    y < deepFrom -> if (b.random.nextDouble() < 0.07) b.pick(deepOres) else b.pick(deep)
                    else -> if (b.random.nextDouble() < 0.07) b.pick(ores) else b.pick(stone)
                }
                b.mirrored(x, y, z, material)
            }
            tops[x to z] = top
            bottoms[x to z] = bottom
        }
    }

    /** Grass and flowers, keeping the spawn spot clear. */
    private fun buildDecoration(b: BlueprintBuilder, tops: Map<Pair<Int, Int>, Int>) {
        for ((column, top) in tops) {
            val (x, z) = column
            if (hypot(x.toDouble(), (z - SPAWN_Z).toDouble()) < 2.5) continue
            if (b.get(x, top, z) != Material.GRASS_BLOCK) continue
            if (b.random.nextDouble() < 0.12) b.mirrored(x, top + 1, z, b.pick(plants))
        }
    }

    private fun buildTrees(b: BlueprintBuilder, tops: Map<Pair<Int, Int>, Int>) {
        for (tree in trees) {
            val ground = tops[tree.x to tree.z] ?: continue
            val leaves = b.data(tree.leaves)
            val crown = ground + tree.height
            b.mirrored(tree.x, ground, tree.z, Material.DIRT)
            for (y in ground + 1..crown) b.mirrored(tree.x, y, tree.z, tree.log)

            for (dy in -1..1) {
                val radius = if (dy < 1) 2 else 1
                for (dx in -radius..radius) for (dz in -radius..radius) {
                    if (dx == 0 && dz == 0 && dy < 1) continue
                    if (abs(dx) == radius && abs(dz) == radius && (dy == 1 || b.random.nextBoolean())) continue
                    val (x, y, z) = Triple(tree.x + dx, crown + dy, tree.z + dz)
                    if (b.get(x, y, z).isAir) b.mirrored(x, y, z, leaves)
                }
            }
            for ((dx, dz) in listOf(0 to 0, 1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                b.mirrored(tree.x + dx, crown + 2, tree.z + dz, leaves)
            }
            // A glowing heart inside the canopy.
            b.mirrored(tree.x, crown + 1, tree.z, Material.SHROOMLIGHT)
        }
    }

    private fun buildLights(b: BlueprintBuilder, tops: Map<Pair<Int, Int>, Int>, bottoms: Map<Pair<Int, Int>, Int>) {
        val wall = Material.MOSSY_COBBLESTONE_WALL
        for ((x, z) in lampPosts) {
            val ground = tops[x to z] ?: continue
            b.mirrored(x, ground + 1, z, wall)
            b.mirrored(x, ground + 2, z, wall)
            b.mirrored(x, ground + 3, z, Material.OCHRE_FROGLIGHT)
        }
        for (island in islands) {
            val x = island.x.roundToInt()
            val z = floor(island.z - 0.5).toInt()
            island.light?.let { light -> tops[x to z]?.let { b.mirrored(x, it, z, light) } }
            // Glowstone hanging below each island.
            val bottom = bottoms[x to z] ?: continue
            b.mirrored(x, bottom - 1, z, Material.GLOWSTONE)
            if (island.depth >= 7) {
                b.mirrored(x, bottom - 2, z, Material.GLOWSTONE)
                b.mirrored(x + 1, bottom - 1, z, Material.GLOWSTONE)
                b.mirrored(x - 1, bottom - 1, z, Material.GLOWSTONE)
            }
        }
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
