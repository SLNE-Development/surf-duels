package dev.slne.surf.duels.paper.blueprint.lobby

import dev.slne.surf.duels.core.common.model.ArenaPosition
import dev.slne.surf.duels.paper.blueprint.BlueprintBuilder
import dev.slne.surf.duels.paper.blueprint.LobbyBlueprint
import dev.slne.surf.duels.paper.blueprint.LobbyBlueprintResult
import org.bukkit.Material
import org.bukkit.Material.*
import org.bukkit.block.data.BlockData
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The default duels lobby: a walled, medieval plaza on a floating sky island in a void world.
 *
 * Layout (relative to the origin, which is the floor level of the spawn; north is -z):
 * - the spawn in the middle of a dark inner court, looking north at the NPC row,
 * - the NPC row (ranked/unranked in the middle, on big podiums) in front of a castle keep with crossed swords,
 * - the walled Kit-Editor hall in the east, reached by an orange carpet path,
 * - three leaderboard walls in the west and one in the south, behind the fountain,
 * - an arena "portal" in the south-east, info podiums everywhere something needs explaining,
 * - a crenellated perimeter wall all around, so nobody falls into the void.
 *
 * Everything is placed through [BlueprintBuilder]; the randomness (floor wear, island shape) comes from its seeded
 * random, so a build is deterministic and can be repeated in place.
 */
object DuelsLobbyBlueprint : LobbyBlueprint {
    override val id = "default"
    override val displayName = "Duels-Lobby"

    /** Half the side of the plaza; the perimeter wall stands at this distance from the spawn. */
    private const val HALF = 36

    /** How high the air above the footprint is cleared before building. */
    private const val CLEAR_HEIGHT = 30

    /** Players fall back to the spawn this far below the lowest block of the island. */
    private const val VOID_MARGIN = 30

    // The Kit-Editor hall: outer walls; the interior is one block inside them, from y = 1 to HALL_CEILING - 1.
    private const val HALL_X1 = 20
    private const val HALL_X2 = 33
    private const val HALL_Z1 = -7
    private const val HALL_Z2 = 6
    private const val HALL_CEILING = 10

    private const val SPAWN_X = 0.5
    private const val SPAWN_Z = 0.5

    private val BRICKS = listOf(STONE_BRICKS, STONE_BRICKS, STONE_BRICKS, STONE_BRICKS, CRACKED_STONE_BRICKS, MOSSY_STONE_BRICKS)
    private val TERRACE = listOf(POLISHED_DEEPSLATE, POLISHED_DEEPSLATE, DEEPSLATE_TILES, DEEPSLATE_BRICKS)
    private val SOIL = listOf(DIRT, DIRT, COARSE_DIRT, ROOTED_DIRT, MOSS_BLOCK)
    private val ROCK = listOf(STONE, STONE, STONE, ANDESITE, TUFF, COBBLED_DEEPSLATE, DEEPSLATE)
    private val ORES = listOf(COAL_ORE, IRON_ORE, COPPER_ORE, DEEPSLATE_COAL_ORE, DEEPSLATE_IRON_ORE)
    private val PLANTS = listOf(SHORT_GRASS, SHORT_GRASS, SHORT_GRASS, FERN, POPPY, CORNFLOWER, ALLIUM, AZURE_BLUET, OXEYE_DAISY)

    /** An NPC with a big framed backdrop ("sign") behind it, colour coded by its role. */
    private class NpcStand(val role: String, val x: Int, val z: Int, val prominent: Boolean, val panel: Material, val icon: Material)

    private val STANDS = listOf(
        NpcStand("ranked", -3, -13, true, RED_CONCRETE, GOLD_BLOCK),
        NpcStand("unranked", 3, -13, true, LIME_CONCRETE, IRON_BLOCK),
        NpcStand("stats", -8, -11, false, LIGHT_BLUE_CONCRETE, LAPIS_BLOCK),
        NpcStand("kits", 8, -11, false, ORANGE_CONCRETE, WAXED_COPPER_BLOCK),
        NpcStand("info", -11, -7, false, YELLOW_CONCRETE, GLOWSTONE),
        NpcStand("info_layouts", 11, -7, false, ORANGE_TERRACOTTA, BOOKSHELF),
    )

    /** A small info podium (bookshelf top) and the point the NPC looks at. */
    private class InfoPodium(val key: String, val x: Int, val z: Int, val lookX: Double = SPAWN_X, val lookZ: Double = SPAWN_Z)

    private val INFO_PODIUMS = listOf(
        InfoPodium("info_welcome", 0, -5),
        InfoPodium("info_queue", 0, -9),
        InfoPodium("info_elo", -5, -8),
        InfoPodium("info_hidden_elo", 5, -8),
        InfoPodium("info_commands", -14, -3),
        InfoPodium("info_spectate", 6, 2),
        InfoPodium("info_after_match", -6, 2),
        InfoPodium("info_challenge", -14, 14),
        InfoPodium("info_kit_editor", 17, -5, 17.5, -0.5),
        InfoPodium("info_kit_slots", 31, -4, 26.5, -0.5),
        InfoPodium("info_arenas", 18, 16),
        InfoPodium("info_leaderboards", -27, -6),
        InfoPodium("info_tiers", -27, 6),
    )

    private val LAMPS = listOf(
        13 to -4, 13 to 3,
        -31 to -6, -31 to 6, -31 to -18, -31 to 18,
        -7 to 15, 7 to 15, -12 to 30, 12 to 30, -18 to 18,
        -18 to -16, 18 to -16, -20 to -30, 20 to -30,
        28 to -14, 28 to 14,
    )

    override fun build(builder: BlueprintBuilder): LobbyBlueprintResult {
        val noiseSeed = builder.random.nextLong()

        builder.fill(-HALF - 2, 1, -HALF - 2, HALF + 2, CLEAR_HEIGHT, HALF + 2, AIR)
        var lowestY = island(builder, noiseSeed)
        lowestY = minOf(lowestY, satellites(builder, noiseSeed))

        floor(builder)
        perimeter(builder)
        keep(builder)
        fountain(builder)
        kitPath(builder)
        kitHall(builder)
        arenaPortal(builder)
        groves(builder)
        LAMPS.forEach { (x, z) -> lampPost(builder, x, z) }

        val leaderboards = listOf(-12, 0, 12).map { z -> leaderboardWall(builder, -33, z, 1, 0) } +
            leaderboardWall(builder, 0, 33, 0, -1)

        val npcSpots = linkedMapOf<String, ArenaPosition>()
        STANDS.forEach { npcSpots[it.role] = npcStand(builder, it) }
        INFO_PODIUMS.forEach { npcSpots[it.key] = infoPodium(builder, it) }

        return LobbyBlueprintResult(
            spawn = builder.position(SPAWN_X, 1.0, SPAWN_Z, lookAtX = SPAWN_X, lookAtZ = -12.0),
            kitZone = builder.bounds(HALL_X1 + 1, 1, HALL_Z1 + 1, HALL_X2 - 1, HALL_CEILING - 1, HALL_Z2 - 1),
            voidY = builder.absoluteY(lowestY - VOID_MARGIN),
            leaderboardSpots = leaderboards,
            npcSpots = npcSpots,
        )
    }

    // ---------------------------------------------------------------- island

    /** The main island below the plaza: soil, rock with ores, stalactites and things hanging below. Returns its lowest y. */
    private fun island(b: BlueprintBuilder, seed: Long): Int {
        val noise = ValueNoise(seed, 6)
        val spikes = List(14) {
            Spike(b.random.nextInt(-28, 29), b.random.nextInt(-28, 29), 2.0 + b.random.nextDouble() * 2.5, 6 + b.random.nextInt(9))
        }
        var lowest = 0
        for (x in -HALF..HALF) for (z in -HALF..HALF) {
            val edge = max(abs(x), abs(z)) * 0.55 + sqrt((x * x + z * z).toDouble()) * 0.45
            val t = (1.0 - edge / (HALF + 4)).coerceIn(0.0, 1.0)
            val spike = spikes.maxOf { it.extraDepth(x, z) }
            val depth = 3 + max(0, (t.pow(1.3) * 24 + (noise.at(x, z) - 0.5) * 8 + spike).roundToInt())
            for (k in 1..depth) {
                b.set(x, -k, z, rock(b, k, depth, edgeRim = max(abs(x), abs(z)) == HALF))
            }
            lowest = minOf(lowest, -depth - hang(b, x, -depth - 1, z))
        }
        return lowest
    }

    private class Spike(val x: Int, val z: Int, val radius: Double, val length: Int) {
        fun extraDepth(px: Int, pz: Int): Double {
            val d = sqrt(((px - x) * (px - x) + (pz - z) * (pz - z)).toDouble())
            return if (d >= radius) 0.0 else length * (1 - d / radius)
        }
    }

    /** The block [k] layers below the surface of a column that is [depth] deep. */
    private fun rock(b: BlueprintBuilder, k: Int, depth: Int, edgeRim: Boolean): Material = when {
        edgeRim && k == 1 -> MOSS_BLOCK
        k <= 2 -> b.pick(SOIL)
        k == depth && b.random.nextInt(4) == 0 -> MOSS_BLOCK
        b.random.nextInt(30) == 0 -> b.pick(ORES)
        else -> b.pick(ROCK)
    }

    /** Sometimes hangs a chain with a lantern, glow berries or roots below a column; returns how far it reaches. */
    private fun hang(b: BlueprintBuilder, x: Int, topY: Int, z: Int): Int {
        val roll = b.random.nextDouble()
        return when {
            roll < 0.006 -> {
                val length = 2 + b.random.nextInt(4)
                for (i in 0 until length) b.set(x, topY - i, z, b.data("minecraft:iron_chain[axis=y]"))
                b.set(x, topY - length, z, b.data("minecraft:lantern[hanging=true]"))
                length + 1
            }

            roll < 0.02 -> {
                val length = 1 + b.random.nextInt(4)
                for (i in 0 until length - 1) b.set(x, topY - i, z, b.data("minecraft:cave_vines_plant[berries=true]"))
                b.set(x, topY - length + 1, z, b.data("minecraft:cave_vines[berries=true]"))
                length
            }

            roll < 0.035 -> {
                b.set(x, topY, z, HANGING_ROOTS)
                1
            }

            else -> 0
        }
    }

    /** A few small floating islands around the lobby, purely decorative. Returns their lowest y. */
    private fun satellites(b: BlueprintBuilder, seed: Long): Int {
        val noise = ValueNoise(seed xor 0x5EED, 3)
        val islands = listOf(
            intArrayOf(-54, -6, 18, 7),
            intArrayOf(52, -10, -24, 6),
            intArrayOf(14, -16, 56, 5),
            intArrayOf(-30, -18, -54, 5),
        )
        var lowest = 0
        for ((cx, cy, cz, radius) in islands) {
            for (dx in -radius - 1..radius + 1) for (dz in -radius - 1..radius + 1) {
                val r = sqrt((dx * dx + dz * dz).toDouble()) + (noise.at(cx + dx, cz + dz) - 0.5) * 1.5
                if (r > radius) continue
                val depth = 2 + ((1 - r / radius) * radius * 1.6 + noise.at(cz + dz, cx + dx) * 2).roundToInt()
                b.set(cx + dx, cy, cz + dz, GRASS_BLOCK)
                for (k in 1..depth) b.set(cx + dx, cy - k, cz + dz, rock(b, k + 1, depth, false))
                lowest = minOf(lowest, cy - depth - hang(b, cx + dx, cy - depth - 1, cz + dz))
                if (r > 1.5 && b.random.nextInt(3) == 0) b.set(cx + dx, cy + 1, cz + dz, b.pick(PLANTS))
            }
            if (radius >= 6) tree(b, cx, cy + 1, cz, 4) else lampPost(b, cx, cz, cy)
        }
        return lowest
    }

    // ---------------------------------------------------------------- plaza

    /** The plaza floor at y = 0: inner court, copper ring, NPC terrace, worn stone bricks with light inlays. */
    private fun floor(b: BlueprintBuilder) {
        for (x in -HALF..HALF) for (z in -HALF..HALF) {
            val r = sqrt((x * x + z * z).toDouble())
            val material = when {
                r <= 2.5 -> POLISHED_BLACKSTONE
                r <= 8.5 -> if ((x + z) and 1 == 0) POLISHED_DEEPSLATE else DEEPSLATE_TILES
                r <= 9.6 -> WAXED_CUT_COPPER
                z < -3 && r <= 17.5 -> b.pick(TERRACE)
                r in 20.0..21.2 -> POLISHED_BLACKSTONE_BRICKS
                max(abs(x), abs(z)) >= HALF - 2 -> POLISHED_DEEPSLATE
                x % 6 == 0 && z % 6 == 0 -> SHROOMLIGHT
                else -> b.pick(BRICKS)
            }
            b.set(x, 0, z, material)
        }
        // Spawn rosette with an arrow pointing at the NPC row, and an orange stripe towards the kit editor.
        b.set(0, 0, 0, WAXED_CHISELED_COPPER)
        listOf(0 to -1, 0 to -2, -1 to -2, 1 to -2, 0 to -3).forEach { (x, z) -> b.set(x, 0, z, WAXED_CUT_COPPER) }
        b.fill(3, 0, -1, 8, 0, 0, ORANGE_TERRACOTTA)
        // Lit copper bulbs light the dark inner court.
        listOf(-5 to -5, 5 to -5, -5 to 5, 5 to 5).forEach { (x, z) -> b.set(x, 0, z, bulb(b)) }
    }

    /** A crenellated wall around the plaza with lantern pillars and corner towers. */
    private fun perimeter(b: BlueprintBuilder) {
        fun sides(i: Int) = listOf(i to -HALF, i to HALF, -HALF to i, HALF to i)

        for (i in -HALF..HALF) for ((x, z) in sides(i)) {
            b.set(x, 1, z, POLISHED_BLACKSTONE_BRICKS)
            for (y in 2..3) b.set(x, y, z, b.pick(BRICKS))
            if (i and 1 == 0) b.set(x, 4, z, STONE_BRICKS)
        }
        for (i in -32..32 step 8) for ((x, z) in sides(i)) {
            b.fill(x, 1, z, x, 5, z, DEEPSLATE_BRICKS)
            b.set(x, 6, z, LANTERN)
        }
        for (sx in listOf(-1, 1)) for (sz in listOf(-1, 1)) {
            val x1 = sx * (HALF - 4)
            val z1 = sz * (HALF - 4)
            val x2 = sx * HALF
            val z2 = sz * HALF
            b.fill(x1, 1, z1, x2, 1, z2, POLISHED_BLACKSTONE_BRICKS)
            b.fill(x1, 2, z1, x2, 7, z2, DEEPSLATE_BRICKS)
            for (x in minOf(x1, x2)..maxOf(x1, x2)) for (z in minOf(z1, z2)..maxOf(z1, z2)) {
                val outline = x == x1 || x == x2 || z == z1 || z == z2
                if (outline && (x + z) and 1 == 0) b.set(x, 8, z, DEEPSLATE_BRICKS)
            }
            b.set(sx * (HALF - 2), 8, sz * (HALF - 2), LANTERN)
        }
    }

    /** The castle keep behind the NPC row, with a crossed-swords emblem above the NPC backdrops. */
    private fun keep(b: BlueprintBuilder) {
        // Center wall and two flanking towers.
        b.fillMixed(-8, 1, -27, 8, 21, -21, BRICKS)
        for (x in -8..8 step 2) {
            b.set(x, 22, -21, STONE_BRICKS)
            b.set(x, 22, -27, STONE_BRICKS)
        }
        for (sx in listOf(-1, 1)) {
            val x1 = sx * 9
            val x2 = sx * 12
            b.fillMixed(x1, 1, -28, x2, 25, -20, BRICKS)
            for (x in minOf(x1, x2)..maxOf(x1, x2)) for (z in -28..-20) {
                val outline = x == x1 || x == x2 || z == -28 || z == -20
                if (outline && (x + z) and 1 == 0) b.set(x, 26, z, STONE_BRICKS)
            }
            for (y in listOf(8, 14, 20)) for (x in listOf(sx * 10, sx * 11)) b.set(x, y, -20, bulb(b))
        }
        b.fill(-12, 1, -28, 12, 2, -20, POLISHED_BLACKSTONE_BRICKS)
        b.fill(-8, 9, -21, 8, 9, -21, POLISHED_DEEPSLATE)

        // Emblem panel: copper frame, dark background, two crossed swords.
        for (x in -6..6) for (y in 10..20) {
            val frame = abs(x) == 6 || y == 10 || y == 20
            b.set(x, y, -21, if (frame) WAXED_CUT_COPPER else POLISHED_BLACKSTONE)
        }
        for (mirror in listOf(1, -1)) {
            b.set(-4 * mirror, 11, -21, GOLD_BLOCK)
            b.set(-3 * mirror, 12, -21, WAXED_COPPER_BLOCK)
            listOf(-2 to 13, -1 to 12, -3 to 14).forEach { (x, y) -> b.set(x * mirror, y, -21, GOLD_BLOCK) }
            for (i in 0..5) b.set((-1 + i) * mirror, 14 + i, -21, IRON_BLOCK)
        }
    }

    /** A round fountain south of the spawn: water sources inside a stone basin, a small upper bowl, lily pads. */
    private fun fountain(b: BlueprintBuilder) {
        val cz = 15
        for (dx in -5..5) for (dz in -5..5) {
            val r = sqrt((dx * dx + dz * dz).toDouble())
            when {
                r <= 3.5 -> {
                    b.set(dx, -1, cz + dz, if (abs(dx) == 2 && abs(dz) == 2) SEA_LANTERN else DEEPSLATE_TILES)
                    b.set(dx, 0, cz + dz, WATER)
                    b.set(dx, 1, cz + dz, WATER)
                }

                r <= 4.5 -> {
                    b.set(dx, 0, cz + dz, POLISHED_BLACKSTONE_BRICKS)
                    b.set(dx, 1, cz + dz, if (dx == 0 || dz == 0) CHISELED_STONE_BRICKS else STONE_BRICKS)
                }
            }
        }
        b.fill(0, 0, cz, 0, 3, cz, CHISELED_STONE_BRICKS)
        b.fill(-1, 4, cz - 1, 1, 4, cz + 1, POLISHED_BLACKSTONE_BRICKS)
        b.set(0, 4, cz, WATER)
        for (dx in listOf(-1, 1)) for (dz in listOf(-1, 1)) b.set(dx, 5, cz + dz, LANTERN)
        listOf(2 to 2, -2 to -2, 3 to 0, -1 to 3).forEach { (dx, dz) -> b.set(dx, 2, cz + dz, LILY_PAD) }
        // A bench facing the fountain.
        for (x in -2..2) b.set(x, 1, 21, b.data("minecraft:dark_oak_stairs[facing=south,half=bottom]"))
    }

    /** The paved path with an orange carpet from the inner court to the kit editor entrance (and into the hall). */
    private fun kitPath(b: BlueprintBuilder) {
        b.fill(10, 0, -2, HALL_X1 - 1, 0, 1, POLISHED_DEEPSLATE)
        b.fill(10, 0, -3, HALL_X1 - 1, 0, -3, WAXED_CUT_COPPER)
        b.fill(10, 0, 2, HALL_X1 - 1, 0, 2, WAXED_CUT_COPPER)
        b.fill(10, 1, -1, HALL_X2 - 1, 1, 0, ORANGE_CARPET)
    }

    /** The walled Kit-Editor hall: big glowing entrance in the west, glass windows, gabled roof. */
    private fun kitHall(b: BlueprintBuilder) {
        for (x in HALL_X1..HALL_X2) for (z in HALL_Z1..HALL_Z2) {
            val edge = x == HALL_X1 || x == HALL_X2 || z == HALL_Z1 || z == HALL_Z2
            b.set(x, 0, z, if (edge) POLISHED_BLACKSTONE_BRICKS else DARK_OAK_PLANKS)
        }
        b.walls(HALL_X1, 1, HALL_Z1, HALL_X2, 1, HALL_Z2, POLISHED_BLACKSTONE_BRICKS)
        for (y in 2 until HALL_CEILING) {
            for (x in HALL_X1..HALL_X2) {
                b.set(x, y, HALL_Z1, b.pick(BRICKS))
                b.set(x, y, HALL_Z2, b.pick(BRICKS))
            }
            for (z in HALL_Z1..HALL_Z2) {
                b.set(HALL_X1, y, z, b.pick(BRICKS))
                b.set(HALL_X2, y, z, b.pick(BRICKS))
            }
        }
        // Timber posts.
        for (x in listOf(HALL_X1, 24, 29, HALL_X2)) for (z in listOf(HALL_Z1, HALL_Z2)) {
            b.fill(x, 1, z, x, HALL_CEILING - 1, z, DARK_OAK_LOG)
        }
        for (z in listOf(-3, 2)) b.fill(HALL_X2, 1, z, HALL_X2, HALL_CEILING - 1, z, DARK_OAK_LOG)
        // Windows and wall lights.
        for (z in listOf(HALL_Z1, HALL_Z2)) {
            for (range in listOf(21..23, 25..28, 30..32)) b.fill(range.first, 3, z, range.last, 6, z, GLASS)
            for (x in listOf(22, 26, 27, 31)) b.set(x, 8, z, bulb(b))
        }
        b.fill(HALL_X2, 3, -6, HALL_X2, 6, -4, GLASS)
        b.fill(HALL_X2, 3, 3, HALL_X2, 6, 5, GLASS)
        // Copper feature wall opposite the entrance.
        b.fill(HALL_X2, 2, -2, HALL_X2, 8, 1, WAXED_CUT_COPPER)
        b.fill(HALL_X2, 5, -1, HALL_X2, 5, 0, bulb(b))
        b.fill(HALL_X2, 8, -2, HALL_X2, 8, 1, WAXED_CHISELED_COPPER)

        // Entrance: 4 wide, 5 high, framed by froglights, with an orange board above it.
        b.fill(HALL_X1, 1, -2, HALL_X1, 5, 1, AIR)
        b.fill(HALL_X1, 1, -3, HALL_X1, 6, -3, OCHRE_FROGLIGHT)
        b.fill(HALL_X1, 1, 2, HALL_X1, 6, 2, OCHRE_FROGLIGHT)
        b.fill(HALL_X1, 6, -3, HALL_X1, 6, 2, OCHRE_FROGLIGHT)
        b.fill(HALL_X1, 7, -3, HALL_X1, 9, 2, ORANGE_CONCRETE)
        b.fill(HALL_X1, 7, -4, HALL_X1, 9, -4, DARK_OAK_LOG)
        b.fill(HALL_X1, 7, 3, HALL_X1, 9, 3, DARK_OAK_LOG)
        b.set(HALL_X1, 8, -1, IRON_BLOCK)
        b.set(HALL_X1, 8, 0, IRON_BLOCK)

        // Ceiling with hanging lanterns.
        b.fill(HALL_X1, HALL_CEILING, HALL_Z1, HALL_X2, HALL_CEILING, HALL_Z2, DARK_OAK_PLANKS)
        for (x in listOf(23, 30)) for (z in listOf(-3, 2)) {
            b.set(x, HALL_CEILING - 1, z, b.data("minecraft:iron_chain[axis=y]"))
            b.set(x, HALL_CEILING - 2, z, b.data("minecraft:waxed_copper_lantern[hanging=true]"))
        }

        // Gabled roof, ridge along x.
        val northStair = b.data("minecraft:deepslate_tile_stairs[facing=south,half=bottom]")
        val southStair = b.data("minecraft:deepslate_tile_stairs[facing=north,half=bottom]")
        for (k in 0..7) {
            val y = HALL_CEILING + 1 + k
            val zNorth = HALL_Z1 - 1 + k
            val zSouth = HALL_Z2 + 1 - k
            for (x in HALL_X1 - 1..HALL_X2 + 1) {
                b.set(x, y, zNorth, northStair)
                b.set(x, y, zSouth, southStair)
            }
            if (zNorth + 1 <= zSouth - 1) b.fill(HALL_X1, y, zNorth + 1, HALL_X2, y, zSouth - 1, DARK_OAK_PLANKS)
        }
        val ridge = b.data("minecraft:waxed_cut_copper_slab[type=bottom]")
        for (x in HALL_X1 - 1..HALL_X2 + 1) for (z in -1..0) b.set(x, HALL_CEILING + 9, z, ridge)

        // The carpet runner continues through the doorway into the hall.
        b.fill(HALL_X1, 1, -1, HALL_X2 - 1, 1, 0, ORANGE_CARPET)
    }

    /** A sealed "portal" arch showing off the arenas, with cracked tiles in front of it. */
    private fun arenaPortal(b: BlueprintBuilder) {
        val x = 22
        b.fill(17, 0, 14, 21, 0, 18, CRACKED_DEEPSLATE_TILES)
        b.fill(x, 1, 13, x, 8, 19, POLISHED_BLACKSTONE_BRICKS)
        b.fill(x, 1, 14, x, 6, 18, CRYING_OBSIDIAN)
        b.fill(x, 1, 15, x, 5, 17, PURPLE_STAINED_GLASS)
        b.fill(x, 8, 15, x, 8, 17, AMETHYST_BLOCK)
        b.set(x, 9, 13, LANTERN)
        b.set(x, 9, 19, LANTERN)
        b.set(x, 9, 16, bulb(b))
    }

    /** Raised tree planters in the four corners of the plaza. */
    private fun groves(b: BlueprintBuilder) {
        for ((cx, cz) in listOf(-26 to -26, 26 to -26, -26 to 26, 26 to 26)) {
            for (dx in -5..5) for (dz in -5..5) {
                val r = sqrt((dx * dx + dz * dz).toDouble())
                when {
                    r <= 3.5 -> {
                        b.set(cx + dx, 1, cz + dz, GRASS_BLOCK)
                        if (r > 1.5 && b.random.nextInt(2) == 0) b.set(cx + dx, 2, cz + dz, b.pick(PLANTS))
                    }

                    r <= 4.5 -> b.set(cx + dx, 1, cz + dz, b.pick(BRICKS))
                }
            }
            tree(b, cx, 2, cz, 6)
        }
    }

    // ---------------------------------------------------------------- npcs & leaderboards

    /** A pedestal (big for ranked/unranked) with a colour-coded backdrop; returns the NPC position on top. */
    private fun npcStand(b: BlueprintBuilder, stand: NpcStand): ArenaPosition {
        val (x, z) = stand.x to stand.z
        val standY = if (stand.prominent) {
            podiumRing(b, x, 1, z, 2, "polished_blackstone_brick")
            b.fill(x - 1, 1, z - 1, x + 1, 1, z + 1, POLISHED_BLACKSTONE_BRICKS)
            podiumRing(b, x, 2, z, 1, "polished_blackstone_brick")
            b.set(x, 2, z, WAXED_CHISELED_COPPER)
            3.0
        } else {
            podiumRing(b, x, 1, z, 1, "polished_blackstone_brick")
            b.set(x, 1, z, WAXED_CHISELED_COPPER)
            2.0
        }

        val w = if (stand.prominent) 2 else 1
        val top = if (stand.prominent) 7 else 5
        val bz = z - w - 1
        for (px in x - w..x + w) {
            b.set(px, 1, bz, POLISHED_BLACKSTONE_BRICKS)
            for (y in 2..top) b.set(px, y, bz, stand.panel)
            b.set(px, top + 1, bz, DARK_OAK_PLANKS)
            b.set(px, top + 1, bz + 1, DARK_OAK_PLANKS)
        }
        val iconY = if (stand.prominent) 5 else 4
        b.set(x, iconY, bz, stand.icon)
        if (stand.prominent) {
            listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1).forEach { (dx, dy) -> b.set(x + dx, iconY + dy, bz, stand.icon) }
        }
        for (px in listOf(x - w - 1, x + w + 1)) {
            b.fill(px, 1, bz, px, top + 1, bz, DARK_OAK_LOG)
            b.set(px, top + 2, bz, LANTERN)
        }
        b.set(x, top, bz + 1, b.data("minecraft:lantern[hanging=true]"))

        return b.position(x + 0.5, standY, z + 0.5, SPAWN_X, SPAWN_Z)
    }

    /** A 3x3 info podium: deepslate steps around a bookshelf; returns the NPC position on top. */
    private fun infoPodium(b: BlueprintBuilder, podium: InfoPodium): ArenaPosition {
        podiumRing(b, podium.x, 1, podium.z, 1, "polished_deepslate")
        b.set(podium.x, 1, podium.z, BOOKSHELF)
        return b.position(podium.x + 0.5, 2.0, podium.z + 0.5, podium.lookX, podium.lookZ)
    }

    /** A square ring of stairs rising towards the center, with slabs on the corners. */
    private fun podiumRing(b: BlueprintBuilder, cx: Int, y: Int, cz: Int, radius: Int, block: String) {
        val slab = b.data("minecraft:${block}_slab[type=bottom]")
        for (dx in -radius..radius) for (dz in -radius..radius) {
            if (max(abs(dx), abs(dz)) != radius) continue
            val facing = when {
                abs(dx) == radius && abs(dz) == radius -> null
                dz == radius -> "north"
                dz == -radius -> "south"
                dx == radius -> "west"
                else -> "east"
            }
            val data = facing?.let { b.data("minecraft:${block}_stairs[facing=$it,half=bottom]") } ?: slab
            b.set(cx + dx, y, cz + dz, data)
        }
    }

    /**
     * A leaderboard wall whose face center block is ([faceX], [faceZ]), facing ([dirX], [dirZ]) into the plaza.
     * Returns the hologram spot two blocks in front of the face.
     */
    private fun leaderboardWall(b: BlueprintBuilder, faceX: Int, faceZ: Int, dirX: Int, dirZ: Int): ArenaPosition {
        val tx = -dirZ
        val tz = dirX
        fun put(u: Int, depth: Int, y: Int, material: Material) =
            b.set(faceX + u * tx - depth * dirX, y, faceZ + u * tz - depth * dirZ, material)

        fun putData(u: Int, depth: Int, y: Int, data: BlockData) =
            b.set(faceX + u * tx - depth * dirX, y, faceZ + u * tz - depth * dirZ, data)

        for (u in -3..3) for (d in 0..2) for (y in 1..8) put(u, d, y, if (y == 1) POLISHED_BLACKSTONE_BRICKS else POLISHED_DEEPSLATE)
        for (u in -2..2) {
            for (y in 2..7) put(u, 0, y, POLISHED_BLACKSTONE)
            put(u, 0, 8, WAXED_CUT_COPPER)
            for (d in 0..2) put(u, d, 9, CHISELED_STONE_BRICKS)
            for (k in 1..3) put(u, -k, 0, POLISHED_DEEPSLATE)
        }
        for (u in listOf(-3, 3)) {
            for (y in 1..9) put(u, 0, y, DARK_OAK_LOG)
            put(u, 0, 10, LANTERN)
        }
        putData(0, 1, 10, bulb(b))

        val spotX = faceX + 0.5 + dirX * 2.5
        val spotZ = faceZ + 0.5 + dirZ * 2.5
        return b.position(spotX, 3.5, spotZ, spotX + dirX, spotZ + dirZ)
    }

    // ---------------------------------------------------------------- small parts

    /** A lamp post: blackstone wall base, dark oak fence, lit copper bulb head, slab cap; standing on [groundY]. */
    private fun lampPost(b: BlueprintBuilder, x: Int, z: Int, groundY: Int = 0) {
        b.set(x, groundY + 1, z, POLISHED_BLACKSTONE_BRICK_WALL)
        b.set(x, groundY + 2, z, DARK_OAK_FENCE)
        b.set(x, groundY + 3, z, DARK_OAK_FENCE)
        b.set(x, groundY + 4, z, bulb(b))
        b.set(x, groundY + 5, z, b.data("minecraft:polished_blackstone_brick_slab[type=bottom]"))
    }

    /** A dark oak trunk of [height] with a round crown of persistent (non-decaying) leaves, starting at [y]. */
    private fun tree(b: BlueprintBuilder, x: Int, y: Int, z: Int, height: Int) {
        val leaves = listOf(
            b.data("minecraft:dark_oak_leaves[persistent=true]"),
            b.data("minecraft:dark_oak_leaves[persistent=true]"),
            b.data("minecraft:azalea_leaves[persistent=true]"),
            b.data("minecraft:flowering_azalea_leaves[persistent=true]"),
        )
        val crownY = y + height
        val radius = if (height >= 6) 3.2 else 2.4
        val r = radius.toInt() + 1
        for (dx in -r..r) for (dy in -r..r) for (dz in -r..r) {
            if (sqrt((dx * dx + dy * dy + dz * dz).toDouble()) > radius) continue
            b.set(x + dx, crownY + dy, z + dz, leaves[b.random.nextInt(leaves.size)])
        }
        b.fill(x, y, z, x, crownY, z, DARK_OAK_LOG)
    }

    private fun bulb(b: BlueprintBuilder) = b.data("minecraft:waxed_copper_bulb[lit=true]")

    private fun BlueprintBuilder.pick(palette: List<Material>) = palette[random.nextInt(palette.size)]

    private fun BlueprintBuilder.fill(x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int, data: BlockData) {
        for (x in minOf(x1, x2)..maxOf(x1, x2)) for (y in minOf(y1, y2)..maxOf(y1, y2)) for (z in minOf(z1, z2)..maxOf(z1, z2)) {
            set(x, y, z, data)
        }
    }

    /** Smooth 2D value noise in [0, 1) on a grid of [cell] blocks; deterministic for a seed. */
    private class ValueNoise(private val seed: Long, private val cell: Int) {
        private fun corner(x: Int, z: Int) = Random(seed xor (x * 73_856_093L) xor (z * 19_349_663L)).nextDouble()

        private fun smooth(t: Double) = t * t * (3 - 2 * t)

        fun at(x: Int, z: Int): Double {
            val gx = Math.floorDiv(x, cell)
            val gz = Math.floorDiv(z, cell)
            val tx = smooth((x - gx * cell).toDouble() / cell)
            val tz = smooth((z - gz * cell).toDouble() / cell)
            val top = corner(gx, gz) * (1 - tx) + corner(gx + 1, gz) * tx
            val bottom = corner(gx, gz + 1) * (1 - tx) + corner(gx + 1, gz + 1) * tx
            return top * (1 - tz) + bottom * tz
        }
    }
}
