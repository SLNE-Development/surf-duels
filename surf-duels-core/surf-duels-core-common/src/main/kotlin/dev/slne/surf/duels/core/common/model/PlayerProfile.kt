package dev.slne.surf.duels.core.common.model

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import kotlinx.serialization.Serializable

/** Everything Paper caches about a player while they are online. */
@Serializable
data class PlayerProfile(
    val stats: PlayerStats,
    val ratings: List<PlayerRating>,
    val kits: List<CustomKit>,
    val layouts: List<KitLayout>,
)

@Serializable
data class PlayerStats(
    val uuid: SerializableUUID,
    val name: String,
    /** Average ranked elo of the placed modes, null while no mode is placed. */
    val globalElo: Int?,
    val rankedWins: Int,
    val winstreak: Int,
    val bestWinstreak: Int,
    val duelsPlayed: Int,
    val challengesEnabled: Boolean,
    val spectateEnabled: Boolean,
)

@Serializable
data class PlayerRating(
    val uuid: SerializableUUID,
    val modeId: String,
    val rankedElo: Int,
    val rankedGames: Int,
    val rankedWins: Int,
    val rankedLosses: Int,
    /** Placement matches are done. */
    val placed: Boolean,
    val hiddenMmr: Int,
    val winstreak: Int,
    val bestWinstreak: Int,
) {
    companion object {
        fun initial(uuid: SerializableUUID, modeId: String) = PlayerRating(
            uuid = uuid,
            modeId = modeId,
            rankedElo = RatingRules.START_ELO,
            rankedGames = 0,
            rankedWins = 0,
            rankedLosses = 0,
            placed = false,
            hiddenMmr = RatingRules.START_ELO,
            winstreak = 0,
            bestWinstreak = 0,
        )
    }
}

/**
 * A kit a player built in the kit zone. [items] uses the same layout as [DuelMode.kitItems]. [baseModeId] decides
 * the rules and arenas the kit is played with.
 */
@Serializable
data class CustomKit(
    val owner: SerializableUUID,
    val slot: Int,
    val name: String,
    val iconMaterial: String,
    val baseModeId: String,
    val items: ByteArray,
    val updatedAt: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CustomKit) return false
        return owner == other.owner && slot == other.slot && name == other.name &&
                iconMaterial == other.iconMaterial && baseModeId == other.baseModeId &&
                items.contentEquals(other.items) && updatedAt == other.updatedAt
    }

    override fun hashCode(): Int {
        var result = owner.hashCode()
        result = 31 * result + slot
        result = 31 * result + updatedAt.hashCode()
        return result
    }

    companion object {
        const val MAX_NAME_LENGTH = 24
    }
}

/**
 * The player's arrangement of a mode kit. [slots] has 36 entries: the storage slot index i of the layout takes the
 * item from kit storage slot `slots[i]`. Armor and offhand are never moved.
 */
@Serializable
data class KitLayout(
    val uuid: SerializableUUID,
    val modeId: String,
    val kitRevision: Int,
    val slots: List<Int>,
) {
    val valid get() = slots.size == STORAGE_SLOTS && slots.sorted() == (0 until STORAGE_SLOTS).toList()

    companion object {
        const val STORAGE_SLOTS = 36
    }
}
