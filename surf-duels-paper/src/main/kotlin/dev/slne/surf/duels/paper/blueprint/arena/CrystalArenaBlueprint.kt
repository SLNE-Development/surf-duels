package dev.slne.surf.duels.paper.blueprint.arena

import dev.slne.surf.duels.paper.blueprint.ArenaBlueprint
import dev.slne.surf.duels.paper.blueprint.ArenaBlueprintResult
import dev.slne.surf.duels.paper.blueprint.BlueprintBuilder
import org.bukkit.Material
import org.bukkit.block.data.BlockData
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Crystal-Arena: a wide, mostly flat stone field for crystal and TNT fights.
 *
 * The floor is ten layers deep (stone over deepslate) on top of a bedrock sheet just below the bounds, so
 * explosions carve craters but never punch through. Low grassy hills give a little cover; the sky stays open.
 * A deepslate rim with lantern posts frames the field outside the bounds.
 *
 * Layout: playable x -30..30, z -30..29 (61 x 60), mirrored across z = 0 (block z <-> -1 - z), so both spawns
 * see the same terrain.
 */
object CrystalArenaBlueprint : ArenaBlueprint {
    override val id = "crystal"
    override val displayName = "Crystal-Arena"
    override val iconMaterial = "END_CRYSTAL"
    override val tags = setOf("crystal", "tnt", "build")

    private const val HALF_X = 30
    private const val HALF_Z = 30
    private const val RIM = 31
    private const val FLOOR_BOTTOM = -9
    private const val BEDROCK_Y = -10
    private const val SPAWN_Z = -23

    private class Bump(val x: Double, val z: Double, val radius: Double, val height: Double)

    /** Hills of the negative-z half (z in column centers); the other half is mirrored. */
    private val bumps = listOf(
        Bump(0.0, 0.0, 6.0, 2.2), // central mound, clipped at z = 0 and mirrored
        Bump(-17.0, -9.0, 6.5, 3.2), Bump(17.0, -9.0, 6.5, 3.2),
        Bump(-8.0, -15.0, 3.5, 1.6), Bump(8.0, -15.0, 3.5, 1.6),
        Bump(-24.0, -23.0, 5.0, 2.6), Bump(24.0, -23.0, 5.0, 2.6),
        Bump(-12.0, -27.0, 3.0, 1.4), Bump(12.0, -27.0, 3.0, 1.4),
    )

    private val surface = listOf(
        Material.STONE, Material.STONE, Material.STONE, Material.STONE, Material.ANDESITE, Material.ANDESITE,
        Material.ANDESITE, Material.TUFF, Material.TUFF, Material.COBBLESTONE, Material.MOSSY_COBBLESTONE,
    )
    private val slope = listOf(
        Material.MOSS_BLOCK, Material.MOSS_BLOCK, Material.COARSE_DIRT, Material.STONE, Material.STONE,
        Material.MOSSY_COBBLESTONE, Material.ANDESITE,
    )
    private val hillTop = listOf(
        Material.GRASS_BLOCK, Material.GRASS_BLOCK, Material.GRASS_BLOCK, Material.MOSS_BLOCK, Material.MOSS_BLOCK,
        Material.COARSE_DIRT,
    )
    private val soil = listOf(Material.DIRT, Material.DIRT, Material.DIRT, Material.ROOTED_DIRT, Material.COARSE_DIRT)
    private val stoneLayer = listOf(
        Material.STONE, Material.STONE, Material.STONE, Material.STONE, Material.ANDESITE, Material.ANDESITE,
        Material.TUFF, Material.TUFF, Material.COBBLESTONE,
    )
    private val deepLayer = listOf(
        Material.DEEPSLATE, Material.DEEPSLATE, Material.DEEPSLATE, Material.DEEPSLATE,
        Material.COBBLED_DEEPSLATE, Material.COBBLED_DEEPSLATE, Material.TUFF,
    )
    private val bottomLayer = listOf(
        Material.DEEPSLATE, Material.DEEPSLATE, Material.DEEPSLATE, Material.COBBLED_DEEPSLATE,
        Material.BLACKSTONE, Material.SMOOTH_BASALT,
    )
    private val rimStone = listOf(
        Material.DEEPSLATE_BRICKS, Material.DEEPSLATE_BRICKS, Material.CRACKED_DEEPSLATE_BRICKS,
        Material.DEEPSLATE_TILES,
    )

    override fun build(builder: BlueprintBuilder): ArenaBlueprintResult {
        val endRod = builder.data("minecraft:end_rod[facing=up]")
        buildFloor(builder)
        buildLights(builder)
        buildSpawnPad(builder)
        buildRim(builder, endRod)
        buildSpectatorBalcony(builder, endRod)

        return ArenaBlueprintResult(
            spawn1 = builder.position(0.5, 1.0, SPAWN_Z + 0.5, 0.5, -SPAWN_Z - 0.5),
            spawn2 = builder.position(0.5, 1.0, -SPAWN_Z - 0.5, 0.5, SPAWN_Z + 0.5),
            spectatorSpawn = builder.position(-39.5, 15.0, 0.0, 0.5, 0.0),
            bounds = builder.bounds(-HALF_X, -8, -HALF_Z, HALF_X, 30, HALF_Z - 1),
            minY = builder.absoluteY(-12),
        )
    }

    /** Terrain height (0..3) of the column, x symmetric around block 0, z measured at the column center. */
    private fun heightAt(x: Int, z: Int): Int {
        val pz = z + 0.5
        var height = 0.0
        for (bump in bumps) {
            val t = 1.0 - hypot(x - bump.x, pz - bump.z) / bump.radius
            if (t > 0) height = maxOf(height, bump.height * t * t * (3 - 2 * t))
        }
        return height.roundToInt()
    }

    private fun buildFloor(b: BlueprintBuilder) {
        for (x in -RIM..RIM) for (z in -RIM..-1) {
            val top = if (abs(x) == RIM || z == -RIM) 0 else heightAt(x, z)
            b.mirrored(x, BEDROCK_Y, z, Material.BEDROCK)
            for (y in FLOOR_BOTTOM..top) b.mirrored(x, y, z, layerMaterial(b, y, top))
            if (top >= 2 && b.random.nextDouble() < 0.25) b.mirrored(x, top + 1, z, Material.SHORT_GRASS)
        }
    }

    private fun layerMaterial(b: BlueprintBuilder, y: Int, top: Int): Material {
        val depth = top - y
        return when {
            depth == 0 -> b.pick(
                when {
                    top >= 2 -> hillTop
                    top == 1 -> slope
                    else -> surface
                },
            )

            depth <= 2 && top >= 1 -> b.pick(soil)
            y >= -3 -> b.pick(stoneLayer)
            y >= -7 -> b.pick(deepLayer)
            else -> b.pick(bottomLayer)
        }
    }

    /** Lights set flush into the ground on a 12-block grid. */
    private fun buildLights(b: BlueprintBuilder) {
        listOf(-24, -12, 0, 12, 24).forEachIndexed { i, x ->
            listOf(-27, -15, -4).forEachIndexed { j, z ->
                val light = if ((i + j) % 2 == 0) Material.SEA_LANTERN else Material.OCHRE_FROGLIGHT
                b.mirrored(x, heightAt(x, z), z, light)
                b.mirrored(x, heightAt(x, z) + 1, z, Material.AIR)
            }
        }
    }

    private fun buildSpawnPad(b: BlueprintBuilder) {
        for (x in -3..3) for (z in SPAWN_Z - 3..SPAWN_Z + 3) {
            val distance = hypot(x.toDouble(), (z - SPAWN_Z).toDouble())
            val material = when {
                distance <= 0.5 -> Material.CHISELED_STONE_BRICKS
                distance <= 1.5 -> Material.POLISHED_ANDESITE
                distance <= 2.6 -> Material.STONE_BRICKS
                else -> continue
            }
            b.mirrored(x, 0, z, material)
        }
    }

    /** Deepslate border wall just outside the bounds, with lantern posts every 8 blocks. */
    private fun buildRim(b: BlueprintBuilder, endRod: BlockData) {
        for (x in -RIM..RIM) for (z in -RIM..-1) {
            if (abs(x) != RIM && z != -RIM) continue
            for (y in FLOOR_BOTTOM..0) b.mirrored(x, y, z, b.pick(rimStone))
            val post = if (z == -RIM) x % 8 == 0 || abs(x) == RIM else z % 8 == 0 || z == -1
            if (post) {
                for (y in 1..4) b.mirrored(x, y, z, if (y % 2 == 1) Material.CHISELED_DEEPSLATE else Material.DEEPSLATE_TILES)
                b.mirrored(x, 5, z, if (abs(x) == RIM) Material.SEA_LANTERN else Material.OCHRE_FROGLIGHT)
                b.mirrored(x, 6, z, endRod)
            } else {
                b.mirrored(x, 1, z, Material.DEEPSLATE_BRICKS)
                b.mirrored(x, 2, z, Material.POLISHED_DEEPSLATE)
            }
        }
    }

    private fun buildSpectatorBalcony(b: BlueprintBuilder, endRod: BlockData) {
        for (x in -42..-37) for (z in -3..-1) {
            val edge = x == -42 || x == -37 || z == -3
            b.mirrored(x, 14, z, if (edge) Material.POLISHED_DEEPSLATE else Material.DEEPSLATE_TILES)
        }
        b.mirrored(-37, 14, -3, Material.SEA_LANTERN)
        b.mirrored(-37, 15, -3, endRod)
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
