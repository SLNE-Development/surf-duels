package dev.slne.surf.duels.core.common.model

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import kotlinx.serialization.Serializable

/**
 * An arena. Its blocks live in a Polar template world ([templateWorldUuid]); every round loads a temporary copy, so
 * coordinates here are valid in the template and in every copy. [templateRevision] grows on every template save and
 * invalidates cached template bytes.
 */
@Serializable
data class ArenaDefinition(
    val id: String,
    val displayName: String,
    val iconMaterial: String,
    val templateWorldUuid: SerializableUUID,
    val spawn1: ArenaPosition?,
    val spawn2: ArenaPosition?,
    val spectatorSpawn: ArenaPosition?,
    val bounds: ArenaBounds?,
    /** Players below this height die. */
    val minY: Int,
    val tags: Set<String>,
    val enabled: Boolean,
    val templateRevision: Int,
) {
    val complete get() = spawn1 != null && spawn2 != null && bounds != null
    val playable get() = enabled && complete

    fun matches(rules: ModeRules) = rules.arenaTags.isEmpty() || rules.arenaTags.any { it in tags }

    companion object {
        val ID_PATTERN = Regex("[a-z0-9_]{1,32}")
    }
}

@Serializable
data class ArenaPosition(
    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
)

@Serializable
data class ArenaBounds(
    val minX: Int,
    val minY: Int,
    val minZ: Int,
    val maxX: Int,
    val maxY: Int,
    val maxZ: Int,
) {
    fun contains(x: Int, y: Int, z: Int) = x in minX..maxX && y in minY..maxY && z in minZ..maxZ

    fun containsHorizontally(x: Double, z: Double) = x >= minX && x < maxX + 1 && z >= minZ && z < maxZ + 1

    companion object {
        fun of(x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int) = ArenaBounds(
            minOf(x1, x2), minOf(y1, y2), minOf(z1, z2),
            maxOf(x1, x2), maxOf(y1, y2), maxOf(z1, z2),
        )
    }
}
